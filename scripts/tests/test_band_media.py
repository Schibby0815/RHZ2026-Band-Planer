"""Automated unit & integration tests for Phase 09D band images, media verification, revocation, and signed package #9."""

from __future__ import annotations

import copy
import json
import shutil
import sys
import tempfile
import unittest
from pathlib import Path

_TESTS_DIR = Path(__file__).resolve().parent
_SCRIPTS_DIR = _TESTS_DIR.parent
_REPO_ROOT = _SCRIPTS_DIR.parent
if str(_SCRIPTS_DIR) not in sys.path:
    sys.path.insert(0, str(_SCRIPTS_DIR))

from rockharz_checker.band_research import (
    ImageResearchCandidate,
    ProposalApprovalError,
    build_revoked_media_entry,
    build_verified_media_entry,
    evaluate_image_candidate_for_review,
)
from rockharz_checker.signing import TrustedKeyEntry, verify_signed_package
from rockharz_checker.validator import (
    compute_media_approval_sha256,
    compute_sha256,
    is_allowed_binary_media_path,
    is_license_complete_for_approval,
    is_plausible_real_utc_timestamp,
    is_safe_image_url,
    is_valid_image_magic_bytes,
    validate_package_directory,
)

SCHEMA_DIR = _REPO_ROOT / "app/src/main/resources/schema"
PILOT_JSON = _REPO_ROOT / "docs/band_research/pilot_band_images.json"
MAIN_ASSETS = _REPO_ROOT / "app/src/main/assets"
ARCHIVE_ASSETS = _REPO_ROOT / "app/src/archiveTest/assets"
FEED_ROOT = _REPO_ROOT / "app/src/archiveTest/resources/online_test_feed"
V8_DIR = FEED_ROOT / "v8_new_band_spotify"
V9_DIR = FEED_ROOT / "v9_band_images"
V10_DIR = FEED_ROOT / "v10_band_images_verified_timestamps"

TRUSTED_ARCHIVE_TEST_KEYS = [
    TrustedKeyEntry("rhz-archivetest-ed25519-v1", "iZN5/Xv+oaY8krX9GxbiIRHhHbl8w9UNSBSjU9WEV0M=", "archive_test", "ACTIVE"),
    TrustedKeyEntry("rhz-archivetest-ed25519-v2", "z75ewwarT8/SieRyiycRSs1OL4TEtjZ/Paxe4XjEIz0=", "archive_test", "ACTIVE"),
    TrustedKeyEntry("rhz-archivetest-ed25519-v3", "FnFp9/KuyxW70aozKM45vNIsnxm9WzWhQcPcq6Qe3QE=", "archive_test", "ACTIVE"),
    TrustedKeyEntry("rhz-archivetest-ed25519-v4", "2jdpa1Ndc6K2f5oRhfouy42tCvIDj2tutbcq8YzMEiY=", "archive_test", "ACTIVE"),
    TrustedKeyEntry("rhz-archivetest-ed25519-v5", "1vOgsmr/C2TpLnfT9BZrdpk/FYzM3lBU1nezUZvewqQ=", "archive_test", "ACTIVE"),
    TrustedKeyEntry("rhz-archivetest-ed25519-v6", "QhYgq0++09TXkrtLC8PSrPL08Hc1TRpPtqLlT/As+eM=", "archive_test", "ACTIVE"),
    TrustedKeyEntry("rhz-archivetest-ed25519-v7", "xGH+DCcmWsSyLKCrB2wpG+u+3kovREgGuKBQL7V2VGM=", "archive_test", "ACTIVE"),
    TrustedKeyEntry("rhz-archivetest-ed25519-v8", "cY7fML672mgwdDLHobzSmm0WycJLGWyNelzr+1GUkH0=", "archive_test", "ACTIVE"),
    TrustedKeyEntry("rhz-archivetest-ed25519-v9", "ulGMeEGD6PcrfILp+oCwirS0grHmUzewXmOfNtTJ6S8=", "archive_test", "ACTIVE"),
]


class Phase09DBandMediaTests(unittest.TestCase):
    def _sample_candidate(self, **overrides) -> ImageResearchCandidate:
        base = dict(
            band_id="band_sabaton",
            band_name="Sabaton",
            image_id="img_sabaton_norway_2010",
            title="Sabaton – Live 2010",
            caption="Sabaton live auf der Bühne (2010)",
            author="Torbjørn S.",
            source_url="https://commons.wikimedia.org/wiki/File:Sabaton_-_Norway_Rock_2010_01.jpg",
            image_url="https://thumb.wikimedia.org/wikipedia/commons/thumb/a/a2/Sabaton_-_Norway_Rock_2010_01.jpg/960px-Sabaton_-_Norway_Rock_2010_01.jpg",
            license_name="CC BY 3.0",
            spdx_id="CC-BY-3.0",
            license_url="https://creativecommons.org/licenses/by/3.0/",
            attribution_text="Foto: Torbjørn S., Lizenz: CC BY 3.0, Quelle: Wikimedia Commons",
            modification_notice="Skaliert auf 960 px für mobile Anzeige",
            local_asset_path="band_images/img_sabaton_norway_2010.jpg",
            checksum_sha256="a" * 64,
            mime_type="image/jpeg",
            width=960,
            height=640,
            file_size_bytes=123456,
            focal_bias_y=0.25,
        )
        base.update(overrides)
        return ImageResearchCandidate(**base)

    def test_01_pilot_band_images_metadata_and_approval_hashes_are_consistent(self) -> None:
        pilot = json.loads(PILOT_JSON.read_text(encoding="utf-8"))
        entries = pilot["pilotImages"]
        self.assertEqual(len(entries), 13)

        main_count = sum(1 for e in entries if e["scope"] == "bundled_main_and_archive")
        archive_only = sum(1 for e in entries if e["scope"] == "bundled_archive_only")
        v9_add = sum(1 for e in entries if e["scope"] == "package_v9_add")
        v9_update = sum(1 for e in entries if e["scope"] == "package_v9_update")
        self.assertEqual((main_count, archive_only, v9_add, v9_update), (8, 3, 1, 1))

        top_ok, top_err = is_plausible_real_utc_timestamp(pilot.get("verifiedAt"))
        self.assertTrue(top_ok, f"pilot_band_images.json verifiedAt unplausibel: {top_err}")

        for entry in entries:
            self.assertNotIn("isApproved", entry, "Raw JSON darf niemals isApproved setzen")
            ver = entry["mediaVerification"]
            self.assertEqual(ver["status"], "VERIFIED")
            self.assertEqual(ver["verifiedBandId"], entry["bandId"])
            self.assertEqual(ver["verifiedImageId"], entry["imageId"])
            self.assertEqual(ver["verifiedSha256"], entry["checksum"])
            ts_ok, ts_err = is_plausible_real_utc_timestamp(ver.get("verifiedAt"))
            self.assertTrue(ts_ok, f"Unplausibler UTC-Zeitstempel bei {entry['imageId']}: {ts_err}")
            recomputed = compute_media_approval_sha256(entry["bandId"], entry)
            self.assertEqual(ver["approvalSha256"], recomputed, f"approvalSha256 mismatch for {entry['imageId']}")
            self.assertTrue(
                is_license_complete_for_approval(entry["license"], entry["author"], entry["sourceUrl"]),
                f"Incomplete license for {entry['imageId']}",
            )
            self.assertNotEqual(entry["license"]["licenseName"].strip().lower(), "attribution")
            self.assertEqual(entry["imageType"], "PHOTO")

    def test_02_signed_package_v9_verifies_end_to_end_against_v8(self) -> None:
        res = verify_signed_package(
            package_dir=V9_DIR,
            schema_dir=SCHEMA_DIR,
            trusted_keys=TRUSTED_ARCHIVE_TEST_KEYS,
            expected_channel="archive_test",
            min_package_sequence=9,
            previous_verified_dir=V8_DIR,
        )
        self.assertTrue(res.is_valid, f"v9_band_images muss gültig verifizieren: {res.errors}")
        self.assertIsNotNone(res.index_data)
        self.assertEqual(res.index_data["packageSequence"], 9)
        self.assertEqual(res.verified_key_id, "rhz-archivetest-ed25519-v8")

        # 2025 & 2026 immutable vs #8
        self.assertEqual(
            (V8_DIR / "json/festival_2025.json").read_bytes(),
            (V9_DIR / "json/festival_2025.json").read_bytes(),
        )
        self.assertEqual(
            (V8_DIR / "json/festival_2026.json").read_bytes(),
            (V9_DIR / "json/festival_2026.json").read_bytes(),
        )

        # Verify 12 verified photos + 1 isolated unapproved candidate (band_dust_bolt) + band_rauhbein image-free
        bands = json.loads((V9_DIR / "bands.json").read_text(encoding="utf-8"))
        by_id = {b["bandId"]: b for b in bands}
        verified_bands = [
            b["bandId"]
            for b in bands
            if b.get("images") and (b["images"][0].get("mediaVerification") or {}).get("status") == "VERIFIED"
        ]
        self.assertEqual(len(verified_bands), 12)
        self.assertIn("band_sabaton", verified_bands)
        self.assertIn("band_accept", verified_bands)
        self.assertEqual(by_id["band_accept"]["images"][0]["imageId"], "img_accept_wacken_2024_v2")
        self.assertEqual(by_id["band_sabaton"]["images"][0]["imageId"], "img_sabaton_norway_2010")
        self.assertEqual(by_id["band_sabaton"]["spotifyVerification"]["status"], "VERIFIED")
        self.assertEqual(by_id["band_rauhbein"]["images"], [])

        # Dust Bolt carries deliberate unapproved candidate (no mediaVerification)
        self.assertEqual(len(by_id["band_dust_bolt"]["images"]), 1)
        self.assertIsNone(by_id["band_dust_bolt"]["images"][0].get("mediaVerification"))

    def test_03_existing_signed_packages_v1_through_v9_remain_fully_valid(self) -> None:
        scenarios = [
            ("v1_no_update", 1, None),
            ("v2_update_available", 2, "v1_no_update"),
            ("v3_key_rotation", 3, "v2_update_available"),
            ("v4_alarm_update", 4, "v3_key_rotation"),
            ("v5_band_profiles", 5, "v4_alarm_update"),
            ("v6_band_profiles_editorial", 6, "v5_band_profiles"),
            ("v7_band_profiles_rauhbein", 7, "v6_band_profiles_editorial"),
            ("v8_new_band_spotify", 8, "v7_band_profiles_rauhbein"),
            ("v9_band_images", 9, "v8_new_band_spotify"),
        ]
        for folder, seq, prev_folder in scenarios:
            res = verify_signed_package(
                package_dir=FEED_ROOT / folder,
                schema_dir=SCHEMA_DIR,
                trusted_keys=TRUSTED_ARCHIVE_TEST_KEYS,
                expected_channel="archive_test",
                min_package_sequence=seq,
                previous_verified_dir=(FEED_ROOT / prev_folder) if prev_folder else None,
            )
            self.assertTrue(res.is_valid, f"Bestandspaket {folder} (#{seq}) muss gültig bleiben: {res.errors}")

    def test_04_validator_rejects_tampered_approval_hash_wrong_band_and_corrupted_jpeg(self) -> None:
        with tempfile.TemporaryDirectory() as tmp:
            # A) Tampered approvalSha256
            pkg_a = Path(tmp) / "tampered_approval"
            shutil.copytree(V9_DIR, pkg_a)
            (pkg_a / "package_index.json").unlink()
            (pkg_a / "package_index.json.sig").unlink()
            bands = json.loads((pkg_a / "bands.json").read_text(encoding="utf-8"))
            for b in bands:
                if b["bandId"] == "band_sabaton":
                    b["images"][0]["author"] = "Manipulierter Fotograf"
            (pkg_a / "bands.json").write_text(json.dumps(bands, ensure_ascii=False, indent=2), encoding="utf-8")
            rep_a = validate_package_directory(pkg_a, SCHEMA_DIR, allow_signed_index_files=False)
            self.assertFalse(rep_a.is_valid)
            self.assertTrue(any("approvalSha256" in e for e in rep_a.errors), rep_a.errors)

            # B) Corrupted JPEG magic bytes in band_images/
            pkg_b = Path(tmp) / "bad_magic"
            shutil.copytree(V9_DIR, pkg_b)
            (pkg_b / "package_index.json").unlink()
            (pkg_b / "package_index.json.sig").unlink()
            (pkg_b / "band_images/img_sabaton_norway_2010.jpg").write_bytes(b"NOT_A_REAL_JPEG_HEADER_123456")
            rep_b = validate_package_directory(pkg_b, SCHEMA_DIR, allow_signed_index_files=False)
            self.assertFalse(rep_b.is_valid)
            self.assertTrue(any("Magic" in e or "Header" in e or "SHA-256" in e for e in rep_b.errors), rep_b.errors)

            # C) Unreferenced binary file in band_images/
            pkg_c = Path(tmp) / "unreferenced_img"
            shutil.copytree(V9_DIR, pkg_c)
            (pkg_c / "package_index.json").unlink()
            (pkg_c / "package_index.json.sig").unlink()
            valid_jpeg = (pkg_c / "band_images/img_sabaton_norway_2010.jpg").read_bytes()
            (pkg_c / "band_images/img_orphan_sneaky.jpg").write_bytes(valid_jpeg)
            rep_c = validate_package_directory(pkg_c, SCHEMA_DIR, allow_signed_index_files=False)
            self.assertFalse(rep_c.is_valid)
            self.assertTrue(
                any("referenziert" in e or "Nicht im Manifest deklarierte Dateien" in e for e in rep_c.errors),
                rep_c.errors,
            )

            # D) Raw JSON isApproved=true rejected by strict schema
            pkg_d = Path(tmp) / "forged_is_approved"
            shutil.copytree(V9_DIR, pkg_d)
            (pkg_d / "package_index.json").unlink()
            (pkg_d / "package_index.json.sig").unlink()
            bands_d = json.loads((pkg_d / "bands.json").read_text(encoding="utf-8"))
            for b in bands_d:
                if b["bandId"] == "band_dust_bolt":
                    b["images"][0]["isApproved"] = True
            (pkg_d / "bands.json").write_text(json.dumps(bands_d, ensure_ascii=False, indent=2), encoding="utf-8")
            rep_d = validate_package_directory(pkg_d, SCHEMA_DIR, allow_signed_index_files=False)
            self.assertFalse(rep_d.is_valid)

    def test_05_validator_accepts_revoked_media_with_warning_and_blocks_local_file(self) -> None:
        with tempfile.TemporaryDirectory() as tmp:
            pkg = Path(tmp) / "revoked_case"
            shutil.copytree(V9_DIR, pkg)
            (pkg / "package_index.json").unlink()
            (pkg / "package_index.json.sig").unlink()
            (pkg / "band_images/img_sabaton_norway_2010.jpg").unlink()
            bands = json.loads((pkg / "bands.json").read_text(encoding="utf-8"))
            for b in bands:
                if b["bandId"] == "band_sabaton":
                    b["images"] = [
                        build_revoked_media_entry(
                            existing_image=b["images"][0],
                            band_id="band_sabaton",
                            revocation_reason="Lizenz auf Wikimedia Commons nachträglich entzogen",
                            revoked_at="2027-05-15T10:00:00Z",
                        )
                    ]
            (pkg / "bands.json").write_text(json.dumps(bands, ensure_ascii=False, indent=2), encoding="utf-8")
            rep = validate_package_directory(pkg, SCHEMA_DIR, allow_signed_index_files=False)
            self.assertTrue(rep.is_valid, f"Widerruf muss gültiges Paket ergeben: {rep.errors}")
            self.assertTrue(any("revoked" in w.lower() or "widerrufen" in w.lower() for w in rep.warnings), rep.warnings)

    def test_06_url_path_license_and_magic_byte_helpers(self) -> None:
        self.assertTrue(is_safe_image_url("https://upload.wikimedia.org/wikipedia/commons/test.jpg"))
        self.assertFalse(is_safe_image_url("http://upload.wikimedia.org/test.jpg"))
        self.assertFalse(is_safe_image_url("https://localhost/test.jpg"))
        self.assertFalse(is_safe_image_url("https://127.0.0.1/test.jpg"))
        self.assertFalse(is_safe_image_url("https://192.168.1.5/test.jpg"))
        self.assertFalse(is_safe_image_url("file:///etc/passwd"))

        self.assertTrue(is_allowed_binary_media_path("band_images/img_test_01.jpg"))
        self.assertFalse(is_allowed_binary_media_path("band_images/../secret.jpg"))
        self.assertFalse(is_allowed_binary_media_path("band_images/img_test.svg"))
        self.assertFalse(is_allowed_binary_media_path("other/img_test.jpg"))

        self.assertTrue(is_valid_image_magic_bytes(b"\xff\xd8\xff\xe0\x00\x10JFIF\x00\x01\x01\x00", "image/jpeg"))
        self.assertTrue(is_valid_image_magic_bytes(b"\x89PNG\r\n\x1a\n\x00\x00\x00\rIHDR", "image/png"))
        self.assertTrue(is_valid_image_magic_bytes(b"RIFF\x10\x00\x00\x00WEBPVP8 ", "image/webp"))
        self.assertFalse(is_valid_image_magic_bytes(b"<svg xmlns='http://www.w3.org/2000/svg'/>", "image/jpeg"))

        # Generic Attribution must be rejected
        self.assertFalse(
            is_license_complete_for_approval(
                {
                    "licenseName": "Attribution",
                    "spdxId": "CC-BY-4.0",
                    "url": "https://creativecommons.org/licenses/by/4.0/",
                    "attributionText": "Foto: Test",
                },
                author="Test",
                source_url="https://commons.wikimedia.org/wiki/File:Test.jpg",
            )
        )

    def test_07_band_research_phase09d_candidate_and_revocation_helpers(self) -> None:
        valid_cand = self._sample_candidate()
        ok, issues = evaluate_image_candidate_for_review(valid_cand)
        self.assertTrue(ok, issues)
        unapproved = valid_cand.to_unapproved_band_image_dict()
        self.assertNotIn("mediaVerification", unapproved)
        self.assertNotIn("isApproved", unapproved)

        verified = build_verified_media_entry(valid_cand)
        self.assertEqual(verified["mediaVerification"]["status"], "VERIFIED")
        ts_ok, ts_err = is_plausible_real_utc_timestamp(verified["mediaVerification"]["verifiedAt"])
        self.assertTrue(ts_ok, f"Standardmäßiges verifiedAt muss echtes UTC sein: {ts_err}")
        self.assertEqual(
            verified["mediaVerification"]["approvalSha256"],
            compute_media_approval_sha256("band_sabaton", verified),
        )

        # Zukunfts- oder Nicht-UTC-Zeitstempel müssen bei regulärer Freigabe abgelehnt werden
        with self.assertRaises(ProposalApprovalError):
            build_verified_media_entry(valid_cand, verified_at="2099-01-01T12:00:00Z")
        with self.assertRaises(ProposalApprovalError):
            build_verified_media_entry(valid_cand, verified_at="2026-12-12T12:00:00+01:00")

        # Auto-publishable flag must ALWAYS be rejected
        forbidden = self._sample_candidate(is_auto_publishable=True)
        ok_f, issues_f = evaluate_image_candidate_for_review(forbidden)
        self.assertFalse(ok_f)
        self.assertTrue(any("automatisch" in i for i in issues_f))
        with self.assertRaises(ProposalApprovalError):
            build_verified_media_entry(forbidden)

        # Generic Attribution rejected
        generic_attr = self._sample_candidate(license_name="Attribution")
        with self.assertRaises(ProposalApprovalError):
            build_verified_media_entry(generic_attr)

        # Revocation clears localAssetPath and preserves SHA-256 binding
        revoked = build_revoked_media_entry(
            existing_image=copy.deepcopy(verified),
            band_id="band_sabaton",
            revocation_reason="Nachträglicher Rechtewiderruf",
            revoked_at="2027-05-20T09:00:00Z",
        )
        self.assertIsNone(revoked["localAssetPath"])
        self.assertEqual(revoked["mediaVerification"]["status"], "REVOKED")
        self.assertEqual(revoked["mediaVerification"]["verifiedSha256"], "a" * 64)
        self.assertEqual(revoked["mediaVerification"]["revocationReason"], "Nachträglicher Rechtewiderruf")

    def test_08_signed_package_v10_verifies_monotonically_after_v9_with_real_utc_timestamps(self) -> None:
        res = verify_signed_package(
            package_dir=V10_DIR,
            schema_dir=SCHEMA_DIR,
            trusted_keys=TRUSTED_ARCHIVE_TEST_KEYS,
            expected_channel="archive_test",
            min_package_sequence=10,
            previous_verified_dir=V9_DIR,
        )
        self.assertTrue(res.is_valid, f"v10_band_images_verified_timestamps muss gültig verifizieren: {res.errors}")
        self.assertEqual(res.index_data["packageSequence"], 10)
        self.assertEqual(res.verified_key_id, "rhz-archivetest-ed25519-v9")

        # 2025 & 2026 unverändert byte-identisch zu #9
        self.assertEqual((V9_DIR / "json/festival_2025.json").read_bytes(), (V10_DIR / "json/festival_2025.json").read_bytes())
        self.assertEqual((V9_DIR / "json/festival_2026.json").read_bytes(), (V10_DIR / "json/festival_2026.json").read_bytes())

        # Alle verifiedAt-Zeitstempel in main/assets, archiveTest/assets und #10 müssen plausibles echtes UTC sein
        registry = json.loads((PILOT_JSON.parent / "band_image_registry.json").read_bytes())
        counts = [i["scope"] for b in registry["bands"] for i in b["approvedImages"]]
        for label, bands_path, expected_min in (
            ("main/assets", MAIN_ASSETS / "bands.json", counts.count("bundled_main_and_archive")),
            ("archiveTest/assets", ARCHIVE_ASSETS / "bands.json", len(counts)),
            ("v10_band_images_verified_timestamps", V10_DIR / "bands.json", 12),
        ):
            bands = json.loads(bands_path.read_text(encoding="utf-8"))
            checked = 0
            for b in bands:
                for img in b.get("images") or []:
                    mver = img.get("mediaVerification")
                    if mver and mver.get("status") == "VERIFIED":
                        ts_ok, ts_err = is_plausible_real_utc_timestamp(mver.get("verifiedAt"))
                        self.assertTrue(ts_ok, f"{label} ({b['bandId']}): {ts_err}")
                        checked += 1
            self.assertEqual(checked, expected_min, f"{label}: unerwartete Anzahl verifizierter Bilder")


if __name__ == "__main__":
    unittest.main()

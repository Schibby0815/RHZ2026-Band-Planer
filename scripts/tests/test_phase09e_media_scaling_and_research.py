"""Automated unit & integration tests for Phase 09E full-band image registry, scaling limits (>100 files),
automatic band+image research, reject/revoke memory, curated protection, and signed Archive-Test package #11."""

from __future__ import annotations

import copy
import json
import shutil
import sys
import tempfile
import unittest
from pathlib import Path
from typing import Any, Dict, List, Optional, Tuple

_TESTS_DIR = Path(__file__).resolve().parent
_SCRIPTS_DIR = _TESTS_DIR.parent
_REPO_ROOT = _SCRIPTS_DIR.parent
if str(_SCRIPTS_DIR) not in sys.path:
    sys.path.insert(0, str(_SCRIPTS_DIR))

from rockharz_checker.band_research import (
    ImageResearchCandidate,
    ProposalApprovalError,
    ResearchCache,
    ResearchFetchError,
    ResearchHttpResponse,
    approve_image_candidate_in_registry,
    audit_commons_wikitext,
    build_verified_media_entry,
    load_band_image_registry,
    parse_commons_license_to_spdx,
    reject_image_candidate_in_registry,
    research_image_candidates_for_band,
    research_single_band,
    revoke_verified_image_in_registry,
    run_band_research_batch,
    run_image_research_for_backlog,
    save_band_image_registry,
    validate_research_url,
)
from rockharz_checker.config import (
    MAX_CORE_PACKAGE_FILE_COUNT,
    MAX_MEDIA_FILES_PER_PACKAGE,
    MAX_PACKAGE_FILE_COUNT,
    MAX_TOTAL_PACKAGE_SIZE_BYTES,
)
from rockharz_checker.signing import TrustedKeyEntry, verify_signed_package
from rockharz_checker.validator import (
    compute_media_approval_sha256,
    compute_sha256,
    is_plausible_real_utc_timestamp,
    validate_package_directory,
)

SCHEMA_DIR = _REPO_ROOT / "app/src/main/resources/schema"
REGISTRY_JSON = _REPO_ROOT / "docs/band_research/band_image_registry.json"
PILOT_JSON = _REPO_ROOT / "docs/band_research/pilot_band_images.json"
REPORT_MD = _REPO_ROOT / "docs/BILDRECHERCHE_BERICHT.md"
MAIN_ASSETS = _REPO_ROOT / "app/src/main/assets"
ARCHIVE_ASSETS = _REPO_ROOT / "app/src/archiveTest/assets"
FEED_ROOT = _REPO_ROOT / "app/src/archiveTest/resources/online_test_feed"
V10_DIR = FEED_ROOT / "v10_band_images_verified_timestamps"
V11_DIR = FEED_ROOT / "v11_media_scaling_dedup"

TRUSTED_ARCHIVE_TEST_KEYS = [
    TrustedKeyEntry("rhz-archivetest-ed25519-v12", (FEED_ROOT.parent / "archive_test_v12.pub").read_text().strip(), "archive_test", "ACTIVE"),
    TrustedKeyEntry("rhz-archivetest-ed25519-v13", (FEED_ROOT.parent / "archive_test_v13.pub").read_text().strip(), "archive_test", "ACTIVE"),
    TrustedKeyEntry("rhz-archivetest-ed25519-v14", (FEED_ROOT.parent / "archive_test_v14.pub").read_text().strip(), "archive_test", "ACTIVE"),
    TrustedKeyEntry("rhz-archivetest-ed25519-v1", "iZN5/Xv+oaY8krX9GxbiIRHhHbl8w9UNSBSjU9WEV0M=", "archive_test", "ACTIVE"),
    TrustedKeyEntry("rhz-archivetest-ed25519-v2", "z75ewwarT8/SieRyiycRSs1OL4TEtjZ/Paxe4XjEIz0=", "archive_test", "ACTIVE"),
    TrustedKeyEntry("rhz-archivetest-ed25519-v3", "FnFp9/KuyxW70aozKM45vNIsnxm9WzWhQcPcq6Qe3QE=", "archive_test", "ACTIVE"),
    TrustedKeyEntry("rhz-archivetest-ed25519-v4", "2jdpa1Ndc6K2f5oRhfouy42tCvIDj2tutbcq8YzMEiY=", "archive_test", "ACTIVE"),
    TrustedKeyEntry("rhz-archivetest-ed25519-v5", "1vOgsmr/C2TpLnfT9BZrdpk/FYzM3lBU1nezUZvewqQ=", "archive_test", "ACTIVE"),
    TrustedKeyEntry("rhz-archivetest-ed25519-v6", "QhYgq0++09TXkrtLC8PSrPL08Hc1TRpPtqLlT/As+eM=", "archive_test", "ACTIVE"),
    TrustedKeyEntry("rhz-archivetest-ed25519-v7", "xGH+DCcmWsSyLKCrB2wpG+u+3kovREgGuKBQL7V2VGM=", "archive_test", "ACTIVE"),
    TrustedKeyEntry("rhz-archivetest-ed25519-v8", "cY7fML672mgwdDLHobzSmm0WycJLGWyNelzr+1GUkH0=", "archive_test", "ACTIVE"),
    TrustedKeyEntry("rhz-archivetest-ed25519-v9", "ulGMeEGD6PcrfILp+oCwirS0grHmUzewXmOfNtTJ6S8=", "archive_test", "ACTIVE"),
    TrustedKeyEntry("rhz-archivetest-ed25519-v10", "m+y2FTabmjxn62Lz0MlHPmEKe4nk7X3K6gAPZaYtrnU=", "archive_test", "ACTIVE"),
]


class OfflineMockFetcher:
    """Deterministic offline ResearchFetcher for Phase 09E automatic band+image research tests."""

    def __init__(
        self,
        responses: Dict[str, Any],
        cache: Optional[ResearchCache] = None,
        fetched_at: str = "2026-12-12T22:00:00Z",
    ) -> None:
        self._responses = dict(responses)
        self._cache = cache
        self._fetched_at = fetched_at
        self.calls: List[str] = []

    def fetch_text(self, url: str, expect_json: bool = False) -> ResearchHttpResponse:
        validate_research_url(url)
        if self._cache is not None:
            cached = self._cache.get(url, now_iso=self._fetched_at)
            if cached is not None:
                return cached
        self.calls.append(url)
        if url not in self._responses:
            raise ResearchFetchError(f"Mock-Fehler 404 für {url}")
        payload = self._responses[url]
        if isinstance(payload, Exception):
            raise payload
        if isinstance(payload, (dict, list)):
            body = json.dumps(payload, ensure_ascii=False)
            ct = "application/json"
        else:
            body = str(payload)
            ct = "text/html"
        resp = ResearchHttpResponse(
            url=url,
            final_url=url,
            status_code=200,
            content_type=ct,
            body_text=body,
            fetched_at=self._fetched_at,
            from_cache=False,
        )
        if self._cache is not None:
            self._cache.put(resp)
        return resp

    def fetch_json(self, url: str) -> Tuple[ResearchHttpResponse, Any]:
        resp = self.fetch_text(url, expect_json=True)
        return resp, json.loads(resp.body_text)


def _commons_page_payload(
    title: str,
    author: str = "Test Photographer",
    license_short: str = "CC BY-SA 4.0",
    license_url: str = "https://creativecommons.org/licenses/by-sa/4.0/",
    wikitext: str = "== {{int:license-header}} ==\n{{self|cc-by-sa-4.0}}",
    categories: Optional[List[str]] = None,
    width: int = 1920,
    height: int = 1280,
    mime: str = "image/jpeg",
) -> Dict[str, Any]:
    clean_file = title[5:] if title.lower().startswith("file:") else title
    slug = clean_file.replace(" ", "_")
    return {
        "pageid": 12345,
        "title": f"File:{clean_file}",
        "imageinfo": [
            {
                "width": width,
                "height": height,
                "size": 150000,
                "mime": mime,
                "url": f"https://upload.wikimedia.org/wikipedia/commons/a/ab/{slug}",
                "thumburl": f"https://thumb.wikimedia.org/wikipedia/commons/thumb/a/ab/{slug}/960px-{slug}",
                "descriptionurl": f"https://commons.wikimedia.org/wiki/File:{slug}",
                "extmetadata": {
                    "Artist": {"value": author},
                    "LicenseShortName": {"value": license_short},
                    "LicenseUrl": {"value": license_url},
                    "ImageDescription": {"value": f"Live photo: {clean_file}"},
                    "DateTimeOriginal": {"value": "2025-07-04"},
                },
            }
        ],
        "revisions": [{"slots": {"main": {"*": wikitext}}}],
        "categories": [{"title": c} for c in (categories or ["Category:Heavy metal bands"])],
    }


def _minimal_jpeg_bytes(seed: int) -> bytes:
    # Synthetically distinct valid JPEG SOI/APP0/EOI payload (> 20 bytes)
    payload = f"RHZ_TEST_JPEG_{seed:04d}".encode("ascii")
    return b"\xff\xd8\xff\xe0\x00\x10JFIF\x00\x01\x01\x00\x00\x01\x00\x01\x00\x00\xff\xfe\x00\x14" + payload + b"\xff\xd9"


class Phase09EMediaScalingAndResearchTests(unittest.TestCase):
    def setUp(self) -> None:
        self.tmp = Path(tempfile.mkdtemp(prefix="rhz_phase09e_test_"))

    def tearDown(self) -> None:
        shutil.rmtree(self.tmp, ignore_errors=True)

    # 1. Vollständigkeit des dauerhaften Bildregisters über alle 167 Bandprofile & Pilot-Nachvollziehbarkeit
    def test_active_research_skips_historical_only_and_includes_future_returning_bands(self):
        from rockharz_checker.band_research import discover_unresearched_bands
        (self.tmp / "json").mkdir()
        bands = [{"bandId": "band_" + name.lower(), "name": name} for name in ("Past", "Next", "Returning")]
        (self.tmp / "bands.json").write_text(json.dumps(bands), encoding="utf-8")
        for year, ids in ((2025, ["band_past", "band_returning"]), (2028, ["band_next", "band_returning"])):
            (self.tmp / f"json/festival_{year}.json").write_text(json.dumps({"year": year, "bandIds": ids}), encoding="utf-8")
        targets, _ = discover_unresearched_bands(candidate_dir=self.tmp, force_band_ids={"band_past"})
        self.assertEqual({"band_next", "band_returning"}, {bid for bid, _ in targets})

    def test_import_resumes_independent_files_and_preserves_exact_bytes(self):
        import argparse
        import base64
        import contextlib
        import hashlib
        import io
        from research_new_bands import _import_review

        preview = base64.b64decode("iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mP8/x8AAusB9Y9dmQAAAABJRU5ErkJggg==")
        digest = hashlib.sha256(preview).hexdigest()
        review = self.tmp / "review"
        assets = self.tmp / "assets"
        (review / "candidates").mkdir(parents=True)
        (assets / "band_images").mkdir(parents=True)
        decisions, audits, shortlist, bands, pages = [], [], [], [], {}
        hashes = {}
        for name, decision in (("First", "approved"), ("Second", "approved"), ("Third", "rejected"), ("Past", "approved")):
            bid = "band_" + name.lower()
            title = f"File:{name}.png"
            url = f"https://commons.wikimedia.org/wiki/{title}"
            original = f"https://upload.wikimedia.org/wikipedia/commons/a/ab/{name}.png"
            rel = f"candidates/{bid}.png"
            year = 2025 if name == "Past" else 2028
            candidate = dict(proposedImageId=f"img_{name.lower()}_test", title=title, sourceUrl=url,
                             originalUrl=original, thumbUrl960=original, author="Fixture Author", licenseName="CC BY 4.0",
                             spdxId="CC-BY-4.0", licenseUrl="https://creativecommons.org/licenses/by/4.0/",
                             attributionText="Fixture Author / CC BY 4.0", suggestedFocalBiasY=0.35, wikitextAuditPassed=True)
            bands.append(dict(bandId=bid, bandName=name, festivalYear=year, candidates=[candidate], approvedImages=[],
                              status="UNVERIFIED_CANDIDATE", rejectedCandidates=[], revokedImages=[]))
            decisions.append(dict(bandId=bid, decision=decision, title=title, sourceUrl=url))
            hashes[bid] = digest
            audits.append(dict(bandId=bid, year=year, name=name, title=title, sourceUrl=url, previewRel=rel,
                               previewBytes=len(preview), cleanAuthor="Fixture Author", spdxId="CC-BY-4.0", wikitextFlags=[]))
            shortlist.append(dict(bandId=bid, year=year, candidate=dict(title=title, descriptionUrl=url, mime="image/png",
                originalUrl=original, thumbUrl960=original, thumbWidth=1, thumbHeight=1, width=1, height=1,
                restrictions="", licenseName="CC BY 4.0", isStandardFreeLicense=True)))
            pages[bid] = dict(title=title, imageinfo=[dict(descriptionurl=url, url=original, extmetadata={
                "LicenseShortName": {"value": "CC BY 4.0"}, "LicenseUrl": {"value": candidate["licenseUrl"]}})])
            (review / rel).write_bytes(preview if name != "First" else b"corrupted")
        def dump(path, obj):
            path.write_text(json.dumps(obj), encoding="utf-8")
        registry_path = self.tmp / "register.json"
        dump(registry_path, {"bands": bands})
        export = self.tmp / "export.json"
        dump(export, dict(decisions=decisions, previewSha256=hashes))
        dump(review / "audited_candidates_167.json", {"candidates": audits})
        dump(review / "candidate_shortlist.json", {"shortlist": shortlist})
        dump(review / "api_cache.json", {"https://commons.wikimedia.org/w/api.php": {"query": {"pages": pages}}})
        args = argparse.Namespace(registry=registry_path, decisions=export, review_dir=review, assets=assets,
                                  expected_sha256=hashlib.sha256(export.read_bytes()).hexdigest())
        with contextlib.redirect_stdout(io.StringIO()):
            self.assertEqual(1, _import_review(args))
            state = json.loads(registry_path.read_bytes())["bands"]
            self.assertEqual(["UNVERIFIED_CANDIDATE", "VERIFIED", "REJECTED", "UNVERIFIED_CANDIDATE"],
                             [b["status"] for b in state])
            self.assertEqual(digest, state[2]["rejectedCandidates"][0]["previewSha256"])
            (review / "candidates/band_first.png").write_bytes(preview)
            self.assertEqual(1, _import_review(args))  # 2025 stays outside the active plan.
            before = registry_path.read_bytes()
            self.assertEqual(1, _import_review(args))
            self.assertEqual(before, registry_path.read_bytes())
        self.assertEqual([preview, preview], [p.read_bytes() for p in (assets / "band_images").iterdir()])

    def test_01_registry_covers_all_167_regular_bands_with_clean_statuses_and_pilot_traceability(self) -> None:
        self.assertTrue(REGISTRY_JSON.is_file(), "docs/band_research/band_image_registry.json muss existieren")
        self.assertTrue(REPORT_MD.is_file(), "docs/BILDRECHERCHE_BERICHT.md muss existieren")

        reg = load_band_image_registry(REGISTRY_JSON)
        bands = reg["bands"]
        self.assertEqual(len(bands), 167)
        self.assertEqual(reg["summary"]["totalRegularBands"], 167)

        # Exakte Jahresverteilung: 50 (2027) + 58 (2026) + 59 (2025) = 167
        by_year = reg["summary"]["byYear"]
        self.assertEqual(by_year["2027"]["total"], 50)
        self.assertEqual(by_year["2026"]["total"], 58)
        self.assertEqual(by_year["2025"]["total"], 59)

        # Jede reguläre bandId aus band_profiles_2025/2026/2027.json muss exakt 1x im Bildregister vorkommen
        expected_ids = set()
        for fname in ("band_profiles_2025.json", "band_profiles_2026.json", "band_profiles_2027.json"):
            arr = json.loads((_REPO_ROOT / "docs/band_research" / fname).read_text(encoding="utf-8"))
            for item in arr:
                expected_ids.add(item["bandId"])
        reg_ids = [b["bandId"] for b in bands]
        self.assertEqual(len(reg_ids), len(set(reg_ids)), "Keine doppelten bandIds im Bildregister")
        self.assertEqual(set(reg_ids), expected_ids)

        # Reine Archiv-Testbands dürfen NICHT im regulären 167er-Bestand stehen
        for archive_test_only in ("band_sabaton", "band_blind_guardian"):
            self.assertNotIn(archive_test_only, expected_ids)

        # Rauhbein bleibt gesperrt (PENDING_RIGHTS_CLEARANCE), Warmen bleibt REJECTED
        by_id = {b["bandId"]: b for b in bands}
        self.assertEqual(by_id["band_rauhbein"]["status"], "PENDING_RIGHTS_CLEARANCE")
        self.assertEqual(by_id["band_rauhbein"]["approvedImages"], [])
        self.assertEqual(by_id["band_warmen"]["status"], "REJECTED")
        self.assertEqual(by_id["band_warmen"]["approvedImages"], [])

        # Nur die 11 echt visuell geprüften Pilotbilder dürfen VERIFIED sein; alle 125 neuen Kandidaten sind UNVERIFIED_CANDIDATE
        verified = [b for b in bands if b["status"] == "VERIFIED"]
        unverified = [b for b in bands if b["status"] == "UNVERIFIED_CANDIDATE"]
        pilot = json.loads(PILOT_JSON.read_bytes())["pilotImages"]
        self.assertEqual(11, sum(i["scope"].startswith("bundled_") for i in pilot))
        self.assertIn("band_sodom", expected_ids)
        self.assertEqual(len(verified), reg["summary"]["byStatus"]["VERIFIED"])
        self.assertEqual(len(unverified), reg["summary"]["byStatus"]["UNVERIFIED_CANDIDATE"])
        for v in verified:
            self.assertEqual(len(v["approvedImages"]), 1)
            img = v["approvedImages"][0]
            self.assertEqual(img["mediaVerification"]["status"], "VERIFIED")
            self.assertEqual(img["mediaVerification"]["verifiedBandId"], v["bandId"])
            self.assertEqual(
                img["mediaVerification"]["approvalSha256"],
                compute_media_approval_sha256(v["bandId"], img),
            )
            ok_ts, err_ts = is_plausible_real_utc_timestamp(img["mediaVerification"]["verifiedAt"])
            self.assertTrue(ok_ts, err_ts)
        for u in unverified:
            self.assertEqual(u["approvedImages"], [], f"Ungeprüfte Band {u['bandId']} darf keine approvedImages haben")
            for c in u["candidates"]:
                self.assertFalse(c["isAutoPublishable"], "Kandidaten dürfen niemals automatisch veröffentlichbar sein")
                self.assertNotEqual(c["licenseName"].strip().lower(), "attribution")

    # 2. Neue Band mit gültigem CC-Bildkandidaten (inkl. Ausschluss von P154-Logo & automatischer Nicht-Freigabe)
    def test_02_new_band_with_valid_cc_candidate_excludes_logo_and_never_auto_publishes(self) -> None:
        mbid = "11111111-2222-3333-4444-555555555555"
        sp_id = "2222222222222222222222"
        p18_title = "File:TestMetalBand Wacken 2025.jpg"
        logo_title = "File:TestMetalBand Logo.svg"
        info_url = (
            "https://commons.wikimedia.org/w/api.php?action=query"
            "&titles=File%3ATestMetalBand%20Wacken%202025.jpg"
            "&prop=imageinfo|revisions|categories&iiprop=url|size|mime|extmetadata|sha1"
            "&iiurlwidth=960&rvprop=content&rvslots=main&cllimit=50&format=json"
        )
        responses = {
            'https://musicbrainz.org/ws/2/artist/?query=artist%3A%22TestMetalBand%22&fmt=json&limit=8': {
                "artists": [
                    {
                        "id": mbid,
                        "name": "TestMetalBand",
                        "type": "Group",
                        "country": "DE",
                        "score": 100,
                        "disambiguation": "German heavy metal band",
                        "tags": [{"name": "heavy metal", "count": 10}],
                    }
                ]
            },
            f"https://musicbrainz.org/ws/2/artist/{mbid}?inc=url-rels+tags+aliases&fmt=json": {
                "id": mbid,
                "name": "TestMetalBand",
                "type": "Group",
                "country": "DE",
                "life-span": {"begin": "2018"},
                "disambiguation": "German heavy metal band",
                "tags": [{"name": "heavy metal", "count": 10}],
                "aliases": [{"name": "TestMetalBand"}],
                "relations": [
                    {"type": "wikidata", "url": {"resource": "https://www.wikidata.org/wiki/Q9990001"}},
                    {"type": "streaming", "url": {"resource": f"https://open.spotify.com/artist/{sp_id}"}},
                ],
            },
            "https://www.wikidata.org/wiki/Special:EntityData/Q9990001.json": {
                "entities": {
                    "Q9990001": {
                        "labels": {"de": {"value": "TestMetalBand"}, "en": {"value": "TestMetalBand"}},
                        "aliases": {},
                        "claims": {
                            "P31": [{"mainsnak": {"datavalue": {"value": {"id": "Q5741069"}}}}],
                            "P495": [{"mainsnak": {"datavalue": {"value": {"id": "Q183"}}}}],
                            "P571": [{"mainsnak": {"datavalue": {"value": {"time": "+2018-00-00T00:00:00Z"}}}}],
                            "P136": [{"mainsnak": {"datavalue": {"value": {"id": "Q38848"}}}}],
                            "P1902": [{"mainsnak": {"datavalue": {"value": sp_id}}}],
                            "P18": [{"mainsnak": {"datavalue": {"value": p18_title[5:]}}}],
                            "P154": [{"mainsnak": {"datavalue": {"value": logo_title[5:]}}}],
                        },
                        "sitelinks": {},
                    }
                }
            },
            f"https://open.spotify.com/oembed?url=https%3A%2F%2Fopen.spotify.com%2Fartist%2F{sp_id}": {
                "title": "TestMetalBand",
            },
            info_url: {"query": {"pages": {"1": _commons_page_payload(p18_title, author="Max Muster")}}},
        }

        fetcher = OfflineMockFetcher(responses)
        proposal = research_single_band(
            band_name="TestMetalBand",
            band_id="band_testmetalband",
            fetcher=fetcher,
            now_iso="2026-12-12T22:00:00Z",
            include_image_research=True,
        )
        self.assertEqual(proposal["identityStatus"], "UNIQUE")
        self.assertEqual(proposal["spotifyStatus"], "VERIFIED_CANDIDATE")
        img_res = proposal["imageResearch"]
        self.assertEqual(img_res["status"], "UNVERIFIED_CANDIDATE")
        self.assertEqual(len(img_res["candidates"]), 1)
        cand = img_res["candidates"][0]
        self.assertEqual(cand["title"], p18_title)
        self.assertEqual(cand["spdxId"], "CC-BY-SA-4.0")
        self.assertEqual(cand["author"], "Max Muster")
        self.assertFalse(cand["isAutoPublishable"])
        self.assertNotIn("Logo", cand["title"])

    # 3. Neue Band ohne Bildkandidaten & gleichnamige/mehrdeutige Band (Homonym-Schutz)
    def test_03_new_band_without_image_and_homonym_band_never_guess_images(self) -> None:
        # A) Neue Band ohne Bildquelle
        mbid = "aaaaaaaa-bbbb-cccc-dddd-eeeeeeeeeeee"
        responses_no_img = {
            'https://musicbrainz.org/ws/2/artist/?query=artist%3A%22NoPhotoBand%22&fmt=json&limit=8': {
                "artists": [
                    {
                        "id": mbid,
                        "name": "NoPhotoBand",
                        "type": "Group",
                        "country": "SE",
                        "score": 100,
                        "disambiguation": "Swedish metal band",
                        "tags": [{"name": "death metal", "count": 5}],
                    }
                ]
            },
            f"https://musicbrainz.org/ws/2/artist/{mbid}?inc=url-rels+tags+aliases&fmt=json": {
                "id": mbid,
                "name": "NoPhotoBand",
                "type": "Group",
                "country": "SE",
                "life-span": {"begin": "2022"},
                "tags": [{"name": "death metal", "count": 5}],
                "aliases": [],
                "relations": [],
            },
            "https://www.wikidata.org/w/api.php?action=wbsearchentities&search=NoPhotoBand&language=de&uselang=de&format=json&limit=6": {
                "search": []
            },
        }
        p_no_img = research_single_band(
            "NoPhotoBand", "band_nophotoband", OfflineMockFetcher(responses_no_img), now_iso="2026-12-12T22:00:00Z"
        )
        self.assertEqual(p_no_img["identityStatus"], "UNIQUE")
        self.assertEqual(p_no_img["imageResearch"]["status"], "NO_SOURCE_FOUND")
        self.assertEqual(p_no_img["imageResearch"]["candidates"], [])

        # B) Gleichnamige Bands (Homonym -> AMBIGUOUS -> MANUAL_REVIEW_REQUIRED, 0 geratene Bilder)
        responses_homonym = {
            'https://musicbrainz.org/ws/2/artist/?query=artist%3A%22Nemesis%22&fmt=json&limit=8': {
                "artists": [
                    {
                        "id": "11111111-1111-1111-1111-111111111111",
                        "name": "Nemesis",
                        "type": "Group",
                        "country": "SE",
                        "score": 100,
                        "disambiguation": "Swedish doom metal band",
                        "tags": [{"name": "doom metal", "count": 5}],
                    },
                    {
                        "id": "22222222-2222-2222-2222-222222222222",
                        "name": "Nemesis",
                        "type": "Group",
                        "country": "DE",
                        "score": 98,
                        "disambiguation": "German thrash metal band",
                        "tags": [{"name": "thrash metal", "count": 5}],
                    },
                ]
            }
        }
        fetcher_h = OfflineMockFetcher(responses_homonym)
        p_hom = research_single_band("Nemesis", "band_nemesis", fetcher_h, now_iso="2026-12-12T22:00:00Z")
        self.assertEqual(p_hom["identityStatus"], "AMBIGUOUS")
        self.assertEqual(p_hom["imageResearch"]["status"], "MANUAL_REVIEW_REQUIRED")
        self.assertEqual(p_hom["imageResearch"]["candidates"], [])
        self.assertFalse(any("commons.wikimedia.org" in c for c in fetcher_h.calls))

    # 4. Vorhandene Band ohne Foto, Ablehnung, Widerruf, wiederholte Läufe ohne Duplikate & Schutz von VERIFIED
    def test_04_existing_band_backlog_reject_revoke_idempotency_and_curated_protection(self) -> None:
        reg_path = self.tmp / "registry.json"
        out_dir = self.tmp / "img_out"
        sample_jpeg = _minimal_jpeg_bytes(42)
        sample_sha = compute_sha256(sample_jpeg)
        existing_verified = build_verified_media_entry(
            ImageResearchCandidate(
                band_id="band_existing_ok",
                band_name="Existing OK",
                image_id="img_existing_ok_2024",
                title="File:Existing OK 2024.jpg",
                caption="Existing OK live",
                author="Verified Fotografin",
                source_url="https://commons.wikimedia.org/wiki/File:Existing_OK_2024.jpg",
                image_url="https://thumb.wikimedia.org/wikipedia/commons/thumb/a/a1/Existing_OK_2024.jpg/960px-Existing_OK_2024.jpg",
                license_name="CC BY-SA 4.0",
                spdx_id="CC-BY-SA-4.0",
                license_url="https://creativecommons.org/licenses/by-sa/4.0/",
                attribution_text="Verified Fotografin, CC BY-SA 4.0, via Wikimedia Commons",
                local_asset_path="band_images/img_existing_ok_2024.jpg",
                checksum_sha256=sample_sha,
                mime_type="image/jpeg",
                width=960,
                height=640,
                file_size_bytes=len(sample_jpeg),
                focal_bias_y=0.3,
            ),
            verified_at="2026-12-12T12:11:20Z",
        )
        registry = {
            "schemaVersion": 1,
            "phase": "09E",
            "generatedAtUtc": "2026-12-12T22:00:00Z",
            "supportedStatuses": [
                "VERIFIED",
                "UNVERIFIED_CANDIDATE",
                "PENDING_RIGHTS_CLEARANCE",
                "NO_SOURCE_FOUND",
                "REJECTED",
                "REVOKED",
            ],
            "bands": [
                {
                    "bandId": "band_existing_ok",
                    "bandName": "Existing OK",
                    "festivalYear": 2027,
                    "wikidataId": "Q111",
                    "status": "VERIFIED",
                    "approvedImages": [existing_verified],
                    "candidates": [],
                    "rejectedCandidates": [],
                    "revokedImages": [],
                    "openChecks": [],
                    "missingReason": None,
                    "lastCheckedAtUtc": "2026-12-12T12:11:20Z",
                },
                {
                    "bandId": "band_missing_photo",
                    "bandName": "MissingPhoto",
                    "festivalYear": 2027,
                    "wikidataId": "Q222",
                    "status": "NO_SOURCE_FOUND",
                    "approvedImages": [],
                    "candidates": [],
                    "rejectedCandidates": [],
                    "revokedImages": [],
                    "openChecks": [],
                    "missingReason": "Noch kein Foto",
                    "lastCheckedAtUtc": "2026-12-12T12:11:20Z",
                },
            ],
        }
        save_band_image_registry(reg_path, registry, now_iso="2026-12-12T22:00:00Z")

        cand_title = "File:MissingPhoto Live 2025.jpg"
        cand_url = "https://commons.wikimedia.org/wiki/File:MissingPhoto_Live_2025.jpg"
        info_url = (
            "https://commons.wikimedia.org/w/api.php?action=query"
            "&titles=File%3AMissingPhoto%20Live%202025.jpg"
            "&prop=imageinfo|revisions|categories&iiprop=url|size|mime|extmetadata|sha1"
            "&iiurlwidth=960&rvprop=content&rvslots=main&cllimit=50&format=json"
        )
        search_url = (
            "https://commons.wikimedia.org/w/api.php?action=query&list=search&srnamespace=6"
            "&srsearch=%22MissingPhoto%22%20band%20OR%20concert%20OR%20live%20OR%20festival&srlimit=10&format=json"
        )
        responses = {
            "https://www.wikidata.org/wiki/Special:EntityData/Q222.json": {
                "entities": {
                    "Q222": {
                        "labels": {"de": {"value": "MissingPhoto"}},
                        "claims": {"P18": [{"mainsnak": {"datavalue": {"value": "MissingPhoto Live 2025.jpg"}}}]},
                    }
                }
            },
            search_url: {"query": {"search": []}},
            info_url: {"query": {"pages": {"1": _commons_page_payload(cand_title, author="Lisa Licht")}}},
        }

        # Lauf 1: Findet Kandidaten für band_missing_photo, überspringt VERIFIED band_existing_ok!
        r1 = run_image_research_for_backlog(
            registry_path=reg_path,
            output_dir=out_dir,
            include_open_backlog=True,
            fetcher=OfflineMockFetcher(responses),
            update_registry=True,
            now_iso="2026-12-12T22:05:00Z",
        )
        self.assertEqual(r1.skipped_verified_band_ids, ["band_existing_ok"])
        self.assertEqual(r1.new_candidate_band_ids, ["band_missing_photo"])
        reg1 = load_band_image_registry(reg_path)
        mp1 = next(b for b in reg1["bands"] if b["bandId"] == "band_missing_photo")
        self.assertEqual(mp1["status"], "UNVERIFIED_CANDIDATE")
        self.assertEqual(len(mp1["candidates"]), 1)

        # Lauf 2 (Idempotenz): Keine doppelten Einträge!
        r2 = run_image_research_for_backlog(
            registry_path=reg_path,
            output_dir=out_dir,
            include_open_backlog=True,
            fetcher=OfflineMockFetcher(responses),
            update_registry=True,
            now_iso="2026-12-12T22:10:00Z",
        )
        self.assertEqual(r2.new_candidate_band_ids, [])
        self.assertEqual(r2.unchanged_band_ids, ["band_missing_photo"])
        reg2 = load_band_image_registry(reg_path)
        mp2 = next(b for b in reg2["bands"] if b["bandId"] == "band_missing_photo")
        self.assertEqual(len(mp2["candidates"]), 1, "Wiederholte Läufe dürfen niemals Duplikate anlegen")

        # Ablehnung: Kandidat wird dauerhaft gesperrt und im Folgelauf NIE erneut vorgeschlagen!
        reject_image_candidate_in_registry(
            registry_path=reg_path,
            band_id="band_missing_photo",
            candidate_source_url=cand_url,
            reviewer="Redaktion",
            reason="Falsche Band / ungeeignetes Motiv",
            now_iso="2026-12-12T22:12:00Z",
        )
        r3 = run_image_research_for_backlog(
            registry_path=reg_path,
            output_dir=out_dir,
            include_open_backlog=True,
            fetcher=OfflineMockFetcher(responses),
            update_registry=True,
            now_iso="2026-12-12T22:15:00Z",
        )
        self.assertEqual(r3.new_candidate_band_ids, [])
        reg3 = load_band_image_registry(reg_path)
        mp3 = next(b for b in reg3["bands"] if b["bandId"] == "band_missing_photo")
        self.assertEqual(mp3["status"], "REJECTED")
        self.assertEqual(mp3["candidates"], [])

        # Widerruf eines freigegebenen Bildes: wird sofort REVOKED & darf nicht wieder freigegeben/wiederhergestellt werden!
        revoke_verified_image_in_registry(
            registry_path=reg_path,
            band_id="band_existing_ok",
            image_id="img_existing_ok_2024",
            revocation_reason="Lizenz nachträglich zurückgezogen",
            revoked_at="2026-12-12T22:20:00Z",
        )
        r4 = run_image_research_for_backlog(
            registry_path=reg_path,
            output_dir=out_dir,
            include_open_backlog=True,
            fetcher=OfflineMockFetcher(responses),
            update_registry=True,
            now_iso="2026-12-12T22:25:00Z",
        )
        self.assertEqual(r4.skipped_revoked_band_ids, ["band_existing_ok"])
        reg4 = load_band_image_registry(reg_path)
        ex4 = next(b for b in reg4["bands"] if b["bandId"] == "band_existing_ok")
        self.assertEqual(ex4["status"], "REVOKED")
        self.assertEqual(ex4["approvedImages"], [])
        self.assertEqual(len(ex4["revokedImages"]), 1)

        # Erneute Freigabe derselben widerrufenen Quelle/SHA-256 muss fehlschlagen!
        with self.assertRaises(ProposalApprovalError):
            approve_image_candidate_in_registry(
                registry_path=reg_path,
                band_id="band_existing_ok",
                candidate_source_url="https://commons.wikimedia.org/wiki/File:Existing_OK_2024.jpg",
                image_bytes=sample_jpeg,
                local_asset_path="band_images/img_existing_ok_2024.jpg",
                width=960,
                height=640,
                mime_type="image/jpeg",
                reviewer="Redaktion",
                verified_at="2026-12-12T22:30:00Z",
            )

    # 5. Sichere Behandlung von Netzwerkfehlern & Lizenz-/Wikitext-Prüfregeln
    def test_05_network_error_handling_and_license_wikitext_guards(self) -> None:
        failing_fetcher = OfflineMockFetcher({})  # Alle URLs werfen ResearchFetchError
        res = research_image_candidates_for_band(
            band_id="band_offline_test",
            band_name="OfflineBand",
            fetcher=failing_fetcher,
            wikidata_image_files=["OfflineBand 2025.jpg"],
            commons_categories=["OfflineBand"],
            allow_commons_search=True,
            now_iso="2026-12-12T22:00:00Z",
        )
        self.assertEqual(res["status"], "NETWORK_ERROR")
        self.assertEqual(res["candidates"], [])
        self.assertGreaterEqual(len(res["warnings"]), 1)

        # Lizenz- & Wikitext-Sperren
        self.assertIsNone(parse_commons_license_to_spdx("Attribution", ""))
        self.assertIsNone(parse_commons_license_to_spdx("CC BY 4.0", "https://creativecommons.org/licenses/by-sa/4.0/"))
        self.assertEqual("CC-BY-SA-3.0-DE", parse_commons_license_to_spdx(
            "CC BY-SA 3.0 de", "https://creativecommons.org/licenses/by-sa/3.0/de/deed.en")[1])
        self.assertIsNone(parse_commons_license_to_spdx("CC BY-NC-SA 4.0", "https://creativecommons.org/licenses/by-nc-sa/4.0/"))
        self.assertIsNone(parse_commons_license_to_spdx("Public domain", ""))
        self.assertEqual(
            parse_commons_license_to_spdx("CC BY-SA 4.0", "https://creativecommons.org/licenses/by-sa/4.0/")[1],
            "CC-BY-SA-4.0",
        )
        self.assertIn("GENERIC_ATTRIBUTION_ONLY", audit_commons_wikitext("{{Attribution|S. Bollmann}}"))
        self.assertIn("WATERMARK", audit_commons_wikitext("{{Watermark}}\n{{cc-by-sa-4.0}}"))
        self.assertEqual(audit_commons_wikitext("{{self|cc-by-sa-4.0}}", ["Category:Rock bands"]), [])

    # 6. Skalierbare Paketierung & Validierung mit >100 Dateien (120 verifizierte Fotos + 8 Kerndateien = 128 Dateien!)
    #    sowie Durchsetzung der neuen Grenzwerte (>50 Kerndateien oder >500 Mediendateien -> abgelehnt)
    def test_06_package_with_more_than_100_files_validates_and_split_limits_enforced(self) -> None:
        self.assertEqual(MAX_CORE_PACKAGE_FILE_COUNT, 50)
        self.assertEqual(MAX_MEDIA_FILES_PER_PACKAGE, 500)
        self.assertEqual(MAX_PACKAGE_FILE_COUNT, 550)
        self.assertEqual(MAX_TOTAL_PACKAGE_SIZE_BYTES, 100 * 1024 * 1024)

        pkg_128 = self.tmp / "pkg_128_files"
        shutil.copytree(V10_DIR, pkg_128)
        for sig in ("package_index.json", "package_index.json.sig"):
            (pkg_128 / sig).unlink()

        bands = json.loads((pkg_128 / "bands.json").read_text(encoding="utf-8"))
        # Bestehende Bandbilder auf 120 verschiedene Bands ausweiten (120 verifizierte Fotos + 8 JSONs = 128 Dateien > altes 100er-Limit!)
        img_dir = pkg_128 / "band_images"
        shutil.rmtree(img_dir)
        img_dir.mkdir(parents=True, exist_ok=True)

        assigned = 0
        for idx, b in enumerate(bands):
            b["images"] = []
            if assigned < 120:
                img_id = f"img_scale_{idx:03d}"
                rel_path = f"band_images/{img_id}.jpg"
                raw_jpeg = _minimal_jpeg_bytes(idx)
                (pkg_128 / rel_path).write_bytes(raw_jpeg)
                sha = compute_sha256(raw_jpeg)
                cand = ImageResearchCandidate(
                    band_id=b["bandId"],
                    band_name=b["name"],
                    image_id=img_id,
                    title=f"File:Scale {idx:03d}.jpg",
                    caption=f"{b['name']} live (Skalierungstest)",
                    author="Skalierungs-Fotograf",
                    source_url=f"https://commons.wikimedia.org/wiki/File:Scale_{idx:03d}.jpg",
                    image_url=f"https://thumb.wikimedia.org/wikipedia/commons/thumb/0/00/Scale_{idx:03d}.jpg/960px-Scale_{idx:03d}.jpg",
                    license_name="CC BY-SA 4.0",
                    spdx_id="CC-BY-SA-4.0",
                    license_url="https://creativecommons.org/licenses/by-sa/4.0/",
                    attribution_text="Skalierungs-Fotograf, CC BY-SA 4.0, via Wikimedia Commons",
                    local_asset_path=rel_path,
                    checksum_sha256=sha,
                    mime_type="image/jpeg",
                    width=960,
                    height=640,
                    file_size_bytes=len(raw_jpeg),
                    focal_bias_y=0.3,
                )
                b["images"] = [build_verified_media_entry(cand, verified_at="2026-12-12T12:11:20Z")]
                assigned += 1

        (pkg_128 / "bands.json").write_text(json.dumps(bands, ensure_ascii=False, indent=2), encoding="utf-8")
        rep_ok = validate_package_directory(pkg_128, SCHEMA_DIR, allow_signed_index_files=False)
        self.assertTrue(rep_ok.is_valid, f"Paket mit 128 Dateien (120 Fotos + 8 JSON) muss gültig sein: {rep_ok.errors}")

        # Negativtest: >50 Kerndateien (51 Dummy-JSONs außerhalb band_images/) müssen strikt abgelehnt werden!
        pkg_too_many_core = self.tmp / "pkg_too_many_core"
        shutil.copytree(V10_DIR, pkg_too_many_core)
        for sig in ("package_index.json", "package_index.json.sig"):
            (pkg_too_many_core / sig).unlink()
        for i in range(45):
            (pkg_too_many_core / f"extra_{i:02d}.json").write_text("{}\n", encoding="utf-8")
        rep_core = validate_package_directory(pkg_too_many_core, SCHEMA_DIR, allow_signed_index_files=False)
        self.assertFalse(rep_core.is_valid)
        self.assertTrue(any("Kern-Dateianzahl" in e for e in rep_core.errors), rep_core.errors)

    # 7. Signiertes Archiv-Testpaket #11 verifiziert monoton nach #10; #1 bis #10 bleiben vollständig gültig & unverändert
    def test_07_signed_packages_v1_through_v11_verify_monotonically_and_production_stays_clean(self) -> None:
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
            ("v10_band_images_verified_timestamps", 10, "v9_band_images"),
            ("v11_media_scaling_dedup", 11, "v10_band_images_verified_timestamps"),
            ("v12_reviewed_media", 12, "v11_media_scaling_dedup"),
            ("v13_reviewed_media", 13, "v12_reviewed_media"),
            ("v14_reviewed_media", 14, "v13_reviewed_media"),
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
            self.assertTrue(res.is_valid, f"Signiertes Paket {folder} (#{seq}) ungültig: {res.errors}")

        # #11 bewahrt 2025, 2026 und alle 12 Bandfotos byte-identisch zu #10 (Basis für 0-Byte-Wiederverwendung!)
        self.assertEqual((V10_DIR / "json/festival_2025.json").read_bytes(), (V11_DIR / "json/festival_2025.json").read_bytes())
        self.assertEqual((V10_DIR / "json/festival_2026.json").read_bytes(), (V11_DIR / "json/festival_2026.json").read_bytes())
        self.assertEqual((V10_DIR / "bands.json").read_bytes(), (V11_DIR / "bands.json").read_bytes())
        v10_imgs = sorted(p.name for p in (V10_DIR / "band_images").glob("*.jpg"))
        v11_imgs = sorted(p.name for p in (V11_DIR / "band_images").glob("*.jpg"))
        self.assertEqual(v10_imgs, v11_imgs)
        self.assertEqual(len(v11_imgs), 12)
        for name in v11_imgs:
            self.assertEqual((V10_DIR / "band_images" / name).read_bytes(), (V11_DIR / "band_images" / name).read_bytes())

        # Produktive Assets bleiben frei von 2025-Archivdaten und frei von ungeprüften Bilddateien!
        self.assertFalse((MAIN_ASSETS / "json/festival_2025.json").exists())
        main_imgs = sorted(p.name for p in (MAIN_ASSETS / "band_images").glob("*"))
        expected = [Path(i["localAssetPath"]).name for b in load_band_image_registry(REGISTRY_JSON)["bands"]
                    for i in b["approvedImages"] if i["scope"] == "bundled_main_and_archive"]
        self.assertEqual(main_imgs, sorted(expected))


if __name__ == "__main__":
    unittest.main()

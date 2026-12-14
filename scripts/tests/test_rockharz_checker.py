"""Comprehensive automated test suite for the Phase 07 ROCKHARZ automatic data checker."""

from __future__ import annotations

import hashlib
import json
import shutil
import sys
import tempfile
import unittest
from pathlib import Path

_TESTS_DIR = Path(__file__).resolve().parent
_SCRIPTS_DIR = _TESTS_DIR.parent
_REPO_ROOT = _SCRIPTS_DIR.parent

for p in (str(_SCRIPTS_DIR), str(_TESTS_DIR)):
    if p not in sys.path:
        sys.path.insert(0, p)

from fixture_builder import (  # noqa: E402
    baseline_2027_daily_split_from_assets,
    build_bands_page_html,
    build_daily_split_html,
    write_fixture_set,
)
from rockharz_checker.config import (  # noqa: E402
    CheckerConfig,
    WP_BANDS_PAGE_URL,
    WP_RECENT_POSTS_URL,
)
from rockharz_checker.http_client import (  # noqa: E402
    DisallowedUrlError,
    FetchError,
    ResponseTooLargeError,
    validate_official_url,
)
from rockharz_checker.identity import (  # noqa: E402
    BandIdentityResolver,
    generate_band_id,
    generate_event_id,
)
from rockharz_checker.parsers import resolve_slot_datetimes  # noqa: E402
from fixture_builder import execute_fixture_check as execute_check  # noqa: E402
from rockharz_checker.validator import (  # noqa: E402
    validate_candidate_against_baseline,
    validate_package_directory,
)


def _snapshot_tree_hashes(root: Path) -> dict[str, str]:
    result = {}
    for f in sorted(root.rglob("*")):
        if f.is_file():
            rel = f.relative_to(root).as_posix()
            result[rel] = hashlib.sha256(f.read_bytes()).hexdigest()
    return result


class RockharzDataCheckerTest(unittest.TestCase):
    """Covers all 13+ required Phase-07 scenarios with real schemas and real baseline assets."""

    def setUp(self) -> None:
        self.tmp_root = Path(tempfile.mkdtemp(prefix="rhz_checker_test_"))
        self.baseline_dir = self.tmp_root / "baseline"
        shutil.copytree(_REPO_ROOT / "app" / "src" / "main" / "assets", self.baseline_dir)
        self.schema_dir = _REPO_ROOT / "app" / "src" / "main" / "resources" / "schema"
        self.baseline_hashes_before = _snapshot_tree_hashes(self.baseline_dir)
        self.all_2027_names, self.days_2027 = baseline_2027_daily_split_from_assets(self.baseline_dir)

    def tearDown(self) -> None:
        # Guarantee baseline was NEVER modified in any scenario
        self.assertEqual(
            self.baseline_hashes_before,
            _snapshot_tree_hashes(self.baseline_dir),
            "Baseline-Datenpaket darf unter keinen Umständen verändert werden!",
        )
        shutil.rmtree(self.tmp_root, ignore_errors=True)

    def _make_daily_split_post(self, days_map: dict[str, list[str]]) -> dict:
        return {
            "id": 85254,
            "slug": "tagesaufteilung-und-tagestickets-fuer-das-rockharz-2027",
            "link": "https://www.rockharz-festival.com/tagesaufteilung-und-tagestickets-fuer-das-rockharz-2027",
            "date_gmt": "2026-11-19T12:00:00",
            "modified_gmt": "2026-12-04T09:03:33",
            "title": {"rendered": "TAGESAUFTEILUNG UND TAGESTICKETS FÜR DAS ROCKHARZ 2027"},
            "content": {"rendered": build_daily_split_html(days_map)},
        }

    # 1. Keine Änderungen (inkl. echte Schreibvarianten von rockharz-festival.com!)
    def test_01_no_changes_and_spelling_variants_do_not_create_new_bands(self) -> None:
        # Simulate real rockharz-festival.com /bands uppercase & spelling variants
        bands_with_variants = []
        variant_map = {
            "Håndgemeng": "HANDGEMENG",
            "Igel vs. Shark": "IGELS VS. SHARK",
            "Setyøursails": "SETYOURSAILS",
            "Skáld": "SKALD",
            "Storm Seeker": "STORMSEEKER",
            "dArtagnan": "DARTAGNAN",
        }
        for name in self.all_2027_names:
            bands_with_variants.append(variant_map.get(name, name.upper()))

        fix_dir = write_fixture_set(
            self.tmp_root / "fix_no_changes",
            bands_html=build_bands_page_html(bands_with_variants, year=2027),
            posts=[self._make_daily_split_post(self.days_2027)],
        )
        out_dir = self.tmp_root / "out_no_changes"
        res = execute_check(
            baseline_dir=self.baseline_dir,
            schema_dir=self.schema_dir,
            output_dir=out_dir,
            fixture_dir=fix_dir,
            now_iso="2026-12-10T20:17:00Z",
        )
        self.assertEqual(res.exit_code, 0)
        self.assertEqual(res.status.last_result, "NO_CHANGES")
        self.assertEqual(res.status.target_year, 2027)
        self.assertEqual(res.status.baseline_data_version, 1)
        self.assertEqual(res.status.candidate_data_version, 1)
        self.assertIsNone(res.candidate_dir)
        self.assertEqual(res.report_payload["changesCount"], 0)
        # Running order not published -> NO artificial times/stages created
        codes = {h["code"] for h in res.report_payload["reviewHints"]}
        self.assertIn("RUNNING_ORDER_NOT_PUBLISHED", codes)
        self.assertIn("SIGNINGS_NOT_PUBLISHED_FOR_YEAR", codes)
        self.assertIn("VERIFIED_ALIAS_MATCHED", codes)
        # Distinct timestamps
        self.assertEqual(res.status.last_check_at, "2026-12-10T20:17:00Z")
        self.assertEqual(res.status.last_successful_check_at, "2026-12-10T20:17:00Z")
        self.assertIsNone(res.status.last_data_change_at)
        self.assertEqual(res.status.last_published_at, "2026-11-19T00:00:00Z")

    # 2. Neue Band
    def test_02_new_band_detected_and_candidate_validated(self) -> None:
        names = list(self.all_2027_names) + ["Blind Guardian"]
        days = {k: list(v) for k, v in self.days_2027.items()}
        days["Samstag, 10. Juli 2027"].append("Blind Guardian")

        fix_dir = write_fixture_set(
            self.tmp_root / "fix_new_band",
            bands_html=build_bands_page_html(names, year=2027),
            posts=[self._make_daily_split_post(days)],
        )
        out_dir = self.tmp_root / "out_new_band"
        res = execute_check(
            baseline_dir=self.baseline_dir,
            schema_dir=self.schema_dir,
            output_dir=out_dir,
            fixture_dir=fix_dir,
            now_iso="2026-12-11T10:17:00Z",
        )
        self.assertEqual(res.exit_code, 0)
        self.assertEqual(res.status.last_result, "CHANGES_DETECTED_CANDIDATE_VALID")
        self.assertIsNotNone(res.candidate_dir)
        self.assertEqual(res.status.candidate_data_version, 2)
        self.assertEqual(res.report_payload["changesCount"], 1)
        ch = res.report_payload["changes"][0]
        self.assertEqual(ch["type"], "NEW_BAND")
        self.assertEqual(ch["bandId"], "band_blind_guardian")
        self.assertEqual(ch["eventId"], "evt_rhz_2027_band_blind_guardian_live_1")

        # Verify no fabricated time/stage for new band before Running Order
        y2027 = json.loads((res.candidate_dir / "json" / "festival_2027.json").read_text(encoding="utf-8"))
        bg_evt = [e for e in y2027["events"] if e["bandId"] == "band_blind_guardian"][0]
        self.assertEqual(bg_evt["dayDate"], "2027-07-10")
        self.assertIsNone(bg_evt["startTime"])
        self.assertIsNone(bg_evt["endTime"])
        self.assertIsNone(bg_evt["stage"])
        self.assertEqual(bg_evt["status"], "ANNOUNCED")

        # Verify no unapproved images / external media copied
        cand_bands = json.loads((res.candidate_dir / "bands.json").read_text(encoding="utf-8"))
        bg_band = [b for b in cand_bands if b["bandId"] == "band_blind_guardian"][0]
        self.assertEqual(bg_band["images"], [])
        self.assertNotIn("logoUrl", bg_band)

    # 3. Bestätigte Absage und Ersatzband
    def test_03_confirmed_cancellation_and_replacement_band(self) -> None:
        names = [n for n in self.all_2027_names if n != "Gutalax"] + ["Sodom"]
        days = {k: [b for b in v if b != "Gutalax"] for k, v in self.days_2027.items()}
        days["Mittwoch, 7. Juli 2027"].append("Sodom")

        cancel_post = {
            "id": 90001,
            "slug": "billing-update-fuer-das-rockharz-2027",
            "link": "https://www.rockharz-festival.com/billing-update-fuer-das-rockharz-2027",
            "date_gmt": "2027-03-10T11:00:00",
            "modified_gmt": "2027-03-10T11:00:00",
            "title": {"rendered": "BILLING-UPDATE FÜR DAS ROCKHARZ 2027"},
            "content": {
                "rendered": (
                    "<p>Aus persönlichen Gründen mussten Gutalax ihren Auftritt auf dem ROCKHARZ 2027 leider absagen.</p>"
                    "<p>Als Ersatz freuen uns sehr, Sodom für das ROCKHARZ 2027 ankündigen zu dürfen!</p>"
                )
            },
        }
        fix_dir = write_fixture_set(
            self.tmp_root / "fix_cancel_repl",
            bands_html=build_bands_page_html(names, year=2027),
            posts=[cancel_post, self._make_daily_split_post(days)],
        )
        out_dir = self.tmp_root / "out_cancel_repl"
        res = execute_check(
            baseline_dir=self.baseline_dir,
            schema_dir=self.schema_dir,
            output_dir=out_dir,
            fixture_dir=fix_dir,
            now_iso="2027-03-10T12:17:00Z",
        )
        self.assertEqual(res.exit_code, 0)
        self.assertIsNotNone(res.candidate_dir)
        types = [c["type"] for c in res.report_payload["changes"]]
        self.assertIn("BAND_CANCELLED", types)
        self.assertIn("REPLACEMENT_BAND", types)
        # Sodom is reported as REPLACEMENT_BAND, not duplicated as NEW_BAND
        self.assertNotIn("NEW_BAND", types)

        y2027 = json.loads((res.candidate_dir / "json" / "festival_2027.json").read_text(encoding="utf-8"))
        ev_map = {e["eventId"]: e for e in y2027["events"]}
        gut_evt = ev_map["evt_rhz_2027_band_gutalax_live_1"]
        sodom_evt = ev_map["evt_rhz_2027_band_sodom_live_1"]
        self.assertEqual(gut_evt["status"], "CANCELLED")
        # Strict Kotlin FestivalDataValidator direction: CANCELLED -> replacement
        self.assertEqual(gut_evt["replacedEventId"], "evt_rhz_2027_band_sodom_live_1")
        self.assertEqual(sodom_evt["status"], "ANNOUNCED")
        self.assertEqual(sodom_evt["dayDate"], "2027-07-07")
        self.assertNotIn("replacedEventId", sodom_evt)

    # 4. Fehlender Eintrag ohne Absagenachweis
    def test_04_missing_band_without_cancellation_proof_never_cancels(self) -> None:
        names = [n for n in self.all_2027_names if n != "Tankard"]
        days = {k: [b for b in v if b != "Tankard"] for k, v in self.days_2027.items()}

        fix_dir = write_fixture_set(
            self.tmp_root / "fix_missing_unconfirmed",
            bands_html=build_bands_page_html(names, year=2027),
            posts=[self._make_daily_split_post(days)],
        )
        out_dir = self.tmp_root / "out_missing_unconfirmed"
        res = execute_check(
            baseline_dir=self.baseline_dir,
            schema_dir=self.schema_dir,
            output_dir=out_dir,
            fixture_dir=fix_dir,
            now_iso="2026-12-12T08:17:00Z",
        )
        self.assertEqual(res.exit_code, 0)
        self.assertEqual(res.status.last_result, "NO_CHANGES")
        self.assertEqual(res.report_payload["changesCount"], 0)
        self.assertIsNone(res.candidate_dir)
        missing_hints = [
            h for h in res.report_payload["reviewHints"]
            if h["code"] == "MISSING_WITHOUT_CANCELLATION_PROOF"
        ]
        self.assertEqual(len(missing_hints), 1)
        self.assertEqual(missing_hints[0]["bandId"], "band_tankard")
        self.assertEqual(missing_hints[0]["severity"], "MANUAL_REVIEW")

    # 5 & 6. Zeit-, Bühnen- und Tagesänderung + Auftritt über Mitternacht (06:00-Grenze)
    def test_05_and_06_time_stage_day_shift_and_midnight_crossing(self) -> None:
        ro_html = """
        <h3>Mittwoch, 07.07.2027</h3>
        <p>
        15:30 - 16:15 Dark Stage: Angelus Apatrida<br />
        23:30 - 00:30 Rock Stage: Arch Enemy<br />
        00:45 - 01:45 Dark Stage: Dropkick Murphys
        </p>
        <h3>Donnerstag, 08.07.2027</h3>
        <p>
        20:00 - 21:00 Rock Stage: Bruce Dickinson<br />
        23:50 - 00:50 Dark Stage: Eisbrecher
        </p>
        """
        ro_pages = [
            {
                "id": 91000,
                "slug": "running-order-rockharz-2027",
                "link": "https://www.rockharz-festival.com/infos/running-order-rockharz-2027",
                "modified_gmt": "2027-05-20T12:00:00",
                "title": {"rendered": "Running Order ROCKHARZ 2027"},
                "content": {"rendered": ro_html},
            }
        ]
        fix_dir1 = write_fixture_set(
            self.tmp_root / "fix_ro_v1",
            bands_html=build_bands_page_html(self.all_2027_names, year=2027),
            posts=[self._make_daily_split_post(self.days_2027)],
            running_order_pages=ro_pages,
        )
        out_dir1 = self.tmp_root / "out_ro_v1"
        res1 = execute_check(
            baseline_dir=self.baseline_dir,
            schema_dir=self.schema_dir,
            output_dir=out_dir1,
            fixture_dir=fix_dir1,
            now_iso="2027-05-20T13:17:00Z",
        )
        self.assertEqual(res1.exit_code, 0)
        self.assertIsNotNone(res1.candidate_dir)

        y2027_v2 = json.loads((res1.candidate_dir / "json" / "festival_2027.json").read_text(encoding="utf-8"))
        ev_map = {e["eventId"]: e for e in y2027_v2["events"]}

        # Midnight crossing 23:30 - 00:30 on Wednesday 2027-07-07 -> ends 2027-07-08T00:30, dayDate stays 2027-07-07
        arch_ev = ev_map["evt_rhz_2027_band_arch_enemy_live_1"]
        self.assertEqual(arch_ev["dayDate"], "2027-07-07")
        self.assertEqual(arch_ev["startTime"], "2027-07-07T23:30")
        self.assertEqual(arch_ev["endTime"], "2027-07-08T00:30")
        self.assertEqual(arch_ev["stage"], "Rock Stage")
        self.assertEqual(arch_ev["status"], "SCHEDULED")

        # Post-midnight slot 00:45 - 01:45 on Wednesday 2027-07-07 -> calendar day 2027-07-08, dayDate stays 2027-07-07
        dm_ev = ev_map["evt_rhz_2027_band_dropkick_murphys_live_1"]
        self.assertEqual(dm_ev["dayDate"], "2027-07-07")
        self.assertEqual(dm_ev["startTime"], "2027-07-08T00:45")
        self.assertEqual(dm_ev["endTime"], "2027-07-08T01:45")
        self.assertEqual(dm_ev["stage"], "Dark Stage")

        # Now apply a subsequent day + time + stage shift against candidate v2 as baseline!
        ro_html_shifted = """
        <h3>Mittwoch, 07.07.2027</h3>
        <p>
        16:00 - 16:45 Rock Stage: Angelus Apatrida<br />
        23:30 - 00:30 Rock Stage: Arch Enemy<br />
        00:45 - 01:45 Dark Stage: Dropkick Murphys
        </p>
        <h3>Donnerstag, 08.07.2027</h3>
        <p>
        20:30 - 21:30 Dark Stage: Bruce Dickinson<br />
        23:50 - 00:50 Dark Stage: Eisbrecher
        </p>
        """
        ro_pages_v2 = [dict(ro_pages[0], content={"rendered": ro_html_shifted})]
        fix_dir2 = write_fixture_set(
            self.tmp_root / "fix_ro_v2",
            bands_html=build_bands_page_html(self.all_2027_names, year=2027),
            posts=[self._make_daily_split_post(self.days_2027)],
            running_order_pages=ro_pages_v2,
        )
        out_dir2 = self.tmp_root / "out_ro_v2"
        res2 = execute_check(
            baseline_dir=res1.candidate_dir,
            schema_dir=self.schema_dir,
            output_dir=out_dir2,
            fixture_dir=fix_dir2,
            now_iso="2027-06-01T14:17:00Z",
        )
        self.assertEqual(res2.exit_code, 0)
        self.assertEqual(res2.status.candidate_data_version, 3)
        ch_types = {(c["eventId"], c["type"]) for c in res2.report_payload["changes"]}
        self.assertIn(("evt_rhz_2027_band_angelus_apatrida_live_1", "TIME_SHIFT"), ch_types)
        self.assertIn(("evt_rhz_2027_band_angelus_apatrida_live_1", "STAGE_SHIFT"), ch_types)
        self.assertIn(("evt_rhz_2027_band_bruce_dickinson_live_1", "TIME_SHIFT"), ch_types)
        self.assertIn(("evt_rhz_2027_band_bruce_dickinson_live_1", "STAGE_SHIFT"), ch_types)

        y2027_v3 = json.loads((res2.candidate_dir / "json" / "festival_2027.json").read_text(encoding="utf-8"))
        aa_ev = [e for e in y2027_v3["events"] if e["eventId"] == "evt_rhz_2027_band_angelus_apatrida_live_1"][0]
        self.assertEqual(aa_ev["status"], "SHIFTED")
        self.assertEqual(aa_ev["stage"], "Rock Stage")
        self.assertEqual(aa_ev["startTime"], "2027-07-07T16:00")

    # 7. Neue Autogrammstunde (und Ignorieren veralteter 2026er Autogrammstunden)
    def test_07_new_signing_session_detected_and_validated(self) -> None:
        signings_2027_html = """
        <p><strong>Powered by metal.de</strong></p>
        <h3>Mittwoch, 07.07.2027</h3>
        <p>16:00 ARCH ENEMY<br />
        17:30 ORDEN OGAN <em>„Meet &amp; Greet“</em></p>
        <h3>Samstag, 10.07.2027</h3>
        <p>18:00 - 18:45 AMON AMARTH</p>
        """
        fix_dir = write_fixture_set(
            self.tmp_root / "fix_signings",
            bands_html=build_bands_page_html(self.all_2027_names, year=2027),
            posts=[self._make_daily_split_post(self.days_2027)],
            signings_html=signings_2027_html,
        )
        out_dir = self.tmp_root / "out_signings"
        res = execute_check(
            baseline_dir=self.baseline_dir,
            schema_dir=self.schema_dir,
            output_dir=out_dir,
            fixture_dir=fix_dir,
            now_iso="2027-06-25T10:17:00Z",
        )
        self.assertEqual(res.exit_code, 0)
        self.assertIsNotNone(res.candidate_dir)
        self.assertEqual(res.report_payload["changesCount"], 3)
        self.assertTrue(all(c["type"] == "NEW_SIGNING" for c in res.report_payload["changes"]))

        y2027 = json.loads((res.candidate_dir / "json" / "festival_2027.json").read_text(encoding="utf-8"))
        ev_map = {e["eventId"]: e for e in y2027["events"]}
        sig_ae = ev_map["evt_rhz_2027_band_arch_enemy_sig_1"]
        self.assertEqual(sig_ae["type"], "SIGNING")
        self.assertEqual(sig_ae["stage"], "Signing Area")
        self.assertEqual(sig_ae["startTime"], "2027-07-07T16:00")
        self.assertIsNone(sig_ae["endTime"])  # Official source only states the start.

        sig_aa = ev_map["evt_rhz_2027_band_amon_amarth_sig_1"]
        self.assertEqual(sig_aa["startTime"], "2027-07-10T18:00")
        self.assertEqual(sig_aa["endTime"], "2027-07-10T18:45")  # explicit 45m

    # 8. Netzwerkfehler & URL/Redirect/Größen-Sicherheit
    def test_08_network_error_and_security_guards_preserve_baseline(self) -> None:
        # URL allowlist security checks
        with self.assertRaises(DisallowedUrlError):
            validate_official_url("http://www.rockharz-festival.com/bands")  # non-HTTPS
        with self.assertRaises(DisallowedUrlError):
            validate_official_url("https://evil.example.org/bands")  # non-official host
        with self.assertRaises(DisallowedUrlError):
            validate_official_url("https://user:pass@www.rockharz-festival.com/bands")  # embedded creds
        with self.assertRaises(DisallowedUrlError):
            validate_official_url("https://www.rockharz-festival.com/../etc/passwd")  # traversal

        # Network error simulation via fixture error + persistent status file
        state_file = self.tmp_root / "status.json"
        # First a valid run to establish lastSuccessfulCheckAt
        fix_ok = write_fixture_set(
            self.tmp_root / "fix_net_ok",
            bands_html=build_bands_page_html(self.all_2027_names, year=2027),
            posts=[self._make_daily_split_post(self.days_2027)],
        )
        r_ok = execute_check(
            baseline_dir=self.baseline_dir,
            schema_dir=self.schema_dir,
            output_dir=self.tmp_root / "out_net_1",
            state_file=state_file,
            fixture_dir=fix_ok,
            now_iso="2026-12-10T18:17:00Z",
        )
        self.assertEqual(r_ok.exit_code, 0)

        # Now simulate network timeout on /bands
        fix_err = write_fixture_set(
            self.tmp_root / "fix_net_err",
            bands_html=build_bands_page_html(self.all_2027_names, year=2027),
            posts=[],
            url_overrides={WP_BANDS_PAGE_URL: {"error": "Netzwerkfehler: Connection timed out"}},
        )
        r_err = execute_check(
            baseline_dir=self.baseline_dir,
            schema_dir=self.schema_dir,
            output_dir=self.tmp_root / "out_net_2",
            state_file=state_file,
            fixture_dir=fix_err,
            now_iso="2026-12-10T19:17:00Z",
        )
        self.assertEqual(r_err.exit_code, 1)
        self.assertEqual(r_err.status.last_result, "ERROR_BASELINE_PRESERVED")
        self.assertIsNone(r_err.candidate_dir)
        # lastCheck updated, lastSuccessfulCheck preserved from previous run!
        self.assertEqual(r_err.status.last_check_at, "2026-12-10T19:17:00Z")
        self.assertEqual(r_err.status.last_successful_check_at, "2026-12-10T18:17:00Z")

    # 9. Fehlerhafte oder veränderte Webseitenstruktur
    def test_09_broken_or_changed_website_structure_rejected(self) -> None:
        broken_html = "<h3>Wartungsarbeiten</h3><p>Wir gestalten die Seite gerade um.</p>"
        fix_dir = write_fixture_set(
            self.tmp_root / "fix_broken_html",
            bands_html=broken_html,
            posts=[self._make_daily_split_post(self.days_2027)],
        )
        res = execute_check(
            baseline_dir=self.baseline_dir,
            schema_dir=self.schema_dir,
            output_dir=self.tmp_root / "out_broken_html",
            fixture_dir=fix_dir,
            now_iso="2026-12-10T21:17:00Z",
        )
        self.assertEqual(res.exit_code, 1)
        self.assertEqual(res.status.last_result, "ERROR_BASELINE_PRESERVED")
        self.assertIn("band_item", res.status.last_error or "")
        self.assertIsNone(res.candidate_dir)

    # 10. Unvollständige Daten (massiver unplausibler Rückgang)
    def test_10_incomplete_data_rejected_by_plausibility_guard(self) -> None:
        only_three = self.all_2027_names[:3]
        fix_dir = write_fixture_set(
            self.tmp_root / "fix_incomplete",
            bands_html=build_bands_page_html(only_three, year=2027),
            posts=[],
        )
        res = execute_check(
            baseline_dir=self.baseline_dir,
            schema_dir=self.schema_dir,
            output_dir=self.tmp_root / "out_incomplete",
            fixture_dir=fix_dir,
            now_iso="2026-12-10T22:17:00Z",
        )
        self.assertEqual(res.exit_code, 1)
        self.assertEqual(res.status.last_result, "ERROR_BASELINE_PRESERVED")
        self.assertIn("Unvollständige Daten", res.status.last_error or "")
        self.assertIsNone(res.candidate_dir)

    # 11. Identische wiederholte Prüfungen (Determinismus)
    def test_11_repeated_identical_checks_are_deterministic(self) -> None:
        names = list(self.all_2027_names) + ["Kreator"]
        days = {k: list(v) for k, v in self.days_2027.items()}
        days["Freitag, 9. Juli 2027"].append("Kreator")

        fix_dir = write_fixture_set(
            self.tmp_root / "fix_det",
            bands_html=build_bands_page_html(names, year=2027),
            posts=[self._make_daily_split_post(days)],
        )
        r1 = execute_check(
            baseline_dir=self.baseline_dir,
            schema_dir=self.schema_dir,
            output_dir=self.tmp_root / "out_det_1",
            fixture_dir=fix_dir,
            now_iso="2026-12-15T10:17:00Z",
        )
        r2 = execute_check(
            baseline_dir=self.baseline_dir,
            schema_dir=self.schema_dir,
            output_dir=self.tmp_root / "out_det_2",
            fixture_dir=fix_dir,
            now_iso="2026-12-15T10:17:00Z",
        )
        self.assertEqual(r1.exit_code, 0)
        self.assertEqual(r2.exit_code, 0)
        self.assertEqual(r1.report_payload["changes"], r2.report_payload["changes"])
        self.assertEqual(
            r1.report_payload["candidateChecksumsSha256"],
            r2.report_payload["candidateChecksumsSha256"],
        )
        # Re-checking the newly produced candidate as baseline yields NO_CHANGES & no version bump!
        r3 = execute_check(
            baseline_dir=r1.candidate_dir,
            schema_dir=self.schema_dir,
            output_dir=self.tmp_root / "out_det_3",
            fixture_dir=fix_dir,
            now_iso="2026-12-15T11:17:00Z",
        )
        self.assertEqual(r3.exit_code, 0)
        self.assertEqual(r3.status.last_result, "NO_CHANGES")
        self.assertEqual(r3.status.baseline_data_version, 2)
        self.assertEqual(r3.status.candidate_data_version, 2)
        self.assertIsNone(r3.candidate_dir)

    # 12. Schutz bestehender IDs und historischer Daten (2026 ARCHIVED, Týr-ID, etc.)
    def test_12_existing_ids_and_historical_archive_strictly_protected(self) -> None:
        # 12a: Attempting to overwrite archived year 2026 via --year 2026 must fail cleanly
        fix_2026 = write_fixture_set(
            self.tmp_root / "fix_2026",
            bands_html=build_bands_page_html(["Heavysaurus", "Helloween", "Kreator", "Doro", "Soen"], year=2026),
            posts=[],
        )
        res_arch = execute_check(
            baseline_dir=self.baseline_dir,
            schema_dir=self.schema_dir,
            output_dir=self.tmp_root / "out_2026",
            fixture_dir=fix_2026,
            explicit_year=2026,
            now_iso="2026-12-10T23:17:00Z",
        )
        self.assertEqual(res_arch.exit_code, 1)
        self.assertIn("Archivschutz", res_arch.status.last_error or "")

        # 12b: Recurring 2026 band (Kreator) added to 2027 MUST reuse existing band_kreator!
        names = list(self.all_2027_names) + ["KREATOR", "Týr"]
        days = {k: list(v) for k, v in self.days_2027.items()}
        days["Samstag, 10. Juli 2027"].extend(["KREATOR", "Týr"])
        fix_recur = write_fixture_set(
            self.tmp_root / "fix_recur",
            bands_html=build_bands_page_html(names, year=2027),
            posts=[self._make_daily_split_post(days)],
        )
        res_recur = execute_check(
            baseline_dir=self.baseline_dir,
            schema_dir=self.schema_dir,
            output_dir=self.tmp_root / "out_recur",
            fixture_dir=fix_recur,
            now_iso="2026-12-16T10:17:00Z",
        )
        self.assertEqual(res_recur.exit_code, 0)
        self.assertIsNotNone(res_recur.candidate_dir)
        # Historical 2026 file MUST be byte-for-byte identical
        self.assertEqual(
            (self.baseline_dir / "json" / "festival_2026.json").read_bytes(),
            (res_recur.candidate_dir / "json" / "festival_2026.json").read_bytes(),
        )
        # Existing Kreator bandId reused & curated profile preserved
        cand_bands = {
            b["bandId"]: b
            for b in json.loads((res_recur.candidate_dir / "bands.json").read_text(encoding="utf-8"))
        }
        base_bands = {
            b["bandId"]: b
            for b in json.loads((self.baseline_dir / "bands.json").read_text(encoding="utf-8"))
        }
        self.assertEqual(cand_bands["band_kreator"], base_bands["band_kreator"])
        # Týr gets stable overridden band_tyr (never band_t_r)
        self.assertIn("band_tyr", cand_bands)
        self.assertNotIn("band_t_r", cand_bands)

    # 13. Schutz manueller Korrekturen & Bandprofile
    def test_13_manual_overrides_and_curated_profiles_protected(self) -> None:
        overrides_path = self.tmp_root / "manual_overrides.json"
        overrides_path.write_text(
            json.dumps(
                {
                    "manualAliases": {
                        "Amon Amarth Special Set": "band_amon_amarth",
                    },
                    "lockedEventIds": [
                        "evt_rhz_2027_band_arch_enemy_live_1",
                    ],
                },
                indent=2,
            ),
            encoding="utf-8",
        )

        # Rename Amon Amarth to its manual alias + try to move locked Arch Enemy to Thursday
        names = [
            "Amon Amarth Special Set" if n == "Amon Amarth" else n
            for n in self.all_2027_names
        ]
        days = {k: list(v) for k, v in self.days_2027.items()}
        days["Mittwoch, 7. Juli 2027"].remove("Arch Enemy")
        days["Donnerstag, 8. Juli 2027"].append("Arch Enemy")
        days["Samstag, 10. Juli 2027"] = [
            "Amon Amarth Special Set" if b == "Amon Amarth" else b
            for b in days["Samstag, 10. Juli 2027"]
        ]

        fix_dir = write_fixture_set(
            self.tmp_root / "fix_overrides",
            bands_html=build_bands_page_html(names, year=2027),
            posts=[self._make_daily_split_post(days)],
        )
        res = execute_check(
            baseline_dir=self.baseline_dir,
            schema_dir=self.schema_dir,
            output_dir=self.tmp_root / "out_overrides",
            overrides_file=overrides_path,
            fixture_dir=fix_dir,
            now_iso="2026-12-17T10:17:00Z",
        )
        self.assertEqual(res.exit_code, 0)
        # Neither Amon Amarth (resolved via manual alias) nor Arch Enemy (locked event) produced a change!
        self.assertEqual(res.status.last_result, "NO_CHANGES")
        self.assertEqual(res.report_payload["changesCount"], 0)

    # 14. GitHub Actions Workflow Sicherheits- & Kostenprüfung (inkl. SHA-Pinning & persist-credentials)
    def test_14_github_actions_workflow_configuration(self) -> None:
        wf_path = _REPO_ROOT / ".github" / "workflows" / "rockharz-data-check.yml"
        if _REPO_ROOT.parts[-2:] == ("automation", "rockharz-09f"):
            wf_path = _REPO_ROOT.parents[1] / ".github" / "workflows" / wf_path.name
        self.assertTrue(wf_path.is_file(), "GitHub Actions Workflow muss existieren.")
        content = wf_path.read_text(encoding="utf-8")
        self.assertIn('cron: "17 * * * *"', content)
        self.assertIn("workflow_dispatch:", content)
        self.assertIn("contents: read", content)
        self.assertIn("concurrency:", content)
        self.assertIn("timeout-minutes: 5", content)
        self.assertIn("retention-days: 7", content)
        self.assertIn("--dry-run", content)
        self.assertIn("persist-credentials: false", content)
        # All actions pinned to 40-char commit SHAs (no unpinned @v4 / @v5 tags)
        self.assertIn("actions/checkout@11d5960a326750d5838078e36cf38b85af677262", content)
        self.assertIn("actions/setup-python@a26af69be951a213d495a4c3e4e4022e16d87065", content)
        self.assertIn("actions/upload-artifact@ea165f8d65b6e75b540449e92b4886f43607fa02", content)
        self.assertNotIn("actions/checkout@v", content)
        self.assertNotIn("actions/setup-python@v", content)
        self.assertNotIn("actions/upload-artifact@v", content)
        # Workflow comment accurately states workflow_dispatch also requires default branch 'master'
        self.assertIn("workflow_dispatch", content)
        self.assertIn("master", content)
        # Must NOT run gradle / Android builds or contain secrets/tokens
        self.assertNotIn("gradlew", content)
        self.assertNotIn("gradle", content.lower())
        self.assertNotIn("contents: write", content)
        self.assertNotIn("pages: write", content)
        self.assertNotIn("secrets.", content)

    # 15. Unit test for midnight helper directly
    def test_15_midnight_festival_day_boundary_helper(self) -> None:
        day1, st1, et1 = resolve_slot_datetimes("2027-07-08", "23:30", "00:30")
        self.assertEqual((day1, st1, et1), ("2027-07-08", "2027-07-08T23:30", "2027-07-09T00:30"))
        day2, st2, et2 = resolve_slot_datetimes("2027-07-08", "00:05", "01:05")
        self.assertEqual((day2, st2, et2), ("2027-07-08", "2027-07-09T00:05", "2027-07-09T01:05"))

    # 16. Echte ROCKHARZ-Absage-Formulierungen (Multi-Band & Opener-Ersatz & mehrdeutige Meldung)
    def test_16_real_rockharz_cancellation_wordings_and_ambiguous_post(self) -> None:
        from rockharz_checker.parsers import parse_cancellation_and_replacement_posts

        posts = [
            {
                "id": 79646,
                "slug": "billing-update-fuer-das-rockharz-2027",
                "link": "https://www.rockharz-festival.com/billing-update-fuer-das-rockharz-2027",
                "date_gmt": "2027-04-01T12:00:00",
                "title": {"rendered": "BILLING-UPDATE FÜR DAS ROCKHARZ 2027"},
                "content": {
                    "rendered": (
                        "<p>Gutalax und Tankard haben ihr Gastspiel bei uns leider abgesagt.</p>"
                        "<p>Wir freuen uns sehr, Sodom und Destruction für das ROCKHARZ 2027 ankündigen zu können!</p>"
                    )
                },
            },
            {
                "id": 80646,
                "slug": "aenderungen-im-line-up-fuer-den-festivalsamstag-2027",
                "link": "https://www.rockharz-festival.com/aenderungen-im-line-up-fuer-den-festivalsamstag-2027",
                "date_gmt": "2027-06-20T12:00:00",
                "title": {"rendered": "ÄNDERUNGEN IM LINE UP FÜR DEN FESTIVALSAMSTAG 2027"},
                "content": {
                    "rendered": (
                        "<p>Aus persönlichen Gründen mussten Eluveitie ihren Auftritt auf dem ROCKHARZ 2027 leider absagen.</p>"
                        "<p>Den Opener spielen am Festivalsamstag jetzt PINHEAD.</p>"
                    )
                },
            },
            {
                "id": 99999,
                "slug": "wichtiger-hinweis-zum-lineup-2027",
                "link": "https://www.rockharz-festival.com/wichtiger-hinweis-zum-lineup-2027",
                "date_gmt": "2027-06-21T12:00:00",
                "title": {"rendered": "WICHTIGER HINWEIS ZUM LINE-UP 2027"},
                "content": {
                    "rendered": "<p>Leider gibt es eine kurzfristige Absage, Details folgen in Kürze.</p>"
                },
            },
        ]
        from rockharz_checker.identity import BandIdentityResolver
        resolver = BandIdentityResolver(json.loads((self.baseline_dir / "bands.json").read_bytes()), [])
        proofs, hints = parse_cancellation_and_replacement_posts(posts, 2027, "2027-06-21T13:17:00Z", resolver)
        pairs = [(p.cancelled_raw_name, p.replacement_raw_name) for p in proofs]
        # Two ordered lists do not establish which replacement belongs to which cancellation.
        self.assertIn(("Gutalax", None), pairs)
        self.assertIn(("Tankard", None), pairs)
        self.assertIn("AMBIGUOUS_REPLACEMENT_PAIRING", [h.code for h in hints])
        self.assertIn(("Eluveitie", "PINHEAD"), pairs)
        hint_codes = [h.code for h in hints]
        self.assertIn("AMBIGUOUS_CANCELLATION_POST", hint_codes)

    # 17. Geänderte Autogrammstunde (TIME_SHIFT auf bestehendem SIGNING-Event)
    def test_17_changed_signing_session_detected_as_time_shift(self) -> None:
        signings_v1 = "<h3>Mittwoch, 07.07.2027</h3><p>16:00 ARCH ENEMY</p>"
        fix1 = write_fixture_set(
            self.tmp_root / "fix_sig_v1",
            bands_html=build_bands_page_html(self.all_2027_names, year=2027),
            posts=[self._make_daily_split_post(self.days_2027)],
            signings_html=signings_v1,
        )
        res1 = execute_check(
            baseline_dir=self.baseline_dir,
            schema_dir=self.schema_dir,
            output_dir=self.tmp_root / "out_sig_v1",
            fixture_dir=fix1,
            now_iso="2027-06-25T10:17:00Z",
        )
        self.assertEqual(res1.exit_code, 0)
        self.assertIsNotNone(res1.candidate_dir)

        signings_v2 = "<h3>Mittwoch, 07.07.2027</h3><p>16:45 ARCH ENEMY</p>"
        fix2 = write_fixture_set(
            self.tmp_root / "fix_sig_v2",
            bands_html=build_bands_page_html(self.all_2027_names, year=2027),
            posts=[self._make_daily_split_post(self.days_2027)],
            signings_html=signings_v2,
        )
        res2 = execute_check(
            baseline_dir=res1.candidate_dir,
            schema_dir=self.schema_dir,
            output_dir=self.tmp_root / "out_sig_v2",
            fixture_dir=fix2,
            now_iso="2027-06-26T10:17:00Z",
        )
        self.assertEqual(res2.exit_code, 0)
        self.assertEqual(res2.status.candidate_data_version, 3)
        self.assertEqual(res2.report_payload["changesCount"], 1)
        ch = res2.report_payload["changes"][0]
        self.assertEqual(ch["type"], "TIME_SHIFT")
        self.assertEqual(ch["eventId"], "evt_rhz_2027_band_arch_enemy_sig_1")
        self.assertEqual(ch["oldValue"], "2027-07-07T16:00")
        self.assertEqual(ch["newValue"], "2027-07-07T16:45")

    # 18. HTTP-Redirect-Allowlist, robots.txt-Sperre & Response-Größenlimit
    def test_18_http_redirect_robots_and_size_guards(self) -> None:
        import io
        import urllib.request
        import urllib.robotparser
        from rockharz_checker.http_client import (
            RobotsDisallowedError,
            SafeHttpFetcher,
            _AllowlistedRedirectHandler,
        )

        # Redirect to non-official domain must raise DisallowedUrlError
        handler = _AllowlistedRedirectHandler(max_redirects=2)
        req = urllib.request.Request("https://www.rockharz-festival.com/bands")
        with self.assertRaises(DisallowedUrlError):
            handler.redirect_request(req, None, 302, "Found", {}, "https://evil.example.org/phish")

        # Excess redirects must raise DisallowedUrlError
        req_limit = urllib.request.Request("https://www.rockharz-festival.com/bands")
        req_limit._rhz_redirect_count = 2
        with self.assertRaises(DisallowedUrlError):
            handler.redirect_request(req_limit, None, 302, "Found", {}, "https://www.rockharz-festival.com/bands2")

        # robots.txt Disallow must raise RobotsDisallowedError
        fetcher = SafeHttpFetcher(config=CheckerConfig(max_response_bytes=128))
        rp = urllib.robotparser.RobotFileParser()
        rp.parse(["User-agent: *", "Disallow: /wp-admin/"])
        fetcher._robots_parser = rp
        fetcher._robots_loaded = True
        with self.assertRaises(RobotsDisallowedError):
            fetcher._check_robots("https://www.rockharz-festival.com/wp-admin/secret")

        # Oversized stream must raise ResponseTooLargeError
        big_stream = io.BytesIO(b"A" * 256)
        with self.assertRaises(ResponseTooLargeError):
            fetcher._read_bounded(big_stream, "https://www.rockharz-festival.com/bands")

    # 19. Eingechecktes reproduzierbares Beispiel-Änderungsszenario
    def test_19_checked_in_sample_change_scenario_validates_cleanly(self) -> None:
        sample_dir = _TESTS_DIR / "fixtures" / "sample_change_scenario"
        self.assertTrue((sample_dir / "index.json").is_file())
        out_dir = self.tmp_root / "out_sample_checked_in"
        res = execute_check(
            baseline_dir=self.baseline_dir,
            schema_dir=self.schema_dir,
            output_dir=out_dir,
            fixture_dir=sample_dir,
            now_iso="2027-05-20T12:17:00Z",
        )
        self.assertEqual(res.exit_code, 0)
        self.assertEqual(res.status.last_result, "CHANGES_DETECTED_CANDIDATE_VALID")
        self.assertEqual(res.status.candidate_data_version, 2)
        self.assertEqual(res.report_payload["changesCount"], 11)
        # Billing articles are now revision-tracked as complete editorial source documents.
        # The independent missing-band hint remains; neither may conceal a program change.
        self.assertEqual(sorted(h["code"] for h in res.report_payload["reviewHints"]),
                         ["BAND_NEWS_REVIEW", "MISSING_WITHOUT_CANCELLATION_PROOF"])
        news_hint = next(h for h in res.report_payload["reviewHints"] if h["code"] == "BAND_NEWS_REVIEW")
        self.assertEqual(news_hint["details"]["revisionVersion"], 2)
        self.assertEqual(len(news_hint["details"]["articleRevision"]), 64)
        self.assertIsNotNone(res.candidate_dir)
        # Unpublished candidate MUST keep publishedAt = null
        y2027 = json.loads((res.candidate_dir / "json" / "festival_2027.json").read_text(encoding="utf-8"))
        self.assertIsNone(y2027["publishedAt"])

    # 20. Phase 07A: Unscharfe Namensähnlichkeit (Fuzzy) darf NIEMALS automatisch matchen, absagen oder verschieben
    def test_20_fuzzy_similarity_only_suggests_never_auto_merges_cancels_or_shifts(self) -> None:
        # "Arch Enemys" (typo/similar to "Arch Enemy") in lineup + cancellation + running order
        names = list(self.all_2027_names) + ["Arch Enemys"]
        days = {k: list(v) for k, v in self.days_2027.items()}
        days["Donnerstag, 8. Juli 2027"].append("Arch Enemys")

        cancel_post = {
            "id": 92001,
            "slug": "billing-update-fuzzy-2027",
            "link": "https://www.rockharz-festival.com/billing-update-fuzzy-2027",
            "date_gmt": "2027-04-10T11:00:00",
            "modified_gmt": "2027-04-10T11:00:00",
            "title": {"rendered": "BILLING-UPDATE FÜR DAS ROCKHARZ 2027"},
            "content": {
                "rendered": "<p>Leider mussten Tankards ihren Auftritt auf dem ROCKHARZ 2027 absagen.</p>"
            },
        }
        ro_pages = [
            {
                "id": 92002,
                "slug": "running-order-rockharz-2027",
                "link": "https://www.rockharz-festival.com/infos/running-order-rockharz-2027",
                "modified_gmt": "2027-05-21T12:00:00",
                "title": {"rendered": "Running Order ROCKHARZ 2027"},
                "content": {
                    "rendered": (
                        "<h3>Donnerstag, 08.07.2027</h3>"
                        "<p>21:00 - 22:00 Rock Stage: Arch Enemys</p>"
                    )
                },
            }
        ]
        fix_dir = write_fixture_set(
            self.tmp_root / "fix_fuzzy_guard",
            bands_html=build_bands_page_html(names, year=2027),
            posts=[cancel_post, self._make_daily_split_post(days)],
            running_order_pages=ro_pages,
        )
        res = execute_check(
            baseline_dir=self.baseline_dir,
            schema_dir=self.schema_dir,
            output_dir=self.tmp_root / "out_fuzzy_guard",
            fixture_dir=fix_dir,
            now_iso="2027-05-21T13:17:00Z",
        )
        self.assertEqual(res.exit_code, 0)
        # Zero automated changes: neither Arch Enemy shifted, nor Tankard cancelled, nor duplicate band created!
        self.assertEqual(res.status.last_result, "NO_CHANGES")
        self.assertEqual(res.report_payload["changesCount"], 0)
        self.assertIsNone(res.candidate_dir)

        fuzzy_hints = [
            h for h in res.report_payload["reviewHints"]
            if h["code"] == "FUZZY_MATCH_SUGGESTION"
        ]
        self.assertGreaterEqual(len(fuzzy_hints), 2)
        for h in fuzzy_hints:
            self.assertEqual(h["severity"], "MANUAL_REVIEW")
            self.assertTrue(h.get("details", {}).get("suggestions"))

        # Verify BandIdentityResolver.resolve() directly NEVER returns fuzzy matches
        bands = json.loads((self.baseline_dir / "bands.json").read_text(encoding="utf-8"))
        reg = json.loads((self.baseline_dir / "id_registry.json").read_text(encoding="utf-8"))
        resolver = BandIdentityResolver(bands=bands, registry_bands=reg["bands"])
        self.assertIsNone(resolver.resolve("Arch Enemys"))
        detailed = resolver.resolve_detailed("Arch Enemys")
        self.assertIsNone(detailed.match)
        self.assertTrue(detailed.requires_manual_review)
        self.assertEqual(detailed.fuzzy_suggestions[0].band_id, "band_arch_enemy")
        # Verified official alias 'IGELS VS. SHARK' resolves deterministically
        verified = resolver.resolve_detailed("IGELS VS. SHARK")
        self.assertIsNotNone(verified.match)
        self.assertEqual(verified.match.band_id, "band_igel_vs_shark")
        self.assertEqual(verified.match.match_kind, "VERIFIED_ALIAS")

    # 21. Phase 07A: Mehrdeutige Aliase erzeugen MANUAL_REVIEW ohne Raten
    def test_21_ambiguous_aliases_emit_manual_review_without_guessing(self) -> None:
        # Inject a shared ambiguous alias onto two existing bands in a temporary baseline copy
        bands_path = self.baseline_dir / "bands.json"
        bands_data = json.loads(bands_path.read_text(encoding="utf-8"))
        for b in bands_data:
            if b["bandId"] in ("band_arch_enemy", "band_amon_amarth"):
                b["alternativeNames"] = list(b.get("alternativeNames") or []) + ["Shared Festival Alias"]
        ambig_baseline = self.tmp_root / "ambig_baseline"
        shutil.copytree(self.baseline_dir, ambig_baseline)
        (ambig_baseline / "bands.json").write_text(
            json.dumps(bands_data, ensure_ascii=False, indent=2) + "\n",
            encoding="utf-8",
        )

        names = list(self.all_2027_names) + ["Shared Festival Alias"]
        fix_dir = write_fixture_set(
            self.tmp_root / "fix_ambig_alias",
            bands_html=build_bands_page_html(names, year=2027),
            posts=[self._make_daily_split_post(self.days_2027)],
        )
        res = execute_check(
            baseline_dir=ambig_baseline,
            schema_dir=self.schema_dir,
            output_dir=self.tmp_root / "out_ambig_alias",
            fixture_dir=fix_dir,
            now_iso="2027-01-10T10:17:00Z",
        )
        self.assertEqual(res.exit_code, 0)
        self.assertEqual(res.status.last_result, "NO_CHANGES")
        self.assertEqual(res.report_payload["changesCount"], 0)
        ambig_hints = [
            h for h in res.report_payload["reviewHints"]
            if h["code"] == "AMBIGUOUS_BAND_ALIAS"
        ]
        self.assertEqual(len(ambig_hints), 1)
        self.assertEqual(ambig_hints[0]["severity"], "MANUAL_REVIEW")
        self.assertEqual(
            set(ambig_hints[0]["details"]["candidates"]),
            {"band_amon_amarth", "band_arch_enemy"},
        )

    # 22. Phase 07A: Historische, undatierte, mehrdeutige und widersprüchliche Absagen blockiert
    def test_22_historical_undated_ambiguous_and_contradictory_cancellations_blocked(self) -> None:
        # Case A: Undated post, multi-year historical post, ambiguous non-1:1 post, conflicting claims,
        # and contradictory post claiming Tankard cancelled while Tankard is still on BOTH /bands and daily_split!
        posts = [
            {
                "id": 93001,
                "slug": "absage-ohne-jahreszahl",
                "link": "https://www.rockharz-festival.com/absage-ohne-jahreszahl",
                "date_gmt": "2027-03-01T12:00:00",
                "modified_gmt": "2027-03-01T12:00:00",
                "title": {"rendered": "BILLING-UPDATE"},
                "content": {"rendered": "<p>Leider mussten Gutalax ihren Auftritt absagen.</p>"},
            },
            {
                "id": 93002,
                "slug": "rueckblick-2026-und-ausblick-2027",
                "link": "https://www.rockharz-festival.com/rueckblick-2026-und-ausblick-2027",
                "date_gmt": "2027-03-02T12:00:00",
                "modified_gmt": "2027-03-02T12:00:00",
                "title": {"rendered": "RÜCKBLICK 2026 UND AUSBLICK ROCKHARZ 2027"},
                "content": {
                    "rendered": "<p>Nachdem 2026 einige Bands pausierten, mussten Gutalax leider absagen. "
                    "Für das ROCKHARZ 2027 freuen wir uns auf ein tolles Fest.</p>"
                },
            },
            {
                "id": 93003,
                "slug": "mehrdeutige-ersatzmeldung-2027",
                "link": "https://www.rockharz-festival.com/mehrdeutige-ersatzmeldung-2027",
                "date_gmt": "2027-03-03T12:00:00",
                "modified_gmt": "2027-03-03T12:00:00",
                "title": {"rendered": "BILLING-UPDATE ROCKHARZ 2027"},
                "content": {
                    "rendered": (
                        "<p>Gutalax und Tankard mussten ihren Auftritt auf dem ROCKHARZ 2027 leider absagen.</p>"
                        "<p>Als Ersatz freuen wir uns, Sodom für das ROCKHARZ 2027 ankündigen zu dürfen!</p>"
                    )
                },
            },
            {
                "id": 93004,
                "slug": "widerspruechliche-absage-2027",
                "link": "https://www.rockharz-festival.com/widerspruechliche-absage-2027",
                "date_gmt": "2027-03-04T12:00:00",
                "modified_gmt": "2027-03-04T12:00:00",
                "title": {"rendered": "UPDATE ROCKHARZ 2027"},
                "content": {
                    "rendered": "<p>Leider mussten Tankard ihren Auftritt auf dem ROCKHARZ 2027 absagen.</p>"
                },
            },
            self._make_daily_split_post(self.days_2027),
        ]
        fix_dir = write_fixture_set(
            self.tmp_root / "fix_bad_cancels",
            bands_html=build_bands_page_html(self.all_2027_names, year=2027),
            posts=posts,
        )
        res = execute_check(
            baseline_dir=self.baseline_dir,
            schema_dir=self.schema_dir,
            output_dir=self.tmp_root / "out_bad_cancels",
            fixture_dir=fix_dir,
            now_iso="2027-03-05T10:17:00Z",
        )
        self.assertEqual(res.exit_code, 0)
        self.assertEqual(res.status.last_result, "NO_CHANGES")
        self.assertEqual(res.report_payload["changesCount"], 0)
        self.assertIsNone(res.candidate_dir)

        codes = {h["code"] for h in res.report_payload["reviewHints"]}
        self.assertIn("UNDATED_CANCELLATION_POST", codes)
        self.assertIn("HISTORICAL_OR_MULTIYEAR_CANCELLATION_POST", codes)
        self.assertIn("AMBIGUOUS_REPLACEMENT_PAIRING", codes)
        self.assertIn("CONTRADICTORY_CANCELLATION_VS_LINEUP", codes)

    # 23. Phase 07A: publishedAt=null auf unveröffentlichtem Kandidaten & stabiler detectedAt bei Wiederholung
    def test_23_unpublished_candidate_null_publishedAt_and_preserves_detectedAt(self) -> None:
        names = list(self.all_2027_names) + ["Blind Guardian"]
        days = {k: list(v) for k, v in self.days_2027.items()}
        days["Samstag, 10. Juli 2027"].append("Blind Guardian")

        fix_dir = write_fixture_set(
            self.tmp_root / "fix_repeat_ts",
            bands_html=build_bands_page_html(names, year=2027),
            posts=[self._make_daily_split_post(days)],
        )
        state_file = self.tmp_root / "persistent_status.json"

        # Run 1 at 10:17Z: change detected for the first time
        r1 = execute_check(
            baseline_dir=self.baseline_dir,
            schema_dir=self.schema_dir,
            output_dir=self.tmp_root / "out_ts_1",
            state_file=state_file,
            fixture_dir=fix_dir,
            now_iso="2027-01-15T10:17:00Z",
        )
        self.assertEqual(r1.exit_code, 0)
        self.assertIsNotNone(r1.candidate_dir)
        y2027_1 = json.loads((r1.candidate_dir / "json" / "festival_2027.json").read_text(encoding="utf-8"))
        self.assertIsNone(y2027_1["publishedAt"])
        self.assertEqual(r1.status.last_check_at, "2027-01-15T10:17:00Z")
        self.assertEqual(r1.status.last_successful_check_at, "2027-01-15T10:17:00Z")
        self.assertEqual(r1.status.last_data_change_at, "2027-01-15T10:17:00Z")
        self.assertEqual(r1.status.last_published_at, "2026-11-19T00:00:00Z")
        self.assertEqual(r1.report_payload["changes"][0]["detectedAt"], "2027-01-15T10:17:00Z")

        # Run 2 one hour later at 11:17Z against the SAME unpublished baseline:
        # lastCheck & lastSuccessfulCheck advance, BUT original detectedAt & lastDataChangeAt MUST NOT be overwritten!
        r2 = execute_check(
            baseline_dir=self.baseline_dir,
            schema_dir=self.schema_dir,
            output_dir=self.tmp_root / "out_ts_2",
            state_file=state_file,
            fixture_dir=fix_dir,
            now_iso="2027-01-15T11:17:00Z",
        )
        self.assertEqual(r2.exit_code, 0)
        self.assertIsNotNone(r2.candidate_dir)
        y2027_2 = json.loads((r2.candidate_dir / "json" / "festival_2027.json").read_text(encoding="utf-8"))
        self.assertIsNone(y2027_2["publishedAt"])
        self.assertEqual(r2.status.last_check_at, "2027-01-15T11:17:00Z")
        self.assertEqual(r2.status.last_successful_check_at, "2027-01-15T11:17:00Z")
        self.assertEqual(r2.status.last_data_change_at, "2027-01-15T10:17:00Z")
        self.assertEqual(r2.status.last_published_at, "2026-11-19T00:00:00Z")
        self.assertEqual(r2.report_payload["changes"][0]["detectedAt"], "2027-01-15T10:17:00Z")
        # Candidate files are even byte-identical across repeated runs!
        self.assertEqual(
            r1.report_payload["candidateChecksumsSha256"],
            r2.report_payload["candidateChecksumsSha256"],
        )

    # 24. Phase 07A: Isolierte Änderungen an Festivaldaten (startDate/endDate) & programStatus erkannt
    def test_24_isolated_festival_dates_and_program_status_changes_detected(self) -> None:
        # Build a temporary baseline where 2027 has no startDate/endDate yet and programStatus = ANNOUNCED,
        # with events that have dayDate = null (so new dates don't conflict)
        meta_baseline = self.tmp_root / "meta_baseline"
        shutil.copytree(self.baseline_dir, meta_baseline)
        y2027_path = meta_baseline / "json" / "festival_2027.json"
        y2027 = json.loads(y2027_path.read_text(encoding="utf-8"))
        y2027["startDate"] = "2027-07-06"
        y2027["endDate"] = "2027-07-11"
        y2027["programStatus"] = "ANNOUNCED"
        y2027_bytes = (json.dumps(y2027, ensure_ascii=False, indent=2) + "\n").encode("utf-8")
        y2027_path.write_bytes(y2027_bytes)
        manifest_path = meta_baseline / "manifest.json"
        manifest = json.loads(manifest_path.read_text(encoding="utf-8"))
        for yr in manifest["years"]:
            if yr["year"] == 2027:
                yr["checksumSha256"] = hashlib.sha256(y2027_bytes).hexdigest()
        manifest_path.write_text(json.dumps(manifest, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")

        # Official page reports 07.07.2027 - 10.07.2027 (matching all existing 2027 events)
        # while ZERO event-level changes happen!
        fix_dir = write_fixture_set(
            self.tmp_root / "fix_meta_only",
            bands_html=build_bands_page_html(self.all_2027_names, year=2027),
            posts=[self._make_daily_split_post(self.days_2027)],
        )
        res = execute_check(
            baseline_dir=meta_baseline,
            schema_dir=self.schema_dir,
            output_dir=self.tmp_root / "out_meta_only",
            fixture_dir=fix_dir,
            now_iso="2027-01-20T10:17:00Z",
        )
        self.assertEqual(res.exit_code, 0)
        self.assertEqual(res.status.last_result, "CHANGES_DETECTED_CANDIDATE_VALID")
        self.assertIsNotNone(res.candidate_dir)
        self.assertEqual(res.status.candidate_data_version, 2)
        self.assertEqual(res.report_payload["changesCount"], 0)
        self.assertEqual(res.report_payload["metadataChangesCount"], 3)
        meta_fields = {m["field"] for m in res.report_payload["metadataChanges"]}
        self.assertEqual(meta_fields, {"startDate", "endDate", "programStatus"})
        cand_y = json.loads((res.candidate_dir / "json" / "festival_2027.json").read_text(encoding="utf-8"))
        self.assertEqual(cand_y["startDate"], "2027-07-07")
        self.assertEqual(cand_y["endDate"], "2027-07-10")
        self.assertEqual(cand_y["programStatus"], "PARTIALLY_SCHEDULED")
        self.assertIsNone(cand_y["publishedAt"])

    # 25. Phase 07A: Korrupte Baseline abgewiesen & alte Kandidaten bei Fehlerlauf gelöscht
    def test_25_corrupt_baseline_rejected_and_stale_candidate_removed_on_failure(self) -> None:
        # Part A: Produce a valid candidate into shared_out first
        shared_out = self.tmp_root / "shared_out"
        names = list(self.all_2027_names) + ["Blind Guardian"]
        days = {k: list(v) for k, v in self.days_2027.items()}
        days["Samstag, 10. Juli 2027"].append("Blind Guardian")
        fix_ok = write_fixture_set(
            self.tmp_root / "fix_stale_ok",
            bands_html=build_bands_page_html(names, year=2027),
            posts=[self._make_daily_split_post(days)],
        )
        r1 = execute_check(
            baseline_dir=self.baseline_dir,
            schema_dir=self.schema_dir,
            output_dir=shared_out,
            fixture_dir=fix_ok,
            now_iso="2027-02-01T10:17:00Z",
        )
        self.assertEqual(r1.exit_code, 0)
        self.assertTrue((shared_out / "candidate_package" / "manifest.json").is_file())

        # Subsequent run FAILS -> stale candidate_package MUST be deleted from shared_out!
        fix_err = write_fixture_set(
            self.tmp_root / "fix_stale_err",
            bands_html="<h3>Broken</h3>",
            posts=[],
        )
        r2 = execute_check(
            baseline_dir=self.baseline_dir,
            schema_dir=self.schema_dir,
            output_dir=shared_out,
            fixture_dir=fix_err,
            now_iso="2027-02-01T11:17:00Z",
        )
        self.assertEqual(r2.exit_code, 1)
        self.assertIsNone(r2.candidate_dir)
        self.assertFalse(
            (shared_out / "candidate_package").exists(),
            "Alter Kandidat darf nach fehlgeschlagenem Prüflauf nicht im Ausgabeordner verbleiben!",
        )

        # Part B: Corrupt baseline (tampered checksum in manifest.json) MUST be rejected before processing
        corrupt_baseline = self.tmp_root / "corrupt_baseline"
        shutil.copytree(self.baseline_dir, corrupt_baseline)
        m_path = corrupt_baseline / "manifest.json"
        m_data = json.loads(m_path.read_text(encoding="utf-8"))
        m_data["years"][0]["checksumSha256"] = "0" * 64
        m_path.write_text(json.dumps(m_data, indent=2) + "\n", encoding="utf-8")

        r3 = execute_check(
            baseline_dir=corrupt_baseline,
            schema_dir=self.schema_dir,
            output_dir=self.tmp_root / "out_corrupt_base",
            fixture_dir=fix_ok,
            now_iso="2027-02-01T12:17:00Z",
        )
        self.assertEqual(r3.exit_code, 1)
        self.assertIn("Baseline-Datenpaket ist ungültig", r3.status.last_error or "")
        self.assertIsNone(r3.candidate_dir)

    # 26. Phase 07A: Pfadüberschneidungs-, Asset- und Symlink-Schutz
    def test_26_path_overlap_protected_assets_and_symlink_guards(self) -> None:
        from unittest import mock

        fix_dir = write_fixture_set(
            self.tmp_root / "fix_path_guard",
            bands_html=build_bands_page_html(self.all_2027_names, year=2027),
            posts=[self._make_daily_split_post(self.days_2027)],
        )

        # 26a: output_dir == baseline_dir -> rejected
        r_same = execute_check(
            baseline_dir=self.baseline_dir,
            schema_dir=self.schema_dir,
            output_dir=self.baseline_dir,
            fixture_dir=fix_dir,
        )
        self.assertEqual(r_same.exit_code, 1)
        self.assertEqual(r_same.status.last_result, "ERROR_PATH_SAFETY")

        # 26b: output_dir inside protected production assets -> rejected
        r_assets = execute_check(
            baseline_dir=self.baseline_dir,
            schema_dir=self.schema_dir,
            output_dir=_REPO_ROOT / "app" / "src" / "main" / "assets" / "sub_out",
            fixture_dir=fix_dir,
        )
        self.assertEqual(r_assets.exit_code, 1)
        self.assertEqual(r_assets.status.last_result, "ERROR_PATH_SAFETY")

        # 26c: state_file inside candidate_package -> rejected
        safe_out = self.tmp_root / "safe_out"
        r_state_cand = execute_check(
            baseline_dir=self.baseline_dir,
            schema_dir=self.schema_dir,
            output_dir=safe_out,
            state_file=safe_out / "candidate_package" / "status.json",
            fixture_dir=fix_dir,
        )
        self.assertEqual(r_state_cand.exit_code, 1)
        self.assertEqual(r_state_cand.status.last_result, "ERROR_PATH_SAFETY")

        # 26d: state_file inside baseline_dir -> rejected
        r_state_base = execute_check(
            baseline_dir=self.baseline_dir,
            schema_dir=self.schema_dir,
            output_dir=safe_out,
            state_file=self.baseline_dir / "status.json",
            fixture_dir=fix_dir,
        )
        self.assertEqual(r_state_base.exit_code, 1)
        self.assertEqual(r_state_base.status.last_result, "ERROR_PATH_SAFETY")

        # 26e: Symlink guard (works cross-platform including Windows without admin symlink privileges)
        target_out = self.tmp_root / "symlinked_out"
        orig_is_symlink = Path.is_symlink

        def fake_is_symlink(path_obj: Path) -> bool:
            if Path(path_obj).name == "symlinked_out":
                return True
            return orig_is_symlink(path_obj)

        with mock.patch.object(Path, "is_symlink", fake_is_symlink):
            r_sym = execute_check(
                baseline_dir=self.baseline_dir,
                schema_dir=self.schema_dir,
                output_dir=target_out,
                fixture_dir=fix_dir,
            )
        self.assertEqual(r_sym.exit_code, 1)
        self.assertEqual(r_sym.status.last_result, "ERROR_PATH_SAFETY")
        self.assertIn("Symlink-Schutz", r_sym.status.last_error or "")

    # 27. Phase 07A: Python-3.12-Kompatibilitätsprüfung aller Checker-Skripte (AST + Standardbibliothek)
    def test_27_python_312_compatibility_audit(self) -> None:
        import ast

        py_files = sorted((_SCRIPTS_DIR).rglob("*.py"))
        self.assertGreaterEqual(len(py_files), 10)
        py313_plus_modules = {"annotationlib", "compression", "dbm.sqlite3", "sysconfig"}
        for py_file in py_files:
            if "__pycache__" in py_file.parts:
                continue
            src = py_file.read_text(encoding="utf-8")
            # Parse explicitly with Python 3.12 grammar!
            tree = ast.parse(src, filename=str(py_file), feature_version=(3, 12))
            for node in ast.walk(tree):
                if isinstance(node, ast.Import):
                    for alias in node.names:
                        self.assertNotIn(alias.name, py313_plus_modules, f"{py_file}: {alias.name}")
                elif isinstance(node, ast.ImportFrom) and node.module:
                    self.assertNotIn(node.module, py313_plus_modules, f"{py_file}: {node.module}")

    # 28. Phase 08: Ersatzband erbt NIEMALS ungeprüft Tag/Uhrzeit/Bühne der abgesagten Band
    def test_28_replacement_band_never_inherits_cancelled_slot_unless_confirmed(self) -> None:
        # Prepare baseline where Gutalax has a full confirmed slot (day + startTime + endTime + stage)
        slot_baseline = self.tmp_root / "slot_baseline"
        shutil.copytree(self.baseline_dir, slot_baseline)
        y2027_p = slot_baseline / "json" / "festival_2027.json"
        y2027 = json.loads(y2027_p.read_text(encoding="utf-8"))
        for evt in y2027["events"]:
            if evt["bandId"] == "band_gutalax":
                evt["dayDate"] = "2027-07-07"
                evt["startTime"] = "2027-07-07T16:00"
                evt["endTime"] = "2027-07-07T16:45"
                evt["stage"] = "Rock Stage"
                evt["status"] = "SCHEDULED"
        y_bytes = (json.dumps(y2027, ensure_ascii=False, indent=2) + "\n").encode("utf-8")
        y2027_p.write_bytes(y_bytes)
        man_p = slot_baseline / "manifest.json"
        man = json.loads(man_p.read_text(encoding="utf-8"))
        for yr in man["years"]:
            if yr["year"] == 2027:
                yr["checksumSha256"] = hashlib.sha256(y_bytes).hexdigest()
        man_p.write_text(json.dumps(man, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")

        # Gutalax cancelled, Sodom named as replacement in post ONLY (NO day/slot in daily split or running order!)
        names = [n for n in self.all_2027_names if n != "Gutalax"] + ["Sodom"]
        days = {k: [n for n in v if n != "Gutalax"] for k, v in self.days_2027.items()}
        cancel_post = {
            "id": 98001,
            "slug": "absage-gutalax-ersatz-sodom-2027",
            "link": "https://www.rockharz-festival.com/absage-gutalax-ersatz-sodom-2027",
            "date_gmt": "2027-03-10T10:00:00",
            "modified_gmt": "2027-03-10T10:00:00",
            "title": {"rendered": "ROCKHARZ 2027: Line-up Update"},
            "content": {
                "rendered": (
                    "<p>Leider mussten Gutalax ihren Auftritt auf dem ROCKHARZ 2027 absagen.</p>"
                    "<p>Als Ersatz freuen wir uns, Sodom für das ROCKHARZ 2027 ankündigen zu dürfen! "
                    "Der genaue Spieltag und die Spielzeit folgen später.</p>"
                )
            },
        }
        ro_html = (
            "<html><body><h1>Running Order ROCKHARZ 2027</h1>"
            "<h2>Mittwoch, 07.07.2027</h2>"
            "<table><tr><td>16:00 - 16:45</td><td>Rock Stage</td><td>Arch Enemy</td></tr></table>"
            "</body></html>"
        )
        ro_page = [
            {
                "id": 99010,
                "slug": "running-order-2027",
                "link": "https://www.rockharz-festival.com/running-order-2027",
                "modified_gmt": "2027-03-10T10:00:00",
                "title": {"rendered": "Running Order 2027"},
                "content": {"rendered": ro_html},
            }
        ]
        fix_dir = write_fixture_set(
            self.tmp_root / "fix_repl_no_inherit",
            bands_html=build_bands_page_html(names, year=2027),
            posts=[cancel_post, self._make_daily_split_post(days)],
            running_order_pages=ro_page,
        )
        res = execute_check(
            baseline_dir=slot_baseline,
            schema_dir=self.schema_dir,
            output_dir=self.tmp_root / "out_repl_no_inherit",
            fixture_dir=fix_dir,
            now_iso="2027-03-11T10:17:00Z",
        )
        self.assertEqual(res.exit_code, 0)
        self.assertIsNotNone(res.candidate_dir)

        cand_y = json.loads((res.candidate_dir / "json" / "festival_2027.json").read_text(encoding="utf-8"))
        gutalax_evts = [e for e in cand_y["events"] if e["bandId"] == "band_gutalax"]
        sodom_evts = [e for e in cand_y["events"] if e["bandId"] == "band_sodom"]
        self.assertEqual(len(gutalax_evts), 1)
        self.assertEqual(gutalax_evts[0]["status"], "CANCELLED")
        self.assertEqual(len(sodom_evts), 1)
        self.assertEqual(gutalax_evts[0]["replacedEventId"], sodom_evts[0]["eventId"])

        # CRITICAL: Sodom must NOT inherit Gutalax's day/start/end/stage!
        self.assertEqual(sodom_evts[0]["status"], "ANNOUNCED")
        self.assertIsNone(sodom_evts[0]["dayDate"])
        self.assertIsNone(sodom_evts[0]["startTime"])
        self.assertIsNone(sodom_evts[0]["endTime"])
        self.assertIsNone(sodom_evts[0]["stage"])

        hint_codes = {h["code"] for h in res.report_payload["reviewHints"]}
        self.assertIn("REPLACEMENT_SLOT_UNCONFIRMED", hint_codes)

    # 29. Phase 08: Bereits abgesagte Events werden durch alte Webseiten-Reste NICHT neu angelegt
    def test_29_cancelled_events_not_recreated_from_lingering_old_website_entries(self) -> None:
        cancelled_baseline = self.tmp_root / "cancelled_baseline"
        shutil.copytree(self.baseline_dir, cancelled_baseline)

        y2027_p = cancelled_baseline / "json" / "festival_2027.json"
        y2027 = json.loads(y2027_p.read_text(encoding="utf-8"))
        reg_p = cancelled_baseline / "id_registry.json"
        reg = json.loads(reg_p.read_text(encoding="utf-8"))

        # Mark Gutalax BAND event as already CANCELLED and add a CANCELLED SIGNING event for Gutalax
        for evt in y2027["events"]:
            if evt["bandId"] == "band_gutalax":
                evt["status"] = "CANCELLED"
        cancelled_signing_id = "evt_rhz2027_signing_band_gutalax_1"
        y2027["events"].append(
            {
                "eventId": cancelled_signing_id,
                "festivalId": "rhz-2027",
                "bandId": "band_gutalax",
                "type": "SIGNING",
                "dayDate": "2027-07-07",
                "startTime": "2027-07-07T14:00",
                "endTime": "2027-07-07T14:30",
                "stage": "Autogrammzelt",
                "status": "CANCELLED",
                "replacedEventId": None,
                "sources": [],
            }
        )
        y2027["eventIds"].append(cancelled_signing_id)
        reg["events"].append(
            {
                "eventId": cancelled_signing_id,
                "festivalId": "rhz-2027",
                "bandId": "band_gutalax",
                "type": "SIGNING",
                "slotIndex": 1,
            }
        )

        y_bytes = (json.dumps(y2027, ensure_ascii=False, indent=2) + "\n").encode("utf-8")
        y2027_p.write_bytes(y_bytes)
        reg_p.write_text(json.dumps(reg, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
        man_p = cancelled_baseline / "manifest.json"
        man = json.loads(man_p.read_text(encoding="utf-8"))
        for yr in man["years"]:
            if yr["year"] == 2027:
                yr["checksumSha256"] = hashlib.sha256(y_bytes).hexdigest()
        man_p.write_text(json.dumps(man, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")

        # Subsequent run: Gutalax is STILL listed on website & signing page (stale HTML), NO new post!
        signing_html = (
            "<html><body><h1>Autogrammstunden ROCKHARZ 2027</h1>"
            "<h2>Mittwoch, 07.07.2027</h2>"
            "<p>14:00 - 14:30 Gutalax</p>"
            "</body></html>"
        )
        fix_dir = write_fixture_set(
            self.tmp_root / "fix_lingering_cancelled",
            bands_html=build_bands_page_html(self.all_2027_names, year=2027),
            posts=[self._make_daily_split_post(self.days_2027)],
            signings_html=signing_html,
        )
        res = execute_check(
            baseline_dir=cancelled_baseline,
            schema_dir=self.schema_dir,
            output_dir=self.tmp_root / "out_lingering_cancelled",
            fixture_dir=fix_dir,
            now_iso="2027-03-15T10:17:00Z",
        )
        self.assertEqual(res.exit_code, 0)
        self.assertEqual(res.status.last_result, "NO_CHANGES")
        self.assertEqual(res.report_payload["changesCount"], 0)
        self.assertIsNone(res.candidate_dir)
        codes = {h["code"] for h in res.report_payload["reviewHints"]}
        self.assertIn("CANCELLED_BAND_STILL_LISTED", codes)
        self.assertIn("CANCELLED_SIGNING_STILL_LISTED", codes)

    # 30. Phase 08: Mehrfachauftritte derselben Band NICHT über Listenposition zuordnen
    def test_30_multiple_appearances_same_band_never_matched_by_list_position(self) -> None:
        multi_baseline = self.tmp_root / "multi_baseline"
        shutil.copytree(self.baseline_dir, multi_baseline)

        y2027_p = multi_baseline / "json" / "festival_2027.json"
        y2027 = json.loads(y2027_p.read_text(encoding="utf-8"))
        reg_p = multi_baseline / "id_registry.json"
        reg = json.loads(reg_p.read_text(encoding="utf-8"))

        # Give Arch Enemy TWO distinct BAND events (Mittwoch & Freitag)
        for evt in y2027["events"]:
            if evt["bandId"] == "band_arch_enemy":
                evt["dayDate"] = "2027-07-07"
                evt["startTime"] = "2027-07-07T20:00"
                evt["endTime"] = "2027-07-07T21:00"
                evt["stage"] = "Dark Stage"
                evt["status"] = "SCHEDULED"

        second_evt_id = "evt_rhz2027_band_band_arch_enemy_2"
        y2027["events"].append(
            {
                "eventId": second_evt_id,
                "festivalId": "rhz-2027",
                "bandId": "band_arch_enemy",
                "type": "BAND",
                "dayDate": "2027-07-09",
                "startTime": "2027-07-09T22:00",
                "endTime": "2027-07-09T23:00",
                "stage": "Rock Stage",
                "status": "SCHEDULED",
                "replacedEventId": None,
                "sources": [],
            }
        )
        y2027["eventIds"].append(second_evt_id)
        reg["events"].append(
            {
                "eventId": second_evt_id,
                "festivalId": "rhz-2027",
                "bandId": "band_arch_enemy",
                "type": "BAND",
                "slotIndex": 2,
            }
        )

        y_bytes = (json.dumps(y2027, ensure_ascii=False, indent=2) + "\n").encode("utf-8")
        y2027_p.write_bytes(y_bytes)
        reg_p.write_text(json.dumps(reg, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
        man_p = multi_baseline / "manifest.json"
        man = json.loads(man_p.read_text(encoding="utf-8"))
        for yr in man["years"]:
            if yr["year"] == 2027:
                yr["checksumSha256"] = hashlib.sha256(y_bytes).hexdigest()
        man_p.write_text(json.dumps(man, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")

        # Subcase A: Same two slots listed in REVERSED order on Running Order -> exact match, 0 changes!
        ro_reversed = (
            "<html><body><h1>Running Order ROCKHARZ 2027</h1>"
            "<h2>Freitag, 09.07.2027</h2>"
            "<table><tr><td>22:00 - 23:00</td><td>Rock Stage</td><td>Arch Enemy</td></tr></table>"
            "<h2>Mittwoch, 07.07.2027</h2>"
            "<table><tr><td>20:00 - 21:00</td><td>Dark Stage</td><td>Arch Enemy</td></tr></table>"
            "</body></html>"
        )
        fix_rev = write_fixture_set(
            self.tmp_root / "fix_multi_reversed",
            bands_html=build_bands_page_html(self.all_2027_names, year=2027),
            posts=[self._make_daily_split_post(self.days_2027)],
            running_order_pages=[
                {
                    "id": 99011,
                    "slug": "running-order-2027",
                    "link": "https://www.rockharz-festival.com/running-order-2027",
                    "modified_gmt": "2027-03-20T10:00:00",
                    "title": {"rendered": "Running Order 2027"},
                    "content": {"rendered": ro_reversed},
                }
            ],
        )
        r_rev = execute_check(
            baseline_dir=multi_baseline,
            schema_dir=self.schema_dir,
            output_dir=self.tmp_root / "out_multi_reversed",
            fixture_dir=fix_rev,
            now_iso="2027-03-20T10:17:00Z",
        )
        self.assertEqual(r_rev.exit_code, 0)
        self.assertEqual(r_rev.status.last_result, "NO_CHANGES")
        self.assertEqual(r_rev.report_payload["changesCount"], 0)

        # Subcase B: Both slots changed simultaneously -> ambiguous identity -> MANUAL_REVIEW, NO positional auto-match!
        ro_ambiguous = (
            "<html><body><h1>Running Order ROCKHARZ 2027</h1>"
            "<h2>Donnerstag, 08.07.2027</h2>"
            "<table><tr><td>19:30 - 20:30</td><td>Dark Stage</td><td>Arch Enemy</td></tr></table>"
            "<h2>Samstag, 10.07.2027</h2>"
            "<table><tr><td>21:15 - 22:15</td><td>Rock Stage</td><td>Arch Enemy</td></tr></table>"
            "</body></html>"
        )
        fix_amb = write_fixture_set(
            self.tmp_root / "fix_multi_ambiguous",
            bands_html=build_bands_page_html(self.all_2027_names, year=2027),
            posts=[self._make_daily_split_post(self.days_2027)],
            running_order_pages=[
                {
                    "id": 99012,
                    "slug": "running-order-2027",
                    "link": "https://www.rockharz-festival.com/running-order-2027",
                    "modified_gmt": "2027-03-20T11:00:00",
                    "title": {"rendered": "Running Order 2027"},
                    "content": {"rendered": ro_ambiguous},
                }
            ],
        )
        r_amb = execute_check(
            baseline_dir=multi_baseline,
            schema_dir=self.schema_dir,
            output_dir=self.tmp_root / "out_multi_ambiguous",
            fixture_dir=fix_amb,
            now_iso="2027-03-20T11:17:00Z",
        )
        self.assertEqual(r_amb.exit_code, 0)
        self.assertEqual(r_amb.status.last_result, "NO_CHANGES")
        self.assertEqual(r_amb.report_payload["changesCount"], 0)
        codes = {h["code"] for h in r_amb.report_payload["reviewHints"]}
        self.assertIn("AMBIGUOUS_MULTI_EVENT_IDENTITY", codes)

    # 31. Phase 08: Festivaldaten- & Programmstatus-Änderungen werden im Changelog erfasst
    def test_31_metadata_changes_recorded_in_changelog(self) -> None:
        meta_baseline = self.tmp_root / "meta_cl_baseline"
        shutil.copytree(self.baseline_dir, meta_baseline)
        y2027_p = meta_baseline / "json" / "festival_2027.json"
        y2027 = json.loads(y2027_p.read_text(encoding="utf-8"))
        y2027["startDate"] = "2027-07-06"
        y2027["programStatus"] = "ANNOUNCED"
        y_bytes = (json.dumps(y2027, ensure_ascii=False, indent=2) + "\n").encode("utf-8")
        y2027_p.write_bytes(y_bytes)
        man_p = meta_baseline / "manifest.json"
        man = json.loads(man_p.read_text(encoding="utf-8"))
        for yr in man["years"]:
            if yr["year"] == 2027:
                yr["checksumSha256"] = hashlib.sha256(y_bytes).hexdigest()
        man_p.write_text(json.dumps(man, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")

        fix_dir = write_fixture_set(
            self.tmp_root / "fix_meta_cl",
            bands_html=build_bands_page_html(self.all_2027_names, year=2027),
            posts=[self._make_daily_split_post(self.days_2027)],
        )
        res = execute_check(
            baseline_dir=meta_baseline,
            schema_dir=self.schema_dir,
            output_dir=self.tmp_root / "out_meta_cl",
            fixture_dir=fix_dir,
            now_iso="2027-01-22T10:17:00Z",
        )
        self.assertEqual(res.exit_code, 0)
        self.assertIsNotNone(res.candidate_dir)
        cl = json.loads((res.candidate_dir / "changelog.json").read_text(encoding="utf-8"))
        types = {c["type"] for c in cl}
        self.assertIn("FESTIVAL_DATE_CHANGE", types)
        self.assertIn("PROGRAM_STATUS_CHANGE", types)

    # 32. Phase 08: Ed25519-Signierung, Verifikation, Manipulations-, Schlüsselrotations- & Downgrade-Schutz
    def test_32_ed25519_package_index_signing_verification_and_security_guards(self) -> None:
        import base64
        from rockharz_checker.signing import (
            TrustedKeyEntry,
            generate_ed25519_keypair,
            sign_and_publish_package,
            verify_signed_package,
        )

        priv1, pub1 = generate_ed25519_keypair()
        priv2, pub2 = generate_ed25519_keypair()
        pub1_b64 = base64.b64encode(pub1).decode("ascii")
        pub2_b64 = base64.b64encode(pub2).decode("ascii")

        # Produce a valid candidate first
        names = list(self.all_2027_names) + ["Blind Guardian"]
        days = {k: list(v) for k, v in self.days_2027.items()}
        days["Samstag, 10. Juli 2027"].append("Blind Guardian")
        fix_dir = write_fixture_set(
            self.tmp_root / "fix_sign_v2",
            bands_html=build_bands_page_html(names, year=2027),
            posts=[self._make_daily_split_post(days)],
        )
        chk = execute_check(
            baseline_dir=self.baseline_dir,
            schema_dir=self.schema_dir,
            output_dir=self.tmp_root / "out_sign_chk",
            fixture_dir=fix_dir,
            now_iso="2027-04-01T10:17:00Z",
        )
        self.assertEqual(chk.exit_code, 0)
        self.assertIsNotNone(chk.candidate_dir)

        pub_dir = self.tmp_root / "published_v2"
        pub_state = self.tmp_root / "publish_state.json"
        pub_res = sign_and_publish_package(
            candidate_dir=chk.candidate_dir,
            output_published_dir=pub_dir,
            schema_dir=self.schema_dir,
            private_key_pem=priv1,
            key_id="rhz-test-ed25519-v1",
            channel="archive_test",
            package_sequence=2,
            published_at="2027-04-01T12:00:00Z",
            previous_published_dir=self.baseline_dir,
            target_year=2027,
            publish_state_file=pub_state,
        )
        self.assertEqual(pub_res.package_sequence, 2)
        self.assertTrue((pub_dir / "package_index.json").is_file())
        self.assertTrue((pub_dir / "package_index.json.sig").is_file())
        self.assertTrue(pub_state.is_file())
        # Verify NO reports leaked into published dir
        self.assertFalse((pub_dir / "change_report.json").exists())
        self.assertFalse((pub_dir / "change_report.md").exists())

        # Valid verification with ACTIVE key
        key_v1_active = TrustedKeyEntry("rhz-test-ed25519-v1", pub1_b64, "archive_test", "ACTIVE")
        key_v2_active = TrustedKeyEntry("rhz-test-ed25519-v2", pub2_b64, "archive_test", "ACTIVE")
        v_ok = verify_signed_package(
            pub_dir, self.schema_dir, [key_v1_active, key_v2_active], "archive_test", min_package_sequence=2
        )
        self.assertTrue(v_ok.is_valid, f"Expected valid signature, got: {v_ok.errors}")

        # Key rotation: v1 demoted to VERIFY_ONLY still verifies v2 package
        key_v1_verify_only = TrustedKeyEntry("rhz-test-ed25519-v1", pub1_b64, "archive_test", "VERIFY_ONLY")
        v_rot = verify_signed_package(
            pub_dir, self.schema_dir, [key_v1_verify_only, key_v2_active], "archive_test", min_package_sequence=2
        )
        self.assertTrue(v_rot.is_valid, f"VERIFY_ONLY key should still verify: {v_rot.errors}")

        # Revoked key MUST be rejected
        key_v1_revoked = TrustedKeyEntry("rhz-test-ed25519-v1", pub1_b64, "archive_test", "REVOKED")
        v_rev = verify_signed_package(
            pub_dir, self.schema_dir, [key_v1_revoked, key_v2_active], "archive_test", min_package_sequence=2
        )
        self.assertFalse(v_rev.is_valid)
        self.assertTrue(any("widerrufen" in e for e in v_rev.errors))

        # Unknown key MUST be rejected
        v_unk = verify_signed_package(
            pub_dir, self.schema_dir, [key_v2_active], "archive_test", min_package_sequence=2
        )
        self.assertFalse(v_unk.is_valid)
        self.assertTrue(any("Unbekannter Signaturschlüssel" in e for e in v_unk.errors))

        # Wrong channel MUST be rejected
        v_chan = verify_signed_package(
            pub_dir,
            self.schema_dir,
            [TrustedKeyEntry("rhz-test-ed25519-v1", pub1_b64, "production", "ACTIVE")],
            "production",
            min_package_sequence=1,
        )
        self.assertFalse(v_chan.is_valid)

        # Version downgrade MUST be rejected
        v_down = verify_signed_package(
            pub_dir, self.schema_dir, [key_v1_active], "archive_test", min_package_sequence=3
        )
        self.assertFalse(v_down.is_valid)
        self.assertTrue(any("Versionsrückschritt" in e for e in v_down.errors))

        # Tampered bands.json MUST be rejected
        tampered_dir = self.tmp_root / "tampered_file_pkg"
        shutil.copytree(pub_dir, tampered_dir)
        b_path = tampered_dir / "bands.json"
        b_path.write_text(b_path.read_text(encoding="utf-8") + " ", encoding="utf-8")
        v_tamp = verify_signed_package(
            tampered_dir, self.schema_dir, [key_v1_active], "archive_test", min_package_sequence=1
        )
        self.assertFalse(v_tamp.is_valid)

        # Corrupted signature MUST be rejected
        bad_sig_dir = self.tmp_root / "bad_sig_pkg"
        shutil.copytree(pub_dir, bad_sig_dir)
        raw_sig = bytearray(base64.b64decode((bad_sig_dir / "package_index.json.sig").read_text().strip()))
        raw_sig[0] ^= 0xFF
        (bad_sig_dir / "package_index.json.sig").write_text(
            base64.b64encode(bytes(raw_sig)).decode("ascii") + "\n", encoding="ascii"
        )
        v_sig = verify_signed_package(
            bad_sig_dir, self.schema_dir, [key_v1_active], "archive_test", min_package_sequence=1
        )
        self.assertFalse(v_sig.is_valid)

        # Duplicate JSON key MUST be rejected
        dup_dir = self.tmp_root / "dup_json_pkg"
        shutil.copytree(pub_dir, dup_dir)
        idx_text = (dup_dir / "package_index.json").read_text(encoding="utf-8")
        idx_dup = idx_text.replace('"schemaVersion": 1,', '"schemaVersion": 1,\n  "schemaVersion": 1,', 1)
        (dup_dir / "package_index.json").write_text(idx_dup, encoding="utf-8")
        v_dup = verify_signed_package(
            dup_dir, self.schema_dir, [key_v1_active], "archive_test", min_package_sequence=1
        )
        self.assertFalse(v_dup.is_valid)
        self.assertTrue(any("Doppelter JSON-Schlüssel" in e for e in v_dup.errors))

    # 33. Phase 08: Fortschreibung gegen letzten veröffentlichten Stand statt dauerhaft gegen gebündelte Assets
    def test_33_checker_diffs_against_last_published_baseline_not_bundled_assets(self) -> None:
        from rockharz_checker.signing import generate_ed25519_keypair, sign_and_publish_package

        priv, _ = generate_ed25519_keypair()

        # Step 1: Produce and publish v2 with Blind Guardian
        names = list(self.all_2027_names) + ["Blind Guardian"]
        days = {k: list(v) for k, v in self.days_2027.items()}
        days["Samstag, 10. Juli 2027"].append("Blind Guardian")
        fix_v2 = write_fixture_set(
            self.tmp_root / "fix_pub_v2",
            bands_html=build_bands_page_html(names, year=2027),
            posts=[self._make_daily_split_post(days)],
        )
        r1 = execute_check(
            baseline_dir=self.baseline_dir,
            schema_dir=self.schema_dir,
            output_dir=self.tmp_root / "out_pub_1",
            fixture_dir=fix_v2,
            now_iso="2027-04-05T10:17:00Z",
        )
        self.assertEqual(r1.exit_code, 0)
        self.assertIsNotNone(r1.candidate_dir)

        published_v2_dir = self.tmp_root / "published_state_v2"
        sign_and_publish_package(
            candidate_dir=r1.candidate_dir,
            output_published_dir=published_v2_dir,
            schema_dir=self.schema_dir,
            private_key_pem=priv,
            key_id="rhz-test-ed25519-v1",
            channel="archive_test",
            package_sequence=2,
            published_at="2027-04-05T12:00:00Z",
            previous_published_dir=self.baseline_dir,
            target_year=2027,
        )

        # Step 2: Re-run checker with bundled assets as fallback AND published_v2_dir as published_baseline_dir
        # Because published_v2 already includes Blind Guardian, checker MUST report NO_CHANGES!
        r2 = execute_check(
            baseline_dir=self.baseline_dir,
            published_baseline_dir=published_v2_dir,
            schema_dir=self.schema_dir,
            output_dir=self.tmp_root / "out_pub_2",
            fixture_dir=fix_v2,
            now_iso="2027-04-05T13:17:00Z",
        )
        self.assertEqual(r2.exit_code, 0)
        self.assertEqual(r2.status.last_result, "NO_CHANGES")
        self.assertEqual(r2.report_payload["changesCount"], 0)
        self.assertIsNone(r2.candidate_dir)

        # Step 3: Output overlapping published_baseline_dir MUST be rejected by path guard!
        r3 = execute_check(
            baseline_dir=self.baseline_dir,
            published_baseline_dir=published_v2_dir,
            schema_dir=self.schema_dir,
            output_dir=published_v2_dir / "reports",
            fixture_dir=fix_v2,
        )
        self.assertEqual(r3.exit_code, 1)
        self.assertEqual(r3.status.last_result, "ERROR_PATH_SAFETY")


if __name__ == "__main__":
    unittest.main()

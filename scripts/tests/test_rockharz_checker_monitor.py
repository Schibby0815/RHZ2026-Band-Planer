"""Phase 09F. All changed programs, editorial decisions and GitHub replies here are synthetic."""

import hashlib
import json
import sys
import tempfile
import unittest
from pathlib import Path
from unittest.mock import MagicMock, Mock, patch

HERE = Path(__file__).resolve().parent
ROOT = HERE.parents[1]
sys.path[:0] = [str(HERE), str(HERE.parent)]

from fixture_builder import baseline_2027_daily_split_from_assets, build_bands_page_html, write_fixture_set
from rockharz_checker.band_research import ResearchFetchError
from rockharz_checker.config import WP_RECENT_POSTS_URL, WP_SIGNINGS_PAGE_URL
from rockharz_checker.http_client import FetchError, FixtureFetcher, SafeHttpFetcher
from rockharz_checker.config import CheckerConfig
from rockharz_checker.models import SourceRef
from rockharz_checker.parsers import (ScheduleAttachments, StructureParseError, parse_daily_split_html,
                                      parse_german_date, parse_running_order_html, parse_signings_page_html)
from fixture_builder import execute_fixture_check as execute_check
from rockharz_checker.workflow_state import EMPTY, TITLE, IssueCheckpoint, public_state

BASE = ROOT / "app/src/main/assets"
SCHEMA = ROOT / "app/src/main/resources/schema"
HOST = "https://www.rockharz-festival.com"
SOURCE = SourceRef("fixture", "Lokaler Test", HOST + "/test")


def post(title, content):
    return {"id": 123, "title": {"rendered": title}, "slug": "fixture",
            "link": HOST + "/fixture", "content": {"rendered": content}}


class MonitorTests(unittest.TestCase):
    def setUp(self):
        tmp = tempfile.TemporaryDirectory()
        self.addCleanup(tmp.cleanup)
        self.root = Path(tmp.name)
        self.names, self.days = baseline_2027_daily_split_from_assets(BASE)
        self.news = []
        self.lineup = self.names[:]

    def run_check(self, *, pages=None, year=2027, **kwargs):
        fixture = write_fixture_set(self.root / "fixture", build_bands_page_html(self.lineup, year),
                                    posts=self.news, running_order_pages=pages)
        return execute_check(BASE, SCHEMA, self.root / "report", fixture_dir=fixture, **kwargs)

    def test_paged_news_reconnects_previous_checkpoint(self):
        state = self.root / "news-state.json"
        original = post("Testmeldung", "<p>Lokale Testdaten</p>")
        self.news = [original]
        self.assertEqual(self.run_check(state_file=state).exit_code, 0)
        later = [dict(original, id=i) for i in range(1000, 1040)]
        fixture = write_fixture_set(self.root / "paged", build_bands_page_html(self.names), later,
            url_overrides={WP_RECENT_POSTS_URL + "&page=2": {"file": "older.json"}})
        (fixture / "older.json").write_text(json.dumps([original]))
        r = execute_check(BASE, SCHEMA, self.root / "paged-run", state_file=state, fixture_dir=fixture)
        self.assertEqual(r.exit_code, 0, r.status.last_error)
        self.assertEqual(r.status.newest_news_id, 1000)
        self.assertTrue(any("page=2" in req["url"] for req in r.report_payload["sourceRequests"]))

    def test_optional_source_failure_is_not_no_changes(self):
        fixture = write_fixture_set(self.root / "partial", build_bands_page_html(self.names), [],
                                    url_overrides={WP_SIGNINGS_PAGE_URL: {"error": "lokaler Timeout"}})
        r = execute_check(BASE, SCHEMA, self.root / "partial-run", fixture_dir=fixture)
        self.assertNotEqual(r.exit_code, 0)
        self.assertIsNone(r.candidate_dir)
        self.assertTrue(any(req.get("error") for req in r.report_payload["sourceRequests"]))

    def test_clearly_labelled_band_announcement_before_lineup_update(self):
        self.news = [post("Neue Bands ROCKHARZ 2027", "<p>Neu bestätigt: Fixture Silberklee</p>")]
        r = self.run_check()
        self.assertEqual(r.exit_code, 0, r.status.last_error)
        self.assertEqual([c["bandName"] for c in r.report_payload["changes"]], ["Fixture Silberklee"])

    def test_old_graphics_are_excluded_and_thumbnail_is_not_a_second_task(self):
        self.news = [post("Running Order", '<a href="/rhz2026-schedule.pdf">Archiv</a>'
                         '<a href="/rhz2027-plan.jpg"><img src="/rhz2027-plan-150x150.jpg"></a>')]
        r = self.run_check()
        self.assertEqual([h["sourceUrl"] for h in r.report_payload["reviewHints"]
                          if h["code"] == "RUNNING_ORDER_MANUAL"], [HOST + "/rhz2027-plan.jpg"])

    def test_short_day_in_signings_and_order_uses_evidenced_edition(self):
        for parser, prefix in ((parse_running_order_html, "Rock Stage: "), (parse_signings_page_html, "")):
            for heading in ("Donnerstag, 08.07.", "Do., 8. Juli", "8. Juli"):
                with self.subTest(parser=parser.__name__, heading=heading):
                    fragment = ("<h3>Mittwoch, 07.07.2027</h3><p>16:00 - 16:30 " + prefix + "Angelus Apatrida</p>"
                                f"<h3>{heading}</h3><p>17:30 - 17:45 {prefix}Arch Enemy</p>")
                    year, events = parser(fragment, 2027, SOURCE)
                    self.assertEqual(year, 2027)
                    self.assertEqual([e.day_date for e in events], ["2027-07-07", "2027-07-08"])
                    self.assertEqual(events[1].start_time, "2027-07-08T17:30")

    def test_invalid_missing_or_contradictory_date_never_creates_candidate(self):
        for heading in ("Donnerstag, 32.07.2027", "Freitag, 08.07.2027", "Donnerstag", "Tag 2"):
            for kind in ("running", "signing"):
                with self.subTest(heading=heading, kind=kind):
                    start = "<h3>Mittwoch, 07.07.2027</h3><p>16:00 - 16:30 "
                    stage = "Dark Stage: " if kind == "running" else ""
                    fragment = start + stage + "Angelus Apatrida</p><h3>" + heading + "</h3><p>17:30 - 17:45 " + stage + "Arch Enemy</p>"
                    fixture = write_fixture_set(self.root / "invalid", build_bands_page_html(self.names), [],
                        **({"signings_html": fragment} if kind == "signing" else {"running_order_pages": [post("Running Order 2027", fragment)]}))
                    r = execute_check(BASE, SCHEMA, self.root / "invalid-out", fixture_dir=fixture)
                    self.assertNotEqual(r.exit_code, 0)
                    self.assertIsNone(r.candidate_dir)
                    self.assertFalse((self.root / "invalid-out/candidate_package").exists())

    def test_stage_and_edition_boundaries(self):
        with self.assertRaises(StructureParseError):
            parse_running_order_html("<h2>7. Juli 2027</h2><p>Dark Stage</p><h2>08.07.</h2><p>17:00 - 17:45 Arch Enemy</p>", 2027, SOURCE)
        with self.assertRaises(StructureParseError):
            parse_signings_page_html("<h2>8. Juli</h2><p>03:10 Arch Enemy</p>", 2027, SOURCE)
        with self.assertRaises(StructureParseError):
            parse_signings_page_html("<h2>31.12.2026</h2><h2>01.01.</h2><p>03:10 Arch Enemy</p>", 2027, SOURCE)
        _, slots = parse_signings_page_html("<h2>07.07.2026</h2><h2>08.07.</h2><p>03:10 Arch Enemy</p>"
            "<h2>Autogrammstunden 2027</h2><h2>Donnerstag, 8. Juli</h2><p>03:10 Arch Enemy</p>", 2027, SOURCE)
        self.assertEqual([(s.day_date, s.start_time) for s in slots], [("2027-07-08", "2027-07-09T03:10")])
        self.assertIsNone(parse_german_date("Mittwoch, 8. Juli", 2027))

    def test_daily_split_resets_on_date_without_weekday(self):
        bands, start, end = parse_daily_split_html("<h3>07.07.2027</h3><p>Angelus Apatrida</p>"
            "<h3>08.07.</h3><p>Arch Enemy</p>", 2027, SOURCE)
        self.assertEqual([b.day_date for b in bands], [start, end])
        self.assertEqual(end, "2027-07-08")
        with self.assertRaises(StructureParseError):
            parse_daily_split_html("<h3>Mittwoch, 07.07.2027</h3><h3>Freitag, 08.07.</h3>", 2027, SOURCE)

    def test_signing_pdf_and_current_image_beside_historical_text(self):
        for fragment, path in (
            ('<h3>Autogrammstunden 2027</h3><a href="/autogramme-2027.pdf">Programm</a>', "/autogramme-2027.pdf"),
            ('<h3>01.07.2026</h3><p>16:00 HEAVYSAURUS</p><img src="/rhz2027-autogramme.png">', "/rhz2027-autogramme.png"),
            ('<h3>Autogrammstunden 2026</h3><a href="/download.pdf">Autogrammstunden 2027</a>', "/download.pdf")):
            fixture = write_fixture_set(self.root / "signing-docs", build_bands_page_html(self.names), [], signings_html=fragment)
            r = execute_check(BASE, SCHEMA, self.root / "docs-run", fixture_dir=fixture)
            self.assertEqual(r.status.last_result, "MANUAL_SOURCE_REVIEW", r.status.last_error)
            self.assertIsNone(r.candidate_dir)
            self.assertIn(HOST + path, [h["sourceUrl"] for h in r.report_payload["reviewHints"] if h["code"] == "SIGNING_MANUAL"])

    def test_mixed_order_keeps_slots_and_only_relevant_attachment(self):
        schedule = ("<h3>Mittwoch, 7. Juli 2027</h3><p>16:00 - 16:30 Dark Stage: Angelus Apatrida</p>"
                    '<a href="/uploads/2026/programm.pdf">Vollständiger Spielplan 2027</a>'
                    '<img src="/logo-running-order.jpg"><a href="/programm-2026.pdf">Archiv</a>'
                    '<a href="/tickets.pdf">PDF</a>')
        self.news = [post("Running Order 2027", schedule)]
        state = self.root / "state.json"
        r = self.run_check(state_file=state)
        self.assertIsNotNone(r.candidate_dir, r.status.last_error)
        self.assertEqual([h["sourceUrl"] for h in r.report_payload["reviewHints"] if h["code"] == "RUNNING_ORDER_MANUAL"],
                         [HOST + "/uploads/2026/programm.pdf"])
        self.news = [post("Running Order 2027", schedule + "<p>Anderer Seitenfuß</p>")]
        repeat = self.run_check(state_file=state)
        self.assertEqual(repeat.report_payload["newObservationIds"], [])

    def test_rejection_allows_independent_research_and_controlled_retry(self):
        self.lineup += ["Fixture Kupferfalke", "Fixture Zinnwalze"]
        discovered = self.run_check()
        a, b = discovered.report_payload["changes"]
        decisions = self.root / "editorial.json"
        decisions.write_text(json.dumps({"schemaVersion": 1, "decisions": {a["changeId"]: "REJECTED"}}))
        fetcher = Mock()
        fetcher.fetch_json.side_effect = ResearchFetchError("Offline")
        fetcher.fetch_text.side_effect = ResearchFetchError("Offline")
        args = dict(editorial_file=decisions, research_new_bands=True, research_fetcher=fetcher,
                    research_dir=self.root / "research", state_file=self.root / "status.json")
        for day, hour, expected in ((13, 10, [b["bandId"]]), (13, 11, []), (14, 11, [b["bandId"]])):
            r = self.run_check(now_iso=f"2026-12-{day}T{hour}:00:00Z", **args)
            self.assertEqual(r.status.last_result, "EDITORIAL_REJECTION")
            self.assertIsNone(r.candidate_dir)
            self.assertEqual(r.report_payload["bandResearch"]["researchedBandIds"], expected)
            self.assertEqual(list(json.loads(r.research_store_path.read_bytes())["proposals"]), [b["bandId"]])

    def test_failed_image_retry_preserves_prior_identity_and_limits_attempts(self):
        from rockharz_checker.band_research import run_band_research_batch
        bid = "band_fixture_orion"
        folder = self.root / "prior"
        folder.mkdir()
        path = folder / "band_research_proposals.json"
        path.write_text(json.dumps({"proposals": {bid: {"bandId": bid, "status": "PENDING_REVIEW",
            "identityStatus": "UNIQUE", "imageResearch": {"status": "NETWORK_ERROR"},
            "proposedProfile": {"name": "Fixture Orion", "countryCode": "DE"},
            "review": {"status": "UNREVIEWED"}, "researchedAt": "2026-12-10T00:00:00Z"}}}))
        failed = {"bandId": bid, "identityStatus": "NETWORK_ERROR"}
        with patch("rockharz_checker.band_research.research_single_band", return_value=failed) as lookup:
            for day in (11, 12, 13, 16):
                run_band_research_batch(folder, explicit_bands=[("Fixture Orion", bid)], retry_incomplete=True,
                    fetcher=Mock(), now_iso=f"2026-12-{day}T12:00:00Z")
            self.assertEqual(lookup.call_count, 2)
        saved = json.loads(path.read_bytes())["proposals"][bid]
        self.assertEqual(saved["identityStatus"], "UNIQUE")
        self.assertEqual(saved["proposedProfile"]["countryCode"], "DE")
        self.assertEqual(saved["researchAttempts"], 3)

    def test_checkpoint_projection_excludes_text_urls_binary_and_personal_notes(self):
        private = "PRIVATE_FIXTURE"
        research = {"proposals": {"band_fixture": {"bandId": "band_fixture", "status": "PENDING_REVIEW",
                    "researchedAt": "2026-12-13T10:00:00Z", "review": {"note": private, "reviewedBy": private},
                    "proposedProfile": {"description": private, "countryCode": "DE", "spotifyUrl": private},
                    "imageResearch": {"candidates": [{"sourceUrl": "https://example.invalid/" + private,
                                                      "author": private, "bytes": private}]}}}}
        safe = public_state("research", research)
        self.assertNotIn(private, json.dumps(safe))
        self.assertEqual(safe, public_state("research", safe))
        self.assertEqual(safe["proposals"]["band_fixture"]["proposedProfile"], {"countryCode": "DE"})
        status = public_state("checker", {"lastResult": "ERROR_BASELINE_PRESERVED", "lastError": private,
                              "lastFailedCheck": {"reason": private, "requests": [private]}})
        self.assertNotIn(private, json.dumps(status))

    def test_head_revision_change_and_temporary_failure(self):
        self.news = [post("Running Order 2027", '<a href="/schedule.pdf">PDF</a>')]
        fixture = write_fixture_set(self.root / "head", build_bands_page_html(self.names), self.news)
        fetcher = FixtureFetcher(fixture, CheckerConfig())
        fetcher.attachment_revision = Mock(side_effect=["a"*64, "a"*64, FetchError("Timeout"), "b"*64])
        for expected in (1, 0, 0, 1):
            r = execute_check(BASE, SCHEMA, self.root / "head-out", fetcher=fetcher, state_file=self.root / "state.json")
            self.assertEqual(len(r.report_payload["newObservationIds"]), expected)
            self.assertIsNone(r.candidate_dir)
            self.assertEqual(r.status.last_result, "MANUAL_SOURCE_REVIEW")

    def test_head_uses_headers_without_reading_or_saving_binary(self):
        fetcher = SafeHttpFetcher(CheckerConfig())
        reply = MagicMock()
        reply.geturl.return_value = HOST + "/plan.pdf"
        reply.headers = {"ETag": '"r1"', "Content-Length": "999999999"}
        context = MagicMock()
        context.__enter__.return_value = reply
        with patch.object(fetcher, "_check_robots") as robots, patch.object(fetcher._opener, "open", return_value=context) as opener:
            first = fetcher.attachment_revision(HOST + "/plan.pdf")
            self.assertEqual(len(first), 64)
            self.assertEqual(opener.call_args.args[0].get_method(), "HEAD")
            robots.assert_called_once_with(HOST + "/plan.pdf")
            reply.headers = {"Content-Length": "12"}
            self.assertIsNone(fetcher.attachment_revision(HOST + "/plan.pdf"))
            reply.read.assert_not_called()

    def test_state_permission_errors_and_orphan_limit(self):
        from rockharz_checker.workflow_state import github, MAX_ISSUE_COMMENTS
        with patch("rockharz_checker.workflow_state.subprocess.run", return_value=Mock(returncode=1, stderr=b"HTTP 403")):
            with self.assertRaisesRegex(RuntimeError, "issues:write"):
                github("PATCH", "repos/example/test/issues/1", {})
        calls = []
        def request(method, route, payload=None):
            calls.append(method)
            return [] if "/comments?" in route else {"locked": True, "title": TITLE, "body": EMPTY,
                                                      "comments": MAX_ISSUE_COMMENTS}
        state = IssueCheckpoint("example/test", "1", request)
        local = self.root / "limit"
        state.restore(local)
        records = {f"hint_2027_{i:064x}": {"firstSeen": "2026-12-13T10:00:00Z", "year": 2027}
                   for i in range(150)}
        (local / "checker_status.json").write_text(json.dumps({"lastResult": "NO_CHANGES", "observations": records}))
        with self.assertRaisesRegex(ValueError, "Speichergrenze"):
            state.save(local)
        self.assertEqual(set(calls), {"GET"})

    def test_graphic_and_pdf_have_review_tasks_and_no_invented_times(self):
        self.news = [post("Running Order 2027", '<a href="/schedule.pdf">PDF</a><img src="/plan.png">')]
        r = self.run_check()
        self.assertEqual(r.status.last_result, "MANUAL_SOURCE_REVIEW")
        self.assertIsNone(r.candidate_dir)
        self.assertEqual({h["sourceUrl"] for h in r.report_payload["reviewHints"] if h["code"] == "RUNNING_ORDER_MANUAL"},
                         {HOST + "/schedule.pdf", HOST + "/plan.png"})

    def test_jsonld_and_table_represent_same_midnight_slot(self):
        graph = {"@type": "MusicEvent", "performer": {"name": "Fixture Nordlicht"},
                 "location": {"name": "Dark Stage"}, "startDate": "2027-07-08T00:10:00+02:00",
                 "endDate": "2027-07-08T01:00:00+02:00"}
        parsed = ScheduleAttachments(HOST)
        parsed.feed('<script type="application/ld+json">' + json.dumps(graph) + '</script>')
        _, table = parse_running_order_html("<h2>7. Juli 2027</h2><table><tr><td>00:10 - 01:00</td>"
            "<td>Dark Stage</td><td>Fixture Nordlicht</td></tr></table>", 2027, SOURCE)
        self.assertEqual(len(table), 1)
        self.assertEqual(parsed.schedule_slots(2027, SOURCE), table)
        self.assertEqual(table[0].day_date, "2027-07-07")

    def test_complete_order_then_ten_minute_shift_and_stage_change(self):
        rows = []
        for heading, names in self.days.items():
            rows.append(f"<h2>{heading}</h2>")
            for i, name in enumerate(names):
                hour = 8 + i // 2
                minute = "00" if i % 2 == 0 else "30"
                end = "20" if i % 2 == 0 else "50"
                rows.append(f"<p>{hour:02}:{minute} - {hour:02}:{end} Dark Stage: {name}</p>")
        official = "".join(rows)
        first = self.run_check(pages=[post("Running Order 2027", official)])
        self.assertEqual(first.exit_code, 0, first.status.last_error)
        year = json.loads((first.candidate_dir / "json/festival_2027.json").read_bytes())
        self.assertEqual(year["programStatus"], "FULL_RUNNING_ORDER")
        fixture = write_fixture_set(self.root / "shift", build_bands_page_html(self.names), [], running_order_pages=[
            post("Running Order 2027", official.replace("08:00 - 08:20 Dark Stage", "08:10 - 08:30 Rock Stage", 1))])
        updated = execute_check(first.candidate_dir, SCHEMA, self.root / "second", fixture_dir=fixture)
        self.assertEqual({c["type"] for c in updated.report_payload["changes"]}, {"TIME_SHIFT", "STAGE_SHIFT"})
        self.assertEqual(len({c["eventId"] for c in updated.report_payload["changes"]}), 1)

    def test_two_new_bands_research_resume_and_rejection(self):
        self.lineup += ["Fixture Kupferfalke", "Fixture Zinnwalze"]
        state = self.root / "state.json"
        research = self.root / "research"
        network = Mock()
        network.fetch_json.side_effect = ResearchFetchError("simulierter Rechercheausfall")
        network.fetch_text.side_effect = ResearchFetchError("simulierter Rechercheausfall")
        kwargs = dict(state_file=state, research_new_bands=True, research_dir=research, research_fetcher=network)
        r = self.run_check(**kwargs)
        self.assertEqual(r.exit_code, 0, r.status.last_error)
        self.assertEqual(len(r.report_payload["bandResearch"]["researchedBandIds"]), 2)
        checksums = r.report_payload["candidateChecksumsSha256"]
        self.assertTrue(any(p.endswith(".png") for p in checksums))
        for path, digest in checksums.items():
            if path.startswith("band_images/"):
                self.assertEqual(hashlib.sha256((BASE / path).read_bytes()).hexdigest(), digest)
        count = network.fetch_json.call_count
        repeat = self.run_check(**kwargs)
        self.assertEqual(repeat.report_payload["newObservationIds"], [])
        self.assertTrue(repeat.report_payload["candidateUnchanged"])
        self.assertEqual(len(repeat.report_payload["bandResearch"]["skippedExistingBandIds"]), 2)
        self.assertEqual(network.fetch_json.call_count, count)
        key = r.report_payload["changes"][0]["changeId"]
        editorial = self.root / "editorial.json"
        editorial.write_text(json.dumps({"schemaVersion": 1, "decisions": {key: "REJECTED"}}))
        rejected = self.run_check(editorial_file=editorial, **kwargs)
        self.assertIsNone(rejected.candidate_dir)
        self.assertEqual(rejected.report_payload["candidateBlockedBy"], [key])

    def test_failed_feed_then_fresh_runner_restores_last_good_state(self):
        a = self.root / "state.json"
        r = self.run_check(state_file=a, now_iso="2026-12-13T10:00:00Z")
        fixture = write_fixture_set(self.root / "unavailable", build_bands_page_html(self.names), [],
                                    url_overrides={WP_RECENT_POSTS_URL: {"error": "HTTP 503 (lokaler Test)"}})
        failed = execute_check(BASE, SCHEMA, self.root / "error", state_file=a, fixture_dir=fixture)
        self.assertEqual(failed.exit_code, 1)
        self.assertEqual(failed.status.last_successful_check_at, r.status.last_successful_check_at)
        self.assertTrue(any(req.get("error") for req in failed.report_payload["sourceRequests"]))
        fresh = self.root / "fresh"
        fresh.mkdir()
        (fresh / "state.json").write_bytes(a.read_bytes())
        recovered = self.run_check(state_file=fresh / "state.json")
        self.assertEqual(recovered.status.last_result, "NO_CHANGES")
        self.assertIn("503", str(recovered.status.last_failed_check))
        self.assertEqual(recovered.status.last_successful_snapshot["targetYear"], 2027)

    def test_new_year_preserves_prior_years_and_profiles(self):
        self.lineup = ["Fixture Zinnwalze"]
        r = self.run_check(year=2028)
        self.assertEqual(r.exit_code, 0, r.status.last_error)
        self.assertTrue((r.candidate_dir / "json/festival_2028.json").is_file())
        for old in (BASE / "json").glob("*.json"):
            self.assertEqual(old.read_bytes(), (r.candidate_dir / "json" / old.name).read_bytes())
        old_bands = json.loads((BASE / "bands.json").read_bytes())
        updated = {b["bandId"]: b for b in json.loads((r.candidate_dir / "bands.json").read_bytes())}
        self.assertTrue(all(b == updated[b["bandId"]] for b in old_bands))

    def test_future_dates_without_lineup_do_not_fabricate_events(self):
        self.news = [post("ROCKHARZ 2028", "<p>Das ROCKHARZ findet vom 05. bis 08. Juli 2028 statt.</p>")]
        r = self.run_check()
        self.assertIsNone(r.candidate_dir)
        hints = [h for h in r.report_payload["reviewHints"] if h["code"] == "FUTURE_FESTIVAL_DATES"]
        self.assertEqual(hints[0]["details"]["startDate"], "2028-07-05")

    def test_explicit_rename_retains_id(self):
        self.lineup[self.lineup.index("Arch Enemy")] = "Fixture Umbra"
        self.news = [post("Namensänderung ROCKHARZ 2027", "<p>Arch Enemy heißt jetzt Fixture Umbra.</p>")]
        r = self.run_check()
        self.assertEqual(r.exit_code, 0)
        self.assertFalse(any(c["type"] == "NEW_BAND" for c in r.report_payload["changes"]))
        self.assertTrue(any(h["code"] == "BAND_NAME_CHANGE" for h in r.report_payload["reviewHints"]))

    def test_conflicting_order_sources_block_candidate(self):
        a = "<h3>7. Juli 2027</h3><p>15:00 - 16:00 Rock Stage: Arch Enemy</p>"
        self.news = [post("Running Order 2027", a)]
        r = self.run_check(pages=[post("Running Order 2027", a.replace("15:00", "15:10"))])
        self.assertEqual(r.exit_code, 1)
        self.assertIsNone(r.candidate_dir)

    def test_checkpoint_roundtrip_interrupted_write_corrupt_block_and_race(self):
        body = {"title": TITLE, "locked": True, "body": EMPTY, "comments": 0}
        comments = {}
        def request(method, route, payload=None):
            if method == "PATCH":
                body.update(payload)
            if method == "POST":
                cid = len(comments) + 1
                body["comments"] = cid
                comments[cid] = {**payload, "id": cid, "user": {"login": "github-actions[bot]"},
                                 "issue_url": "https://api.github.com/repos/example/test/issues/1"}
                return {"id": cid}
            if "/comments?" in route:
                return list(comments.values())
            if "/comments/" in route:
                return comments[int(route.rsplit("/", 1)[1])]
            return body.copy()
        remote = IssueCheckpoint("example/test", "1", request)
        first = self.root / "runner1"
        remote.restore(first)
        (first / "checker_status.json").write_text('{"lastResult":"NO_CHANGES"}')
        store = {"proposals": {f"band_fixture_{i}": {"bandId": f"band_fixture_{i}",
                 "status": "PENDING_REVIEW", "researchedAt": "2026-12-13T10:00:00Z",
                 "identityStatus": "UNIQUE"} for i in range(500)}}
        (first / "band_research_proposals.json").write_text(json.dumps(store))
        def interrupt_patch(method, route, payload=None):
            if method == "PATCH":
                raise RuntimeError("Simulierter Schreibabbruch")
            return request(method, route, payload)
        remote.request = interrupt_patch
        with self.assertRaises(RuntimeError):
            remote.save(first)
        self.assertEqual(body["body"], EMPTY)
        orphan_count = len(comments)
        self.assertGreater(orphan_count, 0)
        remote.request = request
        remote.save(first)
        self.assertEqual(len(comments), orphan_count)
        second = self.root / "runner2"
        remote.restore(second)
        self.assertEqual(json.loads((second / "band_research_proposals.json").read_bytes()), public_state("research", store))
        marker = body["body"]
        remote.save(second)
        self.assertEqual(body["body"], marker)
        with self.assertRaises(ValueError):
            remote.save(first)
        (second / "band_research_proposals.json").unlink()
        with self.assertRaises(ValueError):
            remote.save(second)
        self.assertEqual(body["body"], marker)
        comments[1]["body"] = "broken"
        with self.assertRaises(ValueError):
            remote.restore(self.root / "runner3")
        self.assertFalse((self.root / "runner3").exists())

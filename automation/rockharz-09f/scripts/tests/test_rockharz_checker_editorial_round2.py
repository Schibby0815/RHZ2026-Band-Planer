"""Round two: independent 122-case replay, actual workflow CLI and bounded article rotation.

Every simulated event is confined to TemporaryDirectory. GitHub is replaced in the child
interpreter before workflow_state starts; no token, network or real gh command is used.
"""
import json
import os
import subprocess
import sys
import tempfile
import time
import unittest
from copy import deepcopy
from datetime import datetime, timedelta, timezone
from pathlib import Path
from unittest.mock import Mock
from urllib.parse import parse_qs, urlsplit

HERE = Path(__file__).resolve().parent
ROOT = HERE.parents[1]
sys.path[:0] = [str(HERE), str(HERE.parent)]
from editorial_round2_cases import run_scenarios
from fixture_builder import baseline_2027_daily_split_from_assets, build_bands_page_html, build_daily_split_html, write_fixture_set
from rockharz_checker.band_research import ResearchFetchError
from rockharz_checker.editorial import validate_article_register
from rockharz_checker.http_client import FetchResponse, FixtureFetcher
from rockharz_checker.identity import BandIdentityResolver
from rockharz_checker.news import complete_artist_names, parse_announcement
from rockharz_checker.parsers import parse_cancellation_and_replacement_posts
from rockharz_checker.runner import execute_check
from rockharz_checker.workflow_state import HEADER, TITLE, IssueCheckpoint, digest, encode, public_state

BASE = ROOT / "app/src/main/assets"
SCHEMA = ROOT / "app/src/main/resources/schema"
FIXTURE = json.loads((HERE / "fixtures/editorial_round2_2027.json").read_bytes())
CASE_RESULTS = []
ALPHA, BETA = "Morgenfalter Testkapelle", "Zinnklang Testgruppe"

def news(body, title="Bandwelle ROCKHARZ 2027", i=501):
    return dict(id=i, slug="meldung-2027", link="https://www.rockharz-festival.com/meldung-" + str(i),
                title={"rendered": title}, content={"rendered": body})

def load(path):
    return json.loads(path.read_bytes())

def put(path, data):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(data, ensure_ascii=False), encoding="utf-8")

MOCK_GH = r'''
import json, os, subprocess
from pathlib import Path
p = Path(os.environ["OFFLINE_ISSUE"])
def offline(argv, **kwargs):
    if argv[:3] != ["gh", "api", "--method"]:
        raise AssertionError("Only the simulated gh API is allowed")
    method, route = argv[3:5]
    prefix = "repos/offline/festival/issues/1"
    doc = json.loads(p.read_bytes())
    doc["calls"].append([method, route])
    payload = json.loads(kwargs.get("input") or b"{}")
    if method == "GET" and route == prefix:
        result = doc["issue"]
    elif method == "GET" and route.startswith(prefix + "/comments?"):
        result = doc["comments"]
    elif method == "GET" and "/issues/comments/" in route:
        result = doc["comments"][int(route.split("/")[-1]) - 1]
    elif method == "PATCH" and route == prefix:
        doc["issue"]["body"] = payload["body"]
        result = doc["issue"]
    elif method == "POST" and route == prefix + "/comments":
        result = {"id": len(doc["comments"]) + 1, "body": payload["body"],
                  "user": {"login": "github-actions[bot]"}, "issue_url": "https://api.github.com/" + prefix}
        doc["comments"].append(result)
        doc["issue"]["comments"] = len(doc["comments"])
    else:
        raise AssertionError("Unexpected offline API route: " + route)
    p.write_text(json.dumps(doc), encoding="utf-8")
    return subprocess.CompletedProcess(argv, 0, stdout=json.dumps(result).encode(), stderr=b"")
subprocess.run = offline
'''

class RoundTwoTests(unittest.TestCase):
    def setUp(self):
        tmp = tempfile.TemporaryDirectory()
        self.addCleanup(tmp.cleanup)
        self.root = Path(tmp.name)
        self.names, self.days = baseline_2027_daily_split_from_assets(BASE)
        self.bands = load(BASE / "bands.json")
        self.registry = load(BASE / "id_registry.json")["bands"]
        self.resolver = BandIdentityResolver(self.bands, self.registry)
        self.serial = 0
        self.server = {}
        self.requests = []

    def check(self, posts, dec=None, lineup=None, corrupt=None, research=False):
        self.serial += 1
        # A stable recent-feed anchor isolates article rotation from the separate feed-gap guard.
        posts = list(posts)
        if not any(p["id"] == 897 for p in posts):
            posts.insert(0, self.marker())
        self.server.update({p["id"]: p for p in posts})
        folder = self.root / str(self.serial)
        fixture = write_fixture_set(folder / "fixtures", build_bands_page_html(self.names if lineup is None else lineup), posts=list(posts))
        regular = FixtureFetcher(fixture)
        requests = []
        server = self.server
        class Sources:
            def fetch_json(inner, url):
                ids = parse_qs(urlsplit(url).query).get("include")
                if ids:
                    selected = [int(i) for i in ids[0].split(",")]
                    requests.append(selected)
                    rows = [server[i] for i in selected if i in server]
                    if corrupt:
                        rows = corrupt(rows)
                    return FetchResponse(url, url, 200, "application/json", json.dumps(rows)), rows
                return regular.fetch_json(url)
        ef = folder / "editorial.json"
        put(ef, dict(schemaVersion=1, decisions=dec or {}))
        mock = Mock()
        mock.fetch_json.side_effect = ResearchFetchError("Offline test fixture")
        mock.fetch_text.side_effect = ResearchFetchError("Offline test fixture")
        stamp = (datetime(2026, 12, 13, tzinfo=timezone.utc) + timedelta(minutes=self.serial)).isoformat()
        start = time.perf_counter()
        result = execute_check(BASE, SCHEMA, folder / "out", fetcher=Sources(),
                               state_file=self.root / "state.json", editorial_file=ef, now_iso=stamp,
                               research_new_bands=research, research_fetcher=mock, research_dir=self.root / "research")
        self.requests.append(requests)
        p = result.report_payload
        CASE_RESULTS.append(dict(test=self.id(), case=self.serial, seconds=time.perf_counter() - start,
            result=result.status.last_result, exit=result.exit_code, error=result.status.last_error,
            changes=p.get("changes", []), new=p.get("newObservationIds"), open=p.get("openReviewIds"),
            blocked=p.get("candidateBlockedBy"), batchRequests=requests,
            candidateDigest=result.status.last_successful_snapshot.get("candidateDigest")))
        # Simulate the public checkpoint and a fresh runner between all checks.
        if result.exit_code == 0:
            put(self.root / "state.json", public_state("checker", result.status.to_dict()))
        return result

    def marker(self):
        return news("<p>Bericht über den Aufbau.</p>", "Helfer", 897)

    def cli(self, operation, directory):
        hooks = self.root / "hooks"
        hooks.mkdir(exist_ok=True)
        (hooks / "sitecustomize.py").write_text(MOCK_GH, encoding="utf-8")
        env = {k: v for k, v in os.environ.items() if k in ("SYSTEMROOT", "SystemRoot", "WINDIR", "TEMP", "TMP", "PATH")}
        env.update(PYTHONPATH=str(hooks), OFFLINE_ISSUE=str(self.root / "issue.json"),
                   GITHUB_REPOSITORY="offline/festival", STATE_ISSUE="1", PYTHONIOENCODING="utf-8")
        start = time.perf_counter()
        run = subprocess.run([sys.executable, "-B", str(ROOT / "scripts/rockharz_checker/workflow_state.py"),
                              operation, str(directory)], capture_output=True, timeout=20, env=env)
        CASE_RESULTS.append(dict(test=self.id(), case="direct-" + operation, seconds=time.perf_counter() - start,
                                 exit=run.returncode, stderr=run.stderr.decode("utf-8", "replace")))
        return run

    def offline_issue(self):
        put(self.root / "issue.json", {"issue": dict(title=TITLE, locked=True, comments=0,
            body=FIXTURE["initialIssueBody"]), "comments": [], "calls": []})

    def test_independent_122_scenarios_with_corrected_expectations(self):
        result = run_scenarios(ROOT, self.root)
        actual = result["scenarios"]
        expected = FIXTURE["expected"]
        self.assertEqual(len(actual), 122)
        self.assertEqual(set(actual), set(expected))
        for name, fields in expected.items():
            for field, value in fields.items():
                with self.subTest(case=name, field=field):
                    observed = actual[name][field]
                    if field == "changes":
                        observed = [list(row) for row in observed]
                    if field == "hints":
                        observed = sorted(observed)
                    self.assertEqual(observed, value)
        self.assertTrue(result["baselineUnchanged"])
        self.assertNotIn("error", result["workflowEntrypoint"], result["workflowEntrypoint"])
        for name in ("restoreOriginal", "save", "restoredUnchanged"):
            self.assertTrue(result["workflowEntrypoint"][name])
        CASE_RESULTS.append(dict(test=self.id(), case="122-summary", **{k: v for k, v in result.items() if k != "scenarios"}))

    def test_direct_workflow_script_restore_extended_save_restore_repeat(self):
        self.offline_issue()
        a, b = self.root / "a", self.root / "b"
        self.assertEqual(self.cli("restore", a).returncode, 0)
        old = load(a / "checker_status.json")
        self.assertEqual(len(old["observations"]), 3)
        first = self.check([news("<p>Line-up Accept.</p>")])
        key = first.report_payload["openReviewIds"][0]
        approved = self.check([news("<p>Line-up Accept.</p>")], {key: "APPROVED"})
        extended = public_state("checker", approved.status.to_dict())
        extended["observations"].update(old["observations"])
        self.assertTrue(extended["lastSuccessfulSnapshot"]["newsArticles"])
        self.assertTrue(extended["observations"][key]["decisionHistory"])
        put(a / "checker_status.json", extended)
        self.assertEqual(self.cli("save", a).returncode, 0)
        saved = load(self.root / "issue.json")
        self.assertEqual(self.cli("restore", b).returncode, 0)
        self.assertEqual(load(b / "checker_status.json"), extended)
        self.assertEqual(self.cli("save", b).returncode, 0)
        repeated = load(self.root / "issue.json")
        self.assertEqual(repeated["issue"], saved["issue"])
        self.assertEqual(repeated["comments"], [])
        self.assertEqual([x for x in repeated["calls"][len(saved["calls"]):] if x[0] != "GET"], [])
        self.assertEqual(public_state("checker", extended), extended)  # module import, same format

    def test_direct_script_bad_article_register_never_writes(self):
        self.offline_issue()
        target = self.root / "a"
        self.assertEqual(self.cli("restore", target).returncode, 0)
        original = load(target / "checker_status.json")
        for record in ({}, {"year": 2027, "revision": "a" * 64, "sourceFingerprint": "b" * 64, "usage": "UNKNOWN"},
                       {"year": 2027, "revision": "x", "sourceFingerprint": "b" * 64}):
            value = deepcopy(original)
            value["lastSuccessfulSnapshot"]["newsArticles"] = {"501": record}
            put(target / "checker_status.json", value)
            before = load(self.root / "issue.json")
            run = self.cli("save", target)
            self.assertNotEqual(run.returncode, 0)
            after = load(self.root / "issue.json")
            self.assertEqual(after["issue"], before["issue"])
            self.assertEqual(after["comments"], before["comments"])

    def test_direct_script_corrupt_restore_is_atomic(self):
        self.offline_issue()
        doc = load(self.root / "issue.json")
        bodies = [HEADER + "0" * 64 + "\n{}",
                  HEADER + digest(encode({})) + "\n" + encode({}).decode()]
        for n, body in enumerate(bodies):
            doc["issue"]["body"] = body
            put(self.root / "issue.json", doc)
            path = self.root / f"bad{n}"
            self.assertNotEqual(self.cli("restore", path).returncode, 0)
            self.assertFalse(path.exists())
            self.assertEqual(load(self.root / "issue.json")["issue"]["body"], body)

    def test_direct_script_incomplete_local_state_preserves_remote(self):
        self.offline_issue()
        target = self.root / "a"
        self.assertEqual(self.cli("restore", target).returncode, 0)
        before = load(self.root / "issue.json")
        (target / "checker_status.json").unlink()
        self.assertNotEqual(self.cli("save", target).returncode, 0)
        self.assertEqual(load(self.root / "issue.json")["issue"], before["issue"])

    def test_three_complete_rotations_preserve_facts_candidate_and_first_seen(self):
        reviews = [news("<p>Line-up Accept.</p>", i=i) for i in range(100, 145)]
        facts = [news(f"<p>Neu bestätigt: {name}</p>", i=i) for i, name in ((501, ALPHA), (502, BETA))]
        first = self.check([self.marker()] + reviews + facts)
        self.assertEqual(first.exit_code, 0, first.status.last_error)
        expected = first.report_payload["changes"]
        digest_before = first.status.last_successful_snapshot["candidateDigest"]
        seen = {k: v["firstSeen"] for k, v in first.status.observations.items()}
        visited = set()
        for _ in range(9):
            result = self.check([self.marker()])
            self.assertEqual(result.exit_code, 0, result.status.last_error)
            self.assertEqual(result.report_payload["changes"], expected)
            self.assertEqual(result.report_payload["newObservationIds"], [])
            self.assertEqual(result.status.last_successful_snapshot["candidateDigest"], digest_before)
            self.assertEqual({k: v["firstSeen"] for k, v in result.status.observations.items()}, seen)
            requested = set(sum(self.requests[-1], []))
            self.assertTrue({501, 502} <= requested)
            self.assertLessEqual(len(self.requests[-1]), 2)
            self.assertTrue(all(len(batch) <= 20 for batch in self.requests[-1]))
            visited.update(requested)
        self.assertEqual(visited, set(range(100, 145)) | {501, 502})

    def test_rejection_stays_blocked_while_independent_research_continues(self):
        posts = [news("<p>Line-up Accept.</p>", i=i) for i in range(100, 121)]
        first = self.check(posts + [news(f"<p>Neu bestätigt: {ALPHA}</p>")])
        key = first.report_payload["changes"][0]["changeId"]
        decisions = {key: "REJECTED"}
        for n in range(5):
            result = self.check([self.marker()], decisions, lineup=self.names + [BETA], research=True)
            self.assertEqual(result.status.last_result, "EDITORIAL_REJECTION")
            self.assertIsNone(result.candidate_dir)
            self.assertEqual(result.report_payload["candidateBlockedBy"], [key])
            self.assertEqual({c["bandName"] for c in result.report_payload["changes"]}, {ALPHA, BETA})
            self.assertEqual(result.status.observations[key]["decision"], "REJECTED")
            self.assertEqual(len(result.status.observations[key]["decisionHistory"]), 1)
            if n == 0:
                self.assertEqual(result.report_payload["bandResearch"]["researchedBandIds"], ["band_zinnklang_testgruppe"])

    def test_actual_retraction_releases_obsolete_change_without_erasing_rejection(self):
        first = self.check([news(f"<p>Neu bestätigt: {ALPHA}</p>")])
        key = first.report_payload["changes"][0]["changeId"]
        decisions = {key: "REJECTED"}
        blocked = self.check([self.marker()], decisions)
        self.assertEqual(blocked.status.last_result, "EDITORIAL_REJECTION")
        self.server[501] = news("<p>Die vorige Ankündigung wurde zurückgenommen; keine neue Band bestätigt.</p>")
        current = self.check([self.marker()], decisions, lineup=self.names + [BETA])
        self.assertEqual(current.status.last_result, "CHANGES_DETECTED_CANDIDATE_VALID")
        self.assertEqual([c["bandName"] for c in current.report_payload["changes"]], [BETA])
        self.assertFalse(current.status.observations[key]["present"])
        self.assertEqual(current.status.observations[key]["decision"], "REJECTED")
        self.assertTrue(current.report_payload["openReviewIds"])

    def test_missing_required_article_preserves_checkpoint_then_recovers(self):
        first = self.check([news(f"<p>Neu bestätigt: {ALPHA}</p>")])
        key = first.report_payload["changes"][0]["changeId"]
        blocked = self.check([self.marker()], {key: "REJECTED"})
        failed = self.check([self.marker()], {key: "REJECTED"}, corrupt=lambda rows: [])
        self.assertEqual(failed.exit_code, 1)
        self.assertIsNone(failed.candidate_dir)
        self.assertEqual(failed.status.last_successful_snapshot, public_state("checker", blocked.status.to_dict())["lastSuccessfulSnapshot"])
        self.assertEqual(failed.status.observations, public_state("checker", blocked.status.to_dict())["observations"])
        recovered = self.check([self.marker()], {key: "REJECTED"})
        self.assertEqual(recovered.status.last_result, "EDITORIAL_REJECTION")
        self.assertEqual(recovered.report_payload["newObservationIds"], [])

    def test_duplicate_required_article_is_rejected(self):
        first = self.check([news(f"<p>Neu bestätigt: {ALPHA}</p>")])
        failed = self.check([self.marker()], corrupt=lambda rows: rows + rows)
        self.assertEqual(failed.exit_code, 1)
        self.assertEqual(failed.status.last_successful_snapshot, public_state("checker", first.status.to_dict())["lastSuccessfulSnapshot"])

    def test_legacy_usage_is_conservatively_refetched_and_upgraded(self):
        posts = [news("<p>Line-up Accept.</p>", i=i) for i in range(100, 121)]
        first = self.check(posts)
        state = public_state("checker", first.status.to_dict())
        for record in state["lastSuccessfulSnapshot"]["newsArticles"].values():
            record.pop("usage")
        put(self.root / "state.json", state)
        result = self.check([self.marker()])
        self.assertEqual(result.exit_code, 0)
        self.assertEqual(set(sum(self.requests[-1], [])), set(range(100, 121)))
        self.assertEqual({r["usage"] for r in result.status.last_successful_snapshot["newsArticles"].values()}, {"REVIEW"})

    def test_required_program_source_outside_recent_feed_preserves_daily_split(self):
        daily = news(build_daily_split_html(self.days), "Tagesaufteilung ROCKHARZ 2027", 50)
        first = self.check([daily])
        self.assertEqual(first.exit_code, 0, first.status.last_error)
        self.assertEqual(first.status.last_successful_snapshot["newsArticles"]["50"]["usage"], "PROGRAM")
        again = self.check([self.marker()])
        self.assertEqual(again.exit_code, 0, again.status.last_error)
        self.assertEqual(again.report_payload["changes"], first.report_payload["changes"])
        self.assertIn(50, sum(self.requests[-1], []))

    def test_maximum_article_register_is_bounded_and_contains_no_article_text(self):
        records = {str(i): dict(year=2027, revision="a"*64, sourceFingerprint="b"*64, usage="FACTS")
                   for i in range(1, 201)}
        validate_article_register(records, 0)
        for modification in ({"201": records["1"]}, {"1": {**records["1"], "body": "PRIVATE"}},
                             {"1": {**records["1"], "usage": "PUBLISHED"}}):
            with self.assertRaises(ValueError):
                validate_article_register({**records, **modification}, 0)

    def test_replacement_complete_names_aliases_and_whole_word_prepositions(self):
        for value, expected in (("Amon Amarth", "band_amon_amarth"), ("Igel vs. Shark", "band_igel_vs_shark"),
                                ("IGELS VS. SHARK", "band_igel_vs_shark"), ("Håndgemeng", "band_h_ndgemeng")):
            for suffix in ("", ".", " am Donnerstag", " auf dem ROCKHARZ 2027"):
                with self.subTest(value=value, suffix=suffix):
                    names, unclear = complete_artist_names(value + suffix, self.resolver)
                    self.assertFalse(unclear)
                    self.assertEqual(len(names), 1)
                    self.assertEqual(self.resolver.resolve(names[0]).band_id, expected)

    def test_replacement_multiple_known_artists_preserves_only_independent_cancellation(self):
        for separator in (", ", " und ", " | ", " & ", " / ", " + "):
            with self.subTest(separator=separator):
                post = news("<p>Absage: Arch Enemy</p><p>Ersatzband: Accept" + separator + "Jinjer</p>")
                proofs, hints = parse_cancellation_and_replacement_posts([post], 2027, "2026-12-13T00:00:00Z", self.resolver)
                self.assertEqual([(p.cancelled_raw_name, p.replacement_raw_name) for p in proofs], [("Arch Enemy", None)])
                self.assertIn("AMBIGUOUS_REPLACEMENT_PAIRING", [h.code for h in hints])

    def test_replacement_equal_length_lists_do_not_prove_pairing(self):
        post = news("<p>Absage: Arch Enemy und Accept</p><p>Ersatzband: Jinjer und Amon Amarth</p>")
        proofs, hints = parse_cancellation_and_replacement_posts([post], 2027, "2026-12-13T00:00:00Z", self.resolver)
        self.assertEqual({(p.cancelled_raw_name, p.replacement_raw_name) for p in proofs},
                         {("Arch Enemy", None), ("Accept", None)})
        self.assertIn("AMBIGUOUS_REPLACEMENT_PAIRING", [h.code for h in hints])

    def test_complete_composite_names_are_never_split(self):
        for value in ("X | Y", "Amon am Montag", "Morgen, Abend und Nacht", "AC/DC", "Stern & Sonne"):
            resolver = BandIdentityResolver(self.bands + [dict(bandId="band_fixture", name=value)], self.registry)
            self.assertEqual(complete_artist_names(value, resolver), ([value], False))

    def test_title_extra_artist_cannot_hide_behind_recognized_body(self):
        for suffix in ("Accept und Jinjer", "Accept | Jinjer", "Accept und " + ALPHA):
            result = parse_announcement(news("<p>Neu bestätigt: Accept</p>", "Neue Bands 2027 – " + suffix),
                                        2027, "2026-12-13T00:00:00Z", self.resolver)
            self.assertIn("BAND_NEWS_REVIEW", [h.code for h in result.hints])

    def test_two_hundred_required_articles_use_ten_bounded_requests(self):
        posts = [news("<p>Neu bestätigt: Accept</p>", i=i) for i in range(1000, 1200)]
        first = self.check(posts)
        self.assertEqual(first.exit_code, 0, first.status.last_error)
        again = self.check([self.marker()])
        self.assertEqual(again.exit_code, 0, again.status.last_error)
        self.assertEqual(len(self.requests[-1]), 10)
        self.assertEqual([len(batch) for batch in self.requests[-1]], [20] * 10)
        self.assertEqual(set(sum(self.requests[-1], [])), set(range(1000, 1200)))
        self.assertEqual(again.report_payload["newObservationIds"], [])
        self.assertEqual(again.report_payload["changes"], [])
        too_many = self.check([news("<p>Neu bestätigt: Accept</p>", i=1200)])
        self.assertEqual(too_many.exit_code, 1)
        self.assertEqual(len(too_many.status.last_successful_snapshot["newsArticles"]), 200)

    def test_corrupt_decision_is_not_silently_removed_during_save(self):
        self.offline_issue()
        target = self.root / "a"
        self.assertEqual(self.cli("restore", target).returncode, 0)
        original = load(target / "checker_status.json")
        key = next(iter(original["observations"]))
        for invalid in ("APPROVE", None, [], {}, True):
            with self.subTest(value=invalid):
                changed = deepcopy(original)
                changed["observations"][key]["decision"] = invalid
                put(target / "checker_status.json", changed)
                before = load(self.root / "issue.json")["issue"]
                self.assertNotEqual(self.cli("save", target).returncode, 0)
                self.assertEqual(load(self.root / "issue.json")["issue"], before)

    def test_corrupt_decision_history_cannot_be_saved(self):
        self.offline_issue()
        target = self.root / "a"
        self.assertEqual(self.cli("restore", target).returncode, 0)
        value = load(target / "checker_status.json")
        key = next(iter(value["observations"]))
        value["observations"][key]["decisionHistory"] = [{"from": "PENDING", "to": "APPROVED"}]
        put(target / "checker_status.json", value)
        before = load(self.root / "issue.json")["issue"]
        self.assertNotEqual(self.cli("save", target).returncode, 0)
        self.assertEqual(load(self.root / "issue.json")["issue"], before)

    def test_direct_script_concurrent_state_change_is_not_overwritten(self):
        self.offline_issue()
        target = self.root / "a"
        self.assertEqual(self.cli("restore", target).returncode, 0)
        doc = load(self.root / "issue.json")
        checksum, raw = doc["issue"]["body"][len(HEADER):].split("\n", 1)
        changed = json.dumps(json.loads(raw), indent=1)
        doc["issue"]["body"] = HEADER + digest(changed.encode()) + "\n" + changed
        put(self.root / "issue.json", doc)
        self.assertNotEqual(self.cli("save", target).returncode, 0)
        self.assertEqual(load(self.root / "issue.json")["issue"], doc["issue"])

    def test_replacement_sentence_tail_cannot_hide_second_artist(self):
        for value in ("Accept. Jinjer", "Accept am Donnerstag und Jinjer",
                      "Accept (mit Jinjer)", "Accept in Jinjer"):
            with self.subTest(value=value):
                names, unclear = complete_artist_names(value, self.resolver)
                self.assertTrue(unclear)
                self.assertEqual(names, [])

    def test_prose_replacement_list_keeps_cancellation_without_false_pairing(self):
        for value in ("Accept, Jinjer", "Accept und Jinjer", "Accept | Jinjer"):
            p = news("<p>Arch Enemy müssen ihren Auftritt auf dem ROCKHARZ 2027 absagen.</p>"
                     "<p>Als Ersatz freuen wir uns, " + value + " für das ROCKHARZ 2027 ankündigen zu dürfen!</p>")
            proofs, hints = parse_cancellation_and_replacement_posts([p], 2027, "2026-12-13T00:00:00Z", self.resolver)
            self.assertEqual([(v.cancelled_raw_name, v.replacement_raw_name) for v in proofs], [("Arch Enemy", None)])
            self.assertIn("AMBIGUOUS_REPLACEMENT_PAIRING", [h.code for h in hints])

    def test_unchanged_real_catalog_and_identities(self):
        result = self.check(FIXTURE["posts"])
        self.assertEqual(result.exit_code, 0, result.status.last_error)
        self.assertEqual(result.report_payload["knownBandCount"], 50)
        self.assertEqual(result.report_payload["observedBandCount"], 50)
        self.assertEqual(result.report_payload["changes"], [])
        self.assertEqual(len(result.report_payload["openReviewIds"]), 3)
        for name in self.names:
            with self.subTest(name=name):
                self.assertIsNotNone(self.resolver.resolve(name))
        self.assertEqual(load(BASE / "bands.json"), self.bands)
        self.assertEqual(load(BASE / "id_registry.json")["bands"], self.registry)

    def test_direct_script_cannot_erase_previous_observation_ids(self):
        self.offline_issue()
        target = self.root / "a"
        self.assertEqual(self.cli("restore", target).returncode, 0)
        value = load(target / "checker_status.json")
        value["observations"].pop(next(iter(value["observations"])))
        put(target / "checker_status.json", value)
        before = load(self.root / "issue.json")["issue"]
        self.assertNotEqual(self.cli("save", target).returncode, 0)
        self.assertEqual(load(self.root / "issue.json")["issue"], before)

    def test_direct_script_cannot_erase_approved_history(self):
        self.offline_issue()
        a, b = self.root / "a", self.root / "b"
        self.assertEqual(self.cli("restore", a).returncode, 0)
        value = load(a / "checker_status.json")
        key = next(iter(value["observations"]))
        row = value["observations"][key]
        row.update(decision="APPROVED", decisionHistory=[
            dict(**{"from": "PENDING", "to": "APPROVED", "at": "2026-12-13T20:00:00Z"})])
        put(a / "checker_status.json", value)
        self.assertEqual(self.cli("save", a).returncode, 0)
        self.assertEqual(self.cli("restore", b).returncode, 0)
        saved = deepcopy(value)
        before = load(self.root / "issue.json")["issue"]
        for mode in ("remove-history", "rewrite-history", "reset-decision", "rewrite-first-seen"):
            changed = deepcopy(saved)
            row = changed["observations"][key]
            if mode == "remove-history":
                row.pop("decisionHistory")
            elif mode == "rewrite-history":
                row["decisionHistory"][0]["to"] = "REJECTED"
            elif mode == "reset-decision":
                row["decision"] = "PENDING"
            else:
                row["firstSeen"] = "2026-12-13T21:00:00Z"
            put(b / "checker_status.json", changed)
            with self.subTest(mode=mode):
                self.assertNotEqual(self.cli("save", b).returncode, 0)
                self.assertEqual(load(self.root / "issue.json")["issue"], before)

    def test_pipe_is_list_only_when_all_names_are_unambiguous(self):
        for value, count, manual in (("Accept | Jinjer", 2, False), ("Accept | " + ALPHA, 1, True)):
            result = parse_announcement(news("<p>Neu bestätigt: " + value + "</p>"),
                                        2027, "2026-12-13T00:00:00Z", self.resolver)
            self.assertEqual(len(result.mentions), count)
            self.assertEqual(any(h.code == "BAND_NEWS_REVIEW" for h in result.hints), manual)

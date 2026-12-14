"""Production editorial register regressions; every checkpoint mutation stays in TemporaryDirectory."""
import json
import sys
import tempfile
import time
import unittest
from copy import deepcopy
from pathlib import Path
from unittest.mock import patch

HERE = Path(__file__).resolve().parent
ROOT = HERE.parents[1]
sys.path[:0] = [str(HERE), str(HERE.parent)]
from fixture_builder import build_bands_page_html, execute_fixture_check, write_fixture_set
from rockharz_checker.editorial import load_decisions
from rockharz_checker.news import article_revision, legacy_news_key
from rockharz_checker.runner import execute_check
from rockharz_checker.workflow_state import IssueCheckpoint, TITLE, public_state
import test_rockharz_checker_editorial as helpers

FIXTURE = json.loads((HERE / "fixtures/editorial_round2_2027.json").read_bytes())
BASE, SCHEMA = helpers.BASE, helpers.SCHEMA
REGISTER = ROOT / "scripts/rockharz_checker/editorial.json"
APPROVALS = {
    "hint_2027_1cc3fcb76b064d17cb67defe21446513a4b6291d4ffb7b6f046974cc34cd906b": "APPROVED",
    "hint_2027_9f722e7922a18a96cc5f5ac78b2eaa55908d1bea9a66d9d09c80a41686e9347e": "APPROVED",
    "hint_2027_b951f84d829d02673f90ebe358c6b19522635a3dd74f07249464b4db254194f8": "APPROVED",
}
CASE_RESULTS = []


class ApprovedEditorialTests(unittest.TestCase):
    def setUp(self):
        tmp = tempfile.TemporaryDirectory()
        self.addCleanup(tmp.cleanup)
        self.root = Path(tmp.name)
        self.original_register = REGISTER.read_bytes()
        self.baseline = helpers.hashes(BASE)
        self.issue = dict(title=TITLE, locked=True, comments=0, body=FIXTURE["initialIssueBody"])
        self.calls = []
        self.serial = 0
        self.posts = deepcopy(FIXTURE["posts"])
        self.html = FIXTURE["sources"][1]["data"][0]["content"]["rendered"]

    def tearDown(self):
        self.assertEqual(self.original_register, REGISTER.read_bytes())
        self.assertEqual(self.baseline, helpers.hashes(BASE))

    def remote(self):
        def request(method, route, payload=None):
            self.calls.append([method, route])
            self.assertEqual(route, "repos/offline/festival/issues/1")
            self.assertIn(method, ("GET", "PATCH"), "No comments needed for this small local checkpoint")
            if method == "PATCH":
                self.issue["body"] = payload["body"]
            return deepcopy(self.issue)
        return IssueCheckpoint("offline/festival", "1", request)

    def restore(self):
        self.serial += 1
        folder = self.root / ("runner-" + str(self.serial))
        self.remote().restore(folder)
        return folder

    def check(self, directory, posts=None, register=None, html=None):
        fixture = write_fixture_set(directory / "fixtures", html or self.html,
                                    self.posts if posts is None else posts)
        begin = time.perf_counter()
        result = execute_check(BASE, SCHEMA, directory / "out", fixture_dir=fixture,
                               state_file=directory / "checker_status.json", editorial_file=register)
        p = result.report_payload
        CASE_RESULTS.append(dict(test=self.id(), seconds=time.perf_counter()-begin,
            result=result.status.last_result, exit=result.exit_code, error=result.status.last_error,
            open=p.get("openReviewIds"), new=p.get("newObservationIds"), changes=p.get("changes"),
            candidate=bool(result.candidate_dir), migrations=p.get("observationMigrations")))
        return result

    def closed(self, result):
        self.assertEqual(result.exit_code, 0, result.status.last_error)
        self.assertEqual(result.report_payload["knownBandCount"], 50)
        self.assertEqual(result.report_payload["observedBandCount"], 50)
        self.assertEqual(result.report_payload["openReviewIds"], [])
        self.assertEqual(result.report_payload["changes"], [])
        self.assertIsNone(result.candidate_dir)

    def approved_checkpoint(self):
        folder = self.restore()
        previous = json.loads((folder / "checker_status.json").read_bytes())
        result = self.check(folder)
        self.closed(result)
        self.remote().save(folder)
        return previous, result

    def test_productive_register_contains_only_three_authorized_v2_versions(self):
        self.assertEqual(json.loads(REGISTER.read_bytes()), dict(schemaVersion=1, decisions=APPROVALS))
        self.assertEqual(load_decisions(REGISTER, {}), APPROVALS)
        for aid in (81963, 84272, 85016):
            post = next(p for p in self.posts if p["id"] == aid)
            self.assertIn("hint_2027_" + article_revision(post, 2027), APPROVALS)
            self.assertNotIn(legacy_news_key(post, 2027), APPROVALS)

    def test_restore_approve_save_fresh_runner_repeat_keeps_history(self):
        previous, first = self.approved_checkpoint()
        self.assertEqual(len(previous["observations"]), 3)
        self.assertEqual(len(first.status.observations), 6)  # 3 legacy records + 3 V2 records, no loss
        for key, record in previous["observations"].items():
            current = first.status.observations[key]
            self.assertEqual(current["firstSeen"], record["firstSeen"])
            self.assertEqual(current["decision"], record["decision"])
            self.assertEqual(current.get("decisionHistory", []), record.get("decisionHistory", []))
            self.assertIn(current["supersededBy"], APPROVALS)
        for key in APPROVALS:
            record = first.status.observations[key]
            self.assertEqual(record["decision"], "APPROVED")
            self.assertEqual(record["decisionHistory"][-1]["to"], "APPROVED")
            self.assertIn(record["supersedes"], previous["observations"])
        fresh = self.restore()
        restored = json.loads((fresh / "checker_status.json").read_bytes())
        self.assertEqual(restored, public_state("checker", first.status.to_dict()))
        second = self.check(fresh)
        self.closed(second)
        self.assertEqual(second.report_payload["newObservationIds"], [])
        self.assertEqual(set(second.status.observations), set(first.status.observations))
        for key in APPROVALS:
            self.assertEqual(second.status.observations[key]["decisionHistory"],
                             first.status.observations[key]["decisionHistory"])
        self.remote().save(fresh)
        final = self.restore()
        self.assertEqual(json.loads((final / "checker_status.json").read_bytes()),
                         public_state("checker", second.status.to_dict()))
        self.assertEqual(self.issue["comments"], 0)

    def test_identical_checkpoint_save_does_not_write(self):
        self.approved_checkpoint()
        fresh = self.restore()
        count = len(self.calls)
        body = self.issue["body"]
        self.remote().save(fresh)
        self.assertEqual(self.issue["body"], body)
        self.assertTrue(all(call[0] == "GET" for call in self.calls[count:]))

    def test_changed_title_or_body_reopens_only_its_article(self):
        self.approved_checkpoint()
        for field in ("title", "content"):
            for aid in (81963, 84272, 85016):
                with self.subTest(field=field, article=aid):
                    posts = deepcopy(self.posts)
                    post = next(p for p in posts if p["id"] == aid)
                    post[field]["rendered"] += " – SYNTHETISCHER PRÜFZUSATZ"
                    expected = "hint_2027_" + article_revision(post, 2027)
                    result = self.check(self.restore(), posts)
                    self.assertEqual(result.exit_code, 0)
                    self.assertEqual(result.report_payload["openReviewIds"], [expected])
                    self.assertEqual(result.report_payload["newObservationIds"], [expected])
                    self.assertEqual(result.report_payload["changes"], [])
                    self.assertIsNone(result.candidate_dir)
                    self.assertTrue(all(result.status.observations[k]["decision"] == "APPROVED" for k in APPROVALS))

    def test_pure_formatting_keeps_approvals_and_observation_ids(self):
        self.approved_checkpoint()
        posts = deepcopy(self.posts)
        for p in posts:
            if p["id"] in (81963, 84272, 85016):
                p["title"]["rendered"] = "<strong>" + p["title"]["rendered"] + "</strong>"
                p["content"]["rendered"] = "<div>" + p["content"]["rendered"] + "</div>"
        result = self.check(self.restore(), posts)
        self.closed(result)
        self.assertEqual(result.report_payload["newObservationIds"], [])

    def test_missing_approved_decisions_fails_without_losing_checkpoint(self):
        self.approved_checkpoint()
        fresh = self.restore()
        before = json.loads((fresh / "checker_status.json").read_bytes())
        empty = fresh / "empty.json"
        empty.write_text(json.dumps(dict(schemaVersion=1, decisions={})), encoding="utf-8")
        result = self.check(fresh, register=empty)
        self.assertEqual(result.exit_code, 1)
        self.assertIn("unvollständig", result.status.last_error)
        self.assertEqual(result.status.observations, before["observations"])
        self.assertIsNone(result.candidate_dir)

    def test_synthetic_fixtures_ignore_production_defaults(self):
        fixture = write_fixture_set(self.root / "fixture", self.html, self.posts)
        real = execute_check(BASE, SCHEMA, self.root / "production-default", fixture_dir=fixture)
        self.closed(real)
        # A trap detects any accidental attempt to read the default production register.
        import rockharz_checker.runner as runner
        original_loader = runner.load_decisions
        def isolated_loader(path, observations):
            self.assertNotEqual(Path(path).resolve(), REGISTER.resolve())
            return original_loader(path, observations)
        with patch.object(runner, "load_decisions", side_effect=isolated_loader):
            synthetic = execute_fixture_check(BASE, SCHEMA, self.root / "synthetic", fixture_dir=fixture)
        self.assertEqual(synthetic.exit_code, 0)
        self.assertEqual(set(synthetic.report_payload["openReviewIds"]), set(APPROVALS))
        explicit = self.root / "explicit.json"
        explicit.write_bytes(REGISTER.read_bytes())
        passed = execute_fixture_check(BASE, SCHEMA, self.root / "explicit-result",
                                       fixture_dir=fixture, editorial_file=explicit)
        self.closed(passed)
        invalid = self.root / "draft.json"
        invalid.write_text(json.dumps(dict(proposalOnly=True, schemaVersion=1, decisions=APPROVALS)))
        blocked = execute_fixture_check(BASE, SCHEMA, self.root / "invalid", fixture_dir=fixture,
                                         editorial_file=invalid)
        self.assertEqual(blocked.exit_code, 1)
        self.assertIn("proposalOnly", blocked.status.last_error)

    def test_concrete_rejection_stays_blocked_with_filled_register(self):
        self.approved_checkpoint()
        names, _ = helpers.baseline_2027_daily_split_from_assets(BASE)
        html = build_bands_page_html(names + ["Morgenfalter Testkapelle"])
        initial = self.check(self.restore(), html=html)
        change = next(c["changeId"] for c in initial.report_payload["changes"] if c["type"] == "NEW_BAND")
        decisions = self.root / "synthetic-rejection.json"
        decisions.write_text(json.dumps(dict(schemaVersion=1, decisions=APPROVALS | {change: "REJECTED"})))
        for _ in range(3):
            fresh = self.restore()
            result = self.check(fresh, register=decisions, html=html)
            self.assertEqual(result.status.last_result, "EDITORIAL_REJECTION")
            self.assertIn(change, result.report_payload["candidateBlockedBy"])
            self.assertIsNone(result.candidate_dir)
            self.assertTrue(all(result.status.observations[k]["decision"] == "APPROVED" for k in APPROVALS))
            self.remote().save(fresh)

    def test_corrupt_copied_remote_state_fails_without_reinitialization(self):
        before = self.issue["body"]
        self.issue["body"] = before.replace("RHZ09F-v2", "RHZ09F-broken", 1)
        with self.assertRaises(ValueError):
            self.restore()
        self.assertEqual(self.issue["body"], before.replace("RHZ09F-v2", "RHZ09F-broken", 1))
        self.assertTrue(all(call[0] == "GET" for call in self.calls))

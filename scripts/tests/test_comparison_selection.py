"""Race and restart tests for the disposable latest-comparison experiment."""
from concurrent.futures import ThreadPoolExecutor
from copy import deepcopy
import json
from pathlib import Path
import tempfile
from threading import Event
import unittest
from unittest.mock import patch

import time_observer_fixture as fixtures
from comparison_selection_fixture import Hold, SelectionLab, VERSION, digest, source_order
from release_runner_fixture import public
from rockharz_checker import release_gate as gate
from rockharz_checker.monitor_freshness import freshness
from rockharz_checker.release_checkpoint import transaction
from rockharz_checker.release_provenance import authenticated, signed
from rockharz_checker.signing import SigningError, generate_ed25519_keypair


EXPECTED_ROLES = {"bands", "days", "order", "abc", "signings", "news", "orderSearch"}


def at(minutes):
    return f"2027-07-07T{8 + minutes // 60:02}:{minutes % 60:02}:00Z"


class ComparisonSelectionTest(unittest.TestCase):
    def setUp(self):
        temp = tempfile.TemporaryDirectory()
        self.addCleanup(temp.cleanup)
        root = Path(temp.name)
        self.trial = fixtures.Trial(root)
        self.control, observer = generate_ed25519_keypair()
        self.review, reviewer = generate_ed25519_keypair()
        self.sign, signer = generate_ed25519_keypair()
        festival = gate.read_json(self.trial.base / fixtures.YEAR_FILE)
        self.scope = dict(schema=VERSION, simulationOnly=True, observer=public(observer), witnessKey=self.trial.public,
                          reviewer=public(reviewer),
                          signer=public(signer), parent=self.trial.head["sha256"], sequence=self.trial.head["sequence"],
                          channel=self.trial.head["channel"], festivalYear=festival["year"],
                          festivalId=festival["festivalId"], origin={k: v for k, v in self.trial.selection.items()
                                                       if k not in ("runId", "attempt")})
        self.db = SelectionLab(root / "selection.sqlite", self.scope)
        self.db.initialize()

    def start(self, run, start, attempt=1, event="schedule"):
        self.db.begin(run, attempt, at(start), event)

    def report(self, run, start, read, end, move, revision, attempt=1, variation=None):
        self.trial.selection.update(runId=run, attempt=attempt)
        versions = {role: at(revision if role in ("order", "orderSearch") else 1)
                    for role in EXPECTED_ROLES}
        if variation:
            role, effect = variation
            if effect in ("neutral", "conflict"):
                versions[role] = at(start)
            elif effect == "older":
                versions[role] = at(0)
        with patch.object(fixtures, "NOW", at(read)):
            self.trial.monitor((move,), revisions=versions, variation=variation)
        self.controls = {name: (gate.digest(data), versions[name])
                         for name, data in self.trial.inputs.items()}
        body = dict(run=run, attempt=attempt, start=at(start), end=at(end), scope=digest(self.scope))
        if variation and effect in ("failed", "conflict"):
            self.assertIsNone(self.trial.witness)
            self.assertIsNone(self.trial.candidate)
            if effect == "failed":
                self.assertIn("Offline fixture unavailable", self.trial.failure)
                self.assertTrue(any(r["url"] == fixtures.rule.SOURCE_URLS[role] and "error" in r
                                    for r in self.trial.report["sourceRequests"]))
            else:
                self.assertIn("Widersprüchliche offizielle Running Orders", self.trial.failure)
            with self.assertRaisesRegex(ValueError, "No witness"):
                self.trial.observe()
            return dict(body, status="failed" if effect == "failed" else "incomplete")
        decision = self.trial.observe()
        self.assertIs(decision["simulationOnly"], True)
        self.assertIs(decision["releaseAuthorized"], False)
        self.assertEqual(decision["packageResult"], "AUTO_ELIGIBLE" if move else "NO_CHANGE", decision)
        return self.complete(body, decision)

    def complete(self, body, decision):
        sources = {name: {key: item[key] for key in ("url", "read", "version", "sha")}
                   for name, item in self.trial.witness["sources"].items()}
        return dict(body, sources=sources, witness=self.trial.evidence,
                    comparison=decision, status="complete")

    def finish(self, body):
        self.db.finish(signed(body, self.control))

    def submit(self, run, start, move=15, attempt=1, event="schedule"):
        self.start(run, start, attempt, event)
        body = self.report(run, start, start + 1, start + 2, move, start, attempt)
        self.finish(body)
        return body

    def receipts(self, ticket):
        payload = dict(schema=VERSION, scope=digest(self.scope), ticket=ticket, simulationOnly=True,
                       releaseAuthorized=False)
        return signed(payload, self.review), signed(payload, self.sign)

    def assert_stopped(self, reason, stage, ticket, receipts, now):
        for reopen in (False, True):
            if reopen:
                self.db = SelectionLab(self.db.path, dict(self.scope))
            with self.assertRaisesRegex(Hold, "^" + reason + "$"):
                self.db.advance(stage, ticket, at(now), *receipts)
            with transaction(self.db.path) as db:
                self.assertIsNone(db.execute("SELECT ticket FROM stages WHERE stage=?", (stage,)).fetchone())

    def check_collection(self, role, effect):
        # Reuse only the two immutable observations. Each transition has its own ledger.
        first = self.submit(1, 1)
        ticket = self.db.ticket(at(3))
        receipts = self.receipts(ticket)
        self.assertEqual(set(first["sources"]), EXPECTED_ROLES, (role, effect))
        controls = self.controls
        stages = ("signed", "backed_up", "active")
        for index, stage in enumerate(stages):
            with self.subTest(role=role, effect=effect, transition=stage):
                if index:
                    self.db = SelectionLab(self.trial.work / (stage + ".sqlite"), dict(self.scope))
                    self.db.initialize()
                    self.start(1, 1)
                    self.finish(first)
                self.assertEqual(self.db.ticket(at(3)), ticket)
                for prior in stages[:index]:
                    self.assertTrue(self.db.advance(prior, ticket, at(3), *receipts))
                self.start(2, 4)
                self.assert_stopped("RUN_PENDING", stage, ticket, receipts, 4)
                if index == 0:
                    second = self.report(2, 4, 5, 6, 15, 1, variation=(role, effect))
                    self.assertEqual(set(self.controls), EXPECTED_ROLES)
                    for other in EXPECTED_ROLES - {role}:
                        self.assertEqual(controls[other], self.controls[other], other)
                    if effect in ("neutral", "conflict"):
                        self.assertNotEqual(controls[role][0], self.controls[role][0])
                        self.assertLess(controls[role][1], self.controls[role][1])
                    else:
                        self.assertEqual(controls[role][0], self.controls[role][0])
                    if effect == "older":
                        self.assertLess(self.controls[role][1], controls[role][1])
                        self.assertGreater(second["sources"][role]["read"], first["sources"][role]["read"])
                        self.assertFalse(source_order(first, second))
                    if effect == "missing":
                        del second["sources"][role]
                if effect == "missing":
                    with self.assertRaisesRegex(Hold, "^SOURCES$"):
                        self.finish(second)
                    reason = "RUN_PENDING"
                else:
                    self.finish(second)
                    if effect == "neutral":
                        self.assertEqual(self.db.ticket(at(6)), digest(second))
                        self.assertNotEqual(ticket, digest(second))
                        self.assertTrue(source_order(first, second))
                        unchanged_revision = deepcopy(second)
                        unchanged_revision["sources"][role]["version"] = first["sources"][role]["version"]
                        self.assertFalse(source_order(first, unchanged_revision))
                        reason = "SUPERSEDED"
                    elif effect == "older":
                        reason = "SOURCE_ORDER_UNKNOWN"
                    else:
                        self.assertNotIn("comparison", second)
                        reason = "NEWER_INCOMPLETE"
                # An exact, valid replay of the old success must never lift the block.
                self.finish(first)
                self.assert_stopped(reason, stage, ticket, receipts, 6)

    def test_collection_witness_binding(self):
        self.start(7, 1)
        body = self.report(7, 1, 2, 3, 15, 1)
        foreign = self.report(7, 1, 2, 3, 15, 1, attempt=2)
        other_run = self.report(8, 1, 2, 3, 15, 1)
        for case in ("swap", "attempt", "run", "digest", "url", "read", "version", "response",
                     "origin", "rebound_version", "rebound_swap"):
            with self.subTest(case=case):
                broken = deepcopy(body)
                sources = broken["sources"]
                proof = broken["witness"]["body"]
                if case == "swap":
                    sources["news"], sources["orderSearch"] = sources["orderSearch"], sources["news"]
                elif case == "attempt":
                    broken["witness"] = foreign["witness"]
                elif case == "run":
                    broken["witness"] = other_run["witness"]
                elif case == "rebound_version":
                    proof["sources"]["news"]["version"] = sources["news"]["version"] = at(0)
                elif case == "rebound_swap":
                    for records in (sources, proof["sources"]):
                        for field in ("sha", "version", "read"):
                            a, b = records["news"], records["orderSearch"]
                            a[field], b[field] = b[field], a[field]
                elif case == "digest":
                    broken["comparison"]["witnessSha256"] = "0" * 64
                elif case == "response":
                    proof["responses"][fixtures.rule.SOURCE_URLS["news"]]["text"] += " "
                elif case == "origin":
                    proof["origin"]["runId"] += 1
                else:
                    sources["news"][case] = {"url": fixtures.ORDER, "read": at(1), "version": at(0)}[case]
                if case in ("response", "origin", "rebound_version", "rebound_swap"):
                    broken["witness"] = signed(proof, self.trial.private)
                if case != "digest":
                    broken["comparison"]["witnessSha256"] = digest(broken["witness"])
                with self.assertRaisesRegex(Hold, "SOURCE_BINDING"):
                    self.finish(broken)
                with self.assertRaisesRegex(Hold, "RUN_PENDING"):
                    self.db.ticket(at(6))
        self.finish(body)

    def test_signed_envelope_cannot_substitute_digest(self):
        self.start(1, 1)
        body = self.report(1, 1, 2, 3, 15, 1)
        body["sources"]["order"]["sha"] = body["sources"]["bands"]["sha"]
        with self.assertRaisesRegex(Hold, "SOURCE_BINDING"):
            self.finish(body)

    def test_collection_revision_without_run_change(self):
        for role in ("news", "orderSearch"):
            with self.subTest(role=role):
                a = self.report(1, 1, 2, 3, 15, 1)
                b = deepcopy(a)
                for record, revision in ((a, 1), (b, 0)):
                    record["sources"][role] = dict(read=at(2), version=at(revision), sha="e" * 64)
                self.assertFalse(source_order(a, b))
                b["sources"][role]["version"] = at(1)
                self.assertTrue(source_order(a, b))

    def test_N1_news_neutral(self):
        self.check_collection("news", "neutral")

    def test_N2_news_failed(self):
        self.check_collection("news", "failed")

    def test_N3_news_older(self):
        self.check_collection("news", "older")

    def test_N4_news_conflict(self):
        self.check_collection("news", "conflict")

    def test_N5_news_missing(self):
        self.check_collection("news", "missing")

    def test_S1_orderSearch_neutral(self):
        self.check_collection("orderSearch", "neutral")

    def test_S2_orderSearch_failed(self):
        self.check_collection("orderSearch", "failed")

    def test_S3_orderSearch_older(self):
        self.check_collection("orderSearch", "older")

    def test_S4_orderSearch_conflict(self):
        self.check_collection("orderSearch", "conflict")

    def test_S5_orderSearch_missing(self):
        self.check_collection("orderSearch", "missing")

    def test_a_approval_binds_both_time_and_run(self):
        self.submit(1, 1)
        old = self.db.ticket(at(3))
        approval, signature = self.receipts(old)
        self.submit(2, 4, 30)
        current = self.db.ticket(at(6))
        self.assertNotEqual(current, old)
        with self.assertRaisesRegex(Hold, "SUPERSEDED"):
            self.db.advance("signed", old, at(6), approval, signature)
        with self.assertRaisesRegex(Hold, "APPROVAL"):
            self.db.advance("signed", current, at(6), approval, self.receipts(current)[1])

    def test_b_older_acquisition_delivered_last(self):
        self.start(90, 1)
        old = self.report(90, 1, 2, 12, 15, 1)
        later = self.submit(8, 4, 30)
        with self.assertRaisesRegex(Hold, "RUN_PENDING"):
            self.db.ticket(at(7))
        self.finish(old)
        self.assertEqual(self.db.ticket(at(12)), digest(later))

    def test_c_complete_no_change_supersedes_candidate(self):
        self.submit(1, 1)
        old = self.db.ticket(at(3))
        credentials = self.receipts(old)
        self.db.advance("signed", old, at(3), *credentials)
        self.submit(2, 5, 0)
        with self.assertRaisesRegex(Hold, "NO_CHANGE"):
            self.db.advance("backed_up", old, at(7), *credentials)
        with self.assertRaisesRegex(Hold, "NO_CHANGE"):
            self.db.ticket(at(7))

    def test_d_failed_incomplete_and_manual_recovery(self):
        self.submit(1, 1)
        for nr, status in ((2, "failed"), (3, "incomplete")):
            self.start(nr, nr * 3)
            self.finish(dict(scope=digest(self.scope), run=nr, attempt=1, start=at(nr*3), end=at(nr*3+1), status=status))
            with self.assertRaisesRegex(Hold, "NEWER_INCOMPLETE"):
                self.db.ticket(at(nr*3+1))
        manual = self.submit(4, 33, event="workflow_dispatch")
        self.assertEqual(self.db.ticket(at(35)), digest(manual))
        history = [dict(completedAt=at(3), event="schedule", result="success", completeSources=True),
                   dict(completedAt=at(7), event="schedule", result="failure", completeSources=False),
                   dict(completedAt=at(10), event="schedule", result="success", completeSources=False),
                   dict(completedAt=at(35), event="workflow_dispatch", result="success", completeSources=True)]
        state = freshness(at(35), "festival", history)
        self.assertEqual((state["sourceFreshness"], state["automaticFreshness"]), ("RECENT", "STALE"))

    def test_e_new_comparison_during_signing_and_after_backup(self):
        self.submit(1, 1)
        old = self.db.ticket(at(3))
        signing, resume = Event(), Event()
        def sign():
            payload = self.receipts(old)
            signing.set()
            self.assertTrue(resume.wait(15))
            return self.db.advance("signed", old, at(4), *payload)
        with ThreadPoolExecutor(max_workers=1) as pool:
            future = pool.submit(sign)
            try:
                self.assertTrue(signing.wait(15))
                self.start(2, 4)
            finally:
                resume.set()
            with self.assertRaisesRegex(Hold, "RUN_PENDING"):
                future.result()
        self.finish(self.report(2, 4, 5, 6, 30, 4))
        current = self.db.ticket(at(6))
        credentials = self.receipts(current)
        for stage in ("signed", "backed_up"):
            self.assertTrue(self.db.advance(stage, current, at(6), *credentials))
        self.submit(3, 7, 15)
        with self.assertRaisesRegex(Hold, "SUPERSEDED"):
            self.db.advance("active", current, at(9), *credentials)

    def test_f_manual_and_scheduled_same_and_different_sources(self):
        self.start(5, 1)
        a = self.report(5, 1, 2, 7, 15, 1)
        self.start(2, 3, event="workflow_dispatch")
        b = self.report(2, 3, 4, 5, 15, 1)
        self.finish(b)
        self.finish(a)
        self.assertEqual(a["sources"]["order"]["sha"], b["sources"]["order"]["sha"])
        self.assertEqual(self.db.ticket(at(7)), digest(b))
        self.start(6, 8)
        c = self.report(6, 8, 9, 15, 15, 1)
        latest = self.submit(3, 10, 30, event="workflow_dispatch")
        self.finish(c)
        self.assertNotEqual(c["sources"]["order"]["sha"], latest["sources"]["order"]["sha"])
        self.assertEqual(self.db.ticket(at(15)), digest(latest))

    def test_g_retry_restart_and_concurrent_idempotent_activation(self):
        self.start(4, 1)
        first = self.report(4, 1, 2, 9, 15, 1)
        second = self.submit(4, 4, 30, attempt=2)
        self.finish(second)
        self.finish(first)
        ticket = self.db.ticket(at(9))
        self.assertEqual(ticket, digest(second))
        credentials = self.receipts(ticket)
        self.assertTrue(self.db.advance("signed", ticket, at(9), *credentials))
        self.db = SelectionLab(self.db.path, dict(self.scope))
        self.assertFalse(self.db.advance("signed", ticket, at(9), *credentials))
        with self.assertRaisesRegex(Hold, "STAGE_ORDER"):
            self.db.advance("active", ticket, at(9), *credentials)
        self.db.advance("backed_up", ticket, at(9), *credentials)
        def activate(_):
            return self.db.advance("active", ticket, at(9), *credentials)
        with ThreadPoolExecutor(max_workers=2) as pool:
            self.assertCountEqual(list(pool.map(activate, range(2))), [True, False])
        self.assertFalse(activate(None))
        with self.assertRaisesRegex(Hold, "PARENT_SPENT"):
            self.db.ticket(at(9))

    def test_h_tied_start_conflict_and_independent_recheck(self):
        self.submit(5, 1)
        self.submit(6, 1, 30)
        with self.assertRaisesRegex(Hold, "ORDER_UNKNOWN"):
            self.db.ticket(at(3))
        verified = self.submit(2, 4, 30, event="workflow_dispatch")
        self.assertEqual(self.db.ticket(at(6)), digest(verified))

    def test_h_equal_source_revision_and_different_bytes(self):
        self.submit(1, 1)
        self.start(2, 6)
        self.finish(self.report(2, 6, 7, 8, 30, 1))
        with self.assertRaisesRegex(Hold, "SOURCE_ORDER_UNKNOWN"):
            self.db.ticket(at(8))

    def test_h_crossing_source_reads_without_reliable_order(self):
        self.start(1, 1)
        old = self.report(1, 1, 8, 9, 15, 1)
        self.submit(2, 4, 30)
        self.finish(old)
        with self.assertRaisesRegex(Hold, "SOURCE_ORDER_UNKNOWN"):
            self.db.ticket(at(9))

    def test_wrong_signature_identity_and_missing_source(self):
        self.start(1, 1)
        first = self.report(1, 1, 2, 3, 15, 1)
        with self.assertRaises(SigningError):
            self.db.finish(signed(first, self.review))
        for field in ("scope", "clock", "sources", "identity"):
            broken = deepcopy(first)
            if field == "scope":
                broken["scope"] = "0"*64
            elif field == "clock":
                broken["sources"]["order"]["read"] = at(4)
            elif field == "sources":
                del broken["sources"]["days"]
            else:
                broken["comparison"]["simulatedOrigin"]["attempt"] = 2
            with self.assertRaises(Hold):
                self.finish(broken)
            with self.assertRaisesRegex(Hold, "RUN_PENDING"):
                self.db.ticket(at(4))
        self.finish(first)
        conflicting = deepcopy(first)
        conflicting["end"] = at(4)
        with self.assertRaisesRegex(Hold, "IDENTITY_CONFLICT"):
            self.finish(conflicting)
        with self.assertRaisesRegex(Hold, "IDENTITY_CONFLICT"):
            self.db.ticket(at(4))

    def test_freshness_uses_read_time_instead_of_late_completion(self):
        self.start(1, 1)
        self.finish(self.report(1, 1, 2, 31, 15, 1))
        self.db.ticket(at(31))
        with self.assertRaisesRegex(Hold, "STALE"):
            self.db.ticket(at(32))

    def test_equal_source_bytes_with_contradictory_observations(self):
        older = self.submit(1, 1)
        self.start(2, 4)
        later = self.report(2, 4, 5, 6, 30, 4)
        later["sources"]["order"]["sha"] = older["sources"]["order"]["sha"]
        later["sources"]["orderSearch"]["sha"] = older["sources"]["orderSearch"]["sha"]
        # The invariant still applies even when an authenticated input is reused.
        self.assertFalse(source_order(older, later))
        with self.assertRaisesRegex(Hold, "SOURCE_BINDING"):
            self.finish(later)
        with self.assertRaisesRegex(Hold, "RUN_PENDING"):
            self.db.ticket(at(6))

    def test_same_authenticated_sources_cannot_report_conflicting_changes(self):
        older = self.submit(1, 1)
        self.start(2, 4)
        later = self.report(2, 4, 5, 6, 15, 1)
        self.assertEqual({k: v["sha"] for k, v in older["sources"].items()},
                         {k: v["sha"] for k, v in later["sources"].items()})
        later["comparison"]["changes"] = []
        self.assertNotEqual(later["comparison"]["changes"], older["comparison"]["changes"])
        self.assertFalse(source_order(older, later))
        with self.assertRaisesRegex(Hold, "^OBSERVATION_MISMATCH_AUTO_ELIGIBLE$"):
            self.finish(later)
        with self.assertRaisesRegex(Hold, "^RUN_PENDING$"):
            self.db.ticket(at(6))

    def test_malformed_second_answer_for_finished_attempt_stops_selection(self):
        original = self.submit(1, 1)
        contradictory = deepcopy(original)
        contradictory["end"] = at(0)
        with self.assertRaisesRegex(Hold, "IDENTITY_CONFLICT"):
            self.finish(contradictory)
        with self.assertRaisesRegex(Hold, "IDENTITY_CONFLICT"):
            self.db.ticket(at(4))

    def test_retry_cannot_claim_start_before_original_attempt(self):
        self.submit(3, 5)
        with self.assertRaisesRegex(Hold, "IDENTITY_CONFLICT"):
            self.start(3, 2, attempt=2)
        with self.assertRaisesRegex(Hold, "IDENTITY_CONFLICT"):
            self.db.ticket(at(8))

    def verify_conflicting_retry(self, completed_stages, late=False):
        self.start(17, 1)
        first = self.report(17, 1, 2, 11, 15, 1)
        other = self.report(17, 1, 9, 11, 30, 8)
        if not late:
            self.finish(first)
        retry = self.submit(17, 4, attempt=2)
        if late:
            self.finish(first)
        ticket = digest(retry)
        credentials = self.receipts(ticket)
        if completed_stages is not None:
            self.assertEqual(self.db.ticket(at(11)), ticket)
            for stage in completed_stages:
                self.assertTrue(self.db.advance(stage, ticket, at(11), *credentials))
        for _ in range(2):
            with self.assertRaisesRegex(Hold, "IDENTITY_CONFLICT"):
                self.finish(other)

        self.db = SelectionLab(self.db.path, dict(self.scope))
        self.submit(17, 12, 30, attempt=3)
        self.submit(18, 15, 30, event="workflow_dispatch")
        with self.assertRaisesRegex(Hold, "IDENTITY_CONFLICT"):
            self.db.ticket(at(18))
        for stage in ("signed", "backed_up", "active"):
            with self.assertRaisesRegex(Hold, "IDENTITY_CONFLICT"):
                self.db.advance(stage, ticket, at(18), *credentials)
        with transaction(self.db.path) as db:
            raw, signature = db.execute("SELECT result,signature FROM runs WHERE run=17 AND attempt=1").fetchone()
            [(proof,)] = db.execute("SELECT envelope FROM conflicting_answers WHERE run=17 AND attempt=1").fetchall()
            self.assertEqual(authenticated(dict(body=json.loads(raw), signature=signature), self.scope["observer"]), first)
            self.assertEqual(authenticated(json.loads(proof), self.scope["observer"]), other)
            self.assertIsNone(db.execute("SELECT 1 FROM stages WHERE stage='active'").fetchone())

    def test_prior_attempt_conflict_before_retry_selection(self):
        self.verify_conflicting_retry(None)

    def test_prior_attempt_conflict_before_signing(self):
        self.verify_conflicting_retry(())

    def test_prior_attempt_conflict_between_signature_and_backup(self):
        self.verify_conflicting_retry(("signed",))

    def test_prior_attempt_conflict_after_backup_late_original(self):
        self.verify_conflicting_retry(("signed", "backed_up"), late=True)

    def test_prior_attempt_conflict_after_backup_early_original(self):
        self.verify_conflicting_retry(("signed", "backed_up"))

    def test_first_attempt_conflict_before_retry_registration(self):
        self.submit(8, 1)
        with self.assertRaisesRegex(Hold, "IDENTITY_CONFLICT"):
            self.finish(self.report(8, 1, 4, 5, 30, 3))
        self.submit(8, 6, 30, attempt=2)
        with self.assertRaisesRegex(Hold, "IDENTITY_CONFLICT"):
            self.db.ticket(at(8))

    def test_exact_prior_replay_allows_one_activation(self):
        first = self.submit(17, 1)
        retry = self.submit(17, 4, attempt=2)
        self.finish(first)
        ticket = self.db.ticket(at(7))
        self.assertEqual(ticket, digest(retry))
        credentials = self.receipts(ticket)
        for stage in ("signed", "backed_up", "active"):
            self.assertTrue(self.db.advance(stage, ticket, at(7), *credentials))
        self.db = SelectionLab(self.db.path, dict(self.scope))
        self.finish(first)
        self.assertFalse(self.db.advance("active", ticket, at(7), *credentials))

    def test_bound_year_sequences_and_strict_identity_types(self):
        self.start(1, 1)
        original = self.report(1, 1, 2, 3, 15, 1)
        for field, invalid, reason in (
                ("festivalYear", (2028, True, 2027.0, "2027", None), "FESTIVAL_YEAR"),
                ("previousSequence", (True, 1.0, "1", None, 2), "SEQUENCE"),
                ("candidateSequence", (1, 9, False, 2.0, "2", None), "SEQUENCE")):
            for value in invalid:
                with self.subTest(field=field, value=value):
                    body = deepcopy(original)
                    body["comparison"][field] = value
                    with self.assertRaisesRegex(Hold, reason):
                        self.finish(body)
        for field in ("runId", "attempt"):
            for value in (True, 1.0, "1"):
                with self.subTest(origin=field, value=value):
                    body = deepcopy(original)
                    body["comparison"]["simulatedOrigin"][field] = value
                    with self.assertRaisesRegex(Hold, "BINDING"):
                        self.finish(body)
        self.finish(original)
        self.assertEqual(self.db.ticket(at(3)), digest(original))

    def test_no_change_retains_predecessor_sequence(self):
        self.start(1, 1)
        original = self.report(1, 1, 2, 3, 0, 1)
        for sequence in (2, True, 1.0):
            body = deepcopy(original)
            body["comparison"]["candidateSequence"] = sequence
            with self.assertRaisesRegex(Hold, "SEQUENCE"):
                self.finish(body)
        self.finish(original)
        with self.assertRaisesRegex(Hold, "NO_CHANGE"):
            self.db.ticket(at(3))

    def test_conflict_log_cannot_authorize_comparisons(self):
        scope = dict(self.scope)
        del scope["witnessKey"]
        path = self.trial.work / "dispatch.sqlite"
        for invalid in (scope, dict(scope, witnessKey=scope["observer"])):
            with self.assertRaisesRegex(Hold, "^KEY_ROLES$"):
                SelectionLab(path, invalid).initialize()
        del scope["origin"]
        ledger = SelectionLab(path, scope)
        ledger.initialize()
        ledger.begin(1, 1, at(1), "schedule")
        result = self.report(1, 1, 2, 3, 15, 1)
        result["scope"] = digest(scope)
        with self.assertRaisesRegex(Hold, "^KEY_ROLES$"):
            ledger.finish(signed(result, self.control))
        with self.assertRaisesRegex(Hold, "^RUN_PENDING$"):
            SelectionLab(path, scope).ticket(at(3))

    def test_trusted_edition_and_parent_must_be_consistent(self):
        for invalid in (dict(festivalYear=2028), dict(festivalYear=True), dict(sequence=True),
                        dict(schema="festival-selection-lab-v1")):
            with self.subTest(invalid=invalid), self.assertRaisesRegex(Hold, "SCOPE"):
                SelectionLab(self.db.path, dict(self.scope, **invalid))

    def rebound(self, body):
        proof = signed(body["witness"]["body"], self.trial.private)
        self.assertEqual(digest(authenticated(proof, self.trial.public)), digest(body["witness"]["body"]))
        body["witness"] = proof
        body["comparison"]["witnessSha256"] = digest(proof)
        envelope = signed(body, self.control)
        self.assertEqual(digest(authenticated(envelope, self.scope["observer"])), digest(body))
        return envelope

    def reject_rebound(self, body, reason):
        envelope = self.rebound(body)
        with self.assertRaisesRegex(Hold, "^" + reason + "$"):
            self.db.finish(envelope)
        self.db = SelectionLab(self.db.path, dict(self.scope))
        with self.assertRaisesRegex(Hold, "^RUN_PENDING$"):
            self.db.ticket(body["end"])

    def test_rebound_sequence_and_origin_types(self):
        self.start(1, 1)
        original = self.report(1, 1, 2, 3, 15, 1)
        for group, field in (("head", "sequence"), (None, "sequence"), ("origin", "runId"), ("origin", "attempt")):
            for value in (True, 1.0, 2.0, "1"):
                with self.subTest(group=group, field=field, value=value):
                    body = deepcopy(original)
                    witness = body["witness"]["body"]
                    (witness[group] if group else witness)[field] = value
                    self.reject_rebound(body, "SOURCE_BINDING")

    def test_rebound_checkout_before_and_after(self):
        self.start(1, 1)
        original = self.report(1, 1, 2, 3, 15, 1)
        for fields in (("checkoutBefore",), ("checkoutAfter",), ("checkoutBefore", "checkoutAfter")):
            with self.subTest(fields=fields):
                body = deepcopy(original)
                for field in fields:
                    body["witness"]["body"][field] = "0" * 64
                self.reject_rebound(body, "OBSERVATION_MISMATCH_BLOCKED")

    def test_rebound_unexplained_declarations(self):
        self.start(1, 1)
        original = self.report(1, 1, 2, 3, 15, 1)
        for value, reason in ((["festival/eventIds"], "OBSERVATION_MISMATCH_BLOCKED"), (["unrelated"], "OBSERVATION_MISMATCH_BLOCKED"),
                              ("", "DECLARATIONS"), ({}, "DECLARATIONS"), ([None], "DECLARATIONS"),
                              (["a", "a"], "DECLARATIONS")):
            with self.subTest(value=value):
                body = deepcopy(original)
                body["witness"]["body"]["declaredOther"] = value
                self.reject_rebound(body, reason)
        self.trial.witness["declaredOther"] = ["unrelated"]
        blocked = self.trial.observe()
        self.assertEqual(blocked["packageResult"], "BLOCKED")
        self.assertIn("UNDECLARED", [item["code"] for item in blocked["findings"]])
        self.finish(dict(original, comparison=blocked, witness=self.trial.evidence))
        with self.assertRaisesRegex(Hold, "^BLOCKED$"):
            self.db.ticket(at(3))

    def test_rebound_first_publication_keeps_manual_review(self):
        self.start(1, 1)
        body = self.report(1, 1, 2, 3, 15, 1)
        body["witness"]["body"]["hadRunningOrder"] = False
        self.reject_rebound(body, "OBSERVATION_MISMATCH_MANUAL_REVIEW")
        self.trial.witness["hadRunningOrder"] = False
        manual = self.trial.observe()
        self.assertIn("FIRST_ORDER", [row["code"] for row in manual["findings"]])
        self.finish(dict(body, comparison=manual, witness=self.trial.evidence))
        with self.assertRaisesRegex(Hold, "^MANUAL_REVIEW$"):
            self.db.ticket(at(3))

    def test_rebound_running_order_requires_boolean(self):
        self.start(1, 1)
        original = self.report(1, 1, 2, 3, 15, 1)
        for value in (0, 1, "true", "false", None):
            with self.subTest(value=value):
                body = deepcopy(original)
                body["witness"]["body"]["hadRunningOrder"] = value
                self.reject_rebound(body, "OBSERVATION_MISMATCH_BLOCKED")

    def test_rebound_source_year_and_status_types(self):
        self.start(1, 1)
        original = self.report(1, 1, 2, 3, 15, 1)
        for role in sorted(EXPECTED_ROLES):
            for field, value in (("year", 2027.0), ("status", 200.0), ("status", True), ("year", True)):
                with self.subTest(role=role, field=field, value=value):
                    body = deepcopy(original)
                    body["witness"]["body"]["sources"][role][field] = value
                    self.reject_rebound(body, "OBSERVATION_MISMATCH_BLOCKED")
        for url in fixtures.rule.SOURCE_URLS.values():
            with self.subTest(url=url):
                body = deepcopy(original)
                body["witness"]["body"]["responses"][url]["status"] = 200.0
                self.reject_rebound(body, "SOURCE_BINDING")

    def test_rebound_selected_order_url(self):
        self.start(1, 1)
        original = self.report(1, 1, 2, 3, 15, 1)
        for role in EXPECTED_ROLES - {"order"}:
            with self.subTest(role=role):
                body = deepcopy(original)
                body["comparison"]["runningOrderUrl"] = body["sources"][role]["url"]
                self.reject_rebound(body, "ORDER_URL")
        self.finish(original)
        ticket = self.db.ticket(at(3))
        self.assertEqual(ticket, digest(original))
        receipts = self.receipts(ticket)
        for stage in ("signed", "backed_up", "active"):
            self.db = SelectionLab(self.db.path, dict(self.scope))
            self.assertTrue(self.db.advance(stage, ticket, at(3), *receipts))

    def test_rebound_missing_fields_and_substituted_capture(self):
        self.start(1, 1)
        original = self.report(1, 1, 2, 3, 15, 1)
        foreign = self.report(1, 1, 2, 3, 15, 1, attempt=2)
        for field in ("checkoutBefore", "checkoutAfter", "hadRunningOrder", "declaredOther", "capture"):
            with self.subTest(field=field):
                body = deepcopy(original)
                del body["witness"]["body"][field]
                reason = "SOURCE_BINDING" if field in ("declaredOther", "capture") else "OBSERVATION_MISMATCH_BLOCKED"
                self.reject_rebound(body, reason)
        body = deepcopy(original)
        body["witness"]["body"]["capture"] = foreign["witness"]["body"]["capture"]
        self.reject_rebound(body, "CAPTURE")
        for section, field, reason in (("comparison", "runningOrderUrl", "SOURCE_BINDING"),
                                       ("comparison", "findings", "OBSERVATION_MISMATCH_AUTO_ELIGIBLE"),
                                       ("comparison", "packageResult", "INCOMPLETE_EVIDENCE")):
            with self.subTest(field=field):
                body = deepcopy(original)
                del body[section][field]
                self.reject_rebound(body, reason)

    def test_rebound_summary_cannot_hide_or_invent_findings(self):
        self.start(1, 1)
        original = self.report(1, 1, 2, 3, 15, 1)
        for section in ("changes", "events", "findings", "changedFiles"):
            with self.subTest(section=section):
                body = deepcopy(original)
                if section == "findings":
                    body["comparison"][section].append(fixtures.rule.issue("BLOCKED", "SOURCE"))
                elif section == "changedFiles":
                    body["comparison"][section].append("unexpected.json")
                else:
                    body["comparison"][section][0]["result"] = "MANUAL_REVIEW"
                self.reject_rebound(body, "OBSERVATION_MISMATCH_AUTO_ELIGIBLE")

    def test_rebound_mixed_package_with_proven_declarations(self):
        self.start(1, 1)
        self.trial.selection.update(runId=1, attempt=1)
        with patch.object(fixtures, "NOW", at(2)):
            self.trial.monitor(signing=True, revisions={role: at(1) for role in EXPECTED_ROLES})
        self.trial.witness["declaredOther"] = ["id_registry.json", "festival/eventIds"]
        decision = self.trial.observe()
        self.assertEqual("MANUAL_REVIEW", decision["packageResult"])
        self.assertIn("SIGNING", {row["code"] for row in decision["changes"]})
        body = self.complete(dict(scope=digest(self.scope), run=1, attempt=1, start=at(1), end=at(3)), decision)
        forged = deepcopy(body)
        forged["comparison"]["packageResult"] = "AUTO_ELIGIBLE"
        self.reject_rebound(forged, "OBSERVATION_MISMATCH_MANUAL_REVIEW")
        self.finish(body)
        with self.assertRaisesRegex(Hold, "^MANUAL_REVIEW$"):
            self.db.ticket(at(3))

    def test_rebound_changed_candidate_or_report(self):
        self.start(1, 1)
        body = self.report(1, 1, 2, 3, 15, 1)
        report = self.trial.candidate.parent / "change_report.json"
        original = report.read_bytes()
        fixtures.write(report, dict(self.trial.report, hasChanges=False))
        self.reject_rebound(body, "OBSERVATION_MISMATCH_BLOCKED")
        report.write_bytes(original)
        year = gate.read_json(self.trial.candidate / fixtures.YEAR_FILE)
        fixtures.year_file(self.trial.candidate, dict(year, festivalId="another-edition"))
        self.reject_rebound(body, "OBSERVATION_MISMATCH_BLOCKED")

    def test_rebound_receipts_require_real_simulation_flags(self):
        self.submit(1, 1)
        ticket = self.db.ticket(at(3))
        approval, signature = self.receipts(ticket)
        for field, value in (("simulationOnly", 1), ("releaseAuthorized", 0)):
            with self.subTest(field=field):
                payload = dict(approval["body"], **{field: value})
                with self.assertRaisesRegex(Hold, "^APPROVAL$"):
                    self.db.advance("signed", ticket, at(3), signed(payload, self.review), signature)
                with self.assertRaisesRegex(Hold, "^SIGNATURE$"):
                    self.db.advance("signed", ticket, at(3), approval, signed(payload, self.sign))
        self.assertTrue(self.db.advance("signed", ticket, at(3), approval, signature))

    def test_rebound_retry_cannot_reuse_old_receipts(self):
        first = self.submit(1, 1)
        ticket = self.db.ticket(at(3))
        receipts = self.receipts(ticket)
        retry = self.report(1, 4, 5, 6, 30, 4, attempt=2)
        retry["witness"]["body"]["hadRunningOrder"] = False
        stages = ("signed", "backed_up", "active")
        for index, stage in enumerate(stages):
            with self.subTest(stage=stage):
                if index:
                    self.db = SelectionLab(self.trial.work / (stage + ".sqlite"), dict(self.scope))
                    self.db.initialize()
                    self.start(1, 1)
                    self.finish(first)
                for prior in stages[:index]:
                    self.assertTrue(self.db.advance(prior, ticket, at(3), *receipts))
                self.start(1, 4, attempt=2)
                self.reject_rebound(retry, "OBSERVATION_MISMATCH_MANUAL_REVIEW")
                self.finish(first)
                self.assert_stopped("RUN_PENDING", stage, ticket, receipts, 6)
                with transaction(self.db.path) as db:
                    self.assertCountEqual(db.execute("SELECT stage, ticket FROM stages").fetchall(),
                                          [(prior, ticket) for prior in stages[:index]])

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
from comparison_selection_fixture import Hold, SelectionLab, VERSION, digest
from release_runner_fixture import public
from rockharz_checker import release_gate as gate
from rockharz_checker.monitor_freshness import freshness
from rockharz_checker.release_checkpoint import transaction
from rockharz_checker.release_provenance import authenticated, signed
from rockharz_checker.signing import SigningError, generate_ed25519_keypair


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
        self.scope = dict(schema=VERSION, simulationOnly=True, observer=public(observer), reviewer=public(reviewer),
                          signer=public(signer), parent=self.trial.head["sha256"], sequence=self.trial.head["sequence"],
                          channel=self.trial.head["channel"], festivalYear=festival["year"],
                          festivalId=festival["festivalId"], origin={k: v for k, v in self.trial.selection.items()
                                                       if k not in ("runId", "attempt")})
        self.db = SelectionLab(root / "selection.sqlite", self.scope)
        self.db.initialize()

    def start(self, run, start, attempt=1, event="schedule"):
        self.db.begin(run, attempt, at(start), event)

    def report(self, run, start, read, end, move, revision, attempt=1):
        self.trial.selection.update(runId=run, attempt=attempt)
        with patch.object(fixtures, "NOW", at(read)):
            self.trial.monitor((move,))
        decision = self.trial.observe()
        self.assertEqual(decision["packageResult"], "AUTO_ELIGIBLE" if move else "NO_CHANGE", decision)
        roles = {"bands": "bands", "days": "posts", "order": "running_order_pages", "signings": "signings", "abc": "abc"}
        snapshots = {role: dict(read=at(read), version=at(revision if role == "order" else 0),
                                sha=gate.digest((self.trial.work / "sources" / (filename + ".json")).read_bytes()))
                     for role, filename in roles.items()}
        return dict(run=run, attempt=attempt, start=at(start), end=at(end), scope=digest(self.scope), sources=snapshots,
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
        self.finish(later)
        with self.assertRaisesRegex(Hold, "SOURCE_ORDER_UNKNOWN"):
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

    def test_trusted_edition_and_parent_must_be_consistent(self):
        for invalid in (dict(festivalYear=2028), dict(festivalYear=True), dict(sequence=True),
                        dict(schema="festival-selection-lab-v1")):
            with self.subTest(invalid=invalid), self.assertRaisesRegex(Hold, "SCOPE"):
                SelectionLab(self.db.path, dict(self.scope, **invalid))

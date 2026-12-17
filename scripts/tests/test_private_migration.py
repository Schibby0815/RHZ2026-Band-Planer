"""Offline fault injection for the private monitor checkpoint. All inputs are synthetic."""
from concurrent.futures import ThreadPoolExecutor
from contextlib import redirect_stdout, redirect_stderr
from copy import deepcopy
from io import StringIO
import json
import os
from pathlib import Path
import shutil
import subprocess
import sys
import tempfile
from threading import Barrier
import unittest
from unittest.mock import patch
from zipfile import ZipFile

from release_runner_fixture import generate_ed25519_keypair, public
import comparison_selection_fixture as selection
from rockharz_checker import band_research
from rockharz_checker.editorial import record_observations
from rockharz_checker.models import CheckerStatus
from test_monitor_privacy import sample, proposals, STAMP, private_worker
import monitor_privacy_fixture as privacy
import private_migration_fixture as lab


NEXT = "2027-07-07T08:30:00Z"
LATER = "2027-07-07T08:45:00Z"
MARKER = "SYNTHETIC_PRIVATE_MIGRATION_17"
STOPS = ("before_write", "writing_A", "written_A", "writing_B", "written_B", "read_A",
         "before_commit", "committed")


def hint(number):
    return "hint_2027_" + format(number, "064x")


def synthetic(count=3):
    decisions, history = {}, {}
    for i in range(count):
        decision = ("REJECTED", "APPROVED", "PENDING")[i % 3]
        entry = dict(firstSeen=STAMP, year=2027, present=True, decision=decision, decisionHistory=[])
        if decision != "PENDING":
            decisions[hint(i)] = decision
            entry["decisionHistory"].append({"at": STAMP, "from": "PENDING", "to": decision})
        history[hint(i)] = entry
    checker = dict(sample("unchanged")["status"], newestNewsId=123, observations=history,
                   lastFailedCheck={"checkedAt": "2027-07-07T07:00:00Z", "error": MARKER},
                   lastDataChangeAt="2027-07-07T07:10:00Z", lastPublishedAt="2027-07-07T07:11:00Z",
                   pendingChangeDetectedAt={hint(2): STAMP}, baselineDataVersion=1, candidateDataVersion=1)
    checker["lastSuccessfulSnapshot"].update(
        targetYear=2027, knownBandCount=50, observedBandCount=50, approvedYearChecksum="a"*64,
        baselineManifestSha256="b"*64, candidateDigest="c"*64, attachmentRevisions={"d"*64: "e"*64},
        newsArticles={"123": dict(year=2027, revision="a"*64, sourceFingerprint="b"*64, usage="REVIEW")},
        articleRecheckCursor=0)
    research = proposals()
    research["proposals"]["band_lab"].update(
        identityStatus="NETWORK_ERROR", spotifyStatus="MANUAL_REVIEW", researchAttempts=2,
        review=dict(note=MARKER, status="UNREVIEWED"), lastAttemptAt=STAMP)
    source = lab.LegacyLab()
    source.save(checker, research, dict(editorial=dict(schemaVersion=1, decisions=decisions),
                                        conflicts={}, originals={"note": MARKER}))
    return source


def advance(source, stamp=NEXT, news=124):
    data = source.capture(2027)
    checker = data["checker.json"]
    checker.update(lastCheckAt=stamp, lastSuccessfulCheckAt=stamp, newestNewsId=news)
    checker["lastSuccessfulSnapshot"]["checkedAt"] = stamp
    source.save(checker, data["research.json"], data["private.json"])


class Interrupted(Exception):
    pass


def interrupt(point):
    def trigger(stage):
        if stage == point:
            raise Interrupted(MARKER)
    return trigger


def evidence(case, result, note=""):
    if os.environ.get("RHZ_MIGRATION_MATRIX") == "1":
        print("LABROW " + json.dumps(dict(case=case, generation=result.generation, copies=result.available,
                                          status=result.status, detail=note)), flush=True)


class PrivateMigration(unittest.TestCase):
    def setUp(self):
        temp = tempfile.TemporaryDirectory()
        self.addCleanup(temp.cleanup)
        self.work = Path(temp.name)
        self.key, raw = generate_ed25519_keypair()
        self.public = public(raw)
        self.start()

    def start(self, name="store", count=3):
        self.home = self.work / name
        self.source = synthetic(count)
        self.store = self.restart()
        self.store.initialize(self.source, self.key)

    def restart(self):
        return lab.Migration(self.home, 2027, "production", self.public)

    def save(self, generation=0, hook=lab.noop):
        return self.store.migrate(self.source, self.key, generation, hook)

    def row(self, number=-1):
        with lab.transaction(self.store.reference) as db:
            return self.store._chain(db)[0][number]

    def path(self, side, number=-1):
        return self.store.folder(side, self.row(number))

    def verify(self, number, generation, status="VERIFIED", copies=("A", "B"), note=""):
        actual = self.restart().inspect()
        self.assertEqual((generation, status, copies), (actual.generation, actual.status, actual.available))
        self.assertEqual(actual.state is None, not copies)
        evidence(number, actual, note)
        return actual

    def test_initial_migration_repeat_and_full_process_restart(self):
        self.assertEqual("INITIALIZED", self.restart().inspect().status)
        state = self.source.capture(2027)
        self.assertEqual(self.save().state, state)
        self.verify(1, 1)
        self.assertEqual(self.save().state, state)
        self.verify(2, 1)
        advance(self.source)
        self.save(1)
        self.verify(3, 2)
        child = subprocess.run([sys.executable, "-B", str(Path(__file__).resolve()), str(self.home), self.public],
                               capture_output=True, timeout=60, check=True)
        self.assertEqual(b"", child.stderr)
        self.assertEqual(json.loads(child.stdout), [2, "VERIFIED", lab.inventory(self.source.capture(2027))])
        self.verify(4, 2, note="fresh Python process")
        for side in ("A", "B"):
            self.assertEqual(self.restart()._read(side, self.row()), self.source.capture(2027))
        self.verify(5, 2)
        self.save(2)
        self.assertEqual(len(list((self.home / "A").iterdir())), 2)
        self.verify(6, 2)

    def test_interruption_and_resumption_at_every_boundary(self):
        for number, stage in enumerate(STOPS, 7):
            with self.subTest(stage=stage):
                self.start(str(number))
                original = self.save()
                advance(self.source)
                with self.assertRaises(Interrupted):
                    self.save(1, interrupt(stage))
                committed = stage == "committed"
                before = self.verify(number, 2 if committed else 1, note=stage)
                self.assertEqual(before.state, self.source.capture(2027) if committed else original.state)
                self.store = self.restart()
                self.assertEqual(self.save(1).state, self.source.capture(2027))
                self.verify(15, 2, note=stage)

    def test_missing_corrupt_or_unreadable_files_and_repair(self):
        self.save()
        for case, side, name, payload in (
            (16, "A", None, None), (17, "B", None, None),
            (18, "A", "checker.json", b"{}"), (19, "B", "research.json", b"{}"),
            (20, "A", "private.json", None), (21, "B", "manifest.json", b'{"generation":1}'),
            (22, "A", "manifest.json", lab.encode(dict(self.row(), files={n: "0"*64 for n in lab.FILES}))),
            (23, "B", "manifest.json", b"\xff"), (43, "A", "unlisted.tmp", MARKER.encode())):
            with self.subTest(case=case):
                path = self.path(side)
                if name is None:
                    shutil.rmtree(path.parent)
                elif payload is None:
                    (path / name).unlink()
                else:
                    (path / name).write_bytes(payload)
                healthy = ("B",) if side == "A" else ("A",)
                result = self.verify(case, 1, "INVESTIGATE", healthy)
                self.assertEqual(result.state, self.source.capture(2027))
                with self.assertRaises(lab.Stop):
                    self.save(1)
                self.assertEqual(self.restart().repair(1).status, "VERIFIED")
                self.assertEqual(self.restart().inspect().state, result.state)

    def test_both_lost_and_no_implicit_initialization(self):
        self.save()
        for side in ("A", "B"):
            (self.path(side) / "source.json").write_bytes(b"broken")
        self.verify(24, 1, "NO_COPY", ())
        for side in ("A", "B"):
            shutil.rmtree(self.home / side)
        self.verify(25, 1, "NO_COPY", ())
        with self.assertRaises(lab.Stop):
            self.restart().repair(1)
        with self.assertRaises(lab.Stop):
            self.save(1)
        with self.assertRaises(FileExistsError):
            self.restart().initialize(self.source, self.key)

    def test_reference_missing_corrupted_or_incomplete(self):
        for reason in ("missing", "corrupt", "gap", "wrong key", "broken parent"):
            self.start(reason)
            self.save()
            advance(self.source)
            self.save(1)
            reader = self.restart()
            if reason == "missing":
                reader.reference.unlink()
            elif reason == "corrupt":
                reader.reference.write_bytes(b"broken")
            elif reason == "wrong key":
                reader.key = public(generate_ed25519_keypair()[1])
            elif reason == "gap":
                with lab.transaction(reader.reference) as db:
                    db.execute("DELETE FROM ledger WHERE generation=1")
            else:
                bad = lab.encode(lab.signed(dict(self.row(), parent="e"*64), self.key))
                with lab.transaction(reader.reference) as db:
                    db.execute("UPDATE ledger SET receipt=? WHERE generation=2", (bad,))
                    db.execute("UPDATE tip SET hash=?", (lab.digest(bad),))
            with self.assertRaisesRegex(lab.Stop, "REFERENCE"):
                reader.inspect()
            if reason == "missing":
                self.assertFalse(reader.reference.exists())
            evidence(26, lab.Recovery(None, (), None, "REFERENCE"), reason)

    def test_older_copies_never_win(self):
        self.save()
        advance(self.source)
        self.save(1)
        for number, old, healthy in ((27, "A", "B"), (28, "B", "A")):
            shutil.rmtree(self.path(old))
            self.assertTrue(self.path(old, 1).exists())
            result = self.verify(number, 2, "INVESTIGATE", (healthy,))
            self.assertEqual(result.state, self.source.capture(2027))
            self.restart().repair(2)
        for side in ("A", "B"):
            shutil.rmtree(self.path(side))
        self.verify(36, 2, "NO_COPY", ())

    def test_internally_consistent_fork_mixed_scope_version_parent(self):
        self.save()
        advance(self.source)
        self.save(1)
        for case in (29, 32, 33, 34, 35, 44):
            with self.subTest(case=case):
                folder = self.path("B")
                row = self.row()
                if case == 29:
                    divergent = self.source.capture(2027)
                    divergent["private.json"]["originals"]["note"] = "different"
                    row["files"] = lab.inventory(divergent)
                    (folder / "private.json").write_bytes(lab.encode(divergent["private.json"]))
                elif case == 32:
                    shutil.copyfile(self.path("B", 1) / "checker.json", folder / "checker.json")
                elif case == 33:
                    row["scope"].update(year=2028, festivalId="rhz-2028")
                elif case == 34:
                    row["scope"]["format"] = "future"
                elif case == 35:
                    row["parent"] = "f"*64
                else:
                    row["scope"]["channel"] = "archive_test"
                (folder / "manifest.json").write_bytes(lab.encode(row))
                self.verify(case, 2, "INVESTIGATE", ("A",))
                self.restart().repair(2)

    def test_higher_unconfirmed_and_replay_of_old_snapshot(self):
        self.save()
        previous = synthetic()
        advance(self.source)
        with self.assertRaises(Interrupted):
            self.save(1, interrupt("before_commit"))
        self.assertEqual(len(list((self.home / "B").iterdir())), 2)
        self.verify(30, 1)
        self.save(1)
        with self.assertRaisesRegex(lab.Stop, "ROLLBACK"):
            self.store.migrate(previous, self.key, 2)
        self.verify(31, 2, note="ROLLBACK")

    def test_simultaneous_writers_share_one_commit(self):
        self.save()
        advance(self.source)
        barrier = Barrier(2)

        def writer():
            return self.restart().migrate(self.source, self.key, 1,
                                          lambda s: barrier.wait(15) if s == "before_write" else None)

        with ThreadPoolExecutor(max_workers=2) as pool:
            jobs = [pool.submit(writer) for _ in range(2)]
            self.assertEqual([job.result().generation for job in jobs], [2, 2])
        self.assertEqual(len(list((self.home / "B").iterdir())), 2)
        self.verify(37, 2)

    def test_delayed_writer_and_idempotent_retry(self):
        self.save()
        advance(self.source)
        newer = synthetic()
        advance(newer, LATER, 125)

        def overtake(stage):
            if stage == "before_commit":
                self.restart().migrate(newer, self.key, 1)

        with self.assertRaisesRegex(lab.Stop, "STALE_WRITER"):
            self.save(1, overtake)
        self.assertEqual(self.verify(38, 2, note="STALE_WRITER").state, newer.capture(2027))
        self.restart().migrate(newer, self.key, 1)
        self.verify(39, 2)

    def test_changed_source_and_restore_while_writing(self):
        original = self.save()
        advance(self.source)

        def race(stage):
            if stage == "written_A":
                self.assertEqual(self.verify(41, 1), original)
            if stage == "before_commit":
                advance(self.source, LATER, 125)

        with self.assertRaisesRegex(lab.Stop, "SOURCE_CHANGED"):
            self.save(1, race)
        self.verify(40, 1, note="SOURCE_CHANGED")
        self.assertEqual(self.save(1).state["checker.json"]["newestNewsId"], 125)

    def test_interrupted_repair_keeps_good_copy(self):
        self.save()
        (self.path("B") / "private.json").unlink()
        with self.assertRaises(Interrupted):
            self.restart().repair(1, interrupt("writing_B"))
        self.verify(42, 1, "INVESTIGATE", ("A",))
        self.assertEqual(self.restart().repair(1).status, "VERIFIED")
        with self.assertRaises(lab.Stop):
            self.restart().repair(1)

    def test_corruption_after_readback_blocks_commit(self):
        self.save()
        advance(self.source)
        prior = self.path("A")

        def corrupt(stage):
            if stage == "before_commit":
                newer, = set(prior.parent.iterdir()) - {prior}
                (newer / "research.json").unlink()

        with self.assertRaisesRegex(lab.Stop, "READBACK"):
            self.save(1, corrupt)
        self.verify(45, 1)

    def test_history_decisions_revisions_time_change_and_research_after_restart(self):
        self.start("history", 540)
        expected = self.source.capture(2027)
        self.assertGreater(len(expected["source.json"]["comments"]), 1)
        self.assertNotIn(MARKER.encode(), lab.encode(expected["checker.json"]))
        self.assertNotIn(MARKER.encode(), lab.encode(expected["research.json"]))
        self.save()
        for side in ("A", "B"):
            self.assertEqual(lab.encode(self.restart()._read(side, self.row())), lab.encode(expected))
        restored = self.restart().inspect().state
        checker = CheckerStatus.from_dict(restored["checker.json"])
        decisions = restored["private.json"]["editorial"]["decisions"]
        observations = checker.observations
        for decision in ("APPROVED", "PENDING", "REJECTED"):
            self.assertEqual(180, sum(v["decision"] == decision for v in observations.values()))
        entries = [dict(changeKey=k, bandName="Testband") for k in observations]
        self.assertFalse(record_observations(checker, entries, decisions, 2027, NEXT)[1])
        new_band = "chg_rhz_2027_v2_new_band_0123456789ab"
        shift = "chg_rhz_2027_v2_time_change_0123456789ac"
        entries = [e for e in entries if e["changeKey"] != hint(1)] + [
            dict(changeKey=hint(540), details={"legacyKey": hint(1)}, bandName="Testband neu"),
            dict(changeId=new_band, bandName="Erstmeldung"),
            dict(changeId=shift, bandName="Testband", oldValue="18:00", newValue="18:15")]
        _, fresh, revisions = record_observations(checker, entries, decisions, 2027, NEXT)
        self.assertEqual(fresh, {hint(540), new_band, shift})
        self.assertEqual(revisions, [{"from": hint(1), "to": hint(540), "decisionTransferred": False}])
        self.assertEqual(checker.observations[hint(540)]["decision"], "PENDING")
        checker.last_check_at = checker.last_successful_check_at = NEXT
        checker.last_successful_snapshot["checkedAt"] = NEXT
        checker.last_result = "CHANGES_DETECTED_CANDIDATE_VALID"
        checker.pending_change_detected_at[shift] = NEXT
        self.source.save(checker.to_dict(), restored["research.json"], restored["private.json"])
        self.save(1)
        reloaded = self.restart().inspect().state
        self.assertEqual(lab.encode(reloaded), lab.encode(self.source.capture(2027)))
        live = CheckerStatus.from_dict(reloaded["checker.json"])
        self.assertFalse(record_observations(live, entries, decisions, 2027, LATER)[1])
        self.assertEqual(live.observations[hint(1)]["supersededBy"], hint(540))
        self.assertEqual(live.observations[hint(540)]["firstSeen"], STAMP)
        self.assertEqual(live.observations[hint(1)]["decision"], "APPROVED")
        self.assertEqual(live.observations[new_band]["firstSeen"], NEXT)
        self.assertEqual(live.pending_change_detected_at[shift], NEXT)
        self.assertEqual(543, len(live.observations))
        research = reloaded["research.json"]
        proposal = research["proposals"]["band_lab"]
        self.assertEqual(proposal["imageResearch"]["status"], "PENDING_RIGHTS_CLEARANCE")
        self.assertEqual(proposal["spotifyStatus"], "MANUAL_REVIEW")
        self.assertTrue(proposal["retryProtected"])
        self.assertEqual((proposal["identityStatus"], proposal["researchAttempts"]), ("NETWORK_ERROR", 2))
        (self.work / lab.legacy.FILES["research"]).write_bytes(lab.encode(research))
        with patch.object(band_research, "research_single_band", side_effect=AssertionError):
            result = band_research.run_band_research_batch(
                self.work, explicit_bands=[("Lab", "band_lab")], retry_incomplete=True, now_iso="2027-07-14T08:45:00Z")
        self.assertEqual(result.skipped_existing_band_ids, ["band_lab"])
        self.assertFalse(result.researched_band_ids)
        self.verify(46, 2, note="540 + 3, 0 duplicates, 0 research calls")

    def test_failed_attempt_does_not_replace_success(self):
        original = self.save().state
        checker = deepcopy(original["checker.json"])
        checker.update(lastCheckAt=NEXT, lastFailedCheck={"checkedAt": NEXT, "reason": MARKER},
                       lastResult="ERROR_BASELINE_PRESERVED")
        self.source.save(checker, original["research.json"], original["private.json"])
        self.save(1)
        restored = self.verify(47, 2).state["checker.json"]
        self.assertEqual(restored["lastSuccessfulSnapshot"], original["checker.json"]["lastSuccessfulSnapshot"])
        self.assertEqual(restored["lastSuccessfulCheckAt"], STAMP)
        self.assertEqual(restored["lastFailedCheck"], {"checkedAt": NEXT})

    def test_conflict_blocks_new_generation_and_missing_originals_are_unknown(self):
        self.save()
        scope = dict(schema=selection.VERSION, simulationOnly=True, festivalYear=2027, festivalId="rhz-2027",
                     sequence=1, parent="a"*64, channel="production", observer=self.public,
                     reviewer=public(generate_ed25519_keypair()[1]), signer=public(generate_ed25519_keypair()[1]))
        ledger = selection.SelectionLab(self.work / "selection.sqlite", scope)
        ledger.initialize()
        ledger.begin(1, 1, STAMP, "schedule")
        with self.assertRaisesRegex(selection.Hold, "IDENTITY_CONFLICT"):
            ledger.begin(1, 1, NEXT, "workflow_dispatch")
        with self.assertRaisesRegex(selection.Hold, "IDENTITY_CONFLICT"):
            selection.SelectionLab(ledger.path, scope).ticket(LATER)
        with lab.transaction(ledger.path) as db:
            for run, attempt, start, event in db.execute("SELECT run,attempt,start,event FROM runs WHERE conflict=1"):
                self.source.private["conflicts"][f"{run}/{attempt}"] = dict(start=start, event=event, scope=scope)
        self.save(1)
        self.verify(48, 2, "IDENTITY_CONFLICT")
        self.source.private["conflicts"].clear()
        with self.assertRaisesRegex(lab.Stop, "IDENTITY_CONFLICT"):
            self.save(2)
        self.start("missing")
        self.save()
        self.source.private["editorial"] = None
        with self.assertRaisesRegex(lab.Stop, "LOST_EDITORIAL"):
            self.save(1)
        self.home = self.work / "incomplete"
        self.store = self.restart()
        self.store.initialize(self.source, self.key)
        self.save()
        self.verify(49, 1, "INCOMPLETE")

    def test_wrong_origin_empty_state_bad_comment_and_decision_mismatch(self):
        with self.assertRaisesRegex(lab.Stop, "EMPTY_CHECKPOINT"):
            lab.LegacyLab().capture(2027)
        advance(self.source)
        with self.assertRaisesRegex(lab.Stop, "ORIGIN"):
            self.save()
        self.start("comments", 540)
        saved = deepcopy(self.source.comments[1])
        for attribute, bad in (("body", "bad"), ("user", {"login": "foreign"}), ("issue_url", "wrong")):
            self.source.comments[1][attribute] = bad
            with self.assertRaises(ValueError):
                self.save()
            self.source.comments[1] = deepcopy(saved)
        self.source.private["editorial"]["decisions"][hint(1)] = "REJECTED"
        with self.assertRaisesRegex(lab.Stop, "EDITORIAL_MISMATCH"):
            self.save()
        self.verify(50, 0, "INITIALIZED", ())

    def test_missing_research_or_selection_evidence_never_means_empty(self):
        for name in ("research", "selection"):
            source = lab.LegacyLab()
            data = self.source.capture(2027)
            if name == "selection":
                data["private.json"]["conflicts"] = None
            source.save(data["checker.json"], None if name == "research" else data["research.json"],
                        data["private.json"])
            self.home = self.work / name
            store = self.restart()
            store.initialize(source, self.key)
            store.migrate(source, self.key, 0)
            self.verify(51, 1, "INCOMPLETE", note=name)
            with self.assertRaisesRegex(lab.Stop, "INCOMPLETE"):
                store.migrate(source, self.key, 1)

    def test_lost_fields_and_ambiguous_clocks_block_forward_import(self):
        self.save()
        for code in ("LOST_ARTICLE", "LOST_ORIGINAL", "LOST_ATTEMPTS", "AMBIGUOUS_CHECK",
                     "PENDING_CHANGED", "FALSE_SUCCESS", "REVISION_CYCLE"):
            with self.subTest(code=code):
                source = synthetic()
                data = source.capture(2027)
                check = data["checker.json"]
                check.update(lastCheckAt=NEXT, lastSuccessfulCheckAt=NEXT)
                check["lastSuccessfulSnapshot"]["checkedAt"] = NEXT
                if code == "LOST_ARTICLE":
                    check["lastSuccessfulSnapshot"]["newsArticles"].clear()
                elif code == "LOST_ORIGINAL":
                    data["private.json"]["originals"].clear()
                elif code == "LOST_ATTEMPTS":
                    data["research.json"]["proposals"]["band_lab"].pop("researchAttempts")
                elif code == "AMBIGUOUS_CHECK":
                    check.update(lastCheckAt=STAMP, lastSuccessfulCheckAt=STAMP, newestNewsId=125)
                    check["lastSuccessfulSnapshot"]["checkedAt"] = STAMP
                elif code == "PENDING_CHANGED":
                    check["pendingChangeDetectedAt"][hint(2)] = NEXT
                elif code == "FALSE_SUCCESS":
                    check.update(lastResult="ERROR_BASELINE_PRESERVED", lastFailedCheck={"checkedAt": NEXT})
                else:
                    for idx in (0, 1):
                        check["observations"][hint(idx)].update(supersedes=hint(1-idx), supersededBy=hint(1-idx))
                source.save(check, data["research.json"], data["private.json"])
                with self.assertRaisesRegex(lab.Stop, code):
                    self.store.migrate(source, self.key, 1)
                self.verify(52, 1, note=code)

    def test_orphan_comment_not_authoritative_and_incomplete_first_write(self):
        with self.assertRaises(Interrupted):
            self.save(0, interrupt("written_A"))
        self.verify(53, 0, "INITIALIZED", ())
        self.save()
        self.source.request("POST", "comments", {"body": MARKER})
        self.assertEqual(self.save(1).generation, 1)
        self.verify(54, 1)

    def confirmed(self, number, expected):
        reader = self.restart()
        result = reader.inspect()
        self.assertEqual((number, ("A", "B"), "VERIFIED"),
                         (result.generation, result.available, result.status))
        self.assertEqual(lab.encode(result.state), lab.encode(expected))
        row = self.row()
        for side in result.available:
            self.assertEqual(lab.encode(reader._read(side, row)), lab.encode(expected))
        return result.state

    def import_state(self, data, number):
        self.source.save(data["checker.json"], data["research.json"], data["private.json"])
        self.save(number)
        return self.confirmed(number + 1, self.source.capture(2027))

    def follow_up(self, state, stamp, *, failed=False):
        data = deepcopy(state)
        checker = data["checker.json"]
        checker["lastCheckAt"] = stamp
        if failed:
            checker.update(lastResult="ERROR_BASELINE_PRESERVED", lastError=MARKER,
                           lastFailedCheck={"checkedAt": stamp, "reason": MARKER, "requests": [MARKER]})
        else:
            checker.update(lastResult="NO_CHANGES", lastSuccessfulCheckAt=stamp)
            checker["lastSuccessfulSnapshot"]["checkedAt"] = stamp
        return data

    def reject_then_resume(self, name, mutate, reason, *, success=False, early=None):
        self.start(name)
        if early:
            self.source.private["editorial"]["decisions"].update(early)
            self.home = self.work / (name + "-origin")
            self.store = self.restart()
            self.store.initialize(self.source, self.key)
        first = self.save().state
        reference = self.store.reference.read_bytes()
        contents = {p.relative_to(self.home): p.read_bytes() for p in self.home.rglob("*.json")}
        candidate = self.follow_up(first, NEXT, failed=not success)
        mutate(candidate)
        self.source.save(candidate["checker.json"], candidate["research.json"], candidate["private.json"])
        with self.assertRaisesRegex(lab.Stop, reason):
            self.save(1)
        self.store = self.restart()
        self.confirmed(1, first)
        self.assertEqual(self.store.reference.read_bytes(), reference)
        self.assertEqual(contents, {p.relative_to(self.home): p.read_bytes() for p in self.home.rglob("*.json")})
        # The authoritative old source may have to be recovered too. Use its intact state.
        self.source = lab.LegacyLab()
        return self.import_state(self.follow_up(first, LATER), 1)

    def test_failed_check_preserves_entire_projected_business_state(self):
        for name, change in (
                ("pending", lambda c: c["pendingChangeDetectedAt"].clear()),
                ("present", lambda c: c["observations"][hint(2)].update(present=False)),
                ("news", lambda c: c.update(newestNewsId=999)),
                ("change", lambda c: c.update(lastDataChangeAt=NEXT)),
                ("candidate", lambda c: c.update(candidateDataVersion=2)),
                ("published", lambda c: c.update(lastPublishedAt=NEXT)),
                ("baseline", lambda c: c.update(baselineDataVersion=2)),
                ("extra", lambda c: c["pendingChangeDetectedAt"].update({hint(1): STAMP}))):
            with self.subTest(name=name):
                self.reject_then_resume(name, lambda d: change(d["checker.json"]), "FAILED_CHECK_CHANGED_STATE")

    def test_spotify_and_image_review_survive_failures_and_successes(self):
        for name, change, reason in (
                ("spotify", lambda p: p.pop("spotifyStatus"), "LOST_RESEARCH_FIELD"),
                ("rights", lambda p: p["imageResearch"].pop("status"), "LOST_IMAGE_STATUS"),
                ("invented", lambda p: p.update(spotifyStatus="VERIFIED_CANDIDATE"), "UNPROVEN_RESEARCH"),
                ("clock", lambda p: p.update(researchAttempts=3, imageResearch={"status": "NO_SOURCE_FOUND"}),
                 "UNPROVEN_RESEARCH")):
            for success in (True, False):
                with self.subTest(name=name, success=success):
                    def modify(data):
                        change(data["research.json"]["proposals"]["band_lab"])
                    self.reject_then_resume(name + str(success), modify, reason, success=success)

    def test_separate_research_attempt_review_and_later_success(self):
        first = self.save().state
        failed = self.follow_up(first, NEXT, failed=True)
        research = failed["research.json"]
        research["updatedAt"] = NEXT
        research["proposals"]["band_lab"].update(researchAttempts=3, researchedAt=NEXT,
                                                   lastAttemptAt=NEXT, identityStatus="UNIQUE",
                                                   spotifyStatus="VERIFIED_CANDIDATE")
        second = self.import_state(failed, 1)
        self.assertEqual(second["research.json"], research)
        self.assertNotIn(MARKER.encode(), lab.encode(second["checker.json"]))
        review = deepcopy(second)
        review["research.json"]["updatedAt"] = LATER
        review["research.json"]["proposals"]["band_lab"].update(
            status="REJECTED", review={"status": "REJECTED"}, lastUpdatedAt=LATER)
        third = self.import_state(review, 2)
        self.assertEqual(third["checker.json"], second["checker.json"])
        success = self.follow_up(third, LATER)
        c = success["checker.json"]
        c.update(newestNewsId=124, lastPublishedAt=LATER, lastDataChangeAt=LATER, candidateDataVersion=2)
        c["pendingChangeDetectedAt"].clear()
        c["observations"][hint(2)]["present"] = False
        fourth = self.import_state(success, 3)
        self.assertEqual(fourth["checker.json"], c)

    def test_actual_monitor_failure_projection_and_retry(self):
        import time_observer_fixture as tim
        order = self.work / "order"
        order.mkdir()
        trial = tim.Trial(order).monitor((15,))
        raw = trial.report["status"]
        missing = order / "missing"
        missing.mkdir()
        current = order / "state.json"
        current.write_bytes(lab.encode(raw))
        result = tim.execute_check(trial.base, tim.gate.SCHEMA, order / "out", state_file=current,
                                   fixture_dir=missing, editorial_file=trial.editorial, now_iso=NEXT)
        self.assertEqual(result.exit_code, 1)
        failed = result.status.to_dict()
        self.assertEqual(failed["lastResult"], "ERROR_BASELINE_PRESERVED")
        self.assertEqual({k for k in raw.keys() | failed.keys() if raw.get(k) != failed.get(k)},
                         {"lastCheckAt", "lastError", "lastFailedCheck", "lastResult"})
        self.source = lab.LegacyLab()
        self.source.save(raw, {"schemaVersion": 1, "proposals": {}},
                         dict(editorial=json.loads(trial.editorial.read_bytes()), conflicts={}, originals={}))
        self.home = self.work / "monitor"
        self.store = self.restart()
        self.store.initialize(self.source, self.key)
        first = self.save().state
        self.assertTrue(first["checker.json"]["pendingChangeDetectedAt"])
        second = self.import_state({**first, "checker.json": failed}, 1)
        prior, now = first["checker.json"], second["checker.json"]
        self.assertEqual({k for k in prior.keys() | now.keys() if prior.get(k) != now.get(k)},
                         {"lastCheckAt", "lastFailedCheck", "lastResult"})
        self.assertEqual(now["lastFailedCheck"], {"checkedAt": NEXT})
        self.import_state(self.follow_up(second, LATER, failed=True), 2)

    def apply_observations(self, data, entries, when):
        path = self.work / "decisions.json"
        path.write_bytes(lab.encode(data["private.json"]["editorial"]))
        live = CheckerStatus.from_dict(data["checker.json"])
        decisions = lab.load_decisions(path, live.observations)
        _, fresh, revisions = record_observations(live, entries, decisions, 2027, when)
        data["checker.json"]["observations"] = live.observations
        return fresh, revisions

    def test_unobserved_approvals_and_vetoes_cannot_be_removed_or_replaced(self):
        key = hint(99)
        for success in (True, False):
            for decision, opposite in (("APPROVED", "REJECTED"), ("REJECTED", "APPROVED")):
                for remove in (True, False):
                    name = f"pending-{success}-{decision}-{remove}"
                    with self.subTest(name=name):
                        def modify(data):
                            register = data["private.json"]["editorial"]["decisions"]
                            if remove:
                                del register[key]
                            else:
                                register[key] = opposite
                        reason = "LOST_REGISTER_ENTRY" if remove else "UNPROVEN_REPLACEMENT"
                        restored = self.reject_then_resume(name, modify, reason, success=success,
                                                           early={key: decision})
                        self.assertNotIn(key, restored["checker.json"]["observations"])
                        self.apply_observations(restored, [dict(changeKey=key)], LATER)
                        self.assertEqual(restored["checker.json"]["observations"][key]["decision"], decision)

    def test_first_sighting_does_not_authorize_replacement(self):
        key = hint(98)

        def replace_and_observe(data):
            data["private.json"]["editorial"]["decisions"][key] = "APPROVED"
            self.apply_observations(data, [dict(changeKey=key)], NEXT)

        self.reject_then_resume("unproven", replace_and_observe, "UNPROVEN_REPLACEMENT",
                                success=True, early={key: "REJECTED"})

    def test_backdated_change_does_not_prove_a_new_decision(self):
        def backdate(data):
            data["private.json"]["editorial"]["decisions"][hint(1)] = "REJECTED"
            self.apply_observations(data, [dict(changeKey=hint(1))], STAMP)
        self.reject_then_resume("backdate", backdate, "UNPROVEN_TRANSITION", success=True)

    def test_predecisions_first_sighting_proven_reversal_and_new_revision(self):
        approved, rejected, revision = hint(100), hint(101), hint(102)
        initial = self.save().state
        update = self.follow_up(initial, NEXT, failed=True)
        update["private.json"]["editorial"]["decisions"].update({approved: "APPROVED", rejected: "REJECTED"})
        stored = self.import_state(update, 1)
        first = self.follow_up(stored, LATER)
        entries = [dict(changeKey=k) for k in (approved, rejected)]
        self.assertEqual(self.apply_observations(first, entries, LATER)[0], {approved, rejected})
        seen = self.import_state(first, 2)
        for key in (approved, rejected):
            row = seen["checker.json"]["observations"][key]
            self.assertEqual(row["decision"], update["private.json"]["editorial"]["decisions"][key])
            self.assertEqual(row["decisionHistory"][0]["from"], "PENDING")
        when = "2027-07-07T09:00:00Z"
        changed = self.follow_up(seen, when)
        changed["private.json"]["editorial"]["decisions"].update({approved: "REJECTED", rejected: "APPROVED"})
        self.assertFalse(self.apply_observations(changed, entries, when)[0])
        confirmed = self.import_state(changed, 3)
        for key in (approved, rejected):
            row = confirmed["checker.json"]["observations"][key]
            self.assertEqual(row["decisionHistory"][-1], {"from": seen["checker.json"]["observations"][key]["decision"],
                                                        "to": row["decision"], "at": when})
            self.assertEqual(len(row["decisionHistory"]), 2)
        later = "2027-07-07T09:15:00Z"
        revised = self.follow_up(confirmed, later)
        entry = dict(changeKey=revision, details={"legacyKey": rejected})
        fresh, changes = self.apply_observations(revised, [entry], later)
        self.assertEqual(fresh, {revision})
        self.assertFalse(changes[0]["decisionTransferred"])
        final = self.import_state(revised, 4)
        self.assertEqual(final["checker.json"]["observations"][revision]["decision"], "PENDING")
        self.assertEqual(final["checker.json"]["observations"][rejected]["decision"], "APPROVED")

    def test_revision_requires_its_own_new_decision_history(self):
        for index in (0, 1):
            old, new = hint(index), hint(200 + index)
            entry = dict(changeKey=new, details={"legacyKey": old})

            def decide(data, stamp):
                decisions = data["private.json"]["editorial"]["decisions"]
                decisions[new] = decisions[old]
                self.apply_observations(data, [entry], stamp)

            def copy_prior(data):
                decide(data, NEXT)
                rows = data["checker.json"]["observations"]
                rows[new]["decisionHistory"] = deepcopy(rows[old]["decisionHistory"])

            resumed = self.reject_then_resume("revision-" + str(index), copy_prior,
                                              "UNPROVEN_REVISION", success=True)
            stamp = "2027-07-07T09:00:00Z"
            separate = self.follow_up(resumed, stamp)
            decide(separate, stamp)
            restored = self.import_state(separate, 2)
            rows = restored["checker.json"]["observations"]
            self.assertEqual(rows[new]["decisionHistory"],
                             [{"from": "PENDING", "to": rows[old]["decision"], "at": stamp}])
            self.assertEqual(rows[new]["firstSeen"], STAMP)

    def decision_baseline(self, approved=False, mixed=False):
        first = self.save().state
        second = self.follow_up(first, NEXT)
        research = second["research.json"]
        if mixed:
            other = deepcopy(research["proposals"]["band_lab"])
            other["bandId"] = "band_pending"
            research["proposals"]["band_pending"] = other
        item = research["proposals"]["band_lab"]
        profile = dict(bandId="band_lab", name="Testgruppe", countryCode="DE",
                       description=MARKER, spotifyStatus="MANUAL_REVIEW")
        item.update(bandName=profile["name"], proposedProfile=profile,
                    proposalContentSha256=band_research.compute_proposal_content_sha256(profile))
        if approved:
            band_research.approve_proposal(research, "band_lab", "Test", now_iso=NEXT)
        else:
            band_research.reject_proposal(research, "band_lab", "Test", "Testveto", now_iso=NEXT)
        research["updatedAt"] = NEXT
        state = self.import_state(second, 1)
        self.assertEqual(band_research.verify_proposal_approval(item, "band_lab")[0], approved)
        projected = state["research.json"]["proposals"]["band_lab"]
        self.assertFalse(band_research.verify_proposal_approval(projected, "band_lab")[0])
        self.assertNotIn(MARKER.encode(), lab.encode(state["research.json"]))
        return state, research

    def refuse_research(self, first, data, reason):
        ref = self.store.reference.read_bytes()
        files = {f.relative_to(self.home): f.read_bytes() for f in self.home.rglob("*.json")}
        self.source.save(data["checker.json"], data["research.json"], data["private.json"])
        with self.assertRaisesRegex(lab.Stop, reason):
            self.save(2)
        # Reconstruct the verified state with only the installation and the public key.
        child = subprocess.run([sys.executable, "-B", str(Path(__file__).resolve()), str(self.home), self.public],
                               capture_output=True, timeout=60, check=True)
        self.assertEqual(child.stderr, b"")
        self.assertEqual(json.loads(child.stdout), [2, "VERIFIED", lab.inventory(first)])
        self.store = self.restart()
        restored = self.confirmed(2, first)
        self.assertEqual(self.store.reference.read_bytes(), ref)
        self.assertEqual(files, {f.relative_to(self.home): f.read_bytes() for f in self.home.rglob("*.json")})
        self.assertEqual(restored["research.json"], first["research.json"])
        self.assertTrue(restored["research.json"]["proposals"]["band_lab"]["retryProtected"])
        self.source = lab.LegacyLab()
        clean = self.follow_up(restored, "2027-07-07T10:00:00Z")
        resumed = self.import_state(clean, 2)
        self.assertEqual(resumed["research.json"], first["research.json"])

    def test_decided_research_never_silently_returns_to_pending(self):
        for approved in (True, False):
            with self.subTest(approved=approved):
                self.start("reset-" + str(approved))
                first, _ = self.decision_baseline(approved)
                data = self.follow_up(first, LATER)
                item = data["research.json"]["proposals"]["band_lab"]
                item.update(status="PENDING_REVIEW", review={"status": "UNREVIEWED"})
                self.refuse_research(first, data, "LOST_REVIEW")

    def test_decided_research_requires_consistent_review(self):
        for approved in (True, False):
            for missing in (True, False):
                with self.subTest(approved=approved, missing=missing):
                    self.start(f"pair-{approved}-{missing}")
                    first, _ = self.decision_baseline(approved)
                    data = self.follow_up(first, LATER)
                    item = data["research.json"]["proposals"]["band_lab"]
                    item["review"] = {} if missing else {"status": "REJECTED" if approved else "APPROVED"}
                    self.refuse_research(first, data, "REVIEW_MISMATCH")

    def test_success_or_retry_cannot_reverse_a_research_decision(self):
        for approved in (True, False):
            for mode in ("silent", "attempt", "failed-attempt"):
                with self.subTest(approved=approved, mode=mode):
                    self.start(f"flip-{approved}-{mode}")
                    first, _ = self.decision_baseline(approved)
                    data = self.follow_up(first, LATER, failed=mode == "failed-attempt")
                    item = data["research.json"]["proposals"]["band_lab"]
                    item["status"] = item["review"]["status"] = "REJECTED" if approved else "APPROVED"
                    if mode != "silent":
                        item.update(researchAttempts=3, lastAttemptAt=LATER)
                        data["research.json"]["updatedAt"] = LATER
                    self.refuse_research(first, data, "REVIEW_CLOCK")

    def test_projected_timestamp_cannot_prove_a_reversal(self):
        for approved in (True, False):
            with self.subTest(approved=approved):
                self.start("timestamp-" + str(approved))
                first, _ = self.decision_baseline(approved)
                data = self.follow_up(first, LATER)
                item = data["research.json"]["proposals"]["band_lab"]
                item["status"] = item["review"]["status"] = "REJECTED" if approved else "APPROVED"
                item["lastUpdatedAt"] = data["research.json"]["updatedAt"] = LATER
                self.refuse_research(first, data, "REJECTION_PROOF" if approved else "APPROVAL_PROOF")

    def test_approval_is_bound_to_original_identity_hash_and_time(self):
        for fault, reason in (("hash", "PROFILE_HASH"), ("profile", "APPROVAL_PROOF"),
                              ("identity", "APPROVAL_PROOF"), ("backdated", "REVIEW_CLOCK"),
                              ("time", "REVIEW_CLOCK"), ("stale", "STALE_PROFILE_HASH")):
            with self.subTest(fault=fault):
                self.start(fault)
                first, raw = self.decision_baseline()
                data = self.follow_up(first, LATER)
                raw["updatedAt"] = LATER
                item = band_research.approve_proposal(raw, "band_lab", "Test", now_iso=NEXT if fault == "backdated" else LATER)
                if fault in ("hash", "profile"):
                    item["proposedProfile"]["description"] = "changed"
                    if fault == "profile":
                        item["proposalContentSha256"] = band_research.compute_proposal_content_sha256(item["proposedProfile"])
                if fault == "identity":
                    item["review"]["approvedBandId"] = "band_other"
                if fault == "time":
                    item["review"]["reviewedAt"] = NEXT
                data["research.json"] = raw
                if fault == "stale":
                    projected = lab.legacy.public_state("research", raw)
                    projected["proposals"]["band_lab"]["proposedProfile"]["countryCode"] = "FR"
                    data["research.json"] = projected
                self.refuse_research(first, data, reason)

    def test_old_approval_cannot_follow_edited_content(self):
        for forged in (True, False):
            with self.subTest(forged=forged):
                self.start("edit-" + str(forged))
                first, raw = self.decision_baseline(approved=True)
                data = self.follow_up(first, LATER)
                raw["updatedAt"] = LATER
                item = band_research.edit_proposal(raw, "band_lab", {"countryCode": "FR"}, now_iso=LATER)
                self.assertEqual("APPROVAL_INVALIDATED", item["status"])
                self.assertFalse(band_research.verify_proposal_approval(item, "band_lab")[0])
                data["research.json"]["updatedAt"] = LATER
                projected = data["research.json"]["proposals"]["band_lab"]
                projected.update(lastUpdatedAt=LATER, proposalContentSha256=item["proposalContentSha256"])
                if forged:
                    projected["proposedProfile"]["countryCode"] = "FR"
                self.refuse_research(first, data, "APPROVAL_PROOF")

    def test_approval_reassessment_and_applied_review_after_restart(self):
        first, raw = self.decision_baseline(mixed=True)
        data = self.follow_up(first, LATER)
        item = band_research.approve_proposal(raw, "band_lab", "Test", now_iso=LATER)
        raw["updatedAt"] = LATER
        data["research.json"] = raw
        third = self.import_state(data, 2)
        self.assertTrue(band_research.verify_proposal_approval(item, "band_lab")[0])
        applied_at = "2027-07-07T09:00:00Z"
        applied = self.follow_up(third, applied_at)
        # Reproduce the marker written by the package importer after successful verification.
        item["status"] = "APPLIED"
        item["lastUpdatedAt"] = raw["updatedAt"] = applied_at
        self.assertTrue(band_research.verify_proposal_approval(item, "band_lab", allow_applied=True)[0])
        applied["research.json"] = raw
        fourth = self.import_state(applied, 3)
        projected = fourth["research.json"]["proposals"]["band_lab"]
        self.assertEqual((projected["status"], projected["review"]["status"]), ("APPLIED", "APPROVED"))
        self.assertFalse(band_research.verify_proposal_approval(projected, "band_lab", allow_applied=True)[0])
        self.store = self.restart()
        fifth = self.import_state(self.follow_up(fourth, "2027-07-07T09:15:00Z", failed=True), 4)
        later = "2027-07-07T09:30:00Z"
        reversal = self.follow_up(fifth, later)
        band_research.reject_proposal(raw, "band_lab", "Test", "Neubewertung", now_iso=later)
        raw["updatedAt"] = later
        reversal["research.json"] = raw
        final = self.import_state(reversal, 5)
        for state in (third, fourth, fifth, final):
            self.assertEqual(state["research.json"]["proposals"]["band_pending"],
                             first["research.json"]["proposals"]["band_pending"])
            self.assertEqual(state["private.json"]["editorial"], first["private.json"]["editorial"])
        self.assertEqual(final["research.json"]["proposals"]["band_lab"]["status"], "REJECTED")

    def test_applied_requires_prior_approval_and_original_binding(self):
        for approved in (True, False):
            with self.subTest(approved=approved):
                self.start("applied-" + str(approved))
                first, _ = self.decision_baseline(approved)
                data = self.follow_up(first, LATER)
                projected = data["research.json"]["proposals"]["band_lab"]
                projected.update(status="APPLIED", review={"status": "APPROVED"}, lastUpdatedAt=LATER)
                data["research.json"]["updatedAt"] = LATER
                self.refuse_research(first, data, "APPLICATION_PROOF")

    def test_independent_retry_then_edit_then_explicit_new_approval(self):
        first, raw = self.decision_baseline(approved=True)
        data = self.follow_up(first, LATER, failed=True)
        when = "2027-07-07T08:39:00Z"
        raw["updatedAt"] = when
        item = raw["proposals"]["band_lab"]
        item.update(researchAttempts=3, lastAttemptAt=when)
        data["research.json"] = raw
        third = self.import_state(data, 2)
        self.assertEqual(third["research.json"]["proposals"]["band_lab"]["review"]["status"], "APPROVED")
        band_research.edit_proposal(raw, "band_lab", {"countryCode": "FR"}, now_iso="2027-07-07T08:53:00Z")
        self.assertFalse(band_research.verify_proposal_approval(item, "band_lab")[0])
        reviewed = "2027-07-07T09:00:00Z"
        band_research.approve_proposal(raw, "band_lab", "Zweite Prüfung", now_iso=reviewed)
        self.assertTrue(band_research.verify_proposal_approval(item, "band_lab")[0])
        raw["updatedAt"] = reviewed
        update = self.follow_up(third, "2027-07-07T09:15:00Z")
        update["research.json"] = raw
        final = self.import_state(update, 3)
        current = final["research.json"]["proposals"]["band_lab"]
        self.assertEqual(current["proposedProfile"]["countryCode"], "FR")
        self.assertNotEqual(current["proposalContentSha256"],
                            first["research.json"]["proposals"]["band_lab"]["proposalContentSha256"])

    def test_private_artifacts_storage_restore_and_diagnosis_failures(self):
        self.save()
        advance(self.source)
        for mode in ("success", "storage", "diagnosis", "restore"):
            run = self.work / mode
            run.mkdir()

            def worker(private):
                (private / "unfinished.tmp").write_text(MARKER, encoding="utf-8")
                if mode == "success":
                    self.assertIn(MARKER, self.restart().inspect().state["private.json"]["originals"]["note"])
                    return private_worker("unchanged")(private)
                if mode == "restore":
                    self.store.reference.unlink()
                    return self.restart().inspect()
                if mode == "diagnosis":
                    (private / "failure.txt").mkdir()
                self.save(1, interrupt("writing_B"))
                self.fail("interruption expected")

            out = StringIO()
            err = StringIO()
            with redirect_stdout(out), redirect_stderr(err):
                receipt = privacy.simulate(run, worker)
            self.assertEqual((out.getvalue(), err.getvalue()), ("", ""))
            self.assertNotIn(MARKER, str(receipt))
            if mode != "success":
                self.assertEqual(receipt, privacy.UNAVAILABLE)
                self.assertFalse((run / "public").exists())
                if mode == "diagnosis":
                    self.assertTrue((run / "private" / "diagnosis-unavailable.txt").is_file())
            else:
                with ZipFile(run / "public" / "monitor-status.zip") as archive:
                    self.assertEqual(archive.namelist(), ["status.json"])
                    self.assertNotIn(MARKER.encode(), archive.read("status.json"))
        self.assertFalse(list(self.home.rglob("*.zip")))


if __name__ == "__main__":
    # A fresh interpreter gets only the simulated installation and the verification key.
    result = lab.Migration(Path(sys.argv[1]), 2027, "production", sys.argv[2]).inspect()
    print(json.dumps([result.generation, result.status, lab.inventory(result.state)]))

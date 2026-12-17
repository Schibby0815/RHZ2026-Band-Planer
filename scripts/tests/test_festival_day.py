"""Local festival rehearsal. All public-source responses, credentials and deployments are fixtures."""
import json
from datetime import datetime
import os
from copy import deepcopy
from pathlib import Path
import shutil
import sqlite3
import tempfile
import unittest
from unittest.mock import Mock, patch

import time_observer_fixture as fixtures
from release_runner_fixture import catalog, make_trust, observe, public, read_catalog
from rockharz_checker import release_checkpoint as state, release_gate as gate, release_site as site
from rockharz_checker import source_provenance as source, time_observer as rule
from rockharz_checker.band_research import ResearchHttpResponse
from rockharz_checker.github_reader import EvidenceError, Reader
from rockharz_checker.monitor_freshness import freshness
from rockharz_checker.release_provenance import monitor_artifact, signed
from rockharz_checker.runner import execute_check
from rockharz_checker.signing import SigningError, generate_ed25519_keypair, sign_bytes_ed25519


def utc(clock):
    return "2027-07-07T" + clock + "Z"


def record(name, data):
    if os.getenv("RHZ_FESTIVAL_PROOF") == "1":
        destination = gate.ROOT / "build" / ("festival-" + name + ".json")
        destination.write_bytes(gate.canonical(data))


class OfflineResearch:
    """Empty synthetic search responses. Any unexpected interface fails locally."""
    def fetch_json(self, url):
        data = {"artists": [], "search": [], "results": {"bindings": []}}
        return ResearchHttpResponse(url, url, 200, "application/json", json.dumps(data), utc("08:00:00")), data


class FestivalDayTest(unittest.TestCase):
    def setUp(self):
        temp = tempfile.TemporaryDirectory()
        self.addCleanup(temp.cleanup)
        self.work = Path(temp.name)
        self.notes = []

    def test_festival_clock_and_manual_recovery(self):
        runs = []
        def completed(clock, event, complete):
            runs.append(dict(completedAt=utc(clock), event=event, result="success", completeSources=complete))

        completed("10:00:00", "schedule", True)
        def check(clock, data, automatic, last):
            result = freshness(utc(clock), "festival", runs)
            self.assertEqual((data, automatic, utc(last)), (result["sourceFreshness"],
                             result["automaticFreshness"], result["lastCompleteComparison"]))
            self.notes.append(result)

        for clock in ("10:15:00", "10:29:59"):
            check(clock, "RECENT", "RECENT", "10:00:00")
        for clock in ("10:30:00", "10:45:00", "11:00:00"):
            check(clock, "STALE", "STALE", "10:00:00")
        completed("11:01:00", "workflow_dispatch", False)
        check("11:01:00", "STALE", "STALE", "10:00:00")
        completed("11:03:00", "workflow_dispatch", True)
        check("11:03:00", "RECENT", "STALE", "11:03:00")
        completed("11:05:00", "workflow_dispatch", False)
        check("11:05:00", "RECENT", "STALE", "11:03:00")
        completed("11:15:00", "schedule", True)
        check("11:15:00", "RECENT", "RECENT", "11:15:00")
        record("clock", self.notes)

    def start_channel(self):
        self.authority = self.work / "authority"
        self.monitor = self.work / "comparison"
        self.editorial = self.work / "editorial.json"
        fixtures.write(self.editorial, {"schemaVersion": 1, "decisions": {}})
        (self.signer, s), (self.reviewer, r), (self.checkpoint, c), (self.observer, o) = [
            generate_ed25519_keypair() for _ in range(4)]
        self.trust = make_trust("production", public(s), public(r), "festival-test-only", public(c), public(o))
        self.objects, self.refs, self.host = (self.work / n for n in ("objects", "references", "hosting"))
        state.create_store(self.objects, references=False)
        state.create_store(self.refs, references=True)
        state.provision(self.refs, self.trust)
        self.head = state.head(self.refs, self.trust)
        gate.initialize(self.authority, "production", public(r), public(s), self.trust.key_id, self.editorial)
        self.base = gate.bootstrap("production")
        inputs = self.work / "synthetic-input"
        inputs.mkdir()
        self.fixture = fixtures.Trial(inputs)
        self.tree = self.work / "test-tree.json"
        catalog(self.tree)
        tree, commit = read_catalog(self.tree)
        for key, value in (("git_tree", tree), ("revision", commit)):
            self.enterContext(patch.object(source, key, return_value=value))
        self.sequence = 1
        self.run_id = 100

    def sources(self, moves, replacement=None):
        if replacement is None:
            replacement = getattr(self, "replacement_announced", False)
        self.fixture.monitor(moves, replacement=replacement)
        self.source_dir = self.fixture.work / "sources"
        if replacement:
            for name in ("bands.json", "posts.json"):
                path = self.source_dir / name
                raw = path.read_text(encoding="utf-8")
                path.write_text(raw.replace("Sodom", "Laborband Nordlicht"), encoding="utf-8")

    def compare(self, clock, research=False):
        self.clock = utc(clock)
        origin = gate.monitor_origin(self.base)
        self.result = execute_check(gate.bootstrap("production"), gate.SCHEMA, self.monitor,
            published_baseline_dir=self.base if self.sequence > 1 else None,
            state_file=self.work / "monitor-state.json", explicit_year=2027, fixture_dir=self.source_dir,
            editorial_file=self.editorial, now_iso=self.clock, research_new_bands=research,
            research_fetcher=OfflineResearch())
        self.assertEqual(self.result.exit_code, 0, self.result.status.last_error)
        gate.write_origin(self.monitor, origin, self.base)
        self.report = self.result.report_payload
        self.candidate = self.result.candidate_dir or self.base
        witness = deepcopy(self.fixture.witness)
        witness.update(checkedAt=self.clock, head=dict(channel="production", sequence=self.sequence,
                       sha256=rule.fingerprint(gate.files(self.base))),
                       sequence=self.sequence + int(self.result.candidate_dir is not None),
                       candidateSha256=rule.fingerprint(gate.files(self.candidate)))
        self.run_id += 1
        self.selection = dict(self.fixture.selection, runId=self.run_id)
        witness["origin"] = self.selection.copy()
        self.witness = witness

    def assess(self, label, expected):
        self.witness["reportSha256"] = rule.fingerprint(self.report)
        decision = rule.observe(self.base, self.candidate, self.report, signed(self.witness, self.fixture.private),
                                observer_key=self.fixture.public, head=self.witness["head"],
                                editorial=self.editorial, selected_run=self.selection)
        self.assertEqual(expected, decision["packageResult"], decision)
        self.assertTrue(decision["simulationOnly"])
        self.assertFalse(decision["releaseAuthorized"])
        self.notes.append(dict(case=label, time=self.clock, decision=decision))
        return decision

    def approve(self, clock):
        register = gate.read_json(self.editorial)
        register["decisions"].update(dict.fromkeys(self.report["openReviewIds"], "APPROVED"))
        fixtures.write(self.editorial, register)
        self.compare(clock)
        return gate.prepare(self.authority, "production", self.monitor, self.sequence + 1)

    def commit_test_copy(self, receipt, exercise_failures=False):
        parent = self.head
        with patch("rockharz_checker.signing.datetime", wraps=datetime) as signing_clock:
            signing_clock.now.return_value = datetime.fromisoformat(self.clock)
            self.base = gate.publish(self.authority, "production", self.monitor, self.sequence + 1,
                                     receipt, sign_bytes_ed25519(receipt, self.reviewer), self.signer)
        artifact = monitor_artifact(self.monitor)
        selection, proof = observe(self.trust, self.tree, 700 + self.sequence, artifact, self.observer)
        self.head = state.seal(self.authority, self.objects, self.refs, self.trust, parent, selection,
                               proof, artifact, self.checkpoint)
        self.sequence = self.head["sequence"]
        self.backup = self.work / ("backup-" + str(self.sequence))
        shutil.copyfile(self.objects, self.backup)
        if exercise_failures:
            self.check_delivery_failures()
        self.active, self.version = self.deliver(self.objects, self.backup, self.refs, "readback-" + str(self.sequence))
        self.assertEqual(self.active, site.active_site(self.host, self.refs, self.trust))

    def deliver(self, objects, backup, refs, label):
        # Rehearsal interlock: two separate readbacks before the local hosting call.
        for role, storage in (("primary", objects), ("backup", backup)):
            restored = state.restore(self.work / (label + "-" + role), storage, refs, self.trust, self.editorial)
            self.assertEqual(self.head, restored)
        ref, version = site.upload(self.host, objects, refs, self.trust)
        return site.activate(self.host, objects, refs, self.trust, ref, version), version

    def test_signed_festival_day(self):
        self.start_channel()
        self.sources((0, 0))
        self.compare("04:30:00")
        self.commit_test_copy(self.approve("04:31:00"))  # Initial, manually approved synthetic running order.
        self.compare("06:00:00")
        self.assess("A", "NO_CHANGE")
        self.assertIsNone(self.result.candidate_dir)
        self.assertEqual(self.report["timestamps"]["lastSuccessfulCheck"], self.clock)
        self.sources((15, 0))
        self.compare("07:00:00")
        decision = self.assess("B", "AUTO_ELIGIBLE")
        self.assertEqual([15], [e["shiftMinutes"] for e in decision["events"]])
        with self.assertRaises(SigningError):
            gate.prepare(self.authority, "production", self.monitor, self.sequence + 1)
        old = self.approve("07:01:00")
        self.sources((15, -20))
        self.compare("07:03:00")
        decision = self.assess("C", "AUTO_ELIGIBLE")
        self.assertCountEqual([15, -20], [e["shiftMinutes"] for e in decision["events"]])
        combined = self.approve("07:04:00")
        with self.assertRaises(SigningError):
            gate.publish(self.authority, "production", self.monitor, self.sequence + 1, old,
                         sign_bytes_ed25519(old, self.reviewer), self.signer)
        self.notes.append(dict(case="C-receipts", old=gate.digest(old), combined=gate.digest(combined), staleRejected=True))
        self.commit_test_copy(combined)
        earlier = self.head, self.version
        self.sources((15, -20), replacement=True)
        self.compare("08:00:00", research=True)
        self.witness["declaredOther"] = ["bands.json", "id_registry.json", "festival/bandIds", "festival/eventIds"]
        result = self.assess("D", "MANUAL_REVIEW")
        codes = {c["code"] for c in result["changes"]}
        self.assertTrue({"CANCEL", "REPLACEMENT"} <= codes, codes)
        self.assertTrue(self.report["bandResearch"]["researchedBandIds"])
        def concert(directory, name):
            band = next(b for b in gate.read_json(directory / "bands.json") if b["name"] == name)
            return next(e for e in gate.read_json(directory / fixtures.YEAR_FILE)["events"]
                        if e.get("bandId") == band["bandId"] and e["type"] == "BAND")
        original = concert(self.base, "Gutalax")["eventId"]
        replacement = concert(self.candidate, "Laborband Nordlicht")["eventId"]
        self.assertNotEqual(original, replacement)
        original_favorites, original_reminders = {original}, {original: 15}
        self.assertNotIn(replacement, original_favorites)
        self.assertNotIn(replacement, original_reminders)
        self.notes.append(dict(case="D-identities", original=original, replacement=replacement,
                               research=self.report["bandResearch"]["researchedBandIds"]))
        self.replacement_announced = True
        self.commit_test_copy(self.approve("08:05:00"))
        self.sources((30, -20))
        self.compare("09:00:00")
        original_report, original_witness = deepcopy(self.report), deepcopy(self.witness)
        for label, old_text, new_text in (("time", "18:30", "18:35"), ("day", "Mittwoch, 07.07", "Donnerstag, 08.07")):
            self.witness["orderHtml"] = self.fixture.html.replace(old_text, new_text)
            self.assertNotEqual(self.witness["orderHtml"], self.fixture.html)
            self.assess("E-" + label, "BLOCKED")
        self.witness = original_witness
        self.report["openReviewIds"] = []
        self.assess("E-missing", "BLOCKED")
        self.report = original_report
        self.report["openReviewIds"].append("hint_unresolved_demo")
        self.assess("E-extra", "MANUAL_REVIEW")
        self.check_manual_comparison()
        self.failures_before_correction()
        self.sources((30, -20))
        self.compare("14:00:00")
        self.assess("H-correction", "AUTO_ELIGIBLE")
        artist = self.fixture.names[self.fixture.events[0]["bandId"]]
        self.assertEqual(concert(self.active / "data", artist)["startTime"], "2027-07-07T18:15")
        self.commit_test_copy(self.approve("14:01:00"), exercise_failures=True)
        self.assertEqual(concert(self.active / "data", artist)["startTime"], "2027-07-07T18:30")
        with self.assertRaises(SigningError):
            site.activate(self.host, self.objects, self.refs, self.trust, *earlier)
        self.assertEqual(self.active, site.active_site(self.host, self.refs, self.trust))
        self.notes.append(dict(case="H", previous=earlier[0], served=self.head, rollback="blocked"))
        self.compare("21:45:00")
        self.assess("Tagesende", "NO_CHANGE")
        self.assertIsNone(self.result.candidate_dir)
        record("day", self.notes)

    def check_manual_comparison(self):
        self.compare("10:00:00")
        def complete(event):
            stamp = self.report["timestamps"]["lastSuccessfulCheck"]
            self.assertEqual(stamp, self.clock)
            return dict(completedAt=stamp, event=event, result="success", completeSources=True)

        runs = [complete("schedule")]
        index = self.source_dir / "index.json"
        previous = index.read_bytes()
        mapping = gate.read_json(index)
        del mapping[next(k for k in mapping if "slug=bands" in k)]
        fixtures.write(index, mapping)
        failed = execute_check(gate.bootstrap("production"), gate.SCHEMA, self.monitor,
                               explicit_year=2027, published_baseline_dir=self.base,
                               fixture_dir=self.source_dir, now_iso=utc("11:01:00"),
                               state_file=self.work / "monitor-state.json", editorial_file=self.editorial)
        self.assertNotEqual(failed.exit_code, 0)
        self.assertEqual(failed.status.last_successful_check_at, utc("10:00:00"))
        runs.append(dict(completedAt=utc("11:01:00"), event="workflow_dispatch", result="failure",
                         completeSources=False))
        index.write_bytes(previous)
        for time, event, expected in (("11:03:00", "workflow_dispatch", "STALE"),
                                      ("11:15:00", "schedule", "RECENT")):
            self.compare(time)
            runs.append(complete(event))
            actual = freshness(self.clock, "festival", runs)
            self.assertEqual((actual["sourceFreshness"], actual["automaticFreshness"]), ("RECENT", expected))
            self.notes.append(dict(case="F-" + event, comparison=self.report["status"]["lastResult"], clock=actual))

    def failures_before_correction(self):
        inventory = gate.files(self.active)
        def unchanged(label):
            self.assertEqual(inventory, gate.files(site.active_site(self.host, self.refs, self.trust)))
            self.notes.append(dict(case="G-" + label, served=self.head["sequence"], intact=True))
        opener = Mock()
        opener.open.side_effect = TimeoutError()
        with self.assertRaises(EvidenceError):
            Reader(opener=opener, pause=lambda seconds: None).json("repos/fixture/RHZ/actions/runs")
        self.assertEqual(opener.open.call_count, 3)
        unchanged("github")
        index = self.source_dir / "index.json"
        mapping = gate.read_json(index)
        del mapping[next(k for k in mapping if "slug=bands" in k)]
        fixtures.write(index, mapping)
        failed = execute_check(gate.bootstrap("production"), gate.SCHEMA, self.monitor, explicit_year=2027,
                    published_baseline_dir=self.base, fixture_dir=self.source_dir, now_iso=utc("12:00:00"),
                    state_file=self.work / "monitor-state.json", editorial_file=self.editorial)
        self.assertNotEqual(failed.exit_code, 0)
        self.assertIsNone(failed.candidate_dir)
        unchanged("source")
        self.sources((30, -20))
        self.compare("13:00:00")
        receipt = self.approve("13:01:00")
        with self.assertRaises((ValueError, SigningError)):
            gate.publish(self.authority, "production", self.monitor, self.sequence + 1, receipt,
                         sign_bytes_ed25519(receipt, self.reviewer), b"")
        unchanged("signer")
        with self.assertRaises(SigningError):
            gate.prepare(self.authority, "production", self.monitor, self.sequence)
        unchanged("newer-head")

    def check_delivery_failures(self):
        inventory = gate.files(self.active)
        def unchanged(label):
            status = site.deployment_status(self.refs, self.trust)
            served = status["served"]["head"]["sequence"]
            self.assertLess(served, self.head["sequence"])
            self.assertEqual(status["accepted"], self.head)
            self.assertEqual(inventory, gate.files(site.active_site(self.host, self.refs, self.trust)))
            self.notes.append(dict(case="G-" + label, accepted=self.sequence, served=served, intact=True))

        missing = self.work / "unavailable"
        for label, objects, backup, refs in (("primary", missing, self.backup, self.refs),
                ("second-copy", self.objects, missing, self.refs), ("reference", self.objects, self.backup, missing)):
            with self.assertRaises(sqlite3.Error):
                self.deliver(objects, backup, refs, label)
            unchanged(label)
        damaged = self.work / "corrupt"
        shutil.copyfile(self.backup, damaged)
        with state.transaction(damaged) as db:
            row = state.checkpoint(db, self.trust, self.head)
            db.execute("UPDATE objects SET contents=? WHERE id=?", (b"damaged", row["files"]["bands.json"]))
        with self.assertRaises(SigningError):
            self.deliver(self.objects, damaged, self.refs, "corrupt-restore")
        unchanged("corrupt")
        with patch.object(site, "get", side_effect=OSError("interrupted upload")):
            with self.assertRaises(OSError):
                site.upload(self.host, self.objects, self.refs, self.trust)
        unchanged("interrupted")

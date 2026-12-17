"""Local authority regression. All decisions, private keys and release writes are disposable."""
import base64
from concurrent.futures import ThreadPoolExecutor
import json
from pathlib import Path
import shutil
import sqlite3
import sys
import tempfile
import unittest
from unittest.mock import patch

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from fixture_builder import (baseline_2027_daily_split_from_assets, build_bands_page_html,
                             build_daily_split_html, write_fixture_set)
from rockharz_checker import release_gate as gate
from rockharz_checker.runner import execute_check
from rockharz_checker.signing import SigningError, generate_ed25519_keypair, sign_bytes_ed25519, sign_and_publish_package


def register(path, decisions):
    path.write_bytes(gate.canonical({"schemaVersion": 1, "decisions": decisions}))


def monitored_fixture(work, baseline, editorial, artist="Probeband Freigabelabor", prior_decisions=None):
    names, days = baseline_2027_daily_split_from_assets(baseline)
    days["Samstag, 10. Juli 2027"].append(artist)
    daily = {"id": 85254, "slug": "tagesaufteilung-und-tagestickets-fuer-das-rockharz-2027",
             "link": "https://www.rockharz-festival.com/tagesaufteilung-und-tagestickets-fuer-das-rockharz-2027",
             "date_gmt": "2026-11-19T12:00:00", "modified_gmt": "2026-12-04T09:03:33",
             "title": {"rendered": "Tagesaufteilung 2027"}, "content": {"rendered": build_daily_split_html(days)}}
    sources = write_fixture_set(work / "sources", build_bands_page_html(names + [artist]), [daily])
    register(editorial, prior_decisions or {})
    monitor = work / "monitor"
    def run():
        published = baseline if (baseline / "package_index.json").exists() else None
        return execute_check(gate.bootstrap("production") if published else baseline, gate.SCHEMA, monitor,
                             published_baseline_dir=published, editorial_file=editorial, fixture_dir=sources,
                             now_iso="2026-12-14T12:00:00Z")
    first = run()
    assert first.exit_code == 0, first.status.last_error
    register(editorial, {**(prior_decisions or {}), **dict.fromkeys(first.report_payload["openReviewIds"], "APPROVED")})
    origin = gate.monitor_origin(baseline)
    result = run()
    assert result.candidate_dir and result.report_payload["changes"], result.report_payload
    gate.write_origin(monitor, origin, baseline)
    return monitor


class ReleaseGateTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        temp = tempfile.TemporaryDirectory()
        cls.addClassCleanup(temp.cleanup)
        base = Path(temp.name)
        cls.template = monitored_fixture(base, gate.bootstrap("production"), base / "editorial.json")
        cls.original = (base / "editorial.json").read_bytes()
        cls.review_key, reviewer = generate_ed25519_keypair()
        cls.sign_key, signer = generate_ed25519_keypair()
        cls.public = (base64.b64encode(reviewer).decode(), base64.b64encode(signer).decode())

    def setUp(self):
        temp = tempfile.TemporaryDirectory()
        self.addCleanup(temp.cleanup)
        self.work = Path(temp.name)
        self.root = self.work / "authority"
        self.monitor = self.work / "report"
        shutil.copytree(self.template, self.monitor)
        self.editorial = self.work / "editorial.json"
        self.editorial.write_bytes(self.original)
        self.init("production")

    def init(self, channel):
        gate.initialize(self.root, channel, *self.public, "local-test", self.editorial)

    def grant(self, seq=2):
        return gate.prepare(self.root, "production", self.monitor, seq)

    def submit(self, grant, sig=None, channel="production", seq=2):
        signature = sign_bytes_ed25519(grant, self.review_key) if sig is None else sig
        return gate.publish(self.root, channel, self.monitor, seq, grant, signature, self.sign_key)

    def test_exact_approved_payload_and_immutable_export(self):
        grant = self.grant()
        target = self.submit(grant)
        inventory = gate.files(target)
        receipt = json.loads(grant)
        self.assertEqual(receipt["files"], {p:h for p,h in inventory.items() if not p.startswith("package_index.")})
        self.assertEqual(receipt["previousSequence"], 1)
        self.assertEqual(receipt["scheduleReviewSuggestions"], [])
        for seq in (1, 2):
            with self.assertRaises(SigningError):
                self.grant(seq)
        with self.assertRaises(SigningError):
            gate.export(self.root, "production", 2)
        self.assertEqual(inventory, gate.files(target))

    def test_missing_and_wrong_reviewer(self):
        grant = self.grant()
        for sig in (b"", sign_bytes_ed25519(grant, self.sign_key)):
            with self.assertRaises(SigningError):
                self.submit(grant, sig)

    def test_missing_run_origin(self):
        (self.monitor / "monitor_origin.json").unlink()
        with self.assertRaises(FileNotFoundError):
            self.grant()

    def test_fresh_run_requires_new_approval(self):
        grant = self.grant()
        baseline = gate.bootstrap("production")
        gate.write_origin(self.monitor, gate.monitor_origin(baseline), baseline)
        with self.assertRaises(SigningError):
            self.submit(grant)

    def test_changed_candidate_or_extra_payload(self):
        grant = self.grant()
        candidate = self.monitor / "candidate_package"
        extra = candidate / "extra.txt"
        extra.write_text("test")
        with self.assertRaises(SigningError):
            self.submit(grant)
        extra.unlink()
        with (candidate / "bands.json").open("ab") as out:
            out.write(b" ")
        with self.assertRaises(SigningError):
            self.submit(grant)

    def test_stale_register(self):
        grant = self.grant()
        register(self.editorial, {})
        with self.assertRaises((ValueError, SigningError)):
            self.submit(grant)

    def change_report(self, edit):
        path = self.monitor / "change_report.json"
        report = gate.read_json(path)
        edit(report)
        path.write_bytes(gate.canonical(report))
        base = gate.bootstrap("production")
        gate.write_origin(self.monitor, gate.monitor_origin(base), base)

    def test_rejected_concrete_fails_even_without_summary_blocker(self):
        def reject(report):
            key = report["changes"][0]["changeId"]
            report["status"]["observations"][key]["decision"] = "REJECTED"
            report["editorialDecisions"][key] = "REJECTED"
            register(self.editorial, report["editorialDecisions"])
        self.change_report(reject)
        with self.assertRaisesRegex(SigningError, "ohne Zustimmung"):
            self.grant()

    def test_resolved_rejected_hint_is_distinct_from_rejected_data(self):
        def hint(report):
            key = "hint_2027_" + "a" * 64
            report["editorialDecisions"][key] = "REJECTED"
            report["status"]["observations"][key] = {"year": 2027, "present": True, "decision": "REJECTED"}
            register(self.editorial, report["editorialDecisions"])
        self.change_report(hint)
        self.assertTrue(self.grant())

    def test_open_review_blocks(self):
        self.change_report(lambda r: r["openReviewIds"].append(r["changes"][0]["changeId"]))
        with self.assertRaises(SigningError):
            self.grant()

    def test_wrong_predecessor_and_absent_ledger(self):
        with self.assertRaises(sqlite3.Error):
            gate.prepare(self.work / "missing", "production", self.monitor, 2)
        with self.assertRaises(FileExistsError):
            self.init("production")
        doc = self.monitor / "monitor_origin.json"
        origin = gate.read_json(doc)
        origin["baselineSha256"] = "0" * 64
        doc.write_bytes(gate.canonical(origin))
        with self.assertRaises(SigningError):
            self.grant()

    def test_channel_boundary_and_archive_fifteen(self):
        production = self.grant()
        self.init("archive_test")
        with self.assertRaises(SigningError):
            self.submit(production, channel="archive_test", seq=15)
        work = self.work / "archive"
        work.mkdir()
        self.monitor = monitored_fixture(work, gate.bootstrap("archive_test"), self.editorial)
        with self.assertRaises(SigningError):
            gate.prepare(self.root, "archive_test", self.monitor, 14)
        archived = gate.prepare(self.root, "archive_test", self.monitor, 15)
        with self.assertRaises(SigningError):
            self.submit(production, channel="archive_test", seq=15)
        self.assertTrue(self.submit(archived, channel="archive_test", seq=15).is_dir())

    def test_bootstrap_refuses_valid_but_different_bundled_bytes(self):
        other = self.work / "other-bundle"
        shutil.copytree(gate.bootstrap("production"), other)
        with (other / "bands.json").open("ab") as stream:
            stream.write(b"\n")
        with patch.object(gate, "bootstrap", return_value=other):
            with self.assertRaisesRegex(SigningError, "Erstregistrierung"):
                gate.initialize(self.work / "other", "production", *self.public, "local-test", self.editorial)

    def test_existing_unowned_target_preserved(self):
        grant = self.grant()
        target = self.root / "production/packages/2"
        target.mkdir(parents=True)
        with self.assertRaises(SigningError):
            self.submit(grant)
        self.assertEqual(list(target.iterdir()), [])

    def test_failure_before_commit_can_retry(self):
        grant = self.grant()
        with patch.object(gate, "_stage_signed_package", side_effect=OSError("interrupted")):
            with self.assertRaises(OSError):
                self.submit(grant)
        self.assertTrue(self.submit(grant).is_dir())

    def test_committed_release_recovers_after_interrupted_export(self):
        grant = self.grant()
        with patch.object(gate, "export", side_effect=OSError("interrupted after commit")):
            with self.assertRaises(OSError):
                self.submit(grant)
        with self.assertRaises(SigningError):
            self.grant()
        target = gate.export(self.root, "production", 2)
        self.assertEqual(gate.read_json(target / "package_index.json")["packageSequence"], 2)

    def test_modified_published_predecessor_blocks_next(self):
        target = self.submit(self.grant())
        (target / "manifest.json").write_text("{}")
        with self.assertRaisesRegex(SigningError, "Vorgängers"):
            self.grant(3)

    def test_damaged_saved_approval_blocks_successor(self):
        self.submit(self.grant())
        with gate.locked(self.root, "production") as (_, db, _policy):
            db.execute("UPDATE releases SET signature=? WHERE seq=2", (b"broken",))
        with self.assertRaisesRegex(SigningError, "Freigabesignatur"):
            self.grant(3)

    def test_competing_publishers_only_one_commit(self):
        grant = self.grant()
        sig = sign_bytes_ed25519(grant, self.review_key)
        def attempt(_):
            try:
                self.submit(grant, sig)
            except SigningError:
                return False
            return True
        with ThreadPoolExecutor(max_workers=2) as pool:
            self.assertEqual(sorted(pool.map(attempt, range(2))), [False, True])

    def test_historical_api_cannot_publish_regular_sequences(self):
        for channel, seq in (("production", 2), ("archive_test", 15)):
            with self.assertRaises(SigningError):
                sign_and_publish_package(self.monitor, self.work, gate.SCHEMA, self.sign_key,
                                         "rhz-test-only", channel, seq)

    def test_scheduling_advice_requires_stable_identity_and_official_order(self):
        event = {"eventId": "fixture-live", "type": "BAND", "bandId": "fixture", "festivalId": "rhz-2027",
                 "status": "SCHEDULED", "stage": "Dark Stage", "dayDate": "2027-07-07",
                 "startTime": "2027-07-07T08:00", "endTime": "2027-07-07T08:20"}
        later = dict(event, stage="Rock Stage", startTime="2027-07-07T08:10", endTime="2027-07-07T08:30")
        source = {"sourceId": "src_rhz_2027_running_order", "url": "https://www.rockharz-festival.com/order"}
        changes = [{"eventId": event["eventId"], "bandId": "fixture", "source": source, "type": kind}
                   for kind in ("TIME_SHIFT", "STAGE_SHIFT")]
        self.assertEqual(gate.schedule_suggestions(changes, [event], [later], 2027), ["fixture-live"])
        for different in (dict(later, bandId="other"), dict(later, stage=None), dict(later, status="CANCELLED")):
            self.assertEqual(gate.schedule_suggestions(changes, [event], [different], 2027), [])
        for kind in ("REPLACEMENT", "CANCELLATION", "NEW_BAND"):
            self.assertEqual(gate.schedule_suggestions(changes + [dict(changes[0], type=kind)], [event], [later], 2027), [])

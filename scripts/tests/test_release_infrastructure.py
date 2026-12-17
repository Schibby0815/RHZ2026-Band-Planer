"""Offline infrastructure regression using independently provisioned trust, storage and runner subprocesses."""
from concurrent.futures import ThreadPoolExecutor
from dataclasses import asdict, replace
import json
import os
from pathlib import Path
import shutil
import sqlite3
import subprocess
import sys
import tempfile
import unittest
from unittest.mock import patch

from release_runner_fixture import catalog, make_trust, observe, public, read_catalog
from rockharz_checker import release_gate as gate, release_checkpoint as state, release_site as site
from rockharz_checker import source_provenance as source
from rockharz_checker.release_provenance import signed, verify_run
from rockharz_checker.signing import generate_ed25519_keypair, SigningError

FIXTURE = Path(__file__).with_name("release_runner_fixture.py").resolve()
CLI = gate.ROOT / "scripts/local_release_infrastructure.py"


def write(path, obj):
    path.write_bytes(gate.canonical(obj))
    return str(path)


class Scenario:
    def __init__(self, base, channel):
        self.base = base
        base.mkdir()
        (self.package, p), (self.review, r), (self.cp, c), (self.observer, o) = [generate_ed25519_keypair() for _ in range(4)]
        self.trust = make_trust(channel, public(p), public(r), "fixture-" + channel, public(c), public(o))
        self.objects, self.refs = base / "objects", base / "references"
        state.create_store(self.objects, references=False)
        state.create_store(self.refs, references=True)
        state.provision(self.refs, self.trust)
        self.tree = base / "fixture-tree.json"
        catalog(self.tree)
        self.initial = state.head(self.refs, self.trust)
        a = self.produce("A", self.initial, {})
        self.first = self.seal(a)
        self.old_store = base / "objects-first"
        shutil.copyfile(self.objects, self.old_store)
        self.edits = gate.read_json(a / "editorial.json")["decisions"]
        self.a_deleted = False
        shutil.rmtree(a)
        self.a_deleted = not a.exists()
        self.b = self.produce("B", self.first, self.edits)
        self.alternative = self.produce("C", self.first, self.edits) if channel == "production" else None
        self.old_refs = base / "references-first"
        shutil.copyfile(self.refs, self.old_refs)
        self.second = self.seal(self.b)

    def cli(self, work, args, **env):
        return subprocess.run([sys.executable, str(CLI), *args], cwd=work, text=True, capture_output=True,
                              env={**os.environ, **env}, check=True).stdout.strip()

    def produce(self, label, parent, decisions):
        work = self.base / label
        work.mkdir()
        shutil.copyfile(self.tree, work / "fixture-tree.json")
        write(work / "editorial.json", {"schemaVersion": 1, "decisions": decisions})
        write(work / "trust.json", asdict(self.trust))
        first = parent == self.initial
        if not first:
            restored = json.loads(self.cli(work, ["restore", "--root", "authority", "--references", str(self.refs),
                "--objects", str(self.objects), "--trust", "trust.json", "--editorial-file", "editorial.json"]))
            assert restored == parent
        write(work / "request.json", {"first": first, "trust": asdict(self.trust), "artist": {"A": "Probekapelle Silberkranich", "B": "Klangversuch Morgenwolke", "C": "Testorchester Blaustein"}[label]})
        run = subprocess.run([sys.executable, str(FIXTURE), "produce", str(work)], cwd=work, capture_output=True,
                       env={**os.environ, "FIXTURE_PACKAGE": self.package.decode(), "FIXTURE_REVIEW": self.review.decode()},
                       text=True)
        if run.returncode:
            raise AssertionError(run.stderr[-4000:])
        selection, evidence = observe(self.trust, self.tree, 800 + ord(label), (work / "artifact.zip").read_bytes(), self.observer)
        write(work / "parent.json", parent)
        write(work / "selection.json", selection)
        write(work / "evidence.json", evidence)
        return work

    def seal(self, work, refs=None):
        return json.loads(self.cli(work, ["seal", "--root", "authority", "--references", str(refs or self.refs),
            "--objects", str(self.objects), "--trust", "trust.json", "--parent", "parent.json",
            "--selection", "selection.json", "--evidence", "evidence.json", "--artifact", "artifact.zip",
            "--checkpoint-key-env", "FIXTURE_CHECKPOINT"], FIXTURE_CHECKPOINT=self.cp.decode()))


class TransferTests(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        temp = tempfile.TemporaryDirectory()
        cls.addClassCleanup(temp.cleanup)
        cls.scenarios = [Scenario(Path(temp.name) / channel, channel) for channel in gate.FLOORS]
        cls.p, cls.a = cls.scenarios
        destination = os.getenv("RHZ_TRANSFER_PROOF")
        if destination:
            target = Path(destination).resolve()
            gate.require(target.is_relative_to(gate.ROOT / "build"), "Testnachweis nur im Build-Verzeichnis.")
            report = {"simulation": True, "channels": {}, "realGitComparison": source.measure(gate.ROOT)}
            for s in cls.scenarios:
                report["channels"][s.trust.channel] = {"genesis": s.initial, "runnerA": s.first, "runnerB": s.second,
                    "runnerARemovedBeforeB": s.a_deleted, "observerSelectionB": gate.read_json(s.b / "selection.json")}
            write(target, report)

    def setUp(self):
        temp = tempfile.TemporaryDirectory()
        self.addCleanup(temp.cleanup)
        self.tmp = Path(temp.name)
        self.objects, self.refs = self.tmp / "objects", self.tmp / "references"
        shutil.copyfile(self.p.objects, self.objects)
        shutil.copyfile(self.p.refs, self.refs)

    def restore(self):
        return state.restore(self.tmp / "fresh", self.objects, self.refs, self.p.trust, self.p.b / "editorial.json")

    def test_isolated_processes_continue_both_channels_after_removing_a(self):
        for s in self.scenarios:
            self.assertTrue(s.a_deleted)
            floor = gate.FLOORS[s.trust.channel]
            self.assertEqual((s.initial["sequence"], s.first["sequence"], s.second["sequence"]), (floor, floor+1, floor+2))
            with state.transaction(s.objects) as db:
                row = state.checkpoint(db, s.trust, s.second)
                self.assertEqual(row["parent"], s.first)
                self.assertTrue(s.edits.keys() <= json.loads(state.get(db, row["receipt"]))["decisions"].keys())
            path = gate.output(s.b / "authority" / s.trust.channel, floor+2)
            self.assertEqual(gate.digest((path / "package_index.json").read_bytes()), s.second["indexSha256"])

    def test_missing_register_never_reinitializes(self):
        self.objects.unlink()
        with self.assertRaises(sqlite3.Error):
            self.restore()
        self.assertFalse(self.objects.exists())
        self.assertFalse((self.tmp / "fresh/production").exists())

    def test_missing_independent_reference(self):
        self.refs.unlink()
        with self.assertRaises(sqlite3.Error):
            self.restore()
        self.assertFalse(self.refs.exists())

    def test_signed_older_store_and_newer_live_reference(self):
        shutil.copyfile(self.p.old_store, self.objects)
        with self.assertRaisesRegex(SigningError, "fehlt"):
            self.restore()
        self.assertFalse((self.tmp / "fresh/production").exists())

    def test_corrupted_payload_is_detected_before_install(self):
        with state.transaction(self.objects) as db:
            row = state.checkpoint(db, self.p.trust, self.p.second)
            db.execute("UPDATE objects SET contents=? WHERE id=?", (b"damaged", row["files"]["bands.json"]))
        with self.assertRaisesRegex(SigningError, "beschädigt"):
            self.restore()
        self.assertFalse((self.tmp / "fresh/production").exists())

    def test_wrong_trust_key_or_channel(self):
        for trust in (self.a.trust, replace(self.p.trust, observer_key=self.a.trust.observer_key)):
            with self.assertRaises(SigningError):
                state.restore(self.tmp / "fresh", self.objects, self.refs, trust, self.p.b / "editorial.json")

    def test_channels_cannot_share_role_keys_in_a_reference_service(self):
        reused = replace(self.a.trust, checkpoint_key=self.p.trust.checkpoint_key)
        with self.assertRaises(sqlite3.IntegrityError):
            state.provision(self.refs, reused)
        state.provision(self.refs, self.a.trust)
        self.assertEqual(state.head(self.refs, self.a.trust), self.a.initial)
        self.assertEqual(state.head(self.refs, self.p.trust), self.p.second)

    def test_independent_index_reference_disagrees(self):
        with state.transaction(self.refs) as db:
            db.execute("UPDATE heads SET head=?", (gate.canonical(dict(self.p.second, indexSha256="0"*64)),))
        with self.assertRaisesRegex(SigningError, "Widersprüchlicher"):
            self.restore()

    def test_run_selection_artifact_and_checked_out_source(self):
        s = self.p
        evidence = gate.read_json(s.b / "evidence.json")
        selection = gate.read_json(s.b / "selection.json")
        artifact = (s.b / "artifact.zip").read_bytes()
        with state.transaction(self.objects) as db:
            receipt = state.get(db, state.checkpoint(db, s.trust, s.second)["receipt"])
        verify_run(s.trust, evidence, selection, artifact, receipt)
        for key, value in (("commit", "0"*40), ("attempt", 2), ("runId", 1)):
            with self.assertRaises(SigningError):
                verify_run(s.trust, evidence, dict(selection, **{key:value}), artifact, receipt)
        with self.assertRaises(SigningError):
            verify_run(s.trust, evidence, selection, artifact + b"changed", receipt)
        for key, value in (("ref", "refs/heads/other"), ("repositoryId", 17), ("workflowId", 42), ("workflowSha256", "0"*64),
                           ("executedSourceSha256", "0"*64), ("gitSourceSha256", "0"*64), ("result", "failure")):
            with self.assertRaises(SigningError):
                verify_run(s.trust, signed(dict(evidence["body"], **{key:value}), s.observer),
                           selection, artifact, receipt)
        with self.assertRaises(SigningError):
            verify_run(s.trust, signed(evidence["body"], s.review), selection, artifact, receipt)

    def test_two_separate_runner_processes_race_one_authoritative_release(self):
        shutil.copyfile(self.p.old_refs, self.refs)
        def attempt(work):
            try:
                return self.p.seal(work, self.refs)
            except subprocess.CalledProcessError as error:
                self.assertIn("fortgeschrieben", error.stderr)
                return None
        with ThreadPoolExecutor(max_workers=2) as pool:
            outcomes = list(pool.map(attempt, (self.p.b, self.p.alternative)))
        self.assertEqual(sum(r is not None for r in outcomes), 1)
        self.assertEqual(state.head(self.refs, self.p.trust), next(r for r in outcomes if r))

    def test_interrupted_checkpoint_and_idempotent_acknowledgement(self):
        shutil.copyfile(self.p.old_refs, self.refs)
        s = self.p
        args = (s.b / "authority", self.objects, self.refs, s.trust, s.first, gate.read_json(s.b / "selection.json"),
                gate.read_json(s.b / "evidence.json"), (s.b / "artifact.zip").read_bytes(), s.cp)
        with patch.object(state, "advance", side_effect=OSError("interrupted")):
            with self.assertRaises(OSError):
                state.seal(*args)
        self.assertEqual(state.head(self.refs, s.trust), s.first)
        self.assertEqual(state.seal(*args), s.second)
        self.assertEqual(state.seal(*args), s.second)

    def test_windows_access_denied_promoting_final_site_preserves_active_generation(self):
        host = self.tmp / "hosting"
        shutil.copyfile(self.p.old_refs, self.refs)
        old, v1 = site.upload(host, self.objects, self.refs, self.p.trust)
        previous = site.activate(host, self.objects, self.refs, self.p.trust, old, v1)
        before = gate.files(previous)
        self.p.seal(self.p.b, self.refs)
        original = Path.rename

        def denied(path, target):
            if path.name == "site" and Path(target).parent == host:
                error = PermissionError("Zugriff verweigert")
                error.winerror = 5
                raise error
            return original(path, target)

        with patch.object(Path, "rename", denied):
            with self.assertRaises(PermissionError) as caught:
                site.upload(host, self.objects, self.refs, self.p.trust)
        self.assertEqual(caught.exception.winerror, 5)
        self.assertEqual(site.active_site(host, self.refs, self.p.trust), previous)
        self.assertEqual(gate.files(previous), before)
        self.assertEqual(set(host.iterdir()), {previous})
        self.assertEqual(state.head(self.refs, self.p.trust), self.p.second)
        for _ in range(3):
            ref, version = site.upload(host, self.objects, self.refs, self.p.trust)
            self.assertEqual(ref, self.p.second)
            latest = site.activate(host, self.objects, self.refs, self.p.trust, ref, version)
            self.assertEqual(site.active_site(host, self.refs, self.p.trust), latest)

    def test_public_allowlist_and_duplicate_upload(self):
        host = self.tmp / "hosting"
        ref, version = site.upload(host, self.objects, self.refs, self.p.trust)
        active = site.activate(host, self.objects, self.refs, self.p.trust, ref, version)
        self.assertEqual(site.active_site(host, self.refs, self.p.trust), active)
        latest = gate.files(active / "data")
        self.assertEqual(latest, gate.files(active / "packages/3/data"))
        self.assertFalse(any("ledger" in name or "approval" in name or "report" in name for name in gate.files(active)))
        self.assertEqual(state.head(self.refs, self.p.trust), self.p.second)

    def test_interrupted_upload_mixed_cache_and_repair_same_sequence(self):
        host = self.tmp / "hosting"
        shutil.copyfile(self.p.old_refs, self.refs)
        old, v1 = site.upload(host, self.objects, self.refs, self.p.trust)
        previous = site.activate(host, self.objects, self.refs, self.p.trust, old, v1)
        self.p.seal(self.p.b, self.refs)
        pending = site.deployment_status(self.refs, self.p.trust)
        self.assertEqual((pending["accepted"], pending["served"]["head"]), (self.p.second, old))
        with patch.object(site, "get", side_effect=OSError("interrupted")):
            with self.assertRaises(OSError):
                site.upload(host, self.objects, self.refs, self.p.trust)
        self.assertEqual(site.active_site(host, self.refs, self.p.trust), previous)
        ref, v2 = site.upload(host, self.objects, self.refs, self.p.trust)
        shutil.copyfile(previous / "data/bands.json", host / v2 / "data/bands.json")
        with self.assertRaises(SigningError):
            site.activate(host, self.objects, self.refs, self.p.trust, ref, v2)
        (host / v2 / "data/bands.json").unlink()
        with self.assertRaises(SigningError):
            site.activate(host, self.objects, self.refs, self.p.trust, ref, v2)
        with self.assertRaises(SigningError):
            site.activate(host, self.objects, self.refs, self.p.trust, old, v1)
        ref, repair = site.upload(host, self.objects, self.refs, self.p.trust)
        latest = site.activate(host, self.objects, self.refs, self.p.trust, ref, repair)
        self.assertEqual(gate.digest((latest / "data/package_index.json").read_bytes()), self.p.second["indexSha256"])


class SourceTests(unittest.TestCase):
    def test_only_python_line_endings_may_differ(self):
        old = {"scripts/m.py": b"one\ntwo\n", "schema.json": b"{}\n"}
        new = dict(old, **{"scripts/m.py": b"one\r\ntwo\r\n"})
        result = source.compare(old, new)
        self.assertEqual(result["eolOnly"], ["scripts/m.py"])
        self.assertEqual(result["changed"], [])
        self.assertNotEqual(result["checkerSha256"], result["gitSourceSha256"])
        new["schema.json"] = b"{}\r\n"
        new["scripts/m.py"] = b"code\n"
        self.assertEqual(source.compare(old, new)["changed"], sorted(old))

    def test_changed_during_run_invalidates_origin(self):
        with tempfile.TemporaryDirectory() as tmp:
            work = Path(tmp)
            origin = gate.monitor_origin(work)
            for key in ("commit", "checkerSha256", "gitSourceSha256"):
                with patch.object(gate, "monitor_origin", return_value=dict(origin, **{key:"0"*64})):
                    with self.assertRaisesRegex(SigningError, "während"):
                        gate.write_origin(work, origin, work)

    def test_real_git_comparison_separates_uncommitted_source(self):
        root = gate.ROOT
        commit = source.revision(root)
        result = source.compare(source.git_tree(root, commit), source.worktree(root))
        self.assertEqual(len(result["checkerSha256"]), 64)
        self.assertTrue(set(result["changed"]).isdisjoint(result["eolOnly"]))

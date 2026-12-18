"""Run explicitly with unittest from scripts/tests. No network or device setup."""
from contextlib import closing, contextmanager, ExitStack
from copy import deepcopy
import json
import multiprocessing
import os
from pathlib import Path
import shutil
import sqlite3
import tempfile
import time
import unittest
from unittest.mock import patch
from uuid import uuid4

import package_lab_fixture as lab
import package_lab_roles as roles
from rockharz_checker import release_gate as gate, release_checkpoint as cp, release_site as site, signing
from rockharz_checker.release_provenance import Trust

CTX = multiprocessing.get_context("spawn")
CHANNEL = lab.CHANNEL
PRIVATE = ("witness", "observer_key", "reviewer", "signer", "checkpoint_key")
CUTS = ("decision", "signed", "export", "A", "B", "readback", "before_ref", "after_ref",
        "upload", "before_active", "after_active")


def timer(start):
    return round(time.perf_counter() - start, 6)


def state(root):
    """Read back persisted rows and materialized bytes, independently of worker responses."""
    result = {}
    with cp.transaction(root / "orders.db") as db:
        result["approvals"] = {str(n): gate.digest(raw) for n, raw in db.execute("SELECT * FROM approvals")}
        result["commands"] = [dict(sequence=n, action=a, request=gate.strict_json_loads(raw.decode()))
                              for n, a, raw in db.execute("SELECT * FROM commands ORDER BY rowid")]
        result["uploads"] = [n for n, in db.execute("SELECT seq FROM uploads ORDER BY seq")]
        result["withdrawals"] = [n for n, in db.execute("SELECT seq FROM withdrawals ORDER BY seq")]
    with gate.locked(root / "authority", CHANNEL) as (directory, db, policy):
        result["releases"] = {str(n): dict(receipt=gate.digest(r), signature=gate.digest(s), inventory=i)
                              for n, r, s, i in db.execute("SELECT * FROM releases")}
        result["payload"] = {}
        for n, name, raw in db.execute("SELECT * FROM payload"):
            result["payload"].setdefault(str(n), {})[name] = gate.digest(raw)
        result["exports"] = gate.files(directory / "packages")
    for side in ("live", "A", "B"):
        path = root / "live.db" if side == "live" else roles.reference(root, side)
        result[side] = None
        if path.is_file():
            with cp.transaction(path) as db:
                row = db.execute("SELECT head,served FROM heads").fetchone()
                if row:
                    result[side] = json.loads(row[0])
                    if side == "live":
                        served = json.loads(row[1]) if row[1] else None
                        result["served"] = served
                        result["activeFiles"] = gate.files(root / "host" / served["deploymentId"]) if served else {}
                        result["updates"] = [k for k, in db.execute("SELECT kind FROM audit ORDER BY rowid")]
    for side in "AB":
        path = roles.store(root, side)
        contents = None
        if path.is_file():
            with cp.transaction(path) as db:
                contents = {key: gate.digest(raw) for key, raw in db.execute("SELECT * FROM objects")}
        result["store" + side] = lab.digest(contents) if contents is not None else None
    result["static"] = lab.digest(gate.files(root / "host"))
    editorial = root / "editorial.json"
    result["editorial"] = gate.read_json(editorial) if editorial.exists() else None
    result["editorialHash"] = gate.digest(editorial.read_bytes()) if editorial.exists() else None
    result["monitor"] = {str(n): lab.digest(gate.files(root / str(n))) for n in (2, 3)}
    return result


@contextmanager
def damage(path, raw=None):
    original = path.read_bytes() if path.exists() else None
    try:
        if raw is None:
            path.unlink()
        else:
            path.write_bytes(raw)
        yield
    finally:
        if original is None:
            path.unlink()
        else:
            path.write_bytes(original)


def queued_worker(pipe, root, seq, cfg, action, private, stop, barrier, first, held, contended):
    """Enforce a real writer collision in the requested order, without scheduler assumptions."""
    transaction = cp.transaction

    @contextmanager
    def ordered(path):
        if path != root / "orders.db":
            with transaction(path) as db:
                yield db
            return
        if not first:
            if not held.wait(30):
                raise AssertionError("FIRST_WRITER")
            with closing(sqlite3.connect(path, timeout=0)) as contender:
                try:
                    contender.execute("BEGIN IMMEDIATE")
                except sqlite3.OperationalError as exc:
                    if exc.sqlite_errorcode != sqlite3.SQLITE_BUSY:
                        raise
                else:
                    raise AssertionError("NO_CONTENTION")
            contended.set()
        with transaction(path) as db:
            if first:
                held.set()
                if not contended.wait(30):
                    raise AssertionError("SECOND_WRITER")
            yield db

    with patch.object(cp, "transaction", ordered):
        roles.worker(pipe, root, seq, cfg, action, private, stop, barrier)


def paused_worker(pipe, root, seq, cfg, action, private, stop, barrier, probe):
    """Pause a real, still uncommitted SQL write. No product hooks or sleeps."""
    owner, method = (site, "activate") if action == "activate" else (cp, "advance")
    original = getattr(owner, method)

    def paused(*args):
        value = original(*args)
        pipe.send(("staged", None))
        if not pipe.poll(30) or pipe.recv() != "continue":
            raise AssertionError("BARRIER")
        if probe == "expiry":
            cfg["now"] = lab.LATER
        return value

    with patch.object(owner, method, paused):
        roles.worker(pipe, root, seq, cfg, action, private, stop, barrier)


class PackageLaboratory(unittest.TestCase):
    def setUp(self):
        self.started = time.perf_counter()
        self.workspace = tempfile.TemporaryDirectory(prefix="rhz09g-")
        self.addCleanup(self.workspace.cleanup)
        self.root = Path(self.workspace.name).resolve()
        self.log = dict(simulationOnly=True, origin=lab.EXPECTED, anchor=lab.ANCHOR, scenarios=[],
                        captures={}, states={}, rounds={}, clean=False)
        self.addCleanup(self.finish)
        self.enterContext(lab.adapter(self.root))
        self.assertTrue(signing._has_cryptography_ed25519())
        self.keys = {name: signing.generate_ed25519_keypair() for name in PRIVATE}
        pub = {name: lab.public(key[1]) for name, key in self.keys.items()}
        self.assertEqual(len(set(pub.values())), len(PRIVATE))
        workflow = ".github/workflows/rockharz-data-check.yml"
        self.trust = Trust(CHANNEL, lab.KEY_ID, pub["signer"], pub["reviewer"], pub["checkpoint_key"],
                           pub["observer_key"], "fixture/RHZ", 901, workflow, 902,
                           gate.digest((gate.ROOT / workflow).read_bytes()), "refs/heads/simulation")
        self.log["publicRoleHashes"] = {name: gate.digest(pair[1]) for name, pair in self.keys.items()}
        self.cfg = dict(trust=self.trust, witness=pub["witness"], measurement=lab.catalog(),
                        heads={}, decisions={}, now=lab.NOW)
        self.log["inputs"] = self.cfg["measurement"]
        self.log["test"] = self.id()
        self.log["completed"] = False
        self.seq = 1
        self.cfg["heads"][1] = self.call("initialize")

    def finish(self):
        self.workspace.cleanup()
        self.log.update(clean=not self.root.exists(), seconds=timer(self.started))
        label = os.environ.get("RHZ_LAB_NAME", "package-lab")
        self.assertTrue(label.isascii() and label.replace("-", "").isalnum())
        output = gate.ROOT / "build/phase09g" / label
        gate._assert_no_symlink_components(output, "Labor")
        output.mkdir(parents=True, exist_ok=True)
        dest = output / (uuid4().hex + ".json")
        raw = gate.canonical(self.log)
        self.assertFalse(any(value in raw.lower() for value in (b"private key", b"users\\", b"users/")))
        with dest.open("xb") as f:
            f.write(raw)
        print("Package lab", dest.name, self.log["seconds"], flush=True)
        self.assertTrue(self.log["clean"])

    def snapshot(self):
        value = state(self.root) if (self.root / "orders.db").exists() else {}
        key = lab.digest(value)
        self.log["states"][key] = value
        return key

    def record(self, name, expected, actual, code, before, start):
        after = self.snapshot()
        self.log["scenarios"].append(dict(name=name, sequence=self.seq, expected=expected, actual=actual,
                                          code=code, before=before, after=after, seconds=timer(start)))
        return after

    def interleave(self, pipe, probe):
        status, _ = pipe.recv()
        self.assertEqual(status, "staged")
        # This connection is in the parent, distinct from the worker process.
        selection = lab.selection(self.root, self.seq, self.cfg)
        for path, sql, args in (
            (selection.path, "INSERT INTO runs(run,attempt,start,event) VALUES (?,?,?,?)",
             (self.seq+1, 1, lab.NOW, "schedule")),
            (self.root / "orders.db", "UPDATE approvals SET grant=? WHERE seq=?", (b"conflict", self.seq)),
        ):
            with closing(sqlite3.connect(path, timeout=0)) as db:
                with self.assertRaises(sqlite3.OperationalError) as busy:
                    db.execute(sql, args)
                self.assertEqual(busy.exception.sqlite_errorcode, sqlite3.SQLITE_BUSY)
        with ExitStack() as stack:
            if probe == "withdrawal":
                path = self.root / "editorial.json"
                stack.enter_context(damage(path, path.read_bytes().replace(b"APPROVED", b"REJECTED")))
            pipe.send("continue")
            self.assertTrue(pipe.poll(60))
            return pipe.recv()

    def call(self, action, *, name=None, reject=None, stop=None, race=None, key=None, root=None, cfg=None,
             probe=None, queued=None):
        """One spawn per role. Barrier workers see the same inputs before either can start."""
        started = time.perf_counter()
        before = self.snapshot()
        label = name or action
        expected = reject or ("STOP_" + stop if stop else race or "OK")
        role = key or roles.ROLES.get(action)
        private = self.keys[role][0] if role else None
        barrier = CTX.Barrier(2) if race else None
        workers = []
        outcomes = []
        if queued:
            delayed, old_first = queued
            held, contended = CTX.Event(), CTX.Event()
        try:
            for index in range(2 if race else 1):
                reader, writer = CTX.Pipe(duplex=bool(probe))
                args = (writer, root or self.root, self.seq, cfg or self.cfg, action, private, stop, barrier)
                if queued:
                    if index == 1:
                        args = (writer, self.root, self.seq-1, self.previous, delayed, None, None, barrier)
                    first = (index == 1) == old_first
                    proc = CTX.Process(target=queued_worker, args=(*args, first, held, contended))
                elif probe:
                    proc = CTX.Process(target=paused_worker, args=(*args, probe))
                else:
                    proc = CTX.Process(target=roles.worker, args=args)
                clean = {k: v for k, v in os.environ.items()
                         if k.upper() in {"SYSTEMROOT", "WINDIR", "TEMP", "TMP", "SYSTEMDRIVE"}}
                with patch.dict(os.environ, clean, clear=True):
                    proc.start()
                writer.close()
                workers.append((proc, reader))
            for proc, pipe in workers:
                self.assertTrue(pipe.poll(90), label)
                try:
                    status, payload = self.interleave(pipe, probe) if probe else pipe.recv()
                except EOFError:
                    status, payload = "STOP_" + str(stop), None
                proc.join(20)
                outcomes.append((status, payload, proc.exitcode))
        finally:
            for proc, pipe in workers:
                if proc.is_alive():
                    proc.terminate()
                    proc.join()
                proc.close()
                pipe.close()
        if cfg is None and action in ("promote", "upload") and any(code == 0 for _, _, code in outcomes):
            # Acknowledging a new reference gives the controller a fresh view. Queued copies stay frozen.
            self.cfg["withdrawal"] = lab.withdrawal_view(self.cfg, self.seq, self.cfg["heads"][self.seq])
        if race:
            codes = sorted(x[2] for x in outcomes)
            actual = sorted(x[0] if x[0] != "OK" else x[1] if isinstance(x[1], str) else "OK" for x in outcomes)
            self.record(label, expected, actual, codes, before, started)
            self.assertEqual(actual, sorted(race), (label, actual))
            self.assertEqual(codes, [0, 4] if queued or action in ("approve", "publish") else [0, 0])
            if queued:
                self.assertTrue(contended.is_set())
                self.assertEqual([outcome[2] for outcome in outcomes], [0, 4])
                self.assertEqual(outcomes[1][0], "STALE_ORDER")
                self.log["scenarios"][-1].update(
                    oldFirst=old_first, writeLock="SQLITE_BUSY",
                    senders=[dict(seq=self.seq, action=action, code=0, result=outcomes[0][1]),
                             dict(seq=self.seq-1, action=delayed, code=4, result=outcomes[1][0])])
            return next(value for status, value, code in outcomes if code == 0)
        status, value, code = outcomes[0]
        after = self.record(label, expected, status, code, before, started)
        self.log["scenarios"][-1]["now"] = (cfg or self.cfg).get("now")
        if probe:
            self.log["scenarios"][-1].update(contended=["selection", "orders"], writeLock="SQLITE_BUSY",
                                              duringCommit=probe)
        if status == "OK" and (isinstance(value, str) or action == "repeat"):
            self.log["scenarios"][-1]["returned"] = value
        self.assertEqual((status, code), (expected, 73 if stop else 4 if reject else 0),
                         (label, status, value if status != "OK" else "unexpected acceptance"))
        if reject:
            self.assertEqual(before, after, label)
        return value

    def blocked(self, name, function, error=signing.SigningError):
        started = time.perf_counter()
        before = self.snapshot()
        with self.assertRaises(error) as rejection:
            function()
        after = self.record(name, error.__name__, type(rejection.exception).__name__, None, before, started)
        self.assertEqual(before, after, name)

    def verify_progress(self, signed, confirmed, active, *, approval_sequences=None):
        current = state(self.root)
        self.assertEqual(current["updates"], ["head", "served"] * (active-1) + ["head"] * (confirmed-active))
        self.assertEqual(current["live"], self.cfg["heads"][confirmed])
        self.assertEqual(list(current["releases"]), [str(i) for i in range(2, signed+1)])
        if approval_sequences is None:
            approval_sequences = range(2, self.seq+1)
        self.assertEqual(set(current["approvals"]), {str(n) for n in approval_sequences})
        self.assertEqual(current["served"]["head"] if current["served"] else None,
                         self.cfg["heads"][active] if active > 1 else None)
        if active > 1:
            roles.check_site(site.active_site(self.root / "host", self.root / "live.db", self.trust),
                             {i: gate.files(lab.package(self.root, i)) for i in range(2, active+1)})

    def restore(self, side, *, reject=None, fault=False):
        source = roles.store(self.root, side)
        cfg = {k: self.cfg[k] for k in ("trust", "decisions", "expected", "heads")}
        cfg["restoreFault"] = fault
        with tempfile.TemporaryDirectory(prefix="rhz-read-") as tmp:
            fresh = Path(tmp).resolve()
            if source.is_file():
                shutil.copyfile(source, fresh / "objects.db")
            result = self.call("restore", name="restore_" + side + ("_fault" if fault else ""),
                               root=fresh, cfg=cfg, reject=reject)
            self.assertEqual((fresh / "authority" / CHANNEL).exists(), not reject)
        self.assertFalse(fresh.exists())
        return result

    def both(self):
        reports = {side: self.restore(side) for side in "AB"}
        self.assertEqual(reports["A"], reports["B"])
        self.cfg["readback"] = reports
        self.log["rounds"][self.seq] = reports

    def prepare(self, cuts, probes, choose=None):
        seq, root = self.seq, self.root
        self.cfg.update(parent=self.cfg["heads"][seq-1], parentInventory=lab.digest(gate.files(lab.package(root, seq-1))))
        work = root / str(seq)
        opening = work / self.call("open")
        self.cfg["request"] = lab.open_request(root, seq, self.cfg)
        self.blocked("open_without_decision", lambda: gate.prepare(root / "authority", CHANNEL, opening, seq))
        if choose:
            choose(opening)
        elif cuts:
            self.call("decision", stop="decision")
            self.assertEqual(len(state(root)["approvals"]), seq-2)
            self.assertEqual(len(gate.read_json(root / "editorial.json")["decisions"]), 1)
        else:
            self.call("decision")
        folder = work / self.call("capture")
        self.assertEqual(self.call("witness"), "AUTO_ELIGIBLE")
        result = self.call("observer")
        self.log["captures"][seq] = dict(open=gate.read_json(opening / "change_report.json"),
                                         report=gate.read_json(folder / "change_report.json"),
                                         witness=gate.read_json(work / "proof.json"),
                                         origin=gate.read_json(folder / "monitor_origin.json"),
                                         candidate={k: gate.read_json(folder / "candidate_package" / k)
                                                    for k in lab.EXPECTED}, **result)
        self.call("publish", name="eligible_without_personal_signature", reject="NO_APPROVAL")
        decision = self.call("approve", race=["OK", "DUPLICATE"] if probes else None)
        self.cfg["decisions"][seq] = decision
        self.cfg["withdrawal"] = lab.withdrawal_view(self.cfg, seq, self.cfg["parent"])
        self.assertEqual(lab.approval(root, seq), decision)
        if probes:
            self.authorization_probes(folder)

    def authorization_probes(self, folder):
        root, seq = self.root, self.seq
        for path, case in ((folder / "change_report.json", "report_bytes"),
                           (folder / "candidate_package/bands.json", "payload_bytes"),
                           (lab.package(root, seq-1) / "manifest.json", "previous_bytes")):
            with damage(path, path.read_bytes() + b" "):
                self.call("publish", name=case, reject="SigningError")
        year = folder / "candidate_package" / lab.YEAR
        with damage(year, year.read_bytes().replace(b"T18:15", b"T18:16")):
            self.call("publish", name="shift_after_approval", reject="SigningError")
        path = root / "editorial.json"
        with damage(path, path.read_bytes().replace(b"APPROVED", b"REJECTED")):
            self.call("publish", name="revoked", reject="SigningError")
        proof = folder / "inputs.json"
        for case in ("missing_source", "contradictory_source"):
            data = gate.read_json(proof)
            if case == "missing_source":
                del data["hashes"]["news"]
            else:
                data["hashes"]["orderSearch"] = "0"*64
            with damage(proof, gate.canonical(data)):
                # Regular prepare alone still accepts this exact grant.
                self.assertEqual(gate.prepare(root / "authority", CHANNEL, folder, seq),
                                 gate.canonical(self.cfg["decisions"][seq]["receipt"]))
                self.call("publish", name=case, reject="CAPTURE")
        path = folder.parent / "observation.json"
        with damage(path, path.read_bytes().replace(b'"attempt":1', b'"attempt":2')):
            self.call("publish", name="different_attempt", reject="RUN")
        self.call("publish", name="expired", cfg=dict(self.cfg, now=lab.LATER), reject="STALE")
        selection = lab.selection(root, seq, self.cfg)
        with damage(selection.path, selection.path.read_bytes()):
            selection.begin(seq+1, 1, "2026-12-14T12:01:00Z", "schedule")
            self.call("publish", name="pending_newer_run", cfg=dict(self.cfg, now="2026-12-14T12:02:00Z"),
                      reject="RUN_PENDING")
        with damage(selection.path, selection.path.read_bytes()):
            old = selection.ticket(lab.NOW)
            self.call("new_witness")
            self.assertNotEqual(old, self.call("new_observer"))
            self.call("publish", name="superseded", reject="SUPERSEDED")
        self.call("publish", name="role_swap", key="reviewer", reject="ROLE")
        self.keys["foreign"] = signing.generate_ed25519_keypair()
        self.call("publish", name="unknown_key", key="foreign", reject="ROLE")
        with damage(root / "orders.db", (root / "orders.db").read_bytes()):
            obj = lab.approval(root, seq)
            obj["signature"] = lab.public(bytes(64))
            with cp.transaction(root / "orders.db") as db:
                db.execute("UPDATE approvals SET grant=? WHERE seq=?", (gate.canonical(obj), seq))
            self.call("publish", name="wrong_approval_signature", reject="SigningError")
        for number, name in ((1, "rollback"), (2, "duplicate"), (4, "skip")):
            self.blocked(name, lambda: gate.prepare(root / "authority", CHANNEL, folder, number))

    def reader_probes(self):
        path = lab.package(self.root, self.seq)
        for name in (lab.INDEX, lab.SIG, "bands.json"):
            raw = (path / name).read_bytes()
            # Valid JSON with a changed newline, or a valid encoding of an invalid signature.
            altered = lab.public(bytes(64)).encode() if name == lab.SIG else raw + b" "
            with damage(path / name, altered):
                self.call("verify", name="tamper_" + name, reject="PACKAGE")
        # A *valid* signature on a sequence above the minimum must still fail.
        raw = gate.read_json(path / lab.INDEX)
        for field, value, reason in (("packageSequence", 4, "EXACT_SEQUENCE"), ("channel", "archive_test", "PACKAGE"),
                                     ("keyId", "alien-lab", "PACKAGE")):
            altered = lab.encode(dict(raw, **{field: value}))
            signature = lab.public(signing.sign_bytes_ed25519(altered, self.keys["signer"][0])).encode()
            with damage(path / lab.INDEX, altered), damage(path / lab.SIG, signature):
                self.call("verify", name="signed_wrong_" + field, reject=reason)

    def backup_probes(self):
        root = self.root
        for side in "AB":
            objects = roles.store(root, side)
            with damage(objects):
                self.call("promote", name="missing_" + side, reject="OperationalError")
            with damage(objects, objects.read_bytes()):
                with cp.transaction(objects) as db:
                    db.execute("UPDATE objects SET contents=? WHERE id=?",
                               (b"damaged", self.cfg["expected"][self.seq][lab.INDEX]))
                self.restore(side, reject="SigningError")
                self.call("promote", name="damaged_after_read_" + side, reject="CORRUPT")
        objects = roles.store(root, "B")
        with damage(objects, objects.read_bytes()):
            with cp.transaction(objects) as db:
                cp.put(db, b"other valid object")
            other = self.restore("B")
            self.assertNotEqual(other, self.cfg["readback"]["A"])
            self.call("promote", name="divergent", reject="READBACK",
                      cfg=dict(self.cfg, readback=dict(self.cfg["readback"], B=other)))
            self.call("promote", name="modified_B", reject="SIDE_CHANGED")
        self.cfg["readback"].pop("A")
        self.restore("A", reject="RESTORE", fault=True)
        self.call("promote", name="incomplete_readback", reject="READBACK")
        self.both()
        live = root / "live.db"
        with damage(live):
            self.call("promote", name="missing_reference", reject="OperationalError")
        with damage(live, live.read_bytes()):
            with cp.transaction(live) as db:
                db.execute("UPDATE heads SET head=?", (gate.canonical(dict(self.cfg["parent"], checkpoint="0"*64)),))
            self.call("promote", name="conflicting_reference", reject="SigningError")
        self.call("promote", name="wrong_parent", cfg=dict(self.cfg, parent=self.cfg["heads"][1]), reject="PARENT")
        self.call("upload", name="premature_upload", reject="NOT_CONFIRMED")

    def site_probes(self):
        root = self.root
        with cp.transaction(root / "orders.db") as db:
            rows = dict(db.execute("SELECT * FROM uploads"))
        new = root / "host" / rows[3]
        self.blocked("outdated_activation", lambda: site.activate(
            root / "host", roles.store(root, "A"), root / "live.db", self.trust, self.cfg["heads"][2], rows[2]))
        for name, path, raw in (("partial_site", new / "data/bands.json", None),
                                ("private_site", new / "internal.json", b"PRIVATE_MARKER")):
            with damage(path, raw):
                self.call("activate", name=name, reject="PUBLIC_INVENTORY")
                self.verify_progress(3, 3, 2)

    def run_generation(self, seq, *, probes=False, cuts=False):
        self.seq = seq
        cfg, root = self.cfg, self.root
        cfg.pop("expected", None)
        cfg.pop("readback", None)
        self.prepare(cuts, probes)
        if cuts:
            # Exercise each export interruption separately against the same committed bytes.
            self.call("publish", stop="signed")
            stored = state(root)["payload"][str(seq)]
            self.assertFalse(lab.package(root, seq).exists())
            self.call("export", stop="export")
            self.assertFalse(lab.package(root, seq).exists())
            self.assertEqual(state(root)["payload"][str(seq)], stored)
            self.call("export")
            self.assertEqual(gate.files(lab.package(root, seq)), stored)
        else:
            self.call("publish", race=["SIGNED", "SigningError"] if probes else None)
        self.verify_progress(seq, seq-1, seq-1)
        cfg["expected"] = self.call("verify")
        self.assertEqual(self.call("repeat"), dict(status="NO_CHANGES", candidate=False))
        if probes:
            self.reader_probes()
        for side in "AB":
            if cuts:
                self.call(side, stop=side)
                self.assertEqual(state(root)[side]["sequence"], seq)
            actual = self.call(side)
            self.assertEqual(cfg["heads"].setdefault(seq, actual), actual)
            self.verify_progress(seq, seq-1, seq-1)
        self.both()
        if probes:
            self.backup_probes()
        if cuts:
            self.call("promote", stop="readback")
            self.both()
            self.call("promote", stop="before_ref")
            self.verify_progress(seq, seq-1, seq-1)
            self.call("promote", stop="after_ref")
            self.verify_progress(seq, seq, seq-1)
            self.assertEqual(self.call("promote"), "CONFIRMED")
            self.call("upload", stop="upload")
            self.verify_progress(seq, seq, seq-1)
        else:
            self.call("promote", race=["ADVANCED", "CONFIRMED"] if probes else None)
        self.assertEqual(self.call("upload"), "UPLOADED")
        self.verify_progress(seq, seq, seq-1)
        if probes:
            self.site_probes()
        if cuts:
            self.call("activate", stop="before_active")
            self.verify_progress(seq, seq, seq-1)
            self.call("activate", stop="after_active")
            self.assertEqual(self.call("activate"), "ACTIVE")
        else:
            self.call("activate", race=["ACTIVATED", "ACTIVE"] if probes else None)
        self.verify_progress(seq, seq, seq)
        self.assertEqual(state(root)["uploads"], list(range(2, seq+1)))
        self.assertEqual(self.call("verify"), cfg["expected"])
        self.assertEqual(gate.files(root / "origin"), lab.EXPECTED)

    def ready_for_reference(self, choose=None):
        self.run_generation(2)
        self.previous = deepcopy(self.cfg)
        self.seq = 3
        self.cfg.pop("expected")
        self.cfg.pop("readback")
        self.prepare(False, False, choose)
        self.call("publish")
        self.cfg["expected"] = self.call("verify")
        for side in "AB":
            target = self.call(side)
            self.assertEqual(self.cfg["heads"].setdefault(self.seq, target), target)
        self.both()

    @contextmanager
    def trial(self, change):
        """Isolate fault injections and positive controls in the disposable test only."""
        root = self.root
        selected = lab.selection(root, self.seq, self.cfg)
        with ExitStack() as stack, patch.dict(self.cfg):
            for path in (root / "live.db", root / "orders.db", selected.path):
                stack.enter_context(damage(path, path.read_bytes()))
            if change == "new_run":
                selected.begin(self.seq+1, 1, "2026-12-14T12:01:00Z", "schedule")
            elif change == "revoked":
                path = root / "editorial.json"
                stack.enter_context(damage(path, path.read_bytes().replace(b"APPROVED", b"REJECTED")))
            elif change == "inputs":
                path = lab.folder_for(root, self.seq) / "inputs.json"
                inputs = gate.read_json(path)
                del inputs["hashes"]["news"]
                stack.enter_context(damage(path, gate.canonical(inputs)))
            elif change == "stored_signature":
                grant = lab.approval(root, self.seq)
                grant["signature"] = lab.public(bytes(64))
                with cp.transaction(root / "orders.db") as db:
                    db.execute("UPDATE approvals SET grant=? WHERE seq=?", (gate.canonical(grant), self.seq))
            yield

    def late_case(self, action, change, now, reason):
        name = action + "." + change
        with self.subTest(case=name), self.trial(change):
            accepted = 2 if action == "promote" else 3
            self.verify_progress(3, accepted, 2)
            result = self.call(action, name=name, cfg=dict(self.cfg, now=now), reject=reason)
            if reason:
                self.verify_progress(3, accepted, 2)
            else:
                self.assertEqual(result, "ADVANCED" if action == "promote" else "ACTIVATED")
                self.verify_progress(3, 3, accepted)
        self.verify_progress(3, accepted, 2)

    def test_last_checks(self):
        self.ready_for_reference()
        for action in ("promote", "activate"):
            for change, now, reason in (
                ("fresh", lab.NOW, None),
                ("late", lab.LATER, "STALE"),
                ("new_run", "2026-12-14T12:02:00Z", "RUN_PENDING"),
                ("revoked", lab.NOW, "DECISION"),
                ("inputs", lab.NOW, "CAPTURE"),
                ("stored_signature", lab.NOW, "SigningError"),
            ):
                self.late_case(action, change, now, reason)
            if action == "promote":
                self.call("promote")
                self.call("upload")
        self.call("activate")
        self.verify_progress(3, 3, 3)
        self.log["completed"] = all(row["expected"] == row["actual"] for row in self.log["scenarios"])

    def final_faults(self, action):
        root, cfg = self.root, self.cfg
        work = lab.folder_for(root, 3)
        accepted = 2 if action == "promote" else 3

        def refused(label, reason, *, approvals=(2, 3), **options):
            self.call(action, name=action + "." + label, reject=reason, **options)
            self.verify_progress(3, accepted, 2, approval_sequences=approvals)

        for change, now, reason in (
            ("just_before", "2026-12-14T12:29:59.999999Z", None),
            ("just_after", "2026-12-14T12:30:00.000001Z", "STALE"),
        ):
            self.late_case(action, change, now, reason)
        for label, reason in (("expiry", "STALE"), ("withdrawal", "DECISION")):
            refused("during_" + label, reason, probe=label)
        for role in sorted(lab.ROLES):
            path = work / "inputs.json"
            record = gate.read_json(path)
            record["hashes"][role] = "0"*64
            with damage(path, gate.canonical(record)):
                refused("changed_" + role, "CAPTURE")
        for path, label in ((work / "change_report.json", "report"),
                            (work / "candidate_package" / lab.YEAR, "candidate")):
            with damage(path, path.read_bytes() + b" "):
                refused(label, "BACKUP_MISMATCH")
        with damage(root / "editorial.json"):
            refused("missing_decision", "FileNotFoundError")
        with damage(root / "3/capture.json", (root / "2/capture.json").read_bytes()):
            refused("exchanged_capture", "BINDING")
        with damage(work / "monitor_origin.json"):
            refused("missing_origin", "FileNotFoundError")
        with damage(root / "3/observation.json", (root / "2/observation.json").read_bytes()):
            refused("other_origin", "BACKUP_MISMATCH")
        for name, value, reason in (
            ("missing_order", None, "NO_APPROVAL"),
            ("malformed_order", b"{", "ORDER_FORMAT"),
            ("old_order", lab.canonical(cfg["decisions"][2]), "SigningError"),
        ):
            path = root / "orders.db"
            with damage(path, path.read_bytes()):
                with cp.transaction(path) as db:
                    if value is None:
                        db.execute("DELETE FROM approvals WHERE seq=3")
                    else:
                        db.execute("UPDATE approvals SET grant=? WHERE seq=3", (value,))
                refused(name, reason, approvals=(2,) if value is None else (2, 3))
        # A second valid reviewer signature on a different receipt is still a conflict.
        receipt = dict(cfg["decisions"][3]["receipt"], dataVersion=99)
        sig = signing.sign_bytes_ed25519(lab.canonical(receipt), self.keys["reviewer"][0])
        alternate = lab.canonical(dict(receipt=receipt, signature=lab.public(sig)))
        path = root / "orders.db"
        with damage(path, path.read_bytes()):
            with cp.transaction(path) as db:
                db.execute("UPDATE approvals SET grant=? WHERE seq=3", (alternate,))
            refused("conflicting_grant", "ORDER_MISMATCH")
        ledger = root / "authority" / CHANNEL / "ledger.sqlite3"
        for label, statement, reason in (
            ("release_signature", "UPDATE releases SET signature=zeroblob(64) WHERE seq=3", "ORDER_MISMATCH"),
            ("package_bytes", "UPDATE payload SET contents=zeroblob(1) WHERE seq=3 AND path='bands.json'",
             "EXPORT_BYTES"),
        ):
            with damage(ledger, ledger.read_bytes()):
                with cp.transaction(ledger) as db:
                    db.execute(statement)
                refused(label, reason)
        for side in "AB":
            path = roles.store(root, side)
            with damage(path, path.read_bytes()):
                with cp.transaction(path) as db:
                    db.execute("UPDATE objects SET contents=? WHERE id=?", (b"bad", cfg["heads"][3]["checkpoint"]))
                refused("checkpoint_" + side, "CORRUPT")
        with self.trial("supersede"):
            self.call("new_witness")
            self.call("new_observer")
            refused("superseded", "SUPERSEDED")
        with self.trial("withdraw"):
            path = root / "editorial.json"
            with damage(path, path.read_bytes()):
                self.call("withdraw")
                refused("withdrawn", "REVOKED")
            refused("restored_old_approval", "REVOKED")
        self.verify_progress(3, accepted, 2)

    def test_commit_boundaries(self):
        self.ready_for_reference()
        self.final_faults("promote")
        self.call("promote", stop="after_ref")
        expired = dict(self.cfg, now=lab.LATER)
        before = self.snapshot()
        self.assertEqual(self.call("promote", name="lost_reference_reply", cfg=expired), "CONFIRMED")
        self.assertEqual(self.snapshot(), before)
        self.call("upload", race=["UPLOADED", "UPLOADED"])
        self.final_faults("activate")
        # Separate restart experiment. Neither the accepted head nor the old offer is rolled back.
        with self.trial("restart"):
            self.call("activate", stop="before_active")
            self.call("activate", name="expired_restart", cfg=expired, reject="STALE")
            self.verify_progress(3, 3, 2)
        # Temporary unavailability: recover exactly the same evidence and revalidate both stores.
        path = lab.folder_for(self.root, 3) / "inputs.json"
        with damage(path):
            self.call("activate", name="waiting_for_proof", reject="CAPTURE")
            self.verify_progress(3, 3, 2)
        self.both()
        self.call("activate", name="retry_intact", stop="after_active",
                  cfg=dict(self.cfg, now="2026-12-14T12:10:00Z"))
        self.verify_progress(3, 3, 3)
        before = self.snapshot()
        self.assertEqual(self.call("withdraw"), "ACTIVE")
        self.assertEqual(self.snapshot(), before)
        self.assertEqual(self.call("activate", name="lost_active_reply", cfg=expired), "ACTIVE")
        self.assertEqual(self.snapshot(), before)
        self.verify_progress(3, 3, 3)
        self.log["completed"] = True

    def test_command_assignment(self):
        """A command from the preceding generation must leave the current one usable."""
        self.ready_for_reference()
        current = self.seq
        approved = self.cfg["decisions"][current]["receipt"]["decisions"]
        older = self.previous["decisions"][current-1]["receipt"]["decisions"]
        self.assertTrue(set(approved).isdisjoint(older))
        for stage in ("promote", "activate"):
            accepted = current-1 if stage == "promote" else current
            for sender, action in ((current-1, "withdraw"), (current-1, "decision"), (current, "withdraw")):
                stale = sender != current
                name = f"{stage}_then_{action}_{sender}"
                with self.trial("command"), damage(self.root / "editorial.json",
                                                   (self.root / "editorial.json").read_bytes()):
                    before = state(self.root)
                    self.assertEqual(before["editorial"]["decisions"], approved)
                    self.assertFalse(before["withdrawals"])
                    self.verify_progress(current, accepted, current-1)
                    with self.subTest(case=name, step="command"):
                        try:
                            self.seq = sender
                            self.call(action, name=name, cfg=self.previous if stale else self.cfg,
                                      reject="STALE_ORDER" if stale else None)
                        finally:
                            self.seq = current
                        after = state(self.root)
                        if stale:
                            self.assertEqual(after, before)
                        else:
                            self.verify_command(before, action)
                            self.assertEqual(after["withdrawals"], [current])
                            self.assertEqual(after["editorial"]["decisions"], dict.fromkeys(approved, "REJECTED"))
                            self.assertEqual(after["activeFiles"], before["activeFiles"])
                            self.assertEqual(after["updates"], before["updates"])
                    with self.subTest(case=name, step="follow"):
                        self.call(stage, name="follow_" + name, cfg=self.cfg, reject=None if stale else "REVOKED")
                        self.verify_progress(current, current if stale else accepted,
                                             current if stale and stage == "activate" else current-1)
                self.verify_progress(current, accepted, current-1)
            if stage == "promote":
                self.call("promote")
                self.call("upload")
        self.call("activate")
        self.verify_progress(current, current, current)
        self.log["completed"] = all(row["expected"] == row["actual"] for row in self.log["scenarios"])

    @contextmanager
    def operator_trial(self):
        before = self.snapshot()
        with ExitStack() as stack:
            for name in ("orders.db", "editorial.json"):
                path = self.root / name
                stack.enter_context(damage(path, path.read_bytes()))
            yield
        self.assertEqual(self.snapshot(), before)

    def verify_command(self, before, action):
        after = state(self.root)
        request = self.cfg["request"]
        approved = action == "decision"
        expected = deepcopy(before)
        expected["commands"].append(dict(sequence=self.seq, action=action,
                                         request=request if approved else self.cfg["withdrawal"]))
        if not approved:
            expected["withdrawals"].append(self.seq)
        expected["editorial"] = dict(schemaVersion=1,
                                     decisions={request["change"]: "APPROVED" if approved else "REJECTED"})
        expected["editorialHash"] = gate.digest(gate.canonical(expected["editorial"]))
        self.assertEqual(after, expected)

    def repeat_command(self, action, result, **kwargs):
        before = self.snapshot()
        self.assertEqual(self.call(action, **kwargs), result)
        self.assertEqual(self.snapshot(), before)

    def compete(self, action, stage=None):
        for delayed in ("decision", "withdraw"):
            for old_first in (True, False):
                with self.operator_trial():
                    name = f"{stage or 'open'}.{action}.{delayed}.old_{'first' if old_first else 'last'}"
                    answer = self.cfg["request"]["change"] if action == "decision" else "WITHDRAWN"
                    before = state(self.root)
                    self.call(action, name=name, race=[answer, "STALE_ORDER"], queued=(delayed, old_first))
                    self.verify_command(before, action)
                    if stage:
                        self.call(stage, name=name + ".follow", reject="REVOKED")

    def initial_commands(self, opening):
        request = self.cfg["request"]
        for field in ("channel", "identity", "sequence", "order", "change", "expected",
                      "comparison", "files", "report", "inputs", "parent", "action"):
            edited = dict(request)
            edited[field] = self.previous["request"][field] if field in ("sequence", "change") else "other"
            self.call("decision", name="wrong_" + field, cfg=dict(self.cfg, request=edited), reject="ORDER_BINDING")
        self.call("decision", name="missing_request", cfg=dict(self.cfg, request=None), reject="ORDER_BINDING")
        path = opening / "change_report.json"
        with damage(path, path.read_bytes() + b" "):
            self.call("decision", name="revised_report", reject="ORDER_BINDING")
        path = opening / "candidate_package" / lab.YEAR
        with damage(path, path.read_bytes() + b" "):
            self.call("decision", name="revised_candidate", reject="OPEN_REPORT")
        path = self.root / "editorial.json"
        with damage(path, gate.canonical(dict(schemaVersion=1, decisions={request["change"]: "REJECTED"}))):
            self.call("decision", name="revised_pending", reject="DECISION_STATE")
        self.compete("decision")
        before = state(self.root)
        with self.operator_trial():
            self.call("decision", name="double_choice", race=[request["change"], "ALREADY_APPROVED"])
            self.verify_command(before, "decision")
        self.call("decision", name="lost_choice", stop="decision")
        self.verify_command(before, "decision")
        self.repeat_command("decision", "ALREADY_APPROVED", name="retry_choice")

    def pending_commands(self, stage):
        view = self.cfg["withdrawal"]
        for field in ("action", "request", "grant", "comparison", "expected", "accepted"):
            self.call("withdraw", name=stage + ".wrong_" + field, reject="STALE_VIEW",
                      cfg=dict(self.cfg, withdrawal=dict(view, **{field: "other"})))
        self.call("withdraw", name=stage + ".missing_view", reject="STALE_VIEW", cfg=dict(self.cfg, withdrawal=None))
        self.call("withdraw", name=stage + ".mixed_request", reject="ORDER_BINDING",
                  cfg=dict(self.cfg, request=self.previous["request"]))
        self.call("withdraw", name=stage + ".mixed_grant", reject="ORDER_GRANT",
                  cfg=dict(self.cfg, decisions=self.previous["decisions"]))
        path = self.root / "editorial.json"
        with damage(path, path.read_bytes().replace(b"APPROVED", b"REJECTED")):
            for action in ("withdraw", "decision"):
                self.call(action, name=stage + ".revised_" + action, reject="DECISION_STATE")
        with self.operator_trial():
            with cp.transaction(self.root / "orders.db") as db:
                db.execute("DELETE FROM commands WHERE action='open' AND seq=?", (self.seq,))
            self.call("withdraw", name=stage + ".no_assignment", reject="ORDER_BINDING")
            self.call(stage, name=stage + ".no_assignment.follow", reject="ORDER_BINDING")
        self.compete("withdraw", stage)
        before = state(self.root)
        with self.operator_trial():
            self.call("withdraw", name=stage + ".double_revoke", race=["WITHDRAWN", "ALREADY_WITHDRAWN"])
            self.verify_command(before, "withdraw")
            self.call(stage, name=stage + ".blocked", reject="REVOKED")
        with self.operator_trial():
            original = path.read_bytes()
            self.call("withdraw", name=stage + ".lost_revoke", stop="withdraw")
            self.verify_command(before, "withdraw")
            self.repeat_command("withdraw", "ALREADY_WITHDRAWN", name=stage + ".retry_revoke")
            self.call("decision", name=stage + ".late_choice", reject="REVOKED")
            with damage(path, original):
                self.call("decision", name=stage + ".restored_choice", reject="REVOKED")
                self.call(stage, name=stage + ".restored_blocked", reject="REVOKED")
        self.repeat_command("decision", "ALREADY_APPROVED", name=stage + ".receipt")

    def test_operator_commands(self):
        self.ready_for_reference(choose=self.initial_commands)
        old_view = deepcopy(self.cfg)
        self.pending_commands("promote")
        self.call("promote")
        self.call("upload")
        self.call("withdraw", name="old_pending_view", cfg=old_view, reject="STALE_VIEW")
        self.pending_commands("activate")
        self.call("activate", stop="after_active")
        self.repeat_command("activate", "ACTIVE", name="confirmed_after_disconnect")
        self.repeat_command("withdraw", "ACTIVE", name="closed_withdrawal")
        self.repeat_command("decision", "ALREADY_APPROVED", name="closed_choice")
        current = self.seq
        try:
            self.seq -= 1
            for action in ("open", "withdraw", "decision"):
                self.call(action, name="completed.old_" + action, cfg=self.previous, reject="STALE_ORDER")
        finally:
            self.seq = current
        with self.operator_trial():
            # A later external rejection cannot undo an activation with a lost response.
            with cp.transaction(self.root / "orders.db") as db:
                db.execute("INSERT INTO withdrawals VALUES (?)", (current,))
                db.execute("INSERT INTO commands VALUES (?,?,?)",
                           (current, "withdraw", gate.canonical(self.cfg["withdrawal"])))
            path = self.root / "editorial.json"
            path.write_bytes(path.read_bytes().replace(b"APPROVED", b"REJECTED"))
            self.repeat_command("activate", "ACTIVE", name="closed_after_rejection",
                                cfg=dict(self.cfg, now=lab.LATER))
        self.repeat_command("activate", "ACTIVE", name="still_active")
        self.verify_progress(current, current, current)
        self.log["completed"] = True

    def test_release_and_refusals(self):
        base = self.root / "origin"
        path = base / "bands.json"
        with damage(path, path.read_bytes() + b" "):
            self.assertTrue(gate.validate_package_directory(base, gate.SCHEMA).is_valid)
            target = self.root / "wrong"
            self.blocked("other_valid_origin", lambda: gate.initialize(
                target, CHANNEL, self.trust.reviewer, self.trust.signer, lab.KEY_ID, self.root / "editorial.json"))
            self.assertFalse((target / CHANNEL).exists())
        self.run_generation(2)
        self.run_generation(3, probes=True)
        self.log["completed"] = True

    def test_interrupt_and_resume(self):
        self.run_generation(2)
        self.run_generation(3, cuts=True)
        self.assertEqual([x["actual"][5:] for x in self.log["scenarios"] if x["code"] == 73], list(CUTS))
        self.log["completed"] = True

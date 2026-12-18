"""Short-lived process roles and interruption points for the Windows package tests."""
from base64 import b64decode
from contextlib import contextmanager, ExitStack
import os
from pathlib import Path
import shutil
import sqlite3
import traceback
from unittest.mock import patch

import package_lab_fixture as lab
from comparison_selection_fixture import Hold
from rockharz_checker import release_site as site
from rockharz_checker.release_gate import digest, read_json, require
from rockharz_checker import release_checkpoint as cp, release_gate as gate, signing
from rockharz_checker.release_provenance import signed

# A process receives at most one private key, never via the environment or argv.
ROLES = {"witness": "witness", "observer": "observer_key", "approve": "reviewer",
         "new_witness": "witness", "new_observer": "observer_key",
         "publish": "signer", "A": "checkpoint_key", "B": "checkpoint_key"}
CHANNEL = lab.CHANNEL


def reference(root, side):
    return root / side / "ref.db"


def store(root, side):
    return root / side / "objects.db"


def provision(path, trust):
    cp.create_store(path, references=True)
    cp.provision(path, trust)


def initialize(root, trust):
    lab.write_base(root / "origin")
    lab.save(root / "editorial.json", dict(schemaVersion=1, decisions={}))
    gate.initialize(root / "authority", CHANNEL, trust.reviewer, trust.signer, trust.key_id, root / "editorial.json")
    (root / "orders.db").touch(exist_ok=False)
    with cp.transaction(root / "orders.db") as db:
        db.execute("CREATE TABLE approvals(seq INTEGER PRIMARY KEY, grant BLOB NOT NULL)")
        db.execute("CREATE TABLE uploads(seq INTEGER PRIMARY KEY, version TEXT UNIQUE)")
        db.execute("CREATE TABLE withdrawals(seq INTEGER PRIMARY KEY)")
        db.execute("""CREATE TABLE commands(seq INTEGER NOT NULL, action TEXT NOT NULL,
                      request BLOB NOT NULL, PRIMARY KEY(seq, action))""")
    provision(root / "live.db", trust)
    # Count effective SQL updates, including writes of the same value.
    with cp.transaction(root / "live.db") as db:
        db.execute("CREATE TABLE audit(kind TEXT)")
        for column in ("head", "served"):
            db.execute(f"""CREATE TRIGGER count_{column} AFTER UPDATE OF {column} ON heads
                           BEGIN INSERT INTO audit VALUES ('{column}'); END""")
    for side in "AB":
        (root / side).mkdir()
        cp.create_store(store(root, side), references=False)
        provision(reference(root, side), trust)


def object_map(db):
    result = {}
    for key, raw in db.execute("SELECT id,contents FROM objects"):
        require(digest(raw) == key, "CORRUPT")
        result[key] = len(raw)
    return result


def seal(root, seq, cfg, side, private):
    trust, parent = cfg["trust"], cfg["parent"]
    objects, refs = store(root, side), reference(root, side)
    current = cp.head(refs, trust)
    if current == parent:
        current = cp.seal(root / "authority", objects, refs, trust, parent,
                          *lab.material(root, seq), private)
    require(current["sequence"] == seq and current["indexSha256"] == cfg["expected"][seq][lab.INDEX],
            "SIDE_HEAD")
    return current


def restore_isolated(root, seq, cfg):
    """The controller supplied an isolated directory containing only one object store."""
    trust = cfg["trust"]
    require(set(p.name for p in root.iterdir()) == {"objects.db"}, "ISOLATION")
    objects, refs = root / "objects.db", root / "fresh.db"
    lab.write_base(root / "origin")
    lab.save(root / "empty.json", dict(schemaVersion=1, decisions={}))
    provision(refs, trust)
    parent = cp.genesis(trust)
    for n in range(2, seq+1):
        cp.advance(objects, refs, trust, parent, cfg["heads"][n])
        parent = cfg["heads"][n]
    require(not (root / "authority").exists(), "RESTORE_TARGET")
    with patch.object(gate, "export", side_effect=OSError("RESTORE")) if cfg.get("restoreFault") else ExitStack():
        head = cp.restore(root / "authority", objects, refs, trust, root / "empty.json")
    inventories = lab.read_chain(root, seq, trust, cfg["decisions"], cfg["expected"])
    require(head == parent, "RESTORE_HEAD")
    with cp.transaction(objects) as db:
        contents = object_map(db)
    return dict(head=head, chain=inventories, objects=contents)


def validate_authorization(root, seq, cfg, selected, orders, ledger, copies):
    """Check all independent authorities while their write locks are held."""
    trust, parent, target = cfg["trust"], cfg["parent"], cfg["heads"][seq]
    require(parent == cfg["heads"][seq-1] and parent["sequence"] == seq-1
            and target["sequence"] == seq and parent["channelId"] == target["channelId"] == trust.identity,
            "PARENT")
    require(not orders.execute("SELECT 1 FROM withdrawals WHERE seq=?", (seq,)).fetchone(), "REVOKED")
    row = orders.execute("SELECT grant FROM approvals WHERE seq=?", (seq,)).fetchone()
    require(row is not None, "NO_APPROVAL")
    _, db, policy = ledger
    try:
        decision = gate.strict_json_loads(row[0].decode())
        receipt = lab.canonical(decision["receipt"])
        signature = b64decode(decision["signature"], validate=True)
    except (ValueError, KeyError, TypeError, AttributeError) as exc:
        raise signing.SigningError("ORDER_FORMAT") from exc
    require(isinstance(decision["receipt"], dict), "ORDER_FORMAT")
    gate.verified_grant(policy, seq, receipt, signature)
    require(row[0] == lab.canonical(cfg["decisions"][seq])
            and db.execute("SELECT receipt,signature FROM releases WHERE seq=?", (seq,)).fetchone()
            == (receipt, signature), "ORDER_MISMATCH")
    lab.read_chain(root, seq, trust, cfg["decisions"], cfg["expected"], locked=ledger)
    run, evidence, artifact = lab.material(root, seq)
    for objects, refs in copies:
        require(cp.current(refs, trust) == target
                and object_map(objects) == cfg["readback"]["A"]["objects"], "SIDE_CHANGED")
        record = cp.checkpoint(objects, trust, target)
        require(record["parent"] == parent and record["files"] == cfg["expected"][seq]
                and record["approvalSignature"] == decision["signature"]
                and cp.get(objects, record["receipt"]) == receipt
                and record["selection"] == run and record["evidence"] == evidence
                and cp.get(objects, record["artifact"]) == artifact, "BACKUP_MISMATCH")
    lab.replay(root, seq, cfg, selected, receipt, cfg["now"])
    lab.require_approval(root, seq, cfg, orders, decision["receipt"])


def transition(root, seq, cfg, stop, *, activate):
    """Only live.db changes. Commit it first, while all other inputs are still pinned."""
    trust, parent, target = cfg["trust"], cfg["parent"], cfg["heads"][seq]
    live, host = root / "live.db", root / "host"
    # Same lock order for either writer. Do not open a second connection to a pinned DB.
    with ExitStack() as stack:
        selected = stack.enter_context(cp.transaction(lab.selection(root, seq, cfg).path))
        orders = stack.enter_context(cp.transaction(root / "orders.db"))
        ledger = stack.enter_context(gate.locked(root / "authority", CHANNEL))
        copies = [(stack.enter_context(cp.transaction(store(root, side))),
                   stack.enter_context(cp.transaction(reference(root, side)))) for side in "AB"]
        authority = stack.enter_context(cp.transaction(live))

        @contextmanager
        def pinned(path):
            yield {live: authority, store(root, "A"): copies[0][0]}[path]

        with patch.object(cp, "transaction", pinned), patch.object(site, "transaction", pinned):
            state = site.deployment_status(live, trust)
            served = state["served"]
            if activate:
                require(state["accepted"] == target, "NOT_CONFIRMED")
                upload = orders.execute("SELECT version FROM uploads WHERE seq=?", (seq,)).fetchone()
                require(upload, "NO_UPLOAD")
                version, = upload
                require(len(version) == 32 and all(c in "0123456789abcdef" for c in version), "DEPLOYMENT")
                if served and served["head"] == target:
                    require(served["deploymentId"] == version, "DEPLOYMENT")
                    check_site(host / version, cfg["expected"])
                    return "ACTIVE"
                check_site(host / version, cfg["expected"])
            elif state["accepted"] == target:
                return "CONFIRMED"
            else:
                require(state["accepted"] == parent, "PARENT")
            require((served is None and parent == cp.genesis(trust))
                    or (served is not None and served["head"] == parent), "PARENT")
            receipts = cfg["readback"]
            require(set(receipts) == {"A", "B"} and receipts["A"] == receipts["B"]
                    and receipts["A"]["chain"] == cfg["expected"] and receipts["A"]["head"] == target,
                    "READBACK")
            if not activate:
                interrupt(stop, "readback")
            validate_authorization(root, seq, cfg, selected, orders, ledger, copies)
            if activate:
                interrupt(stop, "before_active")
                site.activate(host, store(root, "A"), live, trust, target, version)
                check_site(host / version, cfg["expected"])
            else:
                interrupt(stop, "before_ref")
                cp.advance(store(root, "A"), live, trust, parent, target)
            # The SQL update is still invisible. A late file change must roll it back.
            validate_authorization(root, seq, cfg, selected, orders, ledger, copies)
    interrupt(stop, "after_active" if activate else "after_ref")
    return "ACTIVATED" if activate else "ADVANCED"


def promote(root, seq, cfg, stop):
    # A lost acknowledgement needs no new grant and must never trigger another update.
    if cp.head(root / "live.db", cfg["trust"]) == cfg["heads"][seq]:
        return "CONFIRMED"
    return transition(root, seq, cfg, stop, activate=False)


def public_inventory(expected):
    latest = max(expected)
    result = {"data/" + k: v for k, v in expected[latest].items()}
    for seq, files in expected.items():
        result.update({f"packages/{seq}/data/{k}": v for k, v in files.items()})
    return result


def check_site(directory, expected):
    require(gate.files(directory) == public_inventory(expected), "PUBLIC_INVENTORY")
    for name in gate.files(directory):
        data = (directory / name).read_bytes().lower()
        require(not any(marker in data for marker in
                        (b"private key", b"secret", b"authorization", b"access_token", b"file://",
                         b"users\\", b"users/", b"monitor_origin", b"editorialdecisions", b"reviewer",
                         b"checkersha256", b"private_marker", b"sqlite")), "PRIVATE")


def deploy(root, seq, cfg, action, stop):
    trust, target = cfg["trust"], cfg["heads"][seq]
    live, host = root / "live.db", root / "host"
    with cp.transaction(root / "orders.db") as db:
        state = site.deployment_status(live, trust)
        require(state["accepted"] == target, "NOT_CONFIRMED")
        row = db.execute("SELECT version FROM uploads WHERE seq=?", (seq,)).fetchone()
        if state["served"] and state["served"]["head"] == target:
            require(row == (state["served"]["deploymentId"],), "DEPLOYMENT")
            check_site(site.active_site(host, live, trust), cfg["expected"])
            return "ACTIVE"
        if action == "upload":
            if row:
                check_site(host / row[0], cfg["expected"])
                return "UPLOADED"
            with during_write(stop, "upload", "site"):
                head, version = site.upload(host, store(root, "A"), live, trust)
            require(head == target, "HEAD")
            check_site(host / version, cfg["expected"])
            db.execute("INSERT INTO uploads VALUES (?,?)", (seq, version))
            return "UPLOADED"
    return transition(root, seq, cfg, stop, activate=True)


def interrupt(stop, point):
    if stop == point:
        os._exit(73)  # deliberate hard stop of this disposable worker, no Python cleanup


@contextmanager
def during_write(stop, point, segment):
    original = Path.write_bytes

    def write(path, data):
        result = original(path, data)
        if segment in path.parts:
            interrupt(stop, point)
        return result

    with patch.object(Path, "write_bytes", write):
        yield

def apply_editorial(root, orders, seq, action, request, decisions):
    """The journal is authoritative. Replace the projection once under the same writer lock."""
    orders.execute("INSERT INTO commands VALUES (?,?,?)", (seq, action, gate.canonical(request)))
    pending = root / "editorial.pending"
    lab.save(pending, dict(schemaVersion=1, decisions=decisions))
    pending.replace(root / "editorial.json")


def operator_command(root, seq, cfg, action):
    # The initial choice predates selection.db. Never create it on behalf of an old sender.
    trust, parent = cfg["trust"], cfg["parent"]
    work = root / str(seq)
    with ExitStack() as stack:
        if action == "withdraw":
            selected = stack.enter_context(cp.transaction(lab.selection(root, seq, cfg).path))
        orders = stack.enter_context(cp.transaction(root / "orders.db"))
        _, ledger, policy = stack.enter_context(gate.locked(root / "authority", CHANNEL))
        live = stack.enter_context(cp.transaction(root / "live.db"))
        head = cp.current(live, trust)
        raw, = live.execute("SELECT served FROM heads WHERE channel=?", (CHANNEL,)).fetchone()
        visible = gate.strict_json_loads(raw.decode())["head"] if raw else cp.genesis(trust)
        latest, = ledger.execute("SELECT max(seq) FROM releases").fetchone()
        last = latest if latest is not None else gate.FLOORS[CHANNEL]
        editorial = (root / "editorial.json").read_bytes()
        if action == "open":
            previous, = orders.execute("SELECT max(seq) FROM commands").fetchone()
            require(type(seq) is int and last == seq-1 and head == visible == parent
                    and parent == cfg["heads"][seq-1] and parent["sequence"] == seq-1
                    and (previous == latest) and cfg["parentInventory"] == lab.digest(gate.files(
                        lab.package(root, seq-1))), "STALE_ORDER")
            prior = {}
            if latest is not None:
                receipt, = ledger.execute("SELECT receipt FROM releases WHERE seq=?", (latest,)).fetchone()
                prior = gate.strict_json_loads(receipt.decode())["decisions"]
            require(editorial == gate.canonical(dict(schemaVersion=1, decisions=prior)), "DECISION_STATE")
            work.mkdir()
            shutil.copytree(lab.package(root, seq-1), work / "baseline")
            control = lab.selection(root, seq, cfg)
            witness = lab.observe(root, seq, control.scope, cfg["measurement"], initial=True)
            lab.save(work / "open.json", witness)
            request = lab.open_request(root, seq, cfg)
            apply_editorial(root, orders, seq, action, request, {})
            return request["order"]

        request = lab.current_order(root, seq, cfg, orders)
        key = request["change"]
        approved = {key: "APPROVED"}
        recorded = lab.event(orders, seq, "decision")
        revoked = orders.execute("SELECT 1 FROM withdrawals WHERE seq=?", (seq,)).fetchone()
        withdrawal = lab.event(orders, seq, "withdraw")
        grant = orders.execute("SELECT grant FROM approvals WHERE seq=?", (seq,)).fetchone()
        require(bool(revoked) == (withdrawal is not None), "REVOCATION_STATE")
        if action == "decision":
            require(not revoked, "REVOKED")
            if recorded is not None:
                require(recorded == gate.canonical(request)
                        and editorial == gate.canonical(dict(schemaVersion=1, decisions=approved)), "DECISION_STATE")
                return "ALREADY_APPROVED"
            require(last == seq-1 and head == visible == parent and grant is None, "STALE_ORDER")
            require(editorial == gate.canonical(dict(schemaVersion=1, decisions={})), "DECISION_STATE")
            apply_editorial(root, orders, seq, action, request, approved)
            return key

        require(grant is not None and grant[0] == gate.canonical(cfg["decisions"].get(seq)), "ORDER_GRANT")
        decision = cfg["decisions"][seq]
        receipt = gate.canonical(decision["receipt"])
        signature = b64decode(decision["signature"], validate=True)
        proof = gate.verified_grant(policy, seq, receipt, signature)
        require(recorded == gate.canonical(request) and proof["decisions"] == approved
                and lab.digest(proof["files"]) == request["files"]
                and proof["previousSha256"] == cfg["parentInventory"], "ORDER_GRANT")
        require(last == seq-1 or (last == seq and ledger.execute(
            "SELECT receipt,signature FROM releases WHERE seq=?", (seq,)).fetchone() == (receipt, signature)),
            "ORDER_GRANT")
        view = cfg.get("withdrawal")
        if revoked:
            require(gate.canonical(view) == withdrawal, "STALE_VIEW")
            return "ALREADY_WITHDRAWN"
        require(gate.canonical(view) == gate.canonical(lab.withdrawal_view(cfg, seq, head)), "STALE_VIEW")
        if visible == head and head["sequence"] == seq:
            require(head == cfg["heads"].get(seq), "STALE_ORDER")
            return "ACTIVE"
        require(visible == parent and (head == parent or head == cfg["heads"].get(seq)), "STALE_ORDER")
        require(editorial == gate.canonical(dict(schemaVersion=1, decisions=approved)), "DECISION_STATE")
        require(lab.selection(root, seq, cfg).selected(selected, cfg["now"]) == view["comparison"], "SUPERSEDED")
        orders.execute("INSERT INTO withdrawals VALUES (?)", (seq,))
        apply_editorial(root, orders, seq, action, view, {key: "REJECTED"})
        return "WITHDRAWN"


def perform(root, seq, cfg, action, private, stop):
    trust = cfg["trust"]
    role = ROLES.get(action)
    if role:
        expected = cfg["witness"] if role == "witness" else getattr(trust, role)
        require(lab.public(signing.extract_raw_public_key_from_private_pem(private)) == expected, "ROLE")
    else:
        require(private is None, "KEY_LEAK")
    if action == "restore":
        return restore_isolated(root, seq, cfg)
    if action == "verify":
        return lab.read_chain(root, seq, trust, cfg["decisions"], cfg.get("expected"))
    if action == "initialize":
        initialize(root, trust)
        return cp.genesis(trust)
    if action in ("A", "B"):
        result = seal(root, seq, cfg, action, private)
        interrupt(stop, action)
        return result
    if action == "promote":
        return promote(root, seq, cfg, stop)
    if action in ("upload", "activate"):
        return deploy(root, seq, cfg, action, stop)

    work = root / str(seq)
    control = lab.selection(root, seq, cfg)
    if action in ("open", "decision", "withdraw"):
        result = operator_command(root, seq, cfg, action)
        interrupt(stop, action)
        return result
    if action == "capture":
        control.initialize()
        control.begin(seq, 1, lab.START, "schedule")
        witness = lab.observe(root, seq, control.scope, cfg["measurement"])
        first = read_json(work / "open.json")
        require(all(witness[k] == first[k] for k in ("responses", "sources", "candidateSha256")), "CHANGED")
        lab.save(work / "capture.json", witness)
        return witness["capture"]
    if action == "witness":
        witness = read_json(work / "capture.json")
        proof = signed(witness, private)
        lab.save(work / "proof.json", proof)
        return lab.compare(work, control.scope, proof)["comparison"]["packageResult"]
    if action == "new_witness":
        control.begin(seq+1, 1, lab.NOW, "schedule")
        witness = lab.observe(root, seq, control.scope, cfg["measurement"])
        witness["origin"]["runId"] = seq+1
        inputs = work / witness["capture"] / "inputs.json"
        lab.save(inputs, dict(read_json(inputs), origin=witness["origin"]))
        lab.save(work / "new.json", signed(witness, private))
        return "NEW_CAPTURE"
    if action == "new_observer":
        newer = lab.compare(work, control.scope, read_json(work / "new.json"), newer=True)
        control.finish(signed(newer, private))
        return control.ticket(lab.NOW)
    if action == "observer":
        return lab.attest(root, seq, cfg, private)
    if action == "approve":
        return lab.approve(root, seq, cfg, private)
    if action == "publish":
        export = gate.export

        def committed(*args):
            interrupt(stop, "signed")
            return export(*args)

        with patch.object(gate, "export", committed), during_write(stop, "export", "generation"):
            lab.publish(root, seq, cfg, private, cfg["now"])
        return "SIGNED"
    if action == "export":
        with during_write(stop, "export", "generation"), \
                patch.object(signing, "sign_bytes_ed25519", side_effect=AssertionError("RESIGN")):
            gate.export(root / "authority", CHANNEL, seq)
        return "EXPORTED"
    if action == "repeat":
        return lab.observe(root, seq, control.scope, cfg["measurement"], repeat=True)
    raise AssertionError(action)


def worker(pipe, root, seq, cfg, action, private, stop, barrier):
    """No exception strings containing local paths, command lines or key material cross the pipe."""
    try:
        if barrier is not None:
            barrier.wait(timeout=30)
        with lab.adapter(root):
            value = perform(root, seq, cfg, action, private, stop)
        pipe.send(("OK", value))
    except (signing.SigningError, Hold, OSError, sqlite3.Error) as exc:
        reason = str(exc)
        if not (reason.isascii() and reason.replace("_", "").isalnum() and reason.isupper() and len(reason) < 60):
            reason = type(exc).__name__
        frames = [(Path(f.filename).name, f.lineno) for f in traceback.extract_tb(exc.__traceback__)]
        pipe.send((reason, frames[-5:]))
        raise SystemExit(4) from None
    except Exception as exc:
        frames = [(Path(f.filename).name, f.lineno) for f in traceback.extract_tb(exc.__traceback__)]
        pipe.send((type(exc).__name__, frames[-5:]))
        raise SystemExit(5) from None
    finally:
        pipe.close()

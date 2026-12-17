"""Local models of two independent services: immutable objects and a protected, monotonic ref."""
from contextlib import closing, contextmanager
import base64
from pathlib import Path
import re
import sqlite3
import tempfile

from . import release_gate as gate
from .release_provenance import authenticated, signed, verify_run
from .validator import strict_json_loads


def create_store(path, *, references):
    """Explicit administrative provisioning only. Operational methods never create a database."""
    gate._assert_no_symlink_components(path, "Dienstspeicher")
    with path.open("xb"):
        pass
    with closing(sqlite3.connect(path)) as db, db:
        if references:
            db.execute("CREATE TABLE heads(channel TEXT PRIMARY KEY, identity TEXT UNIQUE, head BLOB, served BLOB)")
            db.execute("CREATE TABLE role_keys(public_key TEXT PRIMARY KEY, channel TEXT NOT NULL)")
        else:
            db.execute("CREATE TABLE objects(id TEXT PRIMARY KEY, contents BLOB NOT NULL)")


@contextmanager
def transaction(path):
    gate._assert_no_symlink_components(path, "Dienstspeicher")
    with closing(sqlite3.connect(path.resolve().as_uri() + "?mode=rw", uri=True, timeout=30)) as db, db:
        db.execute("PRAGMA synchronous=FULL")
        db.execute("BEGIN IMMEDIATE")
        yield db


def genesis(trust):
    channel = trust.channel
    signed_index = gate.bootstrap(channel) / "package_index.json"
    return {"channelId": trust.identity, "sequence": gate.FLOORS[channel], "checkpoint": gate.GENESIS[channel],
            "indexSha256": gate.digest(signed_index.read_bytes()) if signed_index.exists() else None}


def provision(refs, trust):
    with transaction(refs) as db:
        db.executemany("INSERT INTO role_keys VALUES(?,?)",
                       ((key, trust.channel) for key in (trust.reviewer, trust.signer, trust.checkpoint_key, trust.observer_key)))
        db.execute("INSERT INTO heads VALUES(?,?,?,NULL)", (trust.channel, trust.identity, gate.canonical(genesis(trust))))


def current(db, trust):
    row = db.execute("SELECT head,served FROM heads WHERE channel=? AND identity=?", (trust.channel, trust.identity)).fetchone()
    gate.require(row is not None, "Kanalreferenz oder Vertrauensbasis fehlt.")
    head = strict_json_loads(row[0].decode())
    gate.require(head["channelId"] == trust.identity and type(head["sequence"]) is int
                 and head["sequence"] >= gate.FLOORS[trust.channel], "Ungültige Kanalreferenz.")
    if row[1] is not None:
        served = strict_json_loads(row[1].decode())["head"]
        gate.require(served["channelId"] == trust.identity and (served["sequence"] < head["sequence"] or served == head),
                     "Kanalreferenz liegt hinter dem aktivierten Angebot oder widerspricht ihm.")
    return head


def head(refs, trust):
    with transaction(refs) as db:
        return current(db, trust)


def get(db, key):
    gate.require(isinstance(key, str) and re.fullmatch("[a-f0-9]{64}", key), "Ungültige Objektreferenz.")
    row = db.execute("SELECT contents FROM objects WHERE id=?", (key,)).fetchone()
    gate.require(row is not None and gate.digest(row[0]) == key, "Sicherungsobjekt fehlt oder ist beschädigt.")
    return row[0]


def put(db, raw):
    key = gate.digest(raw)
    db.execute("INSERT OR IGNORE INTO objects VALUES(?,?)", (key, raw))
    gate.require(get(db, key) == raw, "Widersprüchliches Sicherungsobjekt.")
    return key


def advance(objects, refs, trust, parent, successor):
    # The independent reference service accepts only a signed next checkpoint; runner-local locks
    # or the mere presence of uploaded bytes confer no right to move the published head.
    with transaction(objects) as db:
        row = checkpoint(db, trust, successor)
        gate.require(row["parent"] == parent, "Signierter Checkpoint verweist auf einen anderen Vorgänger.")
        receipt = get(db, row["receipt"])
        policy = {"channel": trust.channel, "keyId": trust.key_id, "signer": trust.signer, "reviewer": trust.reviewer}
        gate.verified_grant(policy, row["sequence"], receipt, base64.b64decode(row["approvalSignature"], validate=True))
        verify_run(trust, row["evidence"], row["selection"], get(db, row["artifact"]), receipt)
    with transaction(refs) as db:
        actual = current(db, trust)
        if actual == successor:
            return
        gate.require(actual == parent and successor["sequence"] == actual["sequence"] + 1,
                     "Kanalreferenz wurde zwischenzeitlich fortgeschrieben.")
        db.execute("UPDATE heads SET head=? WHERE channel=?", (gate.canonical(successor), trust.channel))


def seal(root, objects, refs, trust, parent, selection, evidence, artifact, checkpoint_private):
    """Publish to the model's authority only after every object is durable. CAS is the commit point."""
    with gate.locked(root, trust.channel) as (directory, ledger, policy):
        gate.require((policy["reviewer"], policy["signer"], policy["keyId"], policy["anchor"]) ==
                     (trust.reviewer, trust.signer, trust.key_id, gate.GENESIS[trust.channel]), "Falsche Registeridentität.")
        seq, inventory, data = gate.predecessor(directory, ledger, policy)
        gate.require(parent["channelId"] == trust.identity and seq == parent["sequence"] + 1,
                     "Kandidat hat nicht den erwarteten Vorgänger.")
        receipt, signature = ledger.execute("SELECT receipt,signature FROM releases WHERE seq=?", (seq,)).fetchone()
        grant = gate.verified_grant(policy, seq, receipt, signature)
        verify_run(trust, evidence, selection, artifact, receipt)
        if parent["sequence"] == gate.FLOORS[trust.channel]:
            gate.require(parent == genesis(trust), "Abweichender Kanalursprung.")
            previous = gate.GENESIS[trust.channel]
        else:
            with transaction(objects) as db:
                previous = checkpoint(db, trust, parent)["inventory"]
        gate.require(grant["previousSha256"] == previous and grant["previousSequence"] == parent["sequence"],
                     "Lokales Paket zweigt von einem anderen Vorgänger ab.")
        with transaction(objects) as db:
            payload = {name: put(db, (data / name).read_bytes()) for name in gate.files(data)}
            gate.require(gate.digest(gate.canonical(payload)) == inventory, "Paket beim Sichern geändert.")
            body = {"schema": "rhz-checkpoint-v1", "channelId": trust.identity, "sequence": seq, "parent": parent,
                    "inventory": inventory, "files": payload, "receipt": put(db, receipt),
                    "approvalSignature": base64.b64encode(signature).decode(), "artifact": put(db, artifact),
                    "selection": selection, "evidence": evidence}
            envelope = signed(body, checkpoint_private)
            authenticated(envelope, trust.checkpoint_key)
            cid = put(db, gate.canonical(envelope))
    successor = {"channelId": trust.identity, "sequence": seq, "checkpoint": cid,
                 "indexSha256": payload["package_index.json"]}
    advance(objects, refs, trust, parent, successor)
    return successor


def checkpoint(objects, trust, reference):
    envelope = strict_json_loads(get(objects, reference["checkpoint"]).decode())
    body = authenticated(envelope, trust.checkpoint_key)
    gate.require(body["schema"] == "rhz-checkpoint-v1" and body["channelId"] == reference["channelId"] == trust.identity
                 and body["sequence"] == reference["sequence"] == body["parent"]["sequence"] + 1
                 and body["parent"]["channelId"] == trust.identity and body["files"]["package_index.json"] == reference["indexSha256"]
                 and gate.digest(gate.canonical(body["files"])) == body["inventory"], "Widersprüchlicher Checkpoint.")
    return body


def restore(root, objects, refs, trust, editorial):
    """Rebuild into a fresh root. Never copy a foreign SQLite schema or runner-specific paths."""
    target = gate.channel_dir(root, trust.channel)
    gate.require(not target.exists(), "Wiederherstellungsziel existiert bereits.")
    expected = head(refs, trust)
    anchor = genesis(trust)
    records = []
    cursor = expected
    root.mkdir(exist_ok=True, parents=True)
    with tempfile.TemporaryDirectory(dir=root) as tmp:
        stage = Path(tmp)
        gate.initialize(stage, trust.channel, trust.reviewer, trust.signer, trust.key_id, editorial)
        with transaction(objects) as db:
            while cursor["sequence"] > anchor["sequence"]:
                row = checkpoint(db, trust, cursor)
                records.append(row)
                cursor = row["parent"]
            gate.require(cursor == anchor, "Sicherungskette endet nicht am geprüften Ursprung.")
            previous = anchor["checkpoint"]
            for row in reversed(records):
                seq = row["sequence"]
                with gate.locked(stage, trust.channel) as (_, ledger, policy):
                    receipt = get(db, row["receipt"])
                    signature = base64.b64decode(row["approvalSignature"], validate=True)
                    grant = gate.verified_grant(policy, seq, receipt, signature)
                    gate.require(grant["previousSequence"] == seq - 1 and grant["previousSha256"] == previous,
                                 "Unterbrochene Freigabekette.")
                    verify_run(trust, row["evidence"], row["selection"], get(db, row["artifact"]), receipt)
                    gate.require(set(row["files"]) == grant["files"].keys() | {"package_index.json", "package_index.json.sig"},
                                 "Unzulässiges Dateiinventar im Register.")
                    ledger.execute("INSERT INTO releases VALUES(?,?,?,?)", (seq, receipt, signature, row["inventory"]))
                    ledger.executemany("INSERT INTO payload VALUES(?,?,?)",
                                       ((seq, name, get(db, key)) for name, key in row["files"].items()))
                gate.export(stage, trust.channel, seq)
                previous = row["inventory"]
        with transaction(refs) as db:
            gate.require(current(db, trust) == expected, "Referenz während der Wiederherstellung verändert.")
            (stage / trust.channel).rename(target)
    return expected

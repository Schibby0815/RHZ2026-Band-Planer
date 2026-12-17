"""Local model of immutable Pages deployments. Only the complete selected site root is served."""
from base64 import b64decode
from pathlib import Path
import tempfile
import uuid

from . import release_gate as gate
from .release_checkpoint import checkpoint, current, genesis, get, head, transaction


def generations(db, trust, reference):
    rows = []
    while reference["sequence"] > gate.FLOORS[trust.channel]:
        row = checkpoint(db, trust, reference)
        rows.append(row)
        reference = row["parent"]
    gate.require(reference == genesis(trust) and rows, "Kein freigegebenes Angebot.")
    return rows


def inventory(rows):
    expected = {}
    for row in rows:
        for name, checksum in row["files"].items():
            expected[f"packages/{row['sequence']}/data/{name}"] = checksum
            if row is rows[0]:
                expected["data/" + name] = checksum
    return expected


def upload(host, objects, refs, trust):
    reference = head(refs, trust)
    gate._assert_no_symlink_components(host, "Hostingbereich")
    host.mkdir(parents=True, exist_ok=True)
    policy = {"channel": trust.channel, "keyId": trust.key_id, "signer": trust.signer, "reviewer": trust.reviewer}
    with tempfile.TemporaryDirectory(dir=host) as tmp, transaction(objects) as db:
        stage = Path(tmp) / "site"
        rows = generations(db, trust, reference)
        grants = {}
        for row in rows:
            grant = gate.verified_grant(policy, row["sequence"], get(db, row["receipt"]), b64decode(row["approvalSignature"], validate=True))
            grants[row["sequence"]] = grant
            gate.require(set(row["files"]) == grant["files"].keys() | {"package_index.json", "package_index.json.sig"},
                         "Unerwartete Dateien in der statischen Generation.")
        expected = inventory(rows)
        for name, checksum in expected.items():
            dest = stage / name
            gate.require(dest.resolve().is_relative_to(stage.resolve()) and "\\" not in name and ":" not in name
                         and all(p not in ("", ".", "..") for p in name.split("/")), "Ungültiger statischer Paketpfad.")
            dest.parent.mkdir(parents=True, exist_ok=True)
            dest.write_bytes(get(db, checksum))
        gate.require(gate.files(stage) == expected, "Unvollständiger Upload.")
        for row in rows:
            seq = row["sequence"]
            gate.verify_materialized(stage / f"packages/{seq}/data", seq, policy, row["inventory"], grants[seq])
        version = uuid.uuid4().hex
        stage.rename(host / version)
    return reference, version


def activate(host, objects, refs, trust, reference, version):
    gate.require(len(version) == 32 and all(c in "0123456789abcdef" for c in version), "Unbekannte Deployment-ID.")
    with transaction(objects) as db:
        expected = inventory(generations(db, trust, reference))
    with transaction(refs) as db:
        gate.require(current(db, trust) == reference, "Veralteter Deployment-Auftrag.")
        gate.require(gate.files(host / version) == expected, "Gemischtes oder unvollständiges Deployment.")
        db.execute("UPDATE heads SET served=? WHERE channel=?",
                   (gate.canonical({"head": reference, "deploymentId": version}), trust.channel))
    return host / version


def deployment_status(refs, trust):
    with transaction(refs) as db:
        accepted = current(db, trust)
        version, = db.execute("SELECT served FROM heads WHERE channel=?", (trust.channel,)).fetchone()
        return {"accepted": accepted, "served": gate.strict_json_loads(version.decode()) if version is not None else None}


def active_site(host, refs, trust):
    served = deployment_status(refs, trust)["served"]
    gate.require(served is not None, "Noch kein aktiviertes Angebot.")
    version = served["deploymentId"]
    gate.require(len(version) == 32 and all(c in "0123456789abcdef" for c in version), "Beschädigte Deployment-ID.")
    directory = host / version
    gate.require(gate.digest((directory / "data/package_index.json").read_bytes()) == served["head"]["indexSha256"],
                 "Aktiver Index widerspricht der unabhängigen Bereitstellungsreferenz.")
    return directory

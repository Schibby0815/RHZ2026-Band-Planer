"""Local release authority. SQLite commits the receipt and immutable signed bytes together."""
import base64
from contextlib import closing, contextmanager
from datetime import datetime
import os
import stat
from urllib.parse import urlsplit
import hashlib
import json
from pathlib import Path
import re
import shutil
import sqlite3
import tempfile
import uuid

from .editorial import load_decisions
from .signing import (SigningError, TrustedKeyEntry, _stage_signed_package,
                      extract_raw_public_key_from_private_pem, verify_bytes_ed25519,
                      verify_signed_package)
from .validator import strict_json_loads, validate_package_directory, validate_candidate_against_baseline

ROOT = Path(__file__).resolve().parents[2]
SCHEMA = ROOT / "app/src/main/resources/schema"
ARCHIVE = ROOT / "app/src/archiveTest/resources"
FLOORS = {"production": 1, "archive_test": 14}
# Byte inventories of the independently checked bundled #1 and signed archive #14.
GENESIS = {
    "production": "3a43d6903347f2d754ad83f38748217b7fa311e7ecd7e4296a685baab7684a20",
    "archive_test": "5fe0177ad447e86e5811661d782e404144e88fb871b09f77254f45d4e4c4e98c",
}


def require(condition, message):
    if not condition:
        raise SigningError(message)


def canonical(value):
    return (json.dumps(value, ensure_ascii=False, sort_keys=True, separators=(",", ":")) + "\n").encode()


def digest(raw):
    return hashlib.sha256(raw).hexdigest()


def read_json(path):
    return strict_json_loads(path.read_bytes().decode("utf-8"))


def _assert_no_symlink_components(path, label):
    path = path.absolute()
    for entry in (path, *path.parents):
        if entry.exists() or entry.is_symlink():
            info = entry.lstat()
            require(not stat.S_ISLNK(info.st_mode) and not getattr(info, "st_file_attributes", 0) & 1024,
                    f"Verknüpfung in {label}: {entry}")


def _assert_no_symlinks_inside(directory, label):
    for parent, directories, filenames in os.walk(directory, followlinks=False):
        for name in directories + filenames:
            path = Path(parent) / name
            info = path.lstat()
            require((stat.S_ISDIR(info.st_mode) or stat.S_ISREG(info.st_mode))
                    and not getattr(info, "st_file_attributes", 0) & 1024, f"Verknüpfung in {label}: {path}")


def files(directory):
    _assert_no_symlink_components(directory, "Paketbestand")
    _assert_no_symlinks_inside(directory, "Paketbestand")
    return {p.relative_to(directory).as_posix(): digest(p.read_bytes())
            for p in sorted(directory.rglob("*")) if p.is_file()}


def monitor_origin(baseline):
    from .source_provenance import measure
    return {"runId": str(uuid.uuid4()), **measure(ROOT),
            "baselineSha256": digest(canonical(files(baseline)))}


def write_origin(folder, origin, baseline):
    current = monitor_origin(baseline)
    require(all(origin[k] == current[k] for k in ("commit", "gitSourceSha256", "checkerSha256", "baselineSha256")),
            "Quellstand oder Vorgänger während des Monitorlaufs verändert.")
    (folder / "monitor_origin.json").write_bytes(canonical({
        **origin, "reportSha256": digest((folder / "change_report.json").read_bytes())}))


def channel_dir(root, channel):
    require(channel in FLOORS, "Unbekannter Veröffentlichungskanal.")
    _assert_no_symlink_components(root, "Lokaler Veröffentlichungsstand")
    path = root.resolve() / channel
    require(not path.is_relative_to(ROOT) or path.is_relative_to(ROOT / "build"),
            "Lokale Veröffentlichung im Projekt nur unter build zulässig.")
    _assert_no_symlink_components(path, "Kanal")
    return path


def bootstrap(channel):
    if channel == "production":
        return ROOT / "app/src/main/assets"
    directory = ARCHIVE / "online_test_feed/v14_reviewed_media"
    key = TrustedKeyEntry("rhz-archivetest-ed25519-v14", (ARCHIVE / "archive_test_v14.pub").read_text().strip(), channel)
    verified = verify_signed_package(directory, SCHEMA, [key], channel, 14)
    require(verified.is_valid and verified.index_data["packageSequence"] == 14, "Archivanker #14 ungültig.")
    return directory


def initialize(root, channel, reviewer, signer, key_id, editorial):
    path = channel_dir(root, channel)
    review_key = base64.b64decode(reviewer, validate=True)
    package_key = base64.b64decode(signer, validate=True)
    require(len(review_key) == len(package_key) == 32 and review_key != package_key and key_id,
            "Zwei verschiedene öffentliche Ed25519-Schlüssel erforderlich.")
    load_decisions(editorial, {})
    baseline = bootstrap(channel)
    require(validate_package_directory(baseline, SCHEMA, allow_signed_index_files=channel == "archive_test").is_valid,
            "Ungültiges Ausgangspaket.")
    anchor = digest(canonical(files(baseline)))
    require(anchor == GENESIS[channel], "Ausgangsbestand weicht von der geprüften Erstregistrierung ab.")
    path.parent.mkdir(parents=True, exist_ok=True)
    if path.exists():
        raise FileExistsError(path)
    with tempfile.TemporaryDirectory(dir=path.parent) as tmp:
        fresh = Path(tmp) / "channel"
        fresh.mkdir()
        with closing(sqlite3.connect(fresh / "ledger.sqlite3")) as db, db:
            db.execute("CREATE TABLE policy (document BLOB NOT NULL)")
            db.execute("CREATE TABLE releases (seq INTEGER PRIMARY KEY, receipt BLOB NOT NULL, signature BLOB NOT NULL, inventory TEXT NOT NULL)")
            db.execute("CREATE TABLE payload (seq INTEGER, path TEXT, contents BLOB NOT NULL, PRIMARY KEY(seq,path))")
            db.execute("INSERT INTO policy VALUES (?)", (canonical({
                "channel": channel, "reviewer": reviewer, "signer": signer, "keyId": key_id,
                "editorial": str(editorial.resolve()), "anchor": anchor}),))
        # Concurrent initializers cannot replace a non-empty committed channel.
        fresh.rename(path)


@contextmanager
def locked(root, channel):
    directory = channel_dir(root, channel)
    ledger = directory / "ledger.sqlite3"
    _assert_no_symlink_components(ledger, "Veröffentlichungsregister")
    with closing(sqlite3.connect(ledger.as_uri() + "?mode=rw", uri=True, timeout=30)) as db, db:
        db.execute("PRAGMA synchronous=FULL")
        db.execute("BEGIN IMMEDIATE")
        policy, = db.execute("SELECT document FROM policy").fetchone()
        policy = json.loads(policy)
        require(policy["channel"] == channel, "Kanalregister vertauscht.")
        yield directory, db, policy


def output(directory, sequence):
    return directory / "packages" / str(sequence) / "data"


def verified_grant(policy, sequence, receipt, signature):
    require(verify_bytes_ed25519(receipt, signature, base64.b64decode(policy["reviewer"])),
            "Gespeicherte Freigabesignatur ungültig.")
    grant = strict_json_loads(receipt.decode())
    require(grant["sequence"] == sequence and grant["channel"] == policy["channel"]
            and grant["signer"] == policy["signer"] and grant["keyId"] == policy["keyId"],
            "Gespeicherte Freigabe gehört zu einem anderen Veröffentlichungsstand.")
    return grant


def verify_materialized(directory, sequence, policy, expected, grant):
    require(digest(canonical(files(directory))) == expected, "Dateibestand des veröffentlichten Vorgängers abweichend.")
    key = TrustedKeyEntry(policy["keyId"], policy["signer"], policy["channel"])
    result = verify_signed_package(directory, SCHEMA, [key], policy["channel"], sequence)
    require(result.is_valid and result.index_data["packageSequence"] == sequence, "Veröffentlichte Signatur ungültig.")
    require({f["path"]: f["sha256"] for f in result.index_data["files"]} == grant["files"],
            "Gespeicherter Index weicht von der Freigabe ab.")


def predecessor(directory, db, policy):
    channel = policy["channel"]
    row = db.execute("SELECT seq,inventory,receipt,signature FROM releases ORDER BY seq DESC LIMIT 1").fetchone()
    if row:
        seq, fingerprint, receipt, signature = row
        grant = verified_grant(policy, seq, receipt, signature)
        path = output(directory, seq)
        verify_materialized(path, seq, policy, fingerprint, grant)
    else:
        seq, fingerprint = FLOORS[channel], policy["anchor"]
        path = bootstrap(channel)
        require(digest(canonical(files(path))) == fingerprint, "Gebündelter oder signierter Ausgangsstand verändert.")
    return seq, fingerprint, path


def schedule_suggestions(changes, before, after, year):
    """Advisory only, after validation. Group all changes per event to avoid partial approvals."""
    old = {e["eventId"]: e for e in before}
    new = {e["eventId"]: e for e in after}
    grouped = {}
    for change in changes:
        grouped.setdefault(change.get("eventId"), []).append(change)
    suggestions = []
    for event_id, group in grouped.items():
        a, b = old.get(event_id), new.get(event_id)
        if not a or not b or a["type"] != "BAND" or b["type"] != "BAND":
            continue
        if any(a.get(k) != b.get(k) for k in ("dayDate", "festivalId", "bandId")):
            continue
        if any(e.get("status") not in {"SCHEDULED", "SHIFTED"}
               or e.get("stage") not in {"Dark Stage", "Rock Stage"} for e in (a, b)):
            continue
        if not all(c["type"] in {"TIME_SHIFT", "STAGE_SHIFT"} and c["bandId"] == a["bandId"]
                   and c["source"]["sourceId"] == f"src_rhz_{year}_running_order"
                   and urlsplit(c["source"]["url"]).scheme == "https"
                   and urlsplit(c["source"]["url"]).hostname == "www.rockharz-festival.com" for c in group):
            continue
        if all(e.get("startTime") and e.get("endTime")
               and 0 < (datetime.fromisoformat(e["endTime"]) - datetime.fromisoformat(e["startTime"])).total_seconds() <= 21600
               for e in (a, b)):
            suggestions.append(event_id)
    return sorted(suggestions)


def review(directory, db, policy, monitor, sequence, snapshot):
    seq, fingerprint, previous = predecessor(directory, db, policy)
    require(sequence == seq + 1, f"Erwartete nächste Sequenz ist #{seq + 1}.")
    require(not output(directory, sequence).parent.exists(), "Veröffentlichungsziel existiert bereits.")
    require(not directory.is_relative_to(monitor.resolve()) and not monitor.resolve().is_relative_to(directory),
            "Monitor- und Veröffentlichungsordner müssen getrennt sein.")
    _assert_no_symlink_components(monitor, "Monitorlauf")
    for name in ("change_report.json", "monitor_origin.json", "candidate_package"):
        _assert_no_symlink_components(monitor / name, "Monitoreingabe")
    raw = (monitor / "change_report.json").read_bytes()
    report = strict_json_loads(raw.decode())
    origin = read_json(monitor / "monitor_origin.json")
    require(origin["reportSha256"] == digest(raw) and origin["baselineSha256"] == fingerprint
            and re.fullmatch("[0-9a-f]{40,64}", origin["commit"])
            and re.fullmatch("[0-9a-f]{64}", origin["checkerSha256"])
            and str(uuid.UUID(origin["runId"])) == origin["runId"], "Monitorherkunft oder Vorgänger ungültig.")
    require(report["status"]["lastResult"] == "CHANGES_DETECTED_CANDIDATE_VALID" and report["hasChanges"]
            and not report["error"] and not report["candidateBlockedBy"] and not report["openReviewIds"]
            and report["validation"]["packageValid"] and report["validation"]["baselineGuardValid"]
            and report["sourcesChecked"] and all(s["status"] == 200 for s in report["sourcesChecked"]),
            "Monitorprüfung ausstehend, abgelehnt oder fehlerhaft.")
    year = report["targetYear"]
    require(type(year) is int and year >= 2026 and report["baselineManifestSha256"] == digest((previous / "manifest.json").read_bytes()),
            "Jahr oder Vorgängermanifest abweichend.")
    observations = report["status"]["observations"]
    decisions = load_decisions(Path(policy["editorial"]), observations)
    require(decisions == report["editorialDecisions"], "Entscheidungsregister seit Monitorlauf verändert.")
    concrete = report["changes"] + report["metadataChanges"]
    require(concrete, "Keine konkrete Datenänderung.")
    for item in concrete:
        key = item.get("changeId") or item["changeKey"]
        require(decisions.get(key) == "APPROVED" and observations[key]["present"],
                f"Konkrete Datenänderung ohne Zustimmung: {key}")
    for key, row in observations.items():
        if row["year"] == year and row["present"]:
            require(key in decisions and (key.startswith("hint_") or decisions[key] == "APPROVED"),
                    f"Offene Prüfung oder abgelehnte Datenänderung: {key}")
    candidate = monitor / "candidate_package"
    _assert_no_symlinks_inside(candidate, "Kandidat")
    shutil.copytree(candidate, snapshot, symlinks=True)
    inventory = files(snapshot)
    require(inventory == report["candidateChecksumsSha256"], "Kandidatenbestand nach Monitorprüfung verändert.")
    validation = validate_package_directory(snapshot, SCHEMA)
    guard = validate_candidate_against_baseline(previous, snapshot, year, expect_data_change=True)
    require(validation.is_valid and guard.is_valid, f"Paketprüfung: {validation.errors + guard.errors}")
    versions = {r["year"]: r["dataVersion"] for r in read_json(snapshot / "manifest.json")["years"]}
    require(versions[year] == report["candidateDataVersion"], "Datenversion abweichend.")
    def events(path):
        year_entry = next((r for r in read_json(path / "manifest.json")["years"] if r["year"] == year), None)
        return read_json(path / year_entry["dataUrl"])["events"] if year_entry else []
    suggestions = schedule_suggestions(concrete, events(previous), events(snapshot), year)
    receipt = {"scheduleReviewSuggestions": suggestions, "schema": "rhz-release-approval-v1", "channel": policy["channel"], "keyId": policy["keyId"],
               "signer": policy["signer"], "sequence": sequence, "year": year, "dataVersion": versions[year],
               "previousSequence": seq, "previousSha256": fingerprint, "origin": origin,
               "files": inventory, "decisions": decisions}
    return canonical(receipt), previous


def prepare(root, channel, monitor, sequence):
    with locked(root, channel) as (directory, db, policy), tempfile.TemporaryDirectory(dir=directory) as tmp:
        receipt, _ = review(directory, db, policy, monitor, sequence, Path(tmp) / "candidate")
        return receipt


def publish(root, channel, monitor, sequence, approval, signature, private_key):
    with locked(root, channel) as (directory, db, policy), tempfile.TemporaryDirectory(dir=directory) as tmp:
        snapshot = Path(tmp) / "candidate"
        receipt, previous = review(directory, db, policy, monitor, sequence, snapshot)
        require(receipt == approval and verify_bytes_ed25519(receipt, signature, base64.b64decode(policy["reviewer"])),
                "Fehlende, veraltete oder ungültige Veröffentlichungsfreigabe.")
        require(extract_raw_public_key_from_private_pem(private_key) == base64.b64decode(policy["signer"]),
                "Signierschlüssel gehört nicht zum Kanal.")
        data = Path(tmp) / "data"
        grant = json.loads(receipt)
        _stage_signed_package(snapshot, data, SCHEMA, private_key, policy["keyId"], channel, sequence,
                              previous_published_dir=previous, target_year=grant["year"], stamp_year=False)
        inventory = files(data)
        require({k:v for k,v in inventory.items() if k not in ("package_index.json", "package_index.json.sig")}
                == grant["files"], "Signierte Nutzdateien weichen von der Freigabe ab.")
        require(load_decisions(Path(policy["editorial"]), {}) == grant["decisions"],
                "Freigabe während der Signierung geändert.")
        db.execute("INSERT INTO releases VALUES (?,?,?,?)", (sequence, receipt, signature, digest(canonical(inventory))))
        db.executemany("INSERT INTO payload VALUES (?,?,?)",
                       ((sequence, name, (data / name).read_bytes()) for name in inventory))
    # If materialization fails, the committed bytes can be exported again without signing.
    return export(root, channel, sequence)


def export(root, channel, sequence):
    with locked(root, channel) as (directory, db, policy):
        target = output(directory, sequence)
        _assert_no_symlink_components(target, "Exportziel")
        require(not target.parent.exists(), "Veröffentlichungsziel existiert bereits.")
        row = db.execute("SELECT inventory,receipt,signature FROM releases WHERE seq=?", (sequence,)).fetchone()
        require(row is not None, "Sequenz fehlt im Register.")
        inventory, receipt, signature = row
        grant = verified_grant(policy, sequence, receipt, signature)
        target.parent.parent.mkdir(exist_ok=True)
        with tempfile.TemporaryDirectory(dir=directory) as tmp:
            stage = Path(tmp) / "generation"
            data = stage / "data"
            for name, raw in db.execute("SELECT path,contents FROM payload WHERE seq=?", (sequence,)):
                require(name and not any(p in ("", ".", "..") for p in name.split("/"))
                        and "\\" not in name and ":" not in name, "Ungültiger gespeicherter Dateipfad.")
                dest = data / name
                dest.parent.mkdir(parents=True, exist_ok=True)
                dest.write_bytes(raw)
            verify_materialized(data, sequence, policy, inventory, grant)
            stage.rename(target.parent)
        return target

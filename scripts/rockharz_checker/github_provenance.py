"""Independently selected GitHub report evidence. Never grants authority to publish."""
import base64
import binascii
from dataclasses import dataclass
from datetime import datetime, timezone
import hashlib
import io
import re
import stat
import zipfile

from .github_reader import EvidenceError, field, integer, parse_json


@dataclass(frozen=True)
class Selection:
    repo: str = "Schibby0815/RHZ2026-Band-Planer"
    repository_id: int = 1261947584
    workflow: int = 452250153
    path: str = ".github/workflows/rockharz-data-check.yml"
    workflow_sha256: str = "21a1d0936f359aeb034fbdded84e0715c20d8b75be267a90acbc4f21dfb73653"
    branch: str = "master"
    commit: str = "ddbca294759faf64491fa4784b68ddbe5de037c5"
    run: int = 49355191308
    attempt: int = 1
    run_number: int = 4
    job: int = 151886977547
    event: str = "workflow_dispatch"
    artifact: int = 16791733540
    size: int = 5039
    digest: str = "41d77432d1ee074150daeae7ae7452a06e73215c7509dbdd703384e89f3f6b04"

    def __post_init__(self):
        # A misconfigured selection must never redefine an ID's expected JSON type.
        for key in ("repository_id", "workflow", "run", "run_number", "attempt", "job", "artifact", "size"):
            integer(vars(self), key)


STEPS = ("Run actions/checkout@11d5960a326750d5838078e36cf38b85af677262",
         "Run actions/setup-python@a26af69be951a213d495a4c3e4e4022e16d87065",
         "Datenchecker und dauerhafte Zustandsverwaltung testen", "Letzten Prüfstand laden",
         "Offizielle Quellen und neue Bands prüfen", "Lauf zusammenfassen",
         "Run actions/upload-artifact@ea165f8d65b6e75b540449e92b4886f43607fa02",
         "Neuen oder manuell angeforderten Kandidaten sichern", "Erfolgs- oder Fehlerzustand dauerhaft sichern")
REPORT = "rockharz-checker/change_report."


def require(ok, message):
    if not ok:
        raise EvidenceError(message)


def matches(obj, **fields):
    for k, v in fields.items():
        require(field(obj, k, type(v)) == v, f"Fehlender oder widersprüchlicher Wert für {k}.")


def sha(data):
    return hashlib.sha256(data).hexdigest()


def stamp(value, name="Zeitstempel"):
    pattern = r"[0-9]{4}-[0-9]{2}-[0-9]{2}T[0-9]{2}:[0-9]{2}:[0-9]{2}(?:\.[0-9]{1,6})?(?:Z|[+-](?:[01][0-9]|2[0-3]):[0-5][0-9])"
    require(isinstance(value, str) and re.fullmatch(pattern, value), f"Ungültiger Zeitstempel für {name}.")
    try:
        return datetime.fromisoformat(value)
    except ValueError as exc:
        raise EvidenceError(f"Ungültiges Kalenderdatum oder Uhrzeit für {name}.") from exc


def timestamp(obj, key):
    return stamp(field(obj, key, str), key)


def only_record(data, key):
    rows = field(data, key, list)
    require(len(rows) == 1 and isinstance(rows[0], dict), f"Kein eindeutiger Datensatz für {key}.")
    return rows[0]


def collect(reader, p):
    root = "repos/" + p.repo
    run = f"{root}/actions/runs/{p.run}"
    wf = reader.json(f"{root}/contents/{p.path}?ref={p.commit}")
    def keep(obj, fields):
        require(isinstance(obj, dict) and all(k in obj for k in fields.split()), "Unvollständige GitHub-Antwort.")
        return {key: obj[key] for key in fields.split()}

    data = {"repository": reader.json(root), "workflow": reader.json(f"{root}/actions/workflows/{p.workflow}"),
            "file": keep(wf, "path sha encoding type content"),
            "run": reader.json(run), "attempt": reader.json(f"{run}/attempts/{p.attempt}"),
            "jobs": reader.pages(f"{run}/attempts/{p.attempt}/jobs", "jobs"),
            "artifacts": reader.pages(f"{run}/artifacts", "artifacts")}
    # Store only replay inputs. Raw API responses include unrelated actor metadata and URLs.
    data["repository"] = keep(data["repository"], "id full_name default_branch")
    data["workflow"] = keep(data["workflow"], "id path state")
    for key in ("run", "attempt"):
        entry = keep(data[key], "id run_number workflow_id path head_branch head_sha event run_attempt status conclusion created_at run_started_at updated_at repository head_repository")
        for field in ("repository", "head_repository"):
            entry[field] = keep(entry[field], "id full_name")
        data[key] = entry
    data["jobs"] = [keep(j, "id name run_id run_attempt head_sha head_branch status conclusion started_at completed_at steps") for j in data["jobs"]]
    data["artifacts"] = [keep(a, "id name size_in_bytes expired digest created_at expires_at workflow_run")
                         | ({"updated_at": a["updated_at"]} if "updated_at" in a else {}) for a in data["artifacts"]]
    data["observedAt"] = datetime.now(timezone.utc).isoformat()
    return data


def selected_artifact(data, p, job_start):
    artifacts = field(data, "artifacts", list)
    if p.attempt == 1:
        return only_record(data, "artifacts")
    # GitHub lists artifacts for the entire run. Earlier attempts may still be retained.
    selected = []
    ids = set()
    for artifact in artifacts:
        aid = integer(artifact, "id")
        require(aid not in ids, "Doppelte Artefakt-ID.")
        ids.add(aid)
        if aid == p.artifact:
            selected.append(artifact)
            continue
        name = field(artifact, "name", str)
        previous = re.fullmatch(rf"rockharz-(?:checker-report|candidate)-{p.run}-([1-9][0-9]*)", name)
        require(previous and len(previous[1]) <= len(str(p.attempt)) and int(previous[1]) < p.attempt
                and timestamp(artifact, "created_at") < job_start, "Artefakt keinem früheren Versuch zuordenbar.")
        matches(field(artifact, "workflow_run", dict), id=p.run, repository_id=p.repository_id,
                head_repository_id=p.repository_id, head_sha=p.commit, head_branch=p.branch)
    require(len(selected) == 1, "Kein eindeutiges Artefakt für den ausgewählten Versuch.")
    return selected[0]


def verify_metadata(data, p):
    def repo(obj):
        matches(obj, id=p.repository_id, full_name=p.repo)
    repository = field(data, "repository", dict)
    repo(repository)
    matches(repository, default_branch=p.branch)
    matches(field(data, "workflow", dict), id=p.workflow, path=p.path)
    f = field(data, "file", dict)
    matches(f, encoding="base64", path=p.path, type="file")
    try:
        raw = base64.b64decode("".join(field(f, "content", str).split()), validate=True)
    except (binascii.Error, ValueError) as exc:
        raise EvidenceError("Ungültige Base64-Kodierung der Workflowdatei.") from exc
    require(sha(raw) == p.workflow_sha256, "Workflowbytes widersprechen Vertrauensvorgabe.")
    blob = hashlib.sha1(b"blob " + str(len(raw)).encode() + b"\0" + raw).hexdigest()
    matches(f, sha=blob)

    observed = timestamp(data, "observedAt")
    job = only_record(data, "jobs")
    matches(job, id=p.job, run_id=p.run, run_attempt=p.attempt, head_sha=p.commit, head_branch=p.branch,
            name="check", status="completed", conclusion="success")
    start, end = timestamp(job, "started_at"), timestamp(job, "completed_at")
    require(start <= end, "Jobabschluss liegt vor dem Jobstart.")
    for key in ("run", "attempt"):
        run = field(data, key, dict)
        matches(run, id=p.run, run_number=p.run_number, workflow_id=p.workflow, path=p.path,
                head_branch=p.branch, head_sha=p.commit, run_attempt=p.attempt, event=p.event,
                status="completed", conclusion="success")
        repo(field(run, "repository", dict))
        repo(field(run, "head_repository", dict))
        created = timestamp(run, "created_at")
        started = timestamp(run, "run_started_at")
        updated = timestamp(run, "updated_at")
        # A rerun retains the run number. Each API view must independently bracket this job.
        require(created <= started <= start, f"{key}: created_at/run_started_at widersprechen dem Jobstart.")
        require(end <= updated <= observed, f"{key}: updated_at widerspricht Jobende oder Beobachtungszeit.")

    steps = field(job, "steps", list)
    required = [s for s in steps if field(s, "name", str) in STEPS]
    require(tuple(s["name"] for s in required) == STEPS, "Prüfschritte fehlen oder widersprechen dem Workflow.")
    previous_number = 0
    for step in steps:
        number = integer(step, "number")
        require(number > previous_number, "Doppelte oder ungeordnete Schrittnummer.")
        previous_number = number
        skipped = step["name"] == STEPS[-2]
        matches(step, status="completed", conclusion="skipped" if skipped else "success")
        if skipped and step.get("started_at") is None and step.get("completed_at") is None:
            continue
        require(start <= timestamp(step, "started_at") <= timestamp(step, "completed_at") <= end,
                "Schrittzeit außerhalb des Jobs.")

    a = selected_artifact(data, p, start)
    matches(a, id=p.artifact, name=f"rockharz-checker-report-{p.run}-{p.attempt}", expired=False,
            size_in_bytes=p.size, digest="sha256:" + p.digest)
    matches(field(a, "workflow_run", dict), id=p.run, repository_id=p.repository_id,
            head_repository_id=p.repository_id, head_sha=p.commit, head_branch=p.branch)
    created = timestamp(a, "created_at")
    require(start <= created <= end, "Erstellungszeit des Artefakts außerhalb des Jobs.")
    require(observed < timestamp(a, "expires_at"), "Artefakt war bei Beobachtung abgelaufen.")
    # Snapshots from the original reader did not retain the artifact's updated_at.
    if "updated_at" in a:
        require(created <= timestamp(a, "updated_at") <= observed, "Ungültige Aktualisierungszeit des Artefakts.")
    return blob


def reports(raw):
    with zipfile.ZipFile(io.BytesIO(raw)) as archive:
        entries = archive.infolist()
        require(sorted(e.filename for e in entries) == [REPORT + "json", REPORT + "md"], "Unerwartetes Archivinventar.")
        for e in entries:
            require(e.file_size <= 2 << 20 and not e.flag_bits & 1 and
                    stat.S_IFMT(e.external_attr >> 16) in (0, stat.S_IFREG), "Unzulässiger Archiveintrag.")
        require(archive.read(REPORT + "md").decode("utf-8-sig").strip(), "Markdown-Bericht leer.")
        return parse_json(archive.read(REPORT + "json").decode("utf-8-sig"))


def verify(data, raw, p=Selection()):
    blob = verify_metadata(data, p)
    require(len(raw) == p.size and sha(raw) == p.digest, "Heruntergeladene Bytes haben falsche Länge oder Prüfsumme.")
    report = reports(raw)
    require(isinstance(report, dict) and report.get("mode") == "DRY_RUN" and report.get("hasChanges") is False
            and report.get("autoPublishEnabled") is False and integer(report, "changesCount", minimum=0) == 0
            and integer(report, "metadataChangesCount", minimum=0) == 0 and report.get("candidatePackageDir", True) is None
            and report.get("candidateChecksumsSha256") == {} and report.get("error", True) is None,
            "Bericht entspricht dem ausgewählten Lauf ohne Kandidaten nicht.")
    return {"status": "REPORT_VERIFIED", "run": p.run, "attempt": p.attempt, "commit": p.commit,
            "workflowGitBlob": blob, "workflowSha256": p.workflow_sha256, "artifactSha256": p.digest,
            "executedSourceVerified": False, "releaseAuthorized": False, "candidate": False,
            "inventory": [REPORT + "json", REPORT + "md"]}

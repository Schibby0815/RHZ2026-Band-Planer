"""Offline model of a protected CI observer. The candidate supplies neither trust keys nor run selection."""
import base64
from dataclasses import asdict, dataclass
import io
import re
from zipfile import ZIP_STORED, ZipFile, ZipInfo

from . import release_gate as gate
from .signing import sign_bytes_ed25519, verify_bytes_ed25519
from .validator import strict_json_loads


@dataclass(frozen=True)
class Trust:
    channel: str
    key_id: str
    signer: str
    reviewer: str
    checkpoint_key: str
    observer_key: str
    repository: str
    repository_id: int
    workflow: str
    workflow_id: int
    workflow_sha256: str
    ref: str

    def __post_init__(self):
        keys = [base64.b64decode(v, validate=True) for v in (self.signer, self.reviewer, self.checkpoint_key, self.observer_key)]
        gate.require(self.channel in gate.FLOORS and len(set(keys)) == 4 and all(len(k) == 32 for k in keys),
                     "Ungültige Kanalvertrauensbasis.")
        gate.require(self.repository_id > 0 and self.workflow_id > 0 and self.ref.startswith("refs/heads/")
                     and re.fullmatch("[0-9a-f]{64}", self.workflow_sha256) and self.workflow.startswith(".github/workflows/"), "Unvollständige CI-Vertrauensbasis.")

    @property
    def identity(self):
        return gate.digest(gate.canonical(asdict(self)))


def signed(body, private):
    signature = sign_bytes_ed25519(gate.canonical(body), private)
    return {"body": body, "signature": base64.b64encode(signature).decode()}


def authenticated(envelope, public):
    body = envelope["body"]
    gate.require(verify_bytes_ed25519(gate.canonical(body), base64.b64decode(envelope["signature"], validate=True),
                                      base64.b64decode(public, validate=True)), "Unbekannte oder ungültige Belegsignatur.")
    return body


def monitor_artifact(monitor):
    """Reproducible private artifact. Test transport uses the exact archive bytes."""
    items = {"change_report.json": monitor / "change_report.json", "monitor_origin.json": monitor / "monitor_origin.json"}
    candidate = monitor / "candidate_package"
    items.update({"candidate_package/" + k: candidate / k for k in gate.files(candidate)})
    buf = io.BytesIO()
    with ZipFile(buf, "w", ZIP_STORED) as archive:
        for name, path in sorted(items.items()):
            archive.writestr(ZipInfo(name), path.read_bytes())
    return buf.getvalue()


def verify_run(trust, evidence, selection, artifact, receipt):
    """selection comes from the protected request, evidence from a separately trusted observer."""
    claim = authenticated(evidence, trust.observer_key)
    gate.require(claim["schema"] == "rhz-local-ci-observer-v1" and claim["channelId"] == trust.identity
                 and claim["repository"] == trust.repository and claim["repositoryId"] == trust.repository_id
                 and claim["workflow"] == trust.workflow and claim["workflowId"] == trust.workflow_id
                 and claim["workflowSha256"] == trust.workflow_sha256 and claim["ref"] == trust.ref and claim["result"] == "success", "Unzulässige Ausführungsherkunft.")
    gate.require(set(selection) == {"runId", "attempt", "commit"} and claim["selection"] == selection
                 and all(type(selection[k]) is int and selection[k] > 0 for k in ("runId", "attempt"))
                 and re.fullmatch(r"[a-f0-9]{40}", selection["commit"]), "Run, Versuch oder Commit abweichend.")
    grant = strict_json_loads(receipt.decode())
    origin = grant["origin"]
    gate.require(selection["commit"] == origin["commit"] and claim["artifactSha256"] == gate.digest(artifact)
                 and grant["channel"] == trust.channel and claim["equivalent"] is True and not origin["changed"]
                 and claim["gitSourceSha256"] == origin["gitSourceSha256"]
                 and claim["executedSourceSha256"] == origin["checkerSha256"], "Artefakt oder Quellstand abweichend.")
    expected = {"candidate_package/" + k: v for k, v in grant["files"].items()}
    expected["change_report.json"] = origin["reportSha256"]
    gate.require(len(artifact) <= 256 * 1024**2, "Monitorartefakt zu groß.")
    with ZipFile(io.BytesIO(artifact)) as archive:
        names = archive.namelist()
        gate.require(len(names) == len(set(names)) and set(names) == expected.keys() | {"monitor_origin.json"}
                     and sum(i.file_size for i in archive.infolist()) <= 256 * 1024**2, "Artefaktinventar abweichend.")
        gate.require(strict_json_loads(archive.read("monitor_origin.json").decode()) == origin, "Monitorlauf vertauscht.")
        for path, checksum in expected.items():
            gate.require(gate.digest(archive.read(path)) == checksum, "Artefaktinhalt abweichend: " + path)


def simulated_observation(trust, selection, artifact_digest, source_measurement, observer_private):
    """Test double for authenticated GitHub API/artifact attestation. Never use as a GitHub verifier."""
    gate.require(source_measurement["commit"] == selection["commit"] and not source_measurement["changed"],
                 "Beobachteter Checkout entspricht nicht dem ausgewählten Commit.")
    return signed({"schema": "rhz-local-ci-observer-v1", "channelId": trust.identity, "repository": trust.repository,
                   "repositoryId": trust.repository_id, "workflow": trust.workflow, "workflowId": trust.workflow_id,
                   "workflowSha256": source_measurement["workflowSha256"], "ref": trust.ref, "selection": dict(selection), "result": "success", "artifactSha256": artifact_digest,
                   "gitSourceSha256": source_measurement["gitSourceSha256"],
                   "executedSourceSha256": source_measurement["checkerSha256"], "equivalent": True}, observer_private)

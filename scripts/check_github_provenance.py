"""Read the pinned Actions report, compare Git objects, and summarize the live monitoring history."""
import argparse
from datetime import datetime, timezone
import json
from pathlib import Path
import re
import sys
import tempfile
import time
from zipfile import BadZipFile
from subprocess import TimeoutExpired

from rockharz_checker import github_provenance as proof, source_provenance as source
from rockharz_checker.github_reader import EvidenceError, Reader, existing_credential, field, parse_json
from rockharz_checker.workflow_state import IssueCheckpoint

ROOT = Path(__file__).resolve().parents[1]
P = proof.Selection()
REPO = "repos/" + P.repo
START = proof.stamp("2026-12-13T12:45:49Z")
FIRST_SLOT = proof.stamp("2026-12-13T13:17:00Z")


def write(directory, name, obj):
    (directory / name).write_text(json.dumps(obj, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")


def required_fields(obj, keys):
    proof.require(isinstance(obj, dict) and all(k in obj for k in keys), "Unvollständiger GitHub-Datensatz.")
    return {k: obj[k] for k in keys}


def summary(report):
    return {**{k: report.get(k) for k in ("targetYear", "changesCount", "knownBandCount", "observedBandCount",
                                          "metadataChangesCount", "openReviewIds", "changes", "candidatePackageDir")},
            "result": report.get("status", {}).get("lastResult"),
            "sourceResults": [{k: s.get(k) for k in ("name", "status", "itemsParsed", "detectedYear")}
                              for s in report.get("sourcesChecked", [])],
            "hints": sorted({h["code"] for h in report.get("reviewHints", [])})}


def operations(reader):
    route = f"{REPO}/actions/workflows/{P.workflow}/runs"
    now = datetime.now(timezone.utc)
    rows = []
    for r in reader.pages(route, "workflow_runs"):
        if proof.timestamp(r, "created_at") < START:
            continue
        row = required_fields(r, ("id", "run_attempt", "event", "head_sha", "created_at", "run_started_at",
                                  "updated_at", "status", "conclusion", "html_url"))
        if r["event"] == "schedule":
            run = f"{REPO}/actions/runs/{r['id']}"
            jobs = reader.pages(f"{run}/attempts/{r['run_attempt']}/jobs", "jobs")
            row["jobs"] = [required_fields(j, ("id", "status", "conclusion", "started_at", "completed_at")) for j in jobs]
            for a in reader.pages(run + "/artifacts", "artifacts"):
                if field(a, "name", str) == f"rockharz-checker-report-{r['id']}-{r['run_attempt']}":
                    row["artifact"] = required_fields(a, ("id", "digest", "expired"))
                    proof.integer(a, "size_in_bytes", minimum=0)
                    if not a["expired"]:
                        try:
                            raw = reader.raw(f"{REPO}/actions/artifacts/{a['id']}/zip")
                            proof.require("sha256:" + proof.sha(raw) == a["digest"] and len(raw) == a["size_in_bytes"],
                                          "Berichtsdigest widersprüchlich.")
                            row["report"] = summary(proof.reports(raw))
                        except (ValueError, BadZipFile) as exc:
                            row["reportError"] = str(exc)
        rows.append(row)
    rows.sort(key=lambda r: r["created_at"])
    scheduled = [r for r in rows if r["event"] == "schedule"]
    times = [proof.stamp(r["run_started_at"]) for r in scheduled]
    return {"asOfUtc": now.isoformat(), "due": max(0, 1 + int((now - FIRST_SLOT).total_seconds() // 3600)),
            "scheduled": len(scheduled), "intervalSeconds": [(b-a).total_seconds() for a,b in zip(times,times[1:])],
            "runsSinceActivation": rows}


def issue(reader):
    def get(method, path):
        proof.require(method == "GET", "Nur lesende Zustandsprüfung.")
        return reader.json(path)
    checkpoint = IssueCheckpoint(P.repo, "1", get)
    with tempfile.TemporaryDirectory() as tmp:
        target = Path(tmp) / "restored"
        try:
            checkpoint.restore(target)
        except EvidenceError:
            raise
        except (ValueError, KeyError) as exc:
            raise EvidenceError("Gesicherter Issue-Zustand ungültig oder inkonsistent.") from exc
        files = {f.name: proof.sha(f.read_bytes()) for f in target.iterdir() if f.is_file()}
        proof.require("checker_status.json" in files, "Zustand nicht initialisiert.")
    meta = reader.json(REPO + "/issues/1")
    return {"locked": field(meta, "locked", bool), "state": field(meta, "state", str),
            "updatedAt": field(meta, "updated_at", str),
            "comments": checkpoint.comment_count, "verifiedFileDigests": files}


def trees(reader):
    result = {}
    trees_by_branch = {}
    for branch in ("master", "feature/festival-years-dynamic-data"):
        ref = reader.json(f"{REPO}/git/ref/heads/{branch}")
        commit = field(field(ref, "object", dict), "sha", str)
        result[branch] = commit
        tree = reader.json(f"{REPO}/git/trees/{commit}?recursive=1")
        proof.require(field(tree, "truncated", bool) is False, "Unvollständiger Git-Baum.")
        trees_by_branch[branch] = {field(n, "path", str): (field(n, "mode", str), field(n, "sha", str))
                                   for n in field(tree, "tree", list) if field(n, "type", str) == "blob"}
    master, dev = trees_by_branch.values()
    lines = (ROOT / "docs/phase09f-master-files.txt").read_text(encoding="utf-8-sig").splitlines()
    paths = [line.strip() for line in lines if line.strip() and not line.startswith("#")]
    mapped = {p: p if p == P.path else "automation/rockharz-09f/" + p for p in paths}
    result["inventoryCount"] = len(paths)
    result["inventoryDifferences"] = [p for p, q in mapped.items() if p not in dev or master.get(q) != dev[p]]
    result["extraMasterMonitorPaths"] = sorted(q for q in master if q.startswith("automation/rockharz-09f/") and q not in mapped.values())
    result["worktree"] = source.measure(ROOT)
    working = (ROOT / P.path).read_bytes()
    result["workflowWorkingSha256"] = proof.sha(working)
    result["workflowSameIgnoringCRLF"] = proof.sha(working.replace(b"\r\n", b"\n")) == P.workflow_sha256
    gitfiles = source.git_tree(ROOT, result["worktree"]["commit"])
    result["schemaRawDifferencesEqualAfterEolComparison"] = [
        p for p in result["worktree"]["changed"] if p.endswith(".schema.json") and p in gitfiles and
        gitfiles[p].replace(b"\r\n", b"\n") == (ROOT / p).read_bytes().replace(b"\r\n", b"\n")]
    return result


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--out", type=Path, required=True)
    parser.add_argument("--existing-git-credential", action="store_true")
    parser.add_argument("--archive", type=Path)
    parser.add_argument("--replay", type=Path)
    args = parser.parse_args()
    out = args.out.resolve()
    proof.require(out.is_relative_to(ROOT / "build"), "Nachweisordner muss unter build liegen.")
    out.mkdir(parents=True, exist_ok=False)
    t = time.monotonic()
    if args.replay:
        data = parse_json((args.replay / "metadata.json").read_bytes())
        result = proof.verify(data, (args.replay / "report.zip").read_bytes())
        write(out, "result.json", dict(result, source="offline-replay", seconds=time.monotonic()-t))
        return
    reader = Reader(existing_credential() if args.existing_git_credential else None)
    result = {"source": "live-GitHub-GET", "errors": {}}
    def record(name, fn):
        try:
            result[name] = fn()
        except (EvidenceError, OSError, BadZipFile, UnicodeError) as exc:
            result["errors"][name] = diagnostic(exc)
        write(out, "result.json", result)
    def selected():
        data = proof.collect(reader, P)
        write(out, "metadata.json", data)
        result["verifiedMetadataBlob"] = proof.verify_metadata(data, P)
        if args.archive:
            archived = args.archive.read_bytes()
            result["archiveComparison"] = dict(proof.verify(data, archived), bytesSource="external-local-archive")
        def log():
            job = data["jobs"][0]
            text = reader.raw(f"{REPO}/actions/jobs/{job['id']}/logs").decode("utf-8", errors="replace")
            tests = re.findall(r"Ran \d+ tests? in [0-9.]+s", text)
            proof.require(tests and P.digest in text and str(P.artifact) in text,
                          "Jobprotokoll bestätigt Tests, Upload-ID und Prüfsumme nicht vollständig.")
            return {"tests": tests, "containsDigest": True, "containsArtifactId": True}
        result["jobLog"] = log()
        raw = reader.raw(f"{REPO}/actions/artifacts/{P.artifact}/zip")
        verified = proof.verify(data, raw)
        (out / "report.zip").write_bytes(raw)
        write(out, "change_report.json", proof.reports(raw))
        return verified
    record("selected", selected)
    record("operations", lambda: operations(reader))
    record("issue", lambda: issue(reader))
    record("sourceTrees", lambda: trees(reader))
    result["seconds"] = round(time.monotonic() - t, 3)
    write(out, "result.json", result)
    if result["errors"]:
        raise EvidenceError(" / ".join(f"{key}: {message}" for key, message in result["errors"].items()))
    print(json.dumps({"status": result["selected"]["status"], "seconds": result["seconds"]}))


def diagnostic(exc):
    if isinstance(exc, EvidenceError):
        return str(exc)
    if isinstance(exc, FileExistsError):
        return "Der Ausgabeordner existiert bereits."
    if isinstance(exc, FileNotFoundError):
        return "Erforderliche Eingabedatei oder Verzeichnis fehlt."
    if isinstance(exc, BadZipFile):
        return "Ungültiges oder beschädigtes ZIP-Archiv."
    if isinstance(exc, UnicodeError):
        return "Ungültige Textkodierung im Nachweis."
    if isinstance(exc, TimeoutExpired):
        return "Zeitüberschreitung beim Abruf des vorhandenen Zugangsnachweises."
    return f"Datei- oder Zugriffsfehler (errno {exc.errno})."


if __name__ == "__main__":
    try:
        main()
    except (EvidenceError, OSError, BadZipFile, UnicodeError, TimeoutExpired) as error:
        print("Prüfung fehlgeschlagen: " + diagnostic(error), file=sys.stderr)
        sys.exit(1)

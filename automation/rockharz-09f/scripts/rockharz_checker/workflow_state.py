"""Persist the checker checkpoint in one operator-designated, locked GitHub issue."""

import argparse
import base64
import hashlib
import json
import os
import re
import subprocess
import tempfile
from pathlib import Path

# GitHub invokes this file directly; package imports and script startup are both supported.
if __package__:
    from .editorial import validate_article_register
else:
    from editorial import validate_article_register

TITLE = "ROCKHARZ 09F – Maschinenzustand"
EMPTY = "RHZ09F-INITIALIZE-v1"
HEADER = "RHZ09F-v2\n"
FILES = {"checker": "checker_status.json", "research": "band_research_proposals.json"}
BLOCK = 36000
MAX_BLOCKS = 256
MAX_ISSUE_COMMENTS = 1500


def encode(value):
    return json.dumps(value, ensure_ascii=False, sort_keys=True, separators=(",", ":")).encode()


def digest(raw):
    return hashlib.sha256(raw).hexdigest()


STAMP = r"20\d{2}-\d{2}-\d{2}T\d{2}:\d{2}:\d{2}(?:\.\d+)?(?:Z|\+00:00)"
HASH = r"[0-9a-f]{64}"
CHANGE = r"(?:hint_20\d{2}_[0-9a-f]{64}|(?:chg|meta)_rhz_20\d{2}_v\d+_[a-z_]{2,40}_[0-9a-f]{12})"


def matches(value, pattern):
    return isinstance(value, str) and re.fullmatch(pattern, value) is not None


def fields(record, patterns):
    return {key: record[key] for key, pattern in patterns.items() if matches(record.get(key), pattern)}


def public_state(key, record):
    """Project machine-generated identifiers and measurements before any remote write."""
    if key == "research":
        proposals = {}
        for bid, item in record["proposals"].items():
            if not matches(bid, r"band_[a-z0-9_]{1,160}") or item.get("bandId") != bid:
                raise ValueError("Ungültige Bandidentität im Zustandsregister.")
            result = fields(item, {
                "status": "APPROVED|APPLIED|REJECTED|MANUAL_REVIEW_REQUIRED|PENDING_REVIEW",
                "identityStatus": "UNIQUE|AMBIGUOUS|NOT_FOUND|NETWORK_ERROR",
                "spotifyStatus": "NONE|MANUAL_REVIEW|VERIFIED_CANDIDATE|UNVERIFIED_FALLBACK",
                "proposalContentSha256": HASH, "researchedAt": STAMP, "lastUpdatedAt": STAMP, "lastAttemptAt": STAMP})
            if not {"status", "researchedAt"} <= result.keys():
                raise ValueError("Unvollständiger Rechercheprüfstand.")
            if type(item.get("researchAttempts")) is int and 1 <= item["researchAttempts"] <= 1000:
                result["researchAttempts"] = item["researchAttempts"]
            profile = item.get("proposedProfile") or {}
            public_profile = fields(profile, {"countryCode": "[A-Z]{2}", "wikidataId": r"Q[1-9]\d{0,14}",
                "musicBrainzId": "[a-f0-9]{8}(?:-[a-f0-9]{4}){3}-[a-f0-9]{12}", "spotifyId": "[A-Za-z0-9]{22}"})
            if type(profile.get("foundedYear")) is int and 1800 <= profile["foundedYear"] <= 2099:
                public_profile["foundedYear"] = profile["foundedYear"]
            image = item.get("imageResearch") or {}
            public_image = fields(image, {"status": "MANUAL_REVIEW_REQUIRED|PENDING_RIGHTS_CLEARANCE|UNVERIFIED_CANDIDATE|NO_SOURCE_FOUND|NETWORK_ERROR"})
            public_image["candidates"] = []
            for cand in image.get("candidates", []):
                # Bind the candidate to its public source without storing images or free text.
                candidate = fields(cand, {"sourceFingerprint": HASH, "spdxId": "CC0-1.0|CC-BY(?:-SA)?-[234].0"})
                if type(cand.get("commonsPageId")) is int and 0 < cand["commonsPageId"] < 2**53:
                    candidate["commonsPageId"] = cand["commonsPageId"]
                if cand.get("sourceUrl"):
                    candidate["sourceFingerprint"] = digest(encode(cand["sourceUrl"]))
                if "sourceFingerprint" in candidate:
                    public_image["candidates"].append(candidate)
            result.update(bandId=bid, proposedProfile=public_profile, imageResearch=public_image,
                          review=fields(item.get("review") or {}, {"status": "UNREVIEWED|APPROVED|REJECTED|APPLIED"}))
            result["retryProtected"] = bool(item.get("retryProtected") or (item.get("review") or {}).get("note"))
            proposals[bid] = result
        return {**fields(record, {"updatedAt": STAMP}), "schemaVersion": 1, "proposals": proposals}

    public = fields(record, {k: STAMP for k in ("lastCheckAt", "lastSuccessfulCheckAt", "lastPublishedAt", "lastDataChangeAt")})
    public.update(fields(record, {"lastResult": "NO_CHANGES|EDITORIAL_REJECTION|MANUAL_SOURCE_REVIEW|CHANGES_DETECTED_CANDIDATE_VALID|ERROR_BASELINE_PRESERVED|ERROR_STATE_PRESERVED|ERROR_PATH_SAFETY"}))
    if "lastResult" not in public:
        raise ValueError("Unbekannter Laufzustand.")
    for name in ("targetYear", "newestNewsId", "baselineDataVersion", "candidateDataVersion"):
        if type(record.get(name)) is int:
            public[name] = record[name]
    public["pendingChangeDetectedAt"] = {k: v for k, v in record.get("pendingChangeDetectedAt", {}).items()
                                         if matches(k, CHANGE) and matches(v, STAMP)}
    snapshot = record.get("lastSuccessfulSnapshot") or {}
    safe_snapshot = fields(snapshot, {"checkedAt": STAMP, "publishedAt": STAMP, "approvedYearChecksum": HASH,
                                      "baselineManifestSha256": HASH, "candidateDigest": HASH})
    for name in ("targetYear", "knownBandCount", "observedBandCount"):
        if type(snapshot.get(name)) is int:
            safe_snapshot[name] = snapshot[name]
    safe_snapshot["attachmentRevisions"] = {k: v for k, v in snapshot.get("attachmentRevisions", {}).items()
                                            if matches(k, HASH) and matches(v, HASH)}
    if "newsArticles" in snapshot:
        articles = snapshot["newsArticles"]
        cursor = snapshot.get("articleRecheckCursor", 0)
        validate_article_register(articles, cursor)
        safe_snapshot["newsArticles"] = articles
        safe_snapshot["articleRecheckCursor"] = cursor
    public["lastSuccessfulSnapshot"] = safe_snapshot
    public["lastFailedCheck"] = fields(record.get("lastFailedCheck") or {}, {"checkedAt": STAMP})
    public["observations"] = {}
    observations = record.get("observations", {})
    if not isinstance(observations, dict):
        raise ValueError("Ungültiges Beobachtungsregister.")
    for key, item in observations.items():
        if not isinstance(item, dict) or ("decision" in item and item["decision"] not in ("PENDING", "APPROVED", "REJECTED")):
            raise ValueError("Beschädigter redaktioneller Entscheidungsstand.")
        if not matches(key, CHANGE) or not matches(item.get("firstSeen"), STAMP) or type(item.get("year")) is not int:
            raise ValueError("Ungültiger Beobachtungsschlüssel.")
        public["observations"][key] = {**fields(item, {"firstSeen": STAMP, "decision": "PENDING|APPROVED|REJECTED"}),
                                       "year": item["year"], "present": item.get("present") is True}
        public["observations"][key].update(fields(item, {"supersedes": CHANGE, "supersededBy": CHANGE}))
        if "decisionHistory" in item:
            history = item["decisionHistory"]
            if not isinstance(history, list) or len(history) > 32 or any(not isinstance(row, dict) for row in history):
                raise ValueError("Ungültige Entscheidungshistorie.")
            projected = [fields(row, {"from": "PENDING|APPROVED|REJECTED",
                                     "to": "APPROVED|REJECTED", "at": STAMP}) for row in history]
            if any(set(row) != {"from", "to", "at"} for row in projected):
                raise ValueError("Unvollständige Entscheidungshistorie.")
            public["observations"][key]["decisionHistory"] = projected
    return public


def github(method, route, payload=None):
    command = ["gh", "api", "--method", method, route]
    if payload is not None:
        command.extend(["--input", "-"])
    result = subprocess.run(command, input=encode(payload) if payload is not None else None,
                            capture_output=True, timeout=40, check=False)
    if result.returncode:
        if b"403" in result.stderr or b"404" in result.stderr:
            raise RuntimeError("Zustands-Issue nicht zugänglich. Issue-Nummer, Issues und Tokenrecht issues:write prüfen.")
        raise RuntimeError(f"GitHub-Zustand konnte mit {method} nicht verarbeitet werden.")
    return json.loads(result.stdout)


class IssueCheckpoint:
    def __init__(self, repository, issue, request=github):
        if not re.fullmatch(r"[A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+", repository) or not re.fullmatch(r"[1-9][0-9]*", issue):
            raise ValueError("Repository oder Nummer des Zustands-Issues fehlt.")
        self.issues = f"repos/{repository}/issues"
        self.route = f"{self.issues}/{issue}"
        self.request = request

    def current(self):
        issue = self.request("GET", self.route)
        if issue.get("title") != TITLE or not issue.get("locked") or "pull_request" in issue:
            raise ValueError("Falsches oder ungesperrtes Zustands-Issue.")
        self.comment_count = issue["comments"]
        if type(self.comment_count) is not int or self.comment_count < 0:
            raise ValueError("Kommentaranzahl des Zustands-Issues fehlt.")
        body = issue["body"]
        if body == EMPTY:
            return body, {}
        if not body.startswith(HEADER):
            raise ValueError("Zustand unbekannt. Wiederherstellung erforderlich.")
        checksum, separator, raw_index = body[len(HEADER):].partition("\n")
        if not separator or digest(raw_index.encode()) != checksum:
            raise ValueError("Prüfsumme des Zustandsindex ungültig.")
        records = json.loads(raw_index)
        if not isinstance(records, dict) or not set(records) <= (FILES.keys() | {"history"}) or not {"checker", "history"} <= records.keys():
            raise ValueError("Unvollständiger Zustandsindex.")
        return body, records

    def restore(self, directory):
        if directory.exists() or directory.is_symlink():
            raise ValueError("Für die Wiederherstellung ist ein neuer Ordner erforderlich.")
        directory.parent.mkdir(parents=True, exist_ok=True)
        with tempfile.TemporaryDirectory(dir=directory.parent) as tmp:
            stage = Path(tmp) / "checkpoint"
            stage.mkdir()
            self._restore_files(stage)
            stage.rename(directory)

    def _restore_files(self, directory):
        body, records = self.current()
        history = None
        for key, entry in records.items():
            chunks = entry["blocks"]
            if not isinstance(chunks, list) or not 1 <= len(chunks) <= MAX_BLOCKS:
                raise ValueError("Ungültige Blockanzahl.")
            raw = bytearray()
            for chunk in chunks:
                if "inline" in chunk:
                    data = chunk["inline"]
                else:
                    cid = chunk["comment"]
                    if type(cid) is not int or cid < 1:
                        raise ValueError("Ungültige Kommentar-ID.")
                    comment = self.request("GET", f"{self.issues}/comments/{cid}")
                    if (comment["user"]["login"] != "github-actions[bot]"
                            or not comment["issue_url"].endswith("/" + self.route)):
                        # API issue_url uses /repos/OWNER/REPO/issues/N.
                        raise ValueError("Fremder Zustandskommentar.")
                    data = comment["body"]
                part = base64.b64decode(data, validate=True)
                if len(part) > BLOCK or digest(part) != chunk["sha256"]:
                    raise ValueError("Blockintegrität verletzt.")
                raw.extend(part)
            if digest(raw) != entry["sha256"] or not isinstance(json.loads(raw), dict):
                raise ValueError("Zustand beschädigt.")
            if key == "history":
                history = json.loads(raw)
            else:
                (directory / FILES[key]).write_bytes(raw)
        if history is not None:
            path = directory / FILES["checker"]
            checker = json.loads(path.read_bytes())
            checker["observations"] = history
            path.write_bytes(encode(checker))
        for key in FILES:
            if key in records:
                value = json.loads((directory / FILES[key]).read_bytes())
                if public_state(key, value) != value:
                    raise ValueError("Unerwartete Daten im öffentlichen Checkpoint.")
        observations = json.loads((directory / FILES["checker"]).read_bytes()).get("observations", {}) if "checker" in records else {}
        (directory / "previous.json").write_bytes(encode({"body": digest(body.encode()), "records": records,
                                                         "observations": observations}))

    def save(self, directory):
        previous = json.loads((directory / "previous.json").read_bytes())
        current, old = self.current()
        if digest(current.encode()) != previous["body"]:
            raise ValueError("Zustand während der Prüfung geändert. Erneuten Lauf starten.")
        records = {}
        values = {}
        for key, name in FILES.items():
            path = directory / name
            if not path.is_file():
                if key == "checker" or key in old:
                    raise ValueError(f"Erforderlicher Zustand fehlt: {name}")
                continue
            if path.is_symlink() or path.stat().st_size > MAX_BLOCKS * BLOCK:
                raise ValueError("Zustandsgrenze überschritten.")
            value = json.loads(path.read_bytes())
            if not isinstance(value, dict):
                raise ValueError("Ungültige lokale Zustandsstruktur.")
            value = public_state(key, value)
            if key == "checker" and "observations" in value:
                values["history"] = value.pop("observations")
            values[key] = value
        if "history" in old and "history" not in values:
            raise ValueError("Beobachtungsverlauf fehlt.")
        prior_history = previous.get("observations")
        if not isinstance(prior_history, dict):
            raise ValueError("Lokaler Vergleichsstand unvollständig; Checkpoint erneut wiederherstellen.")
        new_history = values.get("history", {})
        for key, before in prior_history.items():
            after = new_history.get(key)
            if (not isinstance(after, dict) or after.get("firstSeen") != before.get("firstSeen")
                    or after.get("year") != before.get("year")):
                raise ValueError("Frühere Beobachtung fehlt oder wurde umgeschrieben.")
            history = before.get("decisionHistory", [])
            if after.get("decisionHistory", [])[:len(history)] != history:
                raise ValueError("Frühere Entscheidungshistorie fehlt oder wurde umgeschrieben.")
            old_decision = before.get("decision", "PENDING")
            new_decision = after.get("decision", "PENDING")
            if old_decision in ("APPROVED", "REJECTED") and new_decision == "PENDING":
                raise ValueError("Frühere redaktionelle Entscheidung darf nicht still entfallen.")
            if old_decision != new_decision:
                added = after.get("decisionHistory", [])[len(history):]
                if not added or added[0]["from"] != old_decision or added[-1]["to"] != new_decision:
                    raise ValueError("Entscheidungswechsel ohne vollständige Historie.")
        reusable = {c["sha256"]: c for entry in old.values() for c in entry["blocks"] if "comment" in c}
        checked_recent = False
        for key, value in values.items():
            raw = encode(value)
            sha = digest(raw)
            if key in old and old[key]["sha256"] == sha:
                records[key] = old[key]
                continue
            blocks = []
            prior = {c["sha256"]: c for c in old.get(key, {}).get("blocks", [])}
            if not checked_recent and not self.comment_count:
                checked_recent = True
            for start in range(0, len(raw), BLOCK):
                part = raw[start:start + BLOCK]
                checksum = digest(part)
                data = base64.b64encode(part).decode("ascii")
                if len(raw) < 8000:
                    block = {"inline": data}
                elif checksum in prior:
                    blocks.append(prior[checksum])
                    continue
                else:
                    if self.comment_count and not checked_recent:
                        # Recover recent orphaned blocks after an interrupted index write.
                        page = (self.comment_count + 99) // 100
                        for number in range(max(1, page - 1), page + 1):
                            comments = self.request("GET", f"{self.route}/comments?per_page=100&page={number}")
                            for comment in comments:
                                if comment["user"]["login"] != "github-actions[bot]":
                                    continue
                                try:
                                    chunk = base64.b64decode(comment["body"], validate=True)
                                except ValueError:
                                    continue
                                if 0 < len(chunk) <= BLOCK:
                                    hashed = digest(chunk)
                                    reusable[hashed] = {"comment": comment["id"], "sha256": hashed}
                        checked_recent = True
                    if checksum in reusable:
                        blocks.append(reusable[checksum])
                        continue
                    if self.comment_count >= MAX_ISSUE_COMMENTS:
                        raise ValueError("Speichergrenze des Zustands-Issues erreicht. Kontrollierte Migration erforderlich.")
                    comment = self.request("POST", self.route + "/comments", {"body": data})
                    self.comment_count += 1
                    block = {"comment": comment["id"]}
                prior[checksum] = {**block, "sha256": checksum}
                blocks.append(prior[checksum])
            records[key] = {"sha256": sha, "blocks": blocks}
        index = encode(records)
        body = HEADER + digest(index) + "\n" + index.decode()
        if len(body) > 65000:
            raise ValueError("Zustandsindex zu groß. Letzter gültiger Stand erhalten.")
        if body != current:
            if self.current()[0] != current:
                raise ValueError("Parallele Änderung am Zustands-Issue.")
            self.request("PATCH", self.route, {"body": body})


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("operation", choices=("restore", "save"))
    parser.add_argument("directory", type=Path)
    args = parser.parse_args()
    state = IssueCheckpoint(os.environ["GITHUB_REPOSITORY"], os.environ["STATE_ISSUE"])
    getattr(state, args.operation)(args.directory)


if __name__ == "__main__":
    main()

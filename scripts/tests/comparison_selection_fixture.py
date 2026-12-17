"""Disposable, single-predecessor selection experiment. No production entry point or publisher."""
from base64 import b64decode
from contextlib import closing
from datetime import timedelta
import json
from pathlib import Path
import re
import sqlite3

from rockharz_checker import release_gate as gate
from rockharz_checker.monitor_freshness import INTERVAL_MINUTES
from rockharz_checker.release_checkpoint import transaction
from rockharz_checker.release_provenance import authenticated
from rockharz_checker.validator import parse_iso_utc_timestamp


ROLES = {"bands", "days", "order", "abc", "signings"}
VERSION = "festival-selection-lab-v2"


class Hold(ValueError):
    """Machine-readable reason why the local simulation cannot advance."""


def need(ok, code):
    if not ok:
        raise Hold(code)


def stamp(raw):
    value = parse_iso_utc_timestamp(raw)
    need(value is not None, "CLOCK")
    return value


def digest(value):
    return gate.digest(gate.canonical(value))


def sha(value):
    return isinstance(value, str) and re.fullmatch("[0-9a-f]{64}", value) is not None


def source_order(earlier, later):
    """Content can change only with a strictly advancing, independently evidenced source version."""
    for role in ROLES:
        a, b = earlier["sources"][role], later["sources"][role]
        if stamp(b["version"]) < stamp(a["version"]):
            return False
        if a["sha"] != b["sha"] and (stamp(a["version"]) == stamp(b["version"])
                                     or stamp(b["read"]) <= stamp(a["read"])):
            return False
    a, b = earlier["comparison"], later["comparison"]
    if {a["packageResult"], b["packageResult"]} <= {"NO_CHANGE", "AUTO_ELIGIBLE"}:
        same_inputs = all(earlier["sources"][k]["sha"] == later["sources"][k]["sha"] for k in ROLES)
        if same_inputs:
            return a["packageResult"] == b["packageResult"] and a["changes"] == b["changes"]
    return True


class SelectionLab:
    def __init__(self, path, scope):
        # Old scopes did not bind the year or preserve both authenticated answers.
        need(scope.get("schema") == VERSION and scope.get("simulationOnly") is True, "SCOPE")
        year, seq, channel = scope.get("festivalYear"), scope.get("sequence"), scope.get("channel")
        need(type(year) is int and year >= 2026 and scope.get("festivalId") == f"rhz-{year}", "SCOPE")
        need(isinstance(channel, str) and channel in gate.FLOORS and type(seq) is int and seq >= gate.FLOORS[channel]
             and sha(scope.get("parent")), "SCOPE")
        self.path = Path(path)
        self.scope = scope

    def initialize(self):
        keys = [b64decode(self.scope[k], validate=True) for k in ("observer", "reviewer", "signer")]
        need(len(set(keys)) == 3 and all(len(k) == 32 for k in keys), "KEY_ROLES")
        # Never initialize implicitly during a restart.
        with self.path.open("xb"):
            pass
        with closing(sqlite3.connect(self.path)) as db, db:
            db.execute("CREATE TABLE configuration (scope BLOB NOT NULL)")
            db.execute("INSERT INTO configuration VALUES (?)", (gate.canonical(self.scope),))
            db.execute("""CREATE TABLE runs (run INTEGER, attempt INTEGER, start TEXT, event TEXT,
                       result BLOB, signature TEXT, conflict INTEGER DEFAULT 0, PRIMARY KEY(run, attempt))""")
            db.execute("""CREATE TABLE conflicting_answers (run INTEGER, attempt INTEGER, hash TEXT,
                       envelope BLOB NOT NULL, PRIMARY KEY(run, attempt, hash))""")
            db.execute("CREATE TABLE stages (stage TEXT PRIMARY KEY, ticket TEXT NOT NULL)")

    def check_scope(self, db):
        need(db.execute("SELECT scope FROM configuration").fetchone() == (gate.canonical(self.scope),), "SCOPE")

    def begin(self, run, attempt, start, event):
        # Trusted local dispatcher records a start BEFORE it gives the worker its request.
        stamp(start)
        need(all(type(i) is int and i > 0 for i in (run, attempt)), "IDENTITY")
        need(event in {"schedule", "workflow_dispatch"}, "EVENT")
        with transaction(self.path) as db:
            self.check_scope(db)
            row = db.execute("SELECT start,event FROM runs WHERE run=? AND attempt=?", (run, attempt)).fetchone()
            attempts = db.execute("SELECT attempt,start,event FROM runs WHERE run=?", (run,)).fetchall()
            consistent = True
            for number, issued, trigger in attempts:
                if trigger != event or (number < attempt and stamp(issued) >= stamp(start)) or (
                        number > attempt and stamp(issued) <= stamp(start)):
                    consistent = False
                    break
            if row is None:
                db.execute("INSERT INTO runs(run,attempt,start,event) VALUES (?,?,?,?)", (run, attempt, start, event))
            if not consistent:
                db.execute("UPDATE runs SET conflict=1 WHERE run=?", (run,))
            elif row is not None and row != (start, event):
                db.execute("UPDATE runs SET conflict=1 WHERE run=? AND attempt=?", (run, attempt))
        need(consistent and (row is None or row == (start, event)), "IDENTITY_CONFLICT")

    def finish(self, envelope):
        body = authenticated(envelope, self.scope["observer"])
        need(body["scope"] == digest(self.scope), "SCOPE")
        key = body["run"], body["attempt"]
        need(all(type(i) is int and i > 0 for i in key), "IDENTITY")
        with transaction(self.path) as db:
            self.check_scope(db)
            row = db.execute("SELECT start,result FROM runs WHERE run=? AND attempt=?", key).fetchone()
            need(row is not None, "UNSELECTED_RUN")
            raw = gate.canonical(body)
            conflict = row[1] is not None and row[1] != raw
            if conflict:
                db.execute("INSERT OR IGNORE INTO conflicting_answers VALUES (?,?,?,?)",
                           (*key, gate.digest(raw), gate.canonical(envelope)))
                db.execute("UPDATE runs SET conflict=1 WHERE run=? AND attempt=?", key)
            elif row[1] is None:
                self.validate_result(body, row[0], key)
                db.execute("UPDATE runs SET result=?, signature=? WHERE run=? AND attempt=?",
                           (raw, envelope["signature"], *key))
        need(not conflict, "IDENTITY_CONFLICT")

    def validate_result(self, body, registered_start, key):
        # A malformed first report leaves the registered comparison pending (fail closed).
        start = stamp(registered_start)
        end = stamp(body["end"])
        need(start <= end and body["start"] == registered_start, "CLOCK")
        need(body["status"] in {"complete", "incomplete", "failed"}, "STATUS")
        if body["status"] == "complete":
            comparison = body["comparison"]
            need(comparison["ruleVersion"] == "rhz-time-observer-v3" and comparison["simulationOnly"] is True
                 and comparison["releaseAuthorized"] is False, "OBSERVER")
            year = comparison.get("festivalYear")
            previous = comparison.get("previousSequence")
            candidate = comparison.get("candidateSequence")
            changed_files = comparison.get("changedFiles")
            need(type(year) is int and year == self.scope["festivalYear"], "FESTIVAL_YEAR")
            need(type(previous) is int and previous == self.scope["sequence"]
                 and type(candidate) is int and isinstance(changed_files, list)
                 and candidate == previous + int(bool(changed_files)), "SEQUENCE")
            result = comparison["packageResult"]
            if result == "AUTO_ELIGIBLE":
                need(changed_files and comparison.get("candidateSha256") != self.scope["parent"], "SEQUENCE")
            if result == "NO_CHANGE":
                need(not changed_files, "SEQUENCE")
            origin = comparison.get("simulatedOrigin")
            need(isinstance(origin, dict) and type(origin.get("runId")) is int
                 and type(origin.get("attempt")) is int, "BINDING")
            need(comparison["packageResult"] in {"AUTO_ELIGIBLE", "MANUAL_REVIEW", "NO_CHANGE", "BLOCKED"}
                 and all(sha(comparison[k]) for k in ("candidateSha256", "reportSha256", "witnessSha256"))
                 and comparison["baselineSha256"] == self.scope["parent"]
                 and comparison["channel"] == self.scope["channel"] and comparison["festivalId"] == self.scope["festivalId"]
                 and origin == dict(self.scope["origin"], runId=key[0], attempt=key[1]),
                 "BINDING")
            need(set(body["sources"]) == ROLES, "SOURCES")
            for src in body["sources"].values():
                read = stamp(src["read"])
                need(sha(src["sha"]) and start <= read <= stamp(comparison["checkedAt"]) <= end
                     and stamp(src["version"]) <= read, "SOURCE_CLOCK")

    def selected(self, db, now):
        self.check_scope(db)
        moment = stamp(now)
        # A retry changes the eligible answer. It cannot settle an identity conflict.
        need(db.execute("SELECT 1 FROM runs WHERE conflict=1 LIMIT 1").fetchone() is None, "IDENTITY_CONFLICT")
        rows = db.execute("""SELECT r.result FROM runs r WHERE NOT EXISTS
                         (SELECT 1 FROM runs n WHERE n.run=r.run AND n.attempt>r.attempt)""").fetchall()
        need(rows, "NO_RUN")
        need(all(raw is not None for (raw,) in rows), "RUN_PENDING")
        results = [json.loads(raw) for (raw,) in rows]
        need(all(stamp(r["end"]) <= moment for r in results), "CLOCK")
        latest = max(stamp(r["start"]) for r in results)
        leaders = [r for r in results if stamp(r["start"]) == latest]
        need(len(leaders) == 1, "ORDER_UNKNOWN")
        lead = leaders[0]
        need(lead["status"] == "complete", "NEWER_INCOMPLETE")
        # Earlier attempts cannot win, but their authenticated source versions remain evidence.
        for (raw,) in db.execute("SELECT result FROM runs WHERE result IS NOT NULL"):
            other = json.loads(raw)
            if other["status"] == "complete":
                need(source_order(other, lead), "SOURCE_ORDER_UNKNOWN")
        oldest_read = min(stamp(s["read"]) for s in lead["sources"].values())
        need(moment - oldest_read < timedelta(minutes=2 * INTERVAL_MINUTES["festival"]), "STALE")
        classification = lead["comparison"]["packageResult"]
        need(classification == "AUTO_ELIGIBLE", classification)
        return digest(lead)

    def ticket(self, now):
        with transaction(self.path) as db:
            need(db.execute("SELECT 1 FROM stages WHERE stage='active'").fetchone() is None, "PARENT_SPENT")
            return self.selected(db, now)

    def advance(self, stage, ticket, now, approval, signature):
        """One local atomic marker per stage. A marker cannot publish or allocate a package number."""
        previous = {"signed": None, "backed_up": "signed", "active": "backed_up"}
        need(stage in previous, "STAGE")
        payload = dict(schema=VERSION, scope=digest(self.scope), ticket=ticket, simulationOnly=True,
                       releaseAuthorized=False)
        need(authenticated(approval, self.scope["reviewer"]) == payload, "APPROVAL")
        need(authenticated(signature, self.scope["signer"]) == payload, "SIGNATURE")
        with transaction(self.path) as db:
            self.check_scope(db)
            active = db.execute("SELECT ticket FROM stages WHERE stage='active'").fetchone()
            if active:
                need(active == (ticket,), "PARENT_SPENT")
                return False
            need(self.selected(db, now) == ticket, "SUPERSEDED")
            prior = previous[stage]
            if prior:
                need(db.execute("SELECT ticket FROM stages WHERE stage=?", (prior,)).fetchone() == (ticket,), "STAGE_ORDER")
            current = db.execute("SELECT ticket FROM stages WHERE stage=?", (stage,)).fetchone()
            if current == (ticket,):
                return False
            db.execute("INSERT OR REPLACE INTO stages VALUES (?,?)", (stage, ticket))
            return True

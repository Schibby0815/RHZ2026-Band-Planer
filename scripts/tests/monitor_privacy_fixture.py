"""Offline test fixture. It has no service client, release command, or production entry point."""
from contextlib import redirect_stderr, redirect_stdout
from dataclasses import dataclass
from datetime import datetime, timedelta
from io import BytesIO, StringIO
import json
from pathlib import Path
import re
import sys
from zoneinfo import ZoneInfo, ZoneInfoNotFoundError
from zipfile import ZIP_DEFLATED, ZipFile, ZipInfo

from rockharz_checker.berlin_time import _windows_converter
from rockharz_checker.time_observer import VERSION, fingerprint


MESSAGES = {
    "unchanged": "Beim Abgleich des Spielplans wurden keine Änderungen festgestellt.",
    "changed": "Eine Änderung wurde erkannt. Ob sie schon veröffentlicht ist, geht aus dieser Prüfung nicht hervor.",
    "review": "Die Redaktion muss die Angaben prüfen.",
    "unavailable": "Das aktuelle Prüfergebnis ist nicht verfügbar. Ob der Spielplan noch stimmt, ist unklar.",
}
MULTIPLE_CHANGES = ("Es wurden Änderungen erkannt. Ob sie schon veröffentlicht sind, "
                    "geht aus dieser Prüfung nicht hervor.")
MONTHS = ("Januar", "Februar", "März", "April", "Mai", "Juni", "Juli", "August",
          "September", "Oktober", "November", "Dezember")
MAX_COUNT = 10000
FAILED = {"outcome": "unavailable"}


def require(condition):
    if not condition:
        raise ValueError("Unvollständiger Betriebsnachweis.")


def count(rows, declared):
    require(type(rows) is list and type(declared) is int and len(rows) == declared
            and 0 <= declared <= MAX_COUNT and all(type(row) is dict for row in rows))
    return declared


def public_status(report, decision, trigger):
    """Inputs come from the private worker. Only bounded scalars reach a new object."""
    require(trigger in ("schedule", "workflow_dispatch"))
    status = report["status"]
    result = status["lastResult"]
    require(report.get("error") is None and not status.get("lastError"))
    year = report["targetYear"]
    require(type(year) is int and 2026 <= year <= 2099 and type(status["targetYear"]) is int
            and status["targetYear"] == year)
    require(result in ("NO_CHANGES", "CHANGES_DETECTED_CANDIDATE_VALID",
                       "MANUAL_SOURCE_REVIEW", "EDITORIAL_REJECTION"))
    stamp = status["lastCheckAt"]
    require(type(stamp) is str and len(stamp) <= 32 and
            re.fullmatch(r"[0-9]{4}-[0-9]{2}-[0-9]{2}T[0-9]{2}:[0-9]{2}:[0-9]{2}(?:\.[0-9]{1,6})?(?:Z|\+00:00)", stamp))
    moment = datetime.fromisoformat(stamp)
    require(stamp == status["lastSuccessfulCheckAt"] == report["timestamps"]["lastSuccessfulCheck"]
            == report["timestamps"]["lastCheck"] == status["lastSuccessfulSnapshot"]["checkedAt"])
    changes = count(report["changes"], report["changesCount"]) + count(report["metadataChanges"], report["metadataChangesCount"])
    require(changes <= MAX_COUNT)
    count(report["reviewHints"], report["reviewHintsCount"])
    opened = report["openReviewIds"]
    require(type(opened) is list and len(opened) <= MAX_COUNT and
            all(type(value) is str and 0 < len(value) <= 160 for value in opened) and len(set(opened)) == len(opened))
    # A decision is supplied by the existing private observer, never read from an extra report field.
    require(decision["ruleVersion"] == VERSION and decision["simulationOnly"] is True
            and decision["releaseAuthorized"] is False and decision["reportSha256"] == fingerprint(report))
    classification = decision["packageResult"]
    require(classification in ("NO_CHANGE", "AUTO_ELIGIBLE", "MANUAL_REVIEW"))
    if classification == "NO_CHANGE":
        require(result == "NO_CHANGES" and changes == 0 and not opened)
        outcome = "unchanged"
    elif classification == "AUTO_ELIGIBLE":
        require(result == "CHANGES_DETECTED_CANDIDATE_VALID" and changes > 0)
        outcome = "changed"
    else:
        outcome = "review"
    return {"outcome": outcome, "festivalYear": year,
            "checkedAt": moment.strftime("%Y-%m-%dT%H:%M:%SZ"), "changes": changes,
            "openReviews": len(opened), "trigger": trigger}


@dataclass(frozen=True)
class Delivery:
    stdout: str
    stderr: str
    summary: str
    workflow_output: str
    issue: str
    comments: tuple
    artifact: Path | None


def local_check_time(status):
    checked = datetime.fromisoformat(status["checkedAt"])
    require(checked.utcoffset() == timedelta(0))
    try:
        berlin = ZoneInfo("Europe/Berlin")
    except ZoneInfoNotFoundError:
        if sys.platform != "win32":
            raise
        local = _windows_converter()(checked)
    else:
        local = checked.astimezone(berlin).replace(tzinfo=None)
    # Der UTC-Abstand unterscheidet auch die beiden gleichen Stunden im Herbst.
    offset = local - checked.replace(tzinfo=None)
    zone = {timedelta(hours=1): "MEZ", timedelta(hours=2): "MESZ"}[offset]
    year = status["festivalYear"]
    suffix = f" {local.year}" if local.year != year else ""
    return (f"Festival {year} · Geprüft am {local.day}. {MONTHS[local.month - 1]}{suffix} "
            f"um {local.hour:02d}:{local.minute:02d} Uhr ({zone})")


def message(status, artifact=None):
    code = status["outcome"]
    line = MESSAGES[code]
    if code != "unavailable":
        if code == "changed" and status["changes"] > 1:
            line = MULTIPLE_CHANGES
        line += " " + local_check_time(status)
        if status["trigger"] == "workflow_dispatch":
            line += " · Manuell gestartet"
    return Delivery(line, "", line, "status=" + code, line, (), artifact)


def archive_bytes(status):
    # Fixed ZIP metadata and member name. Only machine-generated public values enter this buffer.
    buf = BytesIO()
    with ZipFile(buf, mode="w") as archive:
        archive.writestr(ZipInfo("status.json"), json.dumps(status, ensure_ascii=True, sort_keys=True).encode("ascii"),
                         compress_type=ZIP_DEFLATED)
    return buf.getvalue()


def pack(stage, content):
    with (stage / "monitor-status.zip").open("xb") as file:
        file.write(content)


# Build the public failure receipt independently of the fallible per-run rendering.
UNAVAILABLE = message(FAILED)
NO_DIAGNOSTIC = "Private Diagnose nicht verfügbar."


def record_failure(private, exc):
    """Retain a literal message when available, without invoking exception or argument formatters."""
    try:
        args = BaseException.args.__get__(exc)
        detail = NO_DIAGNOSTIC
        if type(args) is tuple and len(args) == 1 and type(args[0]) is str:
            detail = args[0][:2048]
        elif type(args) is tuple and len(args) == 2 and type(args[0]) is int and type(args[1]) is str:
            detail = args[1][:2048]
        with (private / "failure.txt").open("x", encoding="utf-8") as log:
            log.write(detail)
    except (Exception, KeyboardInterrupt, SystemExit):
        # A partial private write is not evidence that the diagnosis was saved successfully.
        try:
            with (private / "diagnosis-unavailable.txt").open("x", encoding="utf-8") as fallback:
                fallback.write(NO_DIAGNOSTIC)
        except (Exception, KeyboardInterrupt, SystemExit):
            pass  # The constant public failure receipt is still available without storage.


def simulate(run, worker, trigger="schedule"):
    """Single-process lab. The caller supplies an exclusive, disposable run directory."""
    private = run / "private"
    public = run / "public"
    owned = False
    # Covers opening/closing the private streams and recording a secondary failure as well.
    with StringIO() as discard, redirect_stdout(discard), redirect_stderr(discard):
        try:
            private.mkdir(exist_ok=False)
            owned = True
            require(not public.exists() and not public.is_symlink())
            with (private / "diagnostics.txt").open("x", encoding="utf-8") as log:
                with redirect_stdout(log), redirect_stderr(log):
                    report, decision = worker(private)
                    status = public_status(report, decision, trigger)
                    stage = private / "ready"
                    stage.mkdir()
                    content = archive_bytes(status)
                    pack(stage, content)
                    member = stage / "monitor-status.zip"
                    require(not stage.is_symlink() and list(stage.iterdir()) == [member]
                            and not member.is_symlink() and member.is_file()
                            and member.stat().st_size == len(content) and member.read_bytes() == content)
                    delivery = message(status, public / "monitor-status.zip")
            # Closing the private log must succeed before the only public directory appears.
            stage.rename(public)
            return delivery
        except (Exception, KeyboardInterrupt, SystemExit) as exc:
            if owned:
                record_failure(private, exc)
            return UNAVAILABLE

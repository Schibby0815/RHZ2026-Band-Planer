"""Local observation of a package pair. No publisher, credentials, network or write operations."""
from collections import defaultdict
from datetime import date, datetime
from pathlib import Path
import json
import re
from urllib.parse import urlsplit

from . import release_gate as gate
from .berlin_time import instant
from .config import (OFFICIAL_HOST, WP_BANDS_PAGE_URL, WP_FESTIVAL_ABC_PAGE_URL, WP_RECENT_POSTS_URL,
                     WP_RUNNING_ORDER_PAGES_SEARCH_URL, WP_SIGNINGS_PAGE_URL)
from .diff_engine import _canonical_json_bytes, _format_time_range, _make_deterministic_change_id
from .editorial import load_decisions
from .identity import BandIdentityResolver
from .models import MetadataChange, ReviewHint, SourceRef
from .news import review_key
from .parsers import parse_running_order_html, StructureParseError
from .release_provenance import authenticated
from .signing import SigningError
from .validator import (derive_festival_day, parse_iso_utc_timestamp, validate_candidate_against_baseline,
                        validate_package_directory)

LEGACY_WITNESS_SCHEMA = "rhz-time-observer-v1"
WITNESS_SCHEMA = "rhz-time-observer-v2"
VERSION = "rhz-time-observer-v3"
# Older callers stamp the rule label on an otherwise identical signed envelope.
SUPPORTED_WITNESS_SCHEMAS = {LEGACY_WITNESS_SCHEMA, WITNESS_SCHEMA, "rhz-time-observer-v3"}
RANK = ("NO_CHANGE", "AUTO_ELIGIBLE", "MANUAL_REVIEW", "BLOCKED")
REASONS = {
    "FESTIVAL_PERIOD": "Der offizielle Festivalzeitraum ist ungültig oder widerspricht dem Kandidaten.",
    "OPEN_REVIEWS": "Die offenen Prüfungen stimmen nicht mit Beobachtungen und Entscheidungen überein.",
    "UNCHANGED": "Der geprüfte Datenbestand ist unverändert.",
    "SHIFT": "Anfang und Ende eines bekannten Konzerts verschieben sich gleich weit.",
    "FIRST_ORDER": "Eine erstmalige Running Order wird redaktionell geprüft.",
    "FIRST_TIME": "Die bisherige Spielzeit war noch nicht vollständig bekannt.",
    "STAGE": "Ein Bühnenwechsel erfordert redaktionelle Prüfung.",
    "DAY": "Der Auftritt wechselt den Festivaltag.",
    "LONG_SET": "Mehr als sechs Stunden Spieldauer liegen außerhalb der bisherigen Vorschlagsregel.",
    "DURATION": "Die tatsächliche Spieldauer ändert sich.",
    "SIGNING": "Autogrammstunden werden redaktionell geprüft.",
    "CANCEL": "Die Absage eines Auftritts erfordert eine redaktionelle Prüfung.",
    "REPLACEMENT": "Eine Ersatzband wird separat redaktionell geprüft.",
    "NEW_BAND": "Eine neue Band und ihre Recherchevorschläge werden redaktionell geprüft.",
    "EVENT": "Weitere Auftritts-, Identitäts- oder Programmänderung.",
    "CONTENT": "Weitere deklarierte fachliche Änderung außerhalb der Zeitregel.",
    "PENDING": "Ein redaktioneller Hinweis oder ein sonstiger Prüffall ist offen.",
    "EVIDENCE": "Unvollständiger oder ungültiger unabhängiger lokaler Beobachtungsnachweis.",
    "HEAD": "Kanal, Generation oder Bestandsprüfsumme gehört nicht zum gewählten Vorgänger.",
    "INVENTORY": "Der tatsächliche Bestand stimmt nicht mit dem bestätigten Inventar überein.",
    "PACKAGE": "Schema-, Identitäts-, Medien- oder Bestandsprüfung fehlgeschlagen.",
    "SOURCE": "Eine Pflichtquelle fehlt, ist widersprüchlich oder wurde unvollständig verarbeitet.",
    "IDENTITY": "Keine eindeutige Band-, Festival- oder Auftrittsidentität.",
    "ORDER": "Keine eindeutige passende Zeile der offiziellen Running Order.",
    "TIME": "Zeit, Dauer, Zeitzone oder Festivaltag ungültig.",
    "OVERLAP": "Die neue Zeit verursacht oder vergrößert eine Überschneidung auf derselben Bühne.",
    "UNDECLARED": "Die tatsächliche Änderung ist nicht vollständig deklariert.",
    "LOG": "Änderungsprotokoll, Monitorbericht oder abgeleitete Metadaten widersprechen sich.",
    "REJECTED": "Eine ausdrücklich abgelehnte konkrete Änderung sperrt den Kandidaten.",
}
SOURCE_URLS = {"bands": WP_BANDS_PAGE_URL, "news": WP_RECENT_POSTS_URL, "abc": WP_FESTIVAL_ABC_PAGE_URL,
               "orderSearch": WP_RUNNING_ORDER_PAGES_SEARCH_URL, "signings": WP_SIGNINGS_PAGE_URL}
SLOT_FIELDS = ("eventId", "bandId", "dayDate", "stage", "startTime", "endTime")


class Refusal(ValueError):
    def __init__(self, code, detail=""):
        self.code = code
        super().__init__(detail)


def check(ok, code, detail=""):
    if not ok:
        raise Refusal(code, detail)


def issue(status, code, **values):
    return dict(result=status, code=code, description=REASONS[code], **values)


def aggregate(rows):
    return max((row["result"] for row in rows), key=RANK.index, default="NO_CHANGE")


def fingerprint(inventory):
    return gate.digest(gate.canonical(inventory))


def official(url):
    p = urlsplit(url)
    return p.scheme == "https" and p.netloc == OFFICIAL_HOST and len(p.path.strip("/")) > 0 and not p.fragment


def minutes(start, end):
    return (end - start).total_seconds() / 60


def interval(event):
    if not event or not all(event.get(k) for k in ("startTime", "endTime")):
        return None
    try:
        start, end = (instant(event[k]) for k in ("startTime", "endTime"))
        day = derive_festival_day(datetime.fromisoformat(event["startTime"])).isoformat()
        check(day == event["dayDate"] and 0 < minutes(start, end) <= 480, "TIME")
        return start, end
    except (ValueError, TypeError) as exc:
        raise Refusal("TIME", str(exc)) from exc


def overlaps(events, target):
    if target.get("type") != "BAND" or target.get("status") == "CANCELLED" or not target.get("stage"):
        return {}
    bounds = interval(target)
    result = {}
    if bounds:
        for other in events.values():
            if (other["eventId"] == target["eventId"] or other["type"] != "BAND"
                    or other["status"] == "CANCELLED" or other.get("stage") != target["stage"]):
                continue
            other_bounds = interval(other)
            if other_bounds:
                length = minutes(max(bounds[0], other_bounds[0]), min(bounds[1], other_bounds[1]))
                if length > 0:
                    result[other["eventId"]] = length
    return result


def event_result(old, new, changes, slots, source_url, previous_events, next_events, checked_at):
    event = new or old
    row = {"eventId": event["eventId"], "bandId": event["bandId"], "before": old, "after": new,
           "shiftMinutes": None, "oldDurationMinutes": None, "newDurationMinutes": None,
           "source": source_url, "checkedAt": checked_at}
    def finish(category, code):
        return issue(category, code, **row)
    old_bounds, new_bounds = interval(old), interval(new)
    for name, bounds in (("oldDurationMinutes", old_bounds), ("newDurationMinutes", new_bounds)):
        if bounds:
            row[name] = minutes(*bounds)
    if old_bounds and new_bounds:
        row["shiftMinutes"] = minutes(old_bounds[0], new_bounds[0])
    if new:
        previous_overlaps = overlaps(previous_events, old) if old else {}
        if any(n > previous_overlaps.get(k, 0) for k,n in overlaps(next_events, new).items()):
            return finish("BLOCKED", "OVERLAP")
    kinds = {c["type"] for c in changes}
    if "REPLACEMENT_BAND" in kinds:
        return finish("MANUAL_REVIEW", "REPLACEMENT")
    if "BAND_CANCELLED" in kinds:
        return finish("MANUAL_REVIEW", "CANCEL")
    if "NEW_BAND" in kinds:
        return finish("MANUAL_REVIEW", "NEW_BAND")
    if not old or not new:
        return finish("MANUAL_REVIEW", "SIGNING" if event["type"] == "SIGNING" else "EVENT")
    diffs = {k for k in set(old) | set(new) if old.get(k) != new.get(k) or (k in old) != (k in new)}
    if old["type"] != "BAND" or new["type"] != "BAND":
        return finish("MANUAL_REVIEW", "SIGNING")
    if old.get("dayDate") != new.get("dayDate"):
        return finish("MANUAL_REVIEW", "DAY")
    if not old_bounds or not new_bounds:
        return finish("MANUAL_REVIEW", "FIRST_TIME" if not old_bounds and new_bounds else "EVENT")
    if old.get("stage") != new.get("stage"):
        return finish("MANUAL_REVIEW", "STAGE")
    if row["oldDurationMinutes"] != row["newDurationMinutes"]:
        return finish("MANUAL_REVIEW", "DURATION")
    if row["oldDurationMinutes"] > 360:
        return finish("MANUAL_REVIEW", "LONG_SET")
    if (not row["shiftMinutes"] or old.get("stage") not in {"Rock Stage", "Dark Stage"}
            or old["status"] not in {"SCHEDULED", "SHIFTED"} or new["status"] not in {"SCHEDULED", "SHIFTED"}
            or not diffs <= {"startTime", "endTime", "sources", "status"}
            or ("status" in diffs and new["status"] != "SHIFTED")):
        return finish("MANUAL_REVIEW", "EVENT")
    if len(changes) != 1 or changes[0]["type"] != "TIME_SHIFT":
        return finish("BLOCKED", "LOG")
    ch = changes[0]
    src = ch["source"]
    if (src.get("url") != source_url or src.get("sourceId") != "src_rhz_" + new["dayDate"][:4] + "_running_order"
            or src.get("sourceName") != "ROCKHARZ Festival - Running Order"
            or not parse_iso_utc_timestamp(src.get("fetchedAt"))
            or parse_iso_utc_timestamp(src["fetchedAt"]) > parse_iso_utc_timestamp(checked_at)
            or not set(src) <= {"sourceId", "sourceName", "url", "fetchedAt"}):
        return finish("BLOCKED", "ORDER")
    expected = list(old.get("sources", []))
    if not any(s.get("sourceId") == src["sourceId"] and s.get("url") == source_url for s in expected):
        expected.append(src)
    if new.get("sources") != expected:
        return finish("BLOCKED", "UNDECLARED")
    matched = [s for s in slots if s.get("eventId") == event["eventId"]]
    if matched != [{k: new[k] for k in SLOT_FIELDS}]:
        return finish("BLOCKED", "ORDER")
    if any(ch[side] != _format_time_range(e["startTime"], e["endTime"]) for side,e in (("oldValue",old), ("newValue",new))):
        return finish("BLOCKED", "LOG")
    return finish("AUTO_ELIGIBLE", "SHIFT")


def changed_keys(a, b):
    return {k for k in set(a) | set(b) if (k in a) != (k in b) or a.get(k) != b.get(k)}


def hint_key(item, year):
    hint = ReviewHint(item["code"], item["severity"], item["message"], item["sourceUrl"],
                      item["bandId"], item["eventId"], item["rawName"], item["details"])
    return review_key(hint, year)


def review_id_set(report, field):
    values = report[field]
    check(isinstance(values, list) and all(isinstance(key, str) and key for key in values)
          and len(set(values)) == len(values), "OPEN_REVIEWS", f"Ungültige oder doppelte Prüf-ID in {field}.")
    return set(values)


def verify_open_reviews(report, year, records, decisions):
    status = report["status"]
    observations = status["observations"]
    hints = set()
    for hint in report["reviewHints"]:
        if hint["severity"] == "INFO":
            continue
        key = hint_key(hint, year)
        row = observations.get(key)
        check(row is not None and row["present"] is True and row["year"] == year
              and hint["observationId"] == key and hint["reviewStatus"] == row["decision"],
              "OPEN_REVIEWS", "Zu einem redaktionellen Hinweis fehlt die passende Beobachtung.")
        item = {k: v for k, v in hint.items() if k not in {"observationId", "reviewStatus"}}
        check(gate.canonical(row["item"]) == gate.canonical(dict(item, changeKey=key)),
              "OPEN_REVIEWS", "Der redaktionelle Hinweis widerspricht seinem Registereintrag.")
        hints.add(key)

    articles = status["lastSuccessfulSnapshot"]["newsArticles"]
    tracked = {f"hint_{year}_{article['revision']}" for article in articles.values() if article["year"] == year}
    active_hints = {key for key, row in observations.items() if key.startswith("hint_")
                    and row["year"] == year and row["present"] is True}
    retained = active_hints - hints
    check(retained <= tracked and retained == review_id_set(report, "retainedObservationIds"),
          "OPEN_REVIEWS", "Weitergeführte Hinweise sind nicht durch die aktuellen Artikelrevisionen gedeckt.")
    for key in retained:
        item = observations[key]["item"]
        check(item["changeKey"] == key == hint_key(item, year) and item["severity"] != "INFO",
              "OPEN_REVIEWS", "Die Identität des weitergeführten Hinweises ist widersprüchlich.")
    for key in active_hints:
        check(observations[key]["decision"] == decisions.get(key, "PENDING"), "OPEN_REVIEWS",
              "Der Status des Hinweises widerspricht dem Entscheidungsregister.")

    # openReviewIds describes this monitor run. A subsequent explicit veto already
    # blocks the entire package, even when the recorded observation was still pending.
    current = records.keys() | active_hints
    pending = {key for key in current if observations[key]["decision"] == "PENDING"}
    listed = review_id_set(report, "openReviewIds")
    check(pending <= listed, "OPEN_REVIEWS", "Eine offene Beobachtung fehlt in der Prüfliste.")
    extra = listed - pending
    check(not extra & (decisions.keys() | observations.keys()), "OPEN_REVIEWS",
          "Abgeschlossene oder veraltete Beobachtung in der Prüfliste.")
    # An additional, unbound hint goes to manual review; concrete changes require a record.
    check(all(key.startswith("hint_") for key in extra), "OPEN_REVIEWS",
          "Für eine zusätzliche konkrete Prüf-ID fehlt die Beobachtung.")


def verify_monitor_state(report, checked, old_year, new_year, decisions, identities):
    status = report["status"]
    snapshot = status["lastSuccessfulSnapshot"]
    year = old_year["year"]
    checksums = report["candidateChecksumsSha256"]
    digest = gate.digest(json.dumps(checksums, sort_keys=True).encode()) if checksums else None
    check(snapshot["candidateDigest"] == digest
          and snapshot["baselineManifestSha256"] == report["baselineManifestSha256"]
          and snapshot["approvedYearChecksum"] == report["approvedYearChecksum"],
          "INVENTORY", "Die Bestandsprüfsummen im Erfolgsstatus sind widersprüchlich.")
    check(status["lastError"] is None and report["autoPublishEnabled"] is False
          and report["candidatePublishedAt"] is None, "LOG", "Ungültiger lokaler Monitorstatus.")
    for field in ("changes", "metadataChanges", "reviewHints"):
        count = report[field + "Count"]
        check(isinstance(report[field], list) and type(count) is int and count == len(report[field]),
              "LOG", f"Anzahl und Liste stimmen nicht überein: {field}.")

    for field, expected in (("targetYear", year), ("baselineDataVersion", old_year["dataVersion"]),
                            ("candidateDataVersion", new_year["dataVersion"])):
        check(all(type(doc[field]) is int and doc[field] == expected for doc in (report, status)),
              "HEAD", f"Abweichender Wert für {field}.")
    for field, measured in (("knownBandCount", len(old_year["bandIds"])),
                            ("observedBandCount", next(s["itemsParsed"] for s in report["sourcesChecked"]
                                                       if s["url"] == SOURCE_URLS["bands"]))):
        check(all(type(doc[field]) is int and doc[field] == measured for doc in (report, snapshot)),
              "SOURCE", f"Abweichende Bandanzahl: {field}.")
    times = report["timestamps"]
    check(checked == status["lastCheckAt"] == status["lastSuccessfulCheckAt"] == snapshot["checkedAt"]
          and times["lastDataChange"] == status["lastDataChangeAt"]
          and times["lastPublication"] == status["lastPublishedAt"] == snapshot["publishedAt"] == old_year["publishedAt"],
          "SOURCE", "Zeitangaben des Laufs oder des Vorgängers widersprechen sich.")
    for value in (times["lastDataChange"], times["lastPublication"]):
        if value is not None:
            timestamp = parse_iso_utc_timestamp(value)
            check(timestamp is not None and timestamp <= parse_iso_utc_timestamp(checked), "SOURCE",
                  "Ungültiger historischer Zeitpunkt.")
    check(type(snapshot["targetYear"]) is int and snapshot["targetYear"] == year and gate.canonical(snapshot["sources"]) == gate.canonical(report["sourcesChecked"]),
          "SOURCE", "Die letzte erfolgreiche Quellenaufnahme gehört nicht zu diesem Bericht.")
    check(status["lastResult"] != "EDITORIAL_REJECTION" or bool(report["candidateBlockedBy"]),
          "REJECTED", "Ablehnungsstatus ohne zugehörige Kandidatensperre.")
    if status["lastResult"] == "MANUAL_SOURCE_REVIEW":
        check(any(h["code"] in {"RUNNING_ORDER_MANUAL", "SIGNING_MANUAL"} for h in report["reviewHints"]),
              "LOG", "Im Status gemeldete Quellenprüfung ohne zugehörigen Hinweis.")
    records = {c["changeId"]: c for c in report["changes"]}
    records.update({m["changeKey"]: m for m in report["metadataChanges"]})
    observations = status["observations"]
    present = {key for key, row in observations.items() if not key.startswith("hint_")
               and row["year"] == year and row["present"] is True}
    check(present == records.keys() == status["pendingChangeDetectedAt"].keys()
          and snapshot["observedChangeIds"] == sorted(records),
          "LOG", "Aktuelle Änderungen und Beobachtungsregister stimmen nicht überein.")
    verify_open_reviews(report, year, records, decisions)
    for key, record in records.items():
        obs = observations[key]
        check(type(obs["year"]) is int and type(record["dataVersion"]) is int, "LOG", key)
        detected = parse_iso_utc_timestamp(record["detectedAt"])
        check(detected is not None and detected <= parse_iso_utc_timestamp(checked)
              and status["pendingChangeDetectedAt"][key] == record["detectedAt"], "LOG",
              "Zeitpunkt der konkreten Änderung widerspricht dem Register.")
        item = dict(obs["item"])
        if "changeId" in record:
            for name in (item["bandName"], record["bandName"]):
                artist = identities.resolve(name) if isinstance(name, str) else None
                check(artist is not None and artist.band_id == record["bandId"], "IDENTITY",
                      "Künstlername und Band-ID widersprechen sich.")
            item["bandName"] = record["bandName"]
        check(gate.canonical(item) == gate.canonical(record) and obs["firstSeen"] == record["detectedAt"],
              "LOG", f"Beobachtungsinhalt weicht ab: {key}.")
        check(obs["decision"] == decisions.get(key, "PENDING") or decisions.get(key) == "REJECTED",
              "LOG", f"Entscheidungsstand weicht ab: {key}.")


def verify_festival_period(extracted, edition):
    # The ABC parser emits [None, None] when no range for this edition was published.
    if extracted == [None, None]:
        return
    check(isinstance(extracted, list) and len(extracted) == 2, "FESTIVAL_PERIOD",
          "Das Festival-ABC benötigt einen vollständigen Zeitraum.")
    dates = []
    for value in extracted:
        check(isinstance(value, str) and re.fullmatch(r"[0-9]{4}-[0-9]{2}-[0-9]{2}", value),
              "FESTIVAL_PERIOD", "Erwartet wird ein Kalendertag im Format JJJJ-MM-TT.")
        try:
            day = date.fromisoformat(value)
        except ValueError:
            raise Refusal("FESTIVAL_PERIOD", f"Ungültiger Kalendertag im Festival-ABC: {value}.")
        check(day.year == edition["year"], "FESTIVAL_PERIOD", "Festivaljahr und Kalendertag weichen ab.")
        dates.append(day)
    check(dates[0] <= dates[1], "FESTIVAL_PERIOD", "Das Festivalende liegt vor dem Beginn.")
    # The package validator has already checked event days and the 06:00 boundary.
    # Compare against the candidate so a declared, valid editorial range change is possible.
    check(extracted == [edition["startDate"], edition["endDate"]], "FESTIVAL_PERIOD",
          "Der Zeitraum im Festival-ABC widerspricht dem geprüften Kandidaten.")


def verify_sources(witness, report, year):
    checked = witness["checkedAt"]
    check(parse_iso_utc_timestamp(checked) is not None and
          report["timestamps"]["lastSuccessfulCheck"] == report["timestamps"]["lastCheck"] == checked, "SOURCE")
    sources = witness["sources"]
    check(set(sources) == SOURCE_URLS.keys() | {"days", "order"}, "SOURCE")
    reported = {s["url"]: s for s in report["sourcesChecked"]}
    check(all(type(s["status"]) is int and s["status"] == 200 for s in report["sourcesChecked"]), "SOURCE")
    # A recovered retry is allowed. The final request for each fetched URL must agree with the summary.
    requests = {r["url"]: r.get("status") for r in report["sourceRequests"]}
    for url in SOURCE_URLS.values():
        check(type(requests.get(url)) is int and requests[url] == 200, "SOURCE", url)
    for role, src in sources.items():
        url = src["url"]
        check(official(url) and src.get("complete") is True and type(src.get("status")) is int and src["status"] == 200
              and type(src["year"]) is int and src["year"] == year and (role not in SOURCE_URLS or url == SOURCE_URLS[role]), "SOURCE", role)
        if role != "order":
            check(url in reported, "SOURCE", role)
    check(len({s["url"] for s in sources.values()}) == len(sources) and witness["conflicts"] == [], "SOURCE")
    check(type(witness["hadRunningOrder"]) is bool, "SOURCE")
    days = reported[sources["days"]["url"]]
    check(days["name"].startswith("Tagesaufteilung") and type(days.get("itemsParsed")) is int
          and days["itemsParsed"] > 0, "SOURCE", "Tagesliste fehlt oder ist leer.")
    bands = reported[SOURCE_URLS["bands"]]
    signings = reported[SOURCE_URLS["signings"]]
    check(len(reported) == len(report["sourcesChecked"]) and type(bands["detectedYear"]) is int
          and type(bands["itemsParsed"]) is int
          and bands["itemsParsed"] > 0 and bands["detectedYear"] == year, "SOURCE", "Bandliste oder Jahr abweichend.")
    signing_year = signings["detectedYear"]
    check(type(signings["itemsParsed"]) is int and signings["itemsParsed"] >= 0 and
          (type(signing_year) is int and signing_year == year or (signings["itemsParsed"] == 0 and
           (signing_year is None or type(signing_year) is int and 1000 <= signing_year < year))),
          "SOURCE", "Die Autogrammquelle passt nicht zum Zieljahr.")
    check(days["name"].startswith(f"Tagesaufteilung {year} "), "SOURCE", "Tagesaufteilung gehört zu einer anderen Edition.")
    return checked, sources["order"]["url"], reported[SOURCE_URLS["abc"]].get("datesExtracted")


def observe(previous, candidate, report, evidence, *, observer_key, head, editorial, selected_run=None):
    """head and observer_key come from the separate simulated trust authority, never the candidate."""
    result = dict(ruleVersion=VERSION, simulationOnly=True, releaseAuthorized=False, changes=[], events=[],
                  findings=[], festivalYear=None, festivalId=None, baselineSha256=None, candidateSha256=None)
    try:
        _assess(Path(previous), Path(candidate), report, evidence, observer_key, head, editorial, selected_run, result)
    except Refusal as exc:
        result["findings"].append(issue("BLOCKED", exc.code, detail=str(exc)))
    except (StructureParseError, SigningError, ValueError, OSError, TypeError, KeyError, IndexError, AttributeError) as exc:
        result["findings"].append(issue("BLOCKED", "EVIDENCE", detail=type(exc).__name__))
    if result["baselineSha256"] and result["candidateSha256"] and not any(
            row["result"] == "BLOCKED" for row in result["findings"]):
        try:
            check(fingerprint(gate.files(Path(previous))) == result["baselineSha256"]
                  and fingerprint(gate.files(Path(candidate))) == result["candidateSha256"], "INVENTORY")
        except (Refusal, SigningError, OSError):
            result["findings"].append(issue("BLOCKED", "INVENTORY", detail="Bestand während der Prüfung verändert."))
    result["packageResult"] = aggregate(result["changes"] + result["events"] + result["findings"])
    return result

def _assess(previous, candidate, report, evidence, observer_key, head, editorial, selected_run, out):
    w = authenticated(evidence, observer_key)
    check(w["schema"] in SUPPORTED_WITNESS_SCHEMAS and w["simulationOnly"] is True and w["reportSha256"] == fingerprint(report), "EVIDENCE")
    origin = w["origin"]
    check(isinstance(selected_run, dict) and set(selected_run) == {"runId","attempt","commit","gitSourceSha256","executedSourceSha256"}
          and gate.canonical(origin) == gate.canonical(selected_run)
          and all(type(origin[k]) is int and origin[k] > 0 for k in ("runId","attempt"))
          and re.fullmatch(r"[a-f0-9]{40}",origin["commit"])
          and all(re.fullmatch(r"[a-f0-9]{64}",origin[k]) for k in ("gitSourceSha256","executedSourceSha256"))
          and w["checkoutBefore"] == w["checkoutAfter"] == origin["executedSourceSha256"], "EVIDENCE",
          "Ausgewählter synthetischer Lauf, Versuch, Commit oder ausgeführter Quellbestand abweichend.")
    out["simulatedOrigin"] = dict(origin)
    year = report["targetYear"]
    check(type(year) is int and year >= 2026, "IDENTITY")
    out.update(festivalYear=year, festivalId=w["festivalId"], reportSha256=w["reportSha256"],
               witnessSha256=fingerprint(evidence))
    check(type(w["head"]["sequence"]) is int, "HEAD")
    old_files, new_files = gate.files(previous), gate.files(candidate)
    old_hash, new_hash = fingerprint(old_files), fingerprint(new_files)
    out.update(baselineSha256=old_hash, candidateSha256=new_hash)
    check(head == w["head"] and head["channel"] in gate.FLOORS and type(head["sequence"]) is int
          and head["sequence"] >= gate.FLOORS[head["channel"]] and head["sha256"] == old_hash, "HEAD")
    if "package_index.json" in old_files:
        prior_index = gate.read_json(previous / "package_index.json")
        check(prior_index["packageSequence"] == head["sequence"] and prior_index["channel"] == head["channel"]
              and "package_index.json.sig" in old_files, "HEAD")
    prev_payload = {p:h for p,h in old_files.items() if p not in {"package_index.json", "package_index.json.sig"}}
    comparison = prev_payload if new_files == old_files else new_files
    changed_files = sorted(changed_keys(prev_payload, comparison))
    different = bool(changed_files)
    check(type(w["sequence"]) is int and w["sequence"] == head["sequence"] + int(different), "HEAD")
    out.update(channel=head["channel"], previousSequence=head["sequence"], candidateSequence=w["sequence"],
               changedFiles=changed_files)
    check(w["candidateSha256"] == new_hash and report["baselineManifestSha256"] == old_files["manifest.json"]
          and report["candidateChecksumsSha256"] == (new_files if different else {}), "INVENTORY")
    checked, source_url, festival_period = verify_sources(w, report, year)
    out.update(checkedAt=checked, runningOrderUrl=source_url)
    decisions = load_decisions(editorial, report["status"]["observations"])
    check(decisions == report["editorialDecisions"], "EVIDENCE", "Entscheidungsregister abweichend.")
    old_images = {(band["bandId"], img["imageId"]):img for band in gate.read_json(previous/"bands.json")
                  for img in band.get("images") or []}
    for band in gate.read_json(candidate / "bands.json"):
        for img in band.get("images") or []:
            if img.get("localAssetPath") or img != old_images.get((band["bandId"],img["imageId"])):
                check((img.get("mediaVerification") or {}).get("status") == "VERIFIED", "PACKAGE",
                      "Lokales Bild ohne gültigen Freigabestatus.")
    changes, metadata = report["changes"], report["metadataChanges"]
    ids = {c["changeId"] for c in changes} | {m["changeKey"] for m in metadata}
    rejected = {key for key, row in report["status"]["observations"].items()
                if row.get("year") == year and row.get("present") and not key.startswith("hint_")}
    if report["candidateBlockedBy"] or any(decisions.get(key) == "REJECTED" for key in ids | rejected):
        out["findings"].append(issue("BLOCKED", "REJECTED"))
    check(not report["error"] and report["hasChanges"] is different, "LOG")
    validation = report["validation"]
    for field in ("packageErrors", "baselineGuardErrors"):
        check(isinstance(validation[field], list) and not validation[field], "PACKAGE", field)
    if not different:
        check(validation["packageValid"] is None and validation["baselineGuardValid"] is None,
              "PACKAGE", "Unveränderter Bestand mit widersprüchlichem Prüfergebnis.")
    if different:
        check(validation["packageValid"] is True and validation["baselineGuardValid"] is True
              and not validation["packageErrors"] and not validation["baselineGuardErrors"], "PACKAGE")
    for hint in report["reviewHints"]:
        code = hint["code"]
        if code.startswith("AMBIGUOUS_") or "CONFLICT" in code:
            out["findings"].append(issue("BLOCKED", "IDENTITY" if code.startswith("AMBIGUOUS_") else "SOURCE",
                                         detail=code))
    if set(report["openReviewIds"]) - ids or any(h.get("severity") != "INFO" and h.get("reviewStatus") not in
                                                {"APPROVED", "REJECTED"} for h in report["reviewHints"]):
        out["findings"].append(issue("MANUAL_REVIEW", "PENDING"))
    if report["status"]["lastResult"] not in ({"CHANGES_DETECTED_CANDIDATE_VALID", "EDITORIAL_REJECTION"}
                                              if different else {"NO_CHANGES", "MANUAL_SOURCE_REVIEW", "EDITORIAL_REJECTION"}):
        raise Refusal("SOURCE", "Kein vollständig erfolgreicher Monitorvergleich.")
    for directory, signed in ((previous, True), (candidate, new_files == old_files)):
        valid = validate_package_directory(directory, gate.SCHEMA, allow_signed_index_files=signed)
        check(valid.is_valid, "PACKAGE", "; ".join(valid.errors[:3]))
    guard = validate_candidate_against_baseline(previous, candidate, year, different)
    check(guard.is_valid, "PACKAGE", "; ".join(guard.errors[:3]))
    old_manifest, new_manifest = (gate.read_json(d / "manifest.json") for d in (previous, candidate))
    def entry(manifest):
        rows = [r for r in manifest["years"] if r["year"] == year]
        check(len(rows) == 1 and rows[0]["festivalId"] == w["festivalId"], "IDENTITY")
        return rows[0]
    om, nm = entry(old_manifest), entry(new_manifest)
    rel = om["dataUrl"]
    check(report["approvedYearChecksum"] == old_files[rel] and nm["dataUrl"] == rel and nm["checksumSha256"] == new_files[rel]
          and om["checksumSha256"] == old_files[rel] and report["baselineDataVersion"] == om["dataVersion"]
          and report["candidateDataVersion"] == nm["dataVersion"], "HEAD")
    a, b = (gate.read_json(d / rel) for d in (previous, candidate))
    check(all(y["timeZone"] == "Europe/Berlin" and y["festivalId"] == w["festivalId"]
              and y["year"] == year for y in (a, b)), "IDENTITY")
    verify_festival_period(festival_period, b)
    after = {e["eventId"]: e for e in b["events"]}
    for edition in (a,b):
        for event in edition["events"]:
            interval(event)
    slots = []
    order = w["orderHtml"]
    check(isinstance(order, str), "ORDER")
    identities = BandIdentityResolver(gate.read_json(candidate / "bands.json"),
                                      gate.read_json(candidate / "id_registry.json")["bands"])
    if order:
        _, parsed = parse_running_order_html(order, year, SourceRef("order", "Running Order", source_url, checked), year)
        check(parsed or not any(e.get("startTime") for e in after.values()), "ORDER", "Keine auswertbaren Zeilen.")
        for slot in parsed:
            match = identities.resolve(slot.raw_name)
            check(match is not None, "IDENTITY", slot.raw_name)
            matching = [e for e in after.values() if e["type"] == "BAND" and e["status"] != "CANCELLED"
                        and e["bandId"] == match.band_id
                        and e["dayDate"] == slot.day_date and e.get("stage") == slot.stage]
            check(len(matching) == 1, "IDENTITY", slot.raw_name)
            event = matching[0]
            slots.append(dict(eventId=event["eventId"], bandId=event["bandId"], dayDate=slot.day_date,
                              stage=slot.stage, startTime=slot.start_time, endTime=slot.end_time))
    seen = set()
    for slot in slots:
        eid = slot["eventId"]
        check(eid not in seen and all(after[eid].get(k) == v for k,v in slot.items()), "ORDER", eid)
        seen.add(eid)
    if not order and w["hadRunningOrder"]:
        check(not any(e.get("startTime") for e in after.values()), "ORDER", "Bisherige Running Order fehlt.")
    if order and not w["hadRunningOrder"]:
        out["findings"].append(issue("MANUAL_REVIEW", "FIRST_ORDER"))
    verify_monitor_state(report, checked, a, b, decisions, identities)
    if not different:
        check(not ids and not w["declaredOther"], "LOG")
        out["findings"].append(issue("NO_CHANGE", "UNCHANGED"))
        return
    check(nm == dict(om, checksumSha256=new_files[rel], dataVersion=om["dataVersion"]+1)
          and new_manifest == dict(old_manifest, years=[nm if x == om else x for x in old_manifest["years"]])
          and b["publishedAt"] is None, "LOG")
    declarations = set(w["declaredOther"])
    used = set()
    def manual(item):
        check(item in declarations, "UNDECLARED", item)
        used.add(item)
        out["findings"].append(issue("MANUAL_REVIEW", "CONTENT", subject=item))
    def other(item):
        if item not in declarations:
            out["findings"].append(issue("BLOCKED", "UNDECLARED", subject=item))
        else:
            manual(item)
    for path in changed_files:
        if path not in {"manifest.json", rel, "changelog.json"}:
            if path in {"bands.json", "id_registry.json"} and new_files[path] == gate.digest(
                    _canonical_json_bytes(gate.read_json(previous / path))):
                continue  # The monitor reserializes its JSON, including on Windows.
            other(path)
    if metadata:
        for record in metadata:
            field = record["field"]
            check(field in b and record["oldValue"] == a.get(field) and record["newValue"] == b[field]
                  and record["oldValue"] != record["newValue"], "LOG", field)
    for field in sorted(changed_keys(a, b) - {"dataVersion", "publishedAt", "events"}):
        if not any(m["field"] == field for m in metadata):
            other(f"festival/{field}")

    def indexed(rows, key):
        data = {r[key]: r for r in rows}
        check(len(data) == len(rows), "IDENTITY", key)
        return data
    before, after = indexed(a["events"], "eventId"), indexed(b["events"], "eventId")
    # Event ordering has no timing semantics, but changing it is outside the closed whitelist.
    if [i for i in before if i in after] != [i for i in after if i in before]:
        other("festival/eventOrder")
    logs = gate.read_json(previous / "changelog.json")
    new_logs = gate.read_json(candidate / "changelog.json")
    check(new_logs[:len(logs)] == logs, "LOG", "Bestehende Historie verändert.")
    added = indexed(new_logs[len(logs):], "changeId")
    check(set(added) == ids and len(ids) == len(changes) + len(metadata), "LOG")
    groups = defaultdict(list)
    for c in changes:
        event_id = c["eventId"]
        event = after.get(event_id) or before.get(event_id)
        check(event is not None and c["festivalId"] == event["festivalId"] == w["festivalId"]
              and c["bandId"] == event["bandId"] and c["dataVersion"] == nm["dataVersion"], "IDENTITY")
        same_id = _make_deterministic_change_id(c["festivalId"], c["dataVersion"], c["type"], c["bandId"],
                                                event_id, c["oldValue"], c["newValue"])
        check(same_id == c["changeId"], "LOG", "Änderungs-ID passt nicht zum Inhalt.")
        expected = {k:c[k] for k in ("changeId","festivalId","dataVersion","type","bandId","eventId",
                                       "oldValue","newValue","source")}
        check(added[same_id] == dict(expected, timestamp=c["detectedAt"]), "LOG", same_id)
        groups[event_id].append(c)
    for m in metadata:
        source = m["source"]
        ref = SourceRef(source["sourceId"], source["sourceName"], source["url"], source["fetchedAt"])
        expected = MetadataChange(m["changeKey"], m["field"], m["category"], m["festivalId"],
                                  m["dataVersion"], m["detectedAt"], m["oldValue"], m["newValue"], ref)
        check(added[m["changeKey"]] == expected.to_changelog_entry(), "LOG")
        out["changes"].append(issue("MANUAL_REVIEW", "CONTENT", changeId=m["changeKey"], field=m["field"]))
    for eid in sorted(before.keys() | after.keys()):
        old, new = before.get(eid), after.get(eid)
        group = groups.get(eid, [])
        if old == new:
            check(not group, "LOG", eid)
            continue
        row = event_result(old, new, group, slots, source_url, before, after, checked)
        if row["result"] == "AUTO_ELIGIBLE" and not w["hadRunningOrder"]:
            row.update(issue("MANUAL_REVIEW", "FIRST_ORDER"))
        fields = changed_keys(old or {}, new or {})
        types = {c["type"] for c in group}
        reported_fields = set()
        if "TIME_SHIFT" in types:
            reported_fields.update(("startTime","endTime","status","sources"))
        if "STAGE_SHIFT" in types:
            reported_fields.update(("stage","status","sources"))
        if "DAY_SHIFT" in types:
            reported_fields.update(("dayDate","status","sources"))
        if types & {"BAND_CANCELLED","CANCELLED_SIGNING","REPLACEMENT_BAND"}:
            reported_fields.update(("status","replacedEventId","sources"))
        if old is None and types & {"NEW_SIGNING","REPLACEMENT_BAND","NEW_BAND"}:
            reported_fields.update(fields)
        for field in sorted(fields - reported_fields):
            other(f"event/{eid}/{field}")
        if old and new and types <= {"TIME_SHIFT","STAGE_SHIFT","DAY_SHIFT"} and group:
            for c in group:
                if c["type"] == "TIME_SHIFT":
                    old_val, new_val = (_format_time_range(e.get("startTime"), e.get("endTime")) for e in (old,new))
                else:
                    key = "stage" if c["type"] == "STAGE_SHIFT" else "dayDate"
                    old_val, new_val = old.get(key), new.get(key)
                check((old_val, new_val) == (c["oldValue"], c["newValue"]) and old_val != new_val, "LOG", eid)
            if "status" in fields and new["status"] != ("SHIFTED" if old.get("startTime") and old.get("endTime") else "SCHEDULED"):
                other(f"event/{eid}/status")
            if "sources" in fields:
                expected_sources = list(old.get("sources") or [])
                for c in group:
                    src = c["source"]
                    if not any(s.get("sourceId") == src["sourceId"] and s.get("url") == src["url"] for s in expected_sources):
                        expected_sources.append(src)
                if new["sources"] != expected_sources:
                    other(f"event/{eid}/sources")
        if not group and not all(f"event/{eid}/{k}" in declarations for k in fields):
            row = dict(row, **issue("BLOCKED","UNDECLARED"))
        if row["result"] == "AUTO_ELIGIBLE" and not fields <= reported_fields:
            row = dict(row, **issue("BLOCKED","UNDECLARED"))
        if any(decisions.get(c["changeId"]) == "REJECTED" for c in group):
            row.update(issue("BLOCKED", "REJECTED"))
        local_findings = [v for v in out["findings"] if v.get("subject", "").startswith(f"event/{eid}/")]
        if local_findings:
            worst = max([row, *local_findings], key=lambda v: RANK.index(v["result"]))
            row.update(issue(worst["result"], worst["code"]))
        out["events"].append(row)
        for change in group:
            ch = issue(row["result"], row["code"], changeId=change["changeId"], type=change["type"], eventId=eid)
            if decisions.get(change["changeId"]) == "REJECTED":
                ch.update(issue("BLOCKED", "REJECTED"))
            out["changes"].append(ch)
    check(used == declarations, "UNDECLARED", "Nicht zum Kandidaten passende Deklarationen.")
    check(bool(out["events"] or out["changes"] or used), "LOG", "Rein technische Generation.")


def main(argv=None):
    """Read-only CLI. Verification key and current head must be selected independently."""
    import argparse
    import json
    parser = argparse.ArgumentParser(description="Lokale Beobachtung synthetischer Paketänderungen")
    for option in ("previous", "candidate", "report", "witness", "observer-key", "head", "editorial", "selected-run"):
        parser.add_argument("--"+option, type=Path, required=True)
    args = parser.parse_args(argv)
    try:
        result = observe(args.previous, args.candidate, gate.read_json(args.report), gate.read_json(args.witness),
                         observer_key=args.observer_key.read_text(encoding="ascii").strip(),
                         head=gate.read_json(args.head), editorial=args.editorial, selected_run=gate.read_json(args.selected_run))
    except (OSError, ValueError):
        parser.exit(2, "Eingabedatei fehlt oder ist ungültig.\n")
    print(json.dumps(result, ensure_ascii=False, indent=2))
    return 2 if result["packageResult"] == "BLOCKED" else 0


if __name__ == "__main__":
    raise SystemExit(main())

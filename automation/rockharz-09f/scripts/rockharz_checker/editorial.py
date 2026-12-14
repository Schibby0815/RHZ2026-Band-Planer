"""Strict editorial input and lossless observation history. Drafts never authorize production."""
import json
from copy import deepcopy
import re
from pathlib import Path

KEY = re.compile(r"(?:hint_20\d{2}_[0-9a-f]{64}|(?:chg|meta)_rhz_20\d{2}_v\d+_[a-z_]{2,40}_[0-9a-f]{12})")
DECISIONS = {"APPROVED", "REJECTED"}


def unique_object(pairs):
    result = {}
    for key, value in pairs:
        if key in result:
            raise ValueError(f"Doppelter JSON-Schlüssel im Entscheidungsregister: {key}")
        result[key] = value
    return result


def load_decisions(path, observations):
    path = Path(path)
    if path.is_symlink() or not path.is_file() or path.stat().st_size > 2_000_000:
        raise ValueError("Entscheidungsregister fehlt, ist verknüpft oder überschreitet die Größenbegrenzung.")
    try:
        document = json.loads(path.read_text(encoding="utf-8"), object_pairs_hook=unique_object)
    except (UnicodeError, json.JSONDecodeError) as exc:
        raise ValueError("Entscheidungsregister enthält kein gültiges UTF-8-JSON.") from exc
    if not isinstance(document, dict):
        raise ValueError("Entscheidungsregister muss ein Objekt sein.")
    if "proposalOnly" in document:
        raise ValueError("Entwurf/proposalOnly ist keine produktive Entscheidungsdatei.")
    if set(document) != {"schemaVersion", "decisions"} or type(document["schemaVersion"]) is not int or document["schemaVersion"] != 1:
        raise ValueError("Entscheidungsregister benötigt exakt schemaVersion: 1 und decisions.")
    decisions = document["decisions"]
    if not isinstance(decisions, dict) or any(
        not KEY.fullmatch(key) or not isinstance(value, str) or value not in DECISIONS
        for key, value in decisions.items()
    ):
        raise ValueError("Unzulässiger Beobachtungsschlüssel oder Entscheidungsstand.")
    if not isinstance(observations, dict) or any(
        not isinstance(key, str) or not KEY.fullmatch(key) or not isinstance(row, dict)
        or not isinstance(row.get("decision", "PENDING"), str)
        or row.get("decision", "PENDING") not in DECISIONS | {"PENDING"}
        for key, row in observations.items()
    ):
        raise ValueError("Gespeicherte redaktionelle Entscheidungen sind beschädigt.")
    missing = [key for key, row in observations.items()
               if row.get("decision") in DECISIONS and key not in decisions]
    if missing:
        raise ValueError("Entscheidungsregister unvollständig; frühere Entscheidungen fehlen: " + ", ".join(sorted(missing)))
    return decisions


def validate_article_register(records, cursor):
    if not isinstance(records, dict) or len(records) > 200 or type(cursor) is not int or cursor < 0:
        raise ValueError("Ungültiges Register für erneute Artikelprüfungen.")
    for key, row in records.items():
        if not isinstance(key, str) or not re.fullmatch(r"[1-9][0-9]{0,15}", key) or int(key) >= 2**53:
            raise ValueError("Ungültige Artikel-ID im gespeicherten Zustand.")
        required = {"year", "revision", "sourceFingerprint"}
        if not isinstance(row, dict) or not required <= set(row) or not set(row) <= required | {"usage"}:
            raise ValueError("Unvollständige Artikelversion im gespeicherten Zustand.")
        if "usage" in row and (not isinstance(row["usage"], str) or row["usage"] not in {"REVIEW", "FACTS", "PROGRAM"}):
            raise ValueError("Ungültige Artikelverwendung im gespeicherten Zustand.")
        if type(row["year"]) is not int or not 2026 <= row["year"] <= 2099 or any(
            not isinstance(row[k], str) or not re.fullmatch(r"[0-9a-f]{64}", row[k])
            for k in ("revision", "sourceFingerprint")
        ):
            raise ValueError("Ungültige Artikelversion im gespeicherten Zustand.")


def record_observations(status, entries, decisions, year, check_time, retained_keys=()):
    observations = deepcopy(status.observations)
    previously_seen = set(observations)
    # An article outside this run's bounded recheck batch is still an open source.
    # Its last verified revision remains authoritative until the next successful fetch.
    seen, migrations = set(retained_keys) & previously_seen, []
    for row in entries:
        key = row.get("changeId") or row["changeKey"]
        seen.add(key)
        legacy = (row.get("details") or {}).get("legacyKey")
        old = observations.get(legacy)
        if old is not None and old.get("supersededBy") not in (None, key):
            old = None  # Later title revisions get their actual new firstSeen timestamp.
        record = observations.setdefault(key, {
            "firstSeen": old["firstSeen"] if old and legacy != key else check_time, "year": year,
        })
        if old is not None and legacy != key:
            # V1 never bound the title. Preserve the old decision, but NEVER carry it to V2.
            record["supersedes"] = legacy
            old["supersededBy"] = key
            migrations.append({"from": legacy, "to": key, "decisionTransferred": False})
        record.update(present=True, item=row)
    for key, record in observations.items():
        if record["year"] == year and key not in seen:
            record["present"] = False
        previous = record.get("decision", "PENDING")
        current = decisions.get(key, "PENDING")
        if previous != current:
            history = record.setdefault("decisionHistory", [])
            if len(history) >= 32:
                raise ValueError("Entscheidungshistorie voll; explizite Archivierung erforderlich.")
            history.append({"from": previous, "to": current, "at": check_time})
        record["decision"] = current
    status.observations = observations
    return seen, seen - previously_seen, migrations

"""Schema, domain, security, and candidate-vs-baseline validator mirroring Kotlin validators."""

from __future__ import annotations

import hashlib
import json
import os
import re
import urllib.parse
from dataclasses import dataclass, field
from datetime import date, datetime, timedelta
from pathlib import Path
from typing import Any, Dict, List, Optional, Set, Tuple

from .config import (
    FESTIVAL_DAY_BOUNDARY_HOUR,
    MAX_FILE_SIZE_BYTES,
    MAX_PACKAGE_FILE_COUNT,
    MAX_TOTAL_PACKAGE_SIZE_BYTES,
)

HEX64_RE = re.compile(r"^[a-fA-F0-9]{64}$")
ID_SAFE_RE = re.compile(r"^[a-zA-Z0-9_\-]+$")
SPOTIFY_ARTIST_ID_RE = re.compile(r"^[A-Za-z0-9]{22}$")
ISO_UTC_RE = re.compile(r"^\d{4}-\d{2}-\d{2}T\d{2}:\d{2}:\d{2}(?:\.\d+)?(?:Z|[+-]\d{2}:\d{2})$")
SIGNED_INDEX_OPTIONAL_FILES = frozenset({"package_index.json", "package_index.json.sig"})


def strict_json_loads(text: str) -> Any:
    """Parses JSON strictly, rejecting duplicate object keys at any nesting level."""
    def _reject_duplicates(pairs: List[Tuple[str, Any]]) -> Dict[str, Any]:
        result: Dict[str, Any] = {}
        for k, v in pairs:
            if k in result:
                raise ValueError(f"Doppelter JSON-Schlüssel erkannt: '{k}'")
            result[k] = v
        return result

    return json.loads(text, object_pairs_hook=_reject_duplicates)


@dataclass
class ValidationReport:
    is_valid: bool
    errors: List[str] = field(default_factory=list)
    warnings: List[str] = field(default_factory=list)
    checksums: Dict[str, str] = field(default_factory=dict)


def compute_sha256(data: bytes) -> str:
    return hashlib.sha256(data).hexdigest()


def is_secure_https_url(url: Optional[str]) -> bool:
    if not url or any(ch.isspace() for ch in url):
        return False
    parsed = urllib.parse.urlsplit(url)
    if (parsed.scheme or "").lower() != "https":
        return False
    if not parsed.hostname:
        return False
    if parsed.username is not None or parsed.password is not None:
        return False
    return True


def _check_json_type(value: Any, expected: Any) -> bool:
    types = expected if isinstance(expected, list) else [expected]
    for t in types:
        if t == "null" and value is None:
            return True
        if t == "boolean" and isinstance(value, bool):
            return True
        if t == "integer" and isinstance(value, int) and not isinstance(value, bool):
            return True
        if t == "number" and isinstance(value, (int, float)) and not isinstance(value, bool):
            return True
        if t == "string" and isinstance(value, str):
            return True
        if t == "array" and isinstance(value, list):
            return True
        if t == "object" and isinstance(value, dict):
            return True
    return False


def validate_against_schema(
    instance: Any,
    schema: Dict[str, Any],
    path: str = "$",
) -> List[str]:
    """Pure-stdlib Draft-07 subset validator covering all keywords used in RHZ schemas."""
    errors: List[str] = []

    if "type" in schema:
        if not _check_json_type(instance, schema["type"]):
            errors.append(f"{path}: Erwarteter Typ {schema['type']}, erhalten {type(instance).__name__}")
            return errors

    if "enum" in schema and instance not in schema["enum"]:
        errors.append(f"{path}: Wert {instance!r} ist nicht in erlaubten Werten {schema['enum']}")

    if isinstance(instance, str) and "pattern" in schema:
        if not re.search(schema["pattern"], instance):
            errors.append(f"{path}: String {instance!r} entspricht nicht Muster {schema['pattern']!r}")

    if isinstance(instance, (int, float)) and not isinstance(instance, bool):
        if "minimum" in schema and instance < schema["minimum"]:
            errors.append(f"{path}: Wert {instance} unterschreitet Minimum {schema['minimum']}")
        if "maximum" in schema and instance > schema["maximum"]:
            errors.append(f"{path}: Wert {instance} überschreitet Maximum {schema['maximum']}")

    if isinstance(instance, list) and "items" in schema:
        item_schema = schema["items"]
        for idx, item in enumerate(instance):
            errors.extend(validate_against_schema(item, item_schema, f"{path}[{idx}]"))

    if isinstance(instance, dict):
        required = schema.get("required", [])
        for req_key in required:
            if req_key not in instance:
                errors.append(f"{path}: Fehlendes Pflichtfeld '{req_key}'")

        props = schema.get("properties", {})
        if schema.get("additionalProperties") is False:
            for key in instance.keys():
                if key not in props:
                    errors.append(f"{path}: Unerlaubtes Zusatzfeld '{key}'")

        for key, val in instance.items():
            if key in props:
                errors.extend(validate_against_schema(val, props[key], f"{path}.{key}"))

    return errors


def derive_festival_day(dt: datetime) -> date:
    if dt.hour < FESTIVAL_DAY_BOUNDARY_HOUR:
        return dt.date() - timedelta(days=1)
    return dt.date()


def parse_local_dt(value: str) -> datetime:
    # Matches YYYY-MM-DDTHH:MM or YYYY-MM-DDTHH:MM:SS
    return datetime.fromisoformat(value)


def validate_package_directory(
    package_dir: Path,
    schema_dir: Path,
    expected_checksums: Optional[Dict[str, str]] = None,
    allow_signed_index_files: bool = False,
) -> ValidationReport:
    """Validates a complete festival data package directory against schemas and Kotlin domain rules."""
    errors: List[str] = []
    warnings: List[str] = []
    checksums: Dict[str, str] = {}

    package_dir = Path(package_dir)
    if not package_dir.exists() or not package_dir.is_dir() or package_dir.is_symlink():
        return ValidationReport(
            is_valid=False,
            errors=[f"Paketverzeichnis existiert nicht, ist kein regulärer Ordner oder ist ein Symlink: {package_dir}"],
        )

    # Load official JSON Schemas
    schema_files = {
        "manifest": schema_dir / "manifest.schema.json",
        "bands": schema_dir / "bands.schema.json",
        "festival_year": schema_dir / "festival_year.schema.json",
        "themes": schema_dir / "themes.schema.json",
        "id_registry": schema_dir / "id_registry.schema.json",
        "changelog": schema_dir / "changelog.schema.json",
    }
    schemas: Dict[str, Dict[str, Any]] = {}
    for key, spath in schema_files.items():
        if not spath.is_file():
            errors.append(f"Fehlende Schema-Datei: {spath}")
        else:
            schemas[key] = json.loads(spath.read_text(encoding="utf-8"))
    if errors:
        return ValidationReport(is_valid=False, errors=errors)

    # Walk directory safely (no symlinks, size limits, path traversal check)
    base_resolved = package_dir.resolve()
    file_map: Dict[str, bytes] = {}
    total_size = 0

    for root, dirs, files in os.walk(package_dir, followlinks=False):
        root_path = Path(root)
        for d in list(dirs):
            dpath = root_path / d
            if dpath.is_symlink():
                errors.append(f"Symbolischer Verzeichnislink im Paket unzulässig: {dpath}")
                dirs.remove(d)
        for fname in files:
            fpath = root_path / fname
            if fpath.is_symlink():
                errors.append(f"Symbolischer Dateilink im Paket unzulässig: {fpath}")
                continue
            resolved = fpath.resolve()
            if not str(resolved).startswith(str(base_resolved)):
                errors.append(f"Datei außerhalb des Paketverzeichnisses: {fpath}")
                continue
            rel = fpath.relative_to(package_dir).as_posix()
            if ".." in rel or rel.startswith("/") or ":" in rel or "\\" in rel:
                errors.append(f"Unzulässiger Paketpfad: {rel}")
                continue
            if len(file_map) + 1 > MAX_PACKAGE_FILE_COUNT:
                errors.append(f"Dateianzahl überschreitet Maximum von {MAX_PACKAGE_FILE_COUNT}")
                break
            raw = fpath.read_bytes()
            if not raw:
                errors.append(f"Datei '{rel}' ist leer.")
                continue
            if len(raw) > MAX_FILE_SIZE_BYTES:
                errors.append(f"Datei '{rel}' überschreitet 10 MB Einzellimit.")
                continue
            total_size += len(raw)
            if total_size > MAX_TOTAL_PACKAGE_SIZE_BYTES:
                errors.append("Gesamtgröße des Pakets überschreitet 50 MB.")
                break
            try:
                text = raw.decode("utf-8")
            except UnicodeDecodeError as exc:
                errors.append(f"Ungültige UTF-8-Kodierung in '{rel}': {exc}")
                continue
            if not text.strip():
                errors.append(f"Datei '{rel}' enthält nur Leerzeichen.")
                continue
            file_map[rel] = raw
            checksums[rel] = compute_sha256(raw)

    if errors:
        return ValidationReport(is_valid=False, errors=errors, warnings=warnings, checksums=checksums)

    # Required top-level files
    for req in ("manifest.json", "bands.json", "themes.json", "id_registry.json", "changelog.json"):
        if req not in file_map:
            errors.append(f"Fehlende Pflichtdatei im Datenpaket: '{req}'")

    if expected_checksums:
        for rel, exp_hash in expected_checksums.items():
            if rel not in file_map:
                errors.append(f"Erwartete Datei '{rel}' aus Checksums fehlt im Paket.")
            elif not HEX64_RE.match(exp_hash):
                errors.append(f"Ungültiges SHA-256-Format für '{rel}': {exp_hash}")
            elif checksums[rel].lower() != exp_hash.lower():
                errors.append(
                    f"SHA-256-Abweichung für '{rel}': erwartet {exp_hash}, berechnet {checksums[rel]}"
                )

    if errors:
        return ValidationReport(is_valid=False, errors=errors, warnings=warnings, checksums=checksums)

    # Parse JSON & validate schemas
    def load_and_schema(rel: str, schema_key: str) -> Optional[Any]:
        try:
            obj = strict_json_loads(file_map[rel].decode("utf-8"))
        except (json.JSONDecodeError, ValueError) as exc:
            errors.append(f"JSON-Syntax-/Strukturfehler in '{rel}': {exc}")
            return None
        s_errs = validate_against_schema(obj, schemas[schema_key], path=rel)
        errors.extend(s_errs)
        return obj

    manifest = load_and_schema("manifest.json", "manifest")
    bands = load_and_schema("bands.json", "bands")
    themes = load_and_schema("themes.json", "themes")
    registry = load_and_schema("id_registry.json", "id_registry")
    changelog = load_and_schema("changelog.json", "changelog")

    if errors or manifest is None or bands is None or themes is None or registry is None or changelog is None:
        return ValidationReport(is_valid=False, errors=errors, warnings=warnings, checksums=checksums)

    # Manifest checks
    years_entries = manifest["years"]
    seen_years: Set[int] = set()
    seen_fest_ids: Set[str] = set()
    allowed_files = {"manifest.json", "bands.json", "themes.json", "id_registry.json", "changelog.json"}
    if allow_signed_index_files:
        allowed_files.update(SIGNED_INDEX_OPTIONAL_FILES)
    for yr in years_entries:
        if yr["year"] in seen_years:
            errors.append(f"Doppeltes Jahr im Manifest: {yr['year']}")
        seen_years.add(yr["year"])
        if yr["festivalId"] in seen_fest_ids:
            errors.append(f"Doppelte festivalId im Manifest: {yr['festivalId']}")
        seen_fest_ids.add(yr["festivalId"])
        allowed_files.add(yr["dataUrl"])

    if manifest["latestYear"] not in seen_years:
        errors.append(f"latestYear {manifest['latestYear']} nicht in manifest.years enthalten.")

    extra_files = sorted(set(file_map.keys()) - allowed_files)
    if extra_files:
        errors.append(f"Nicht im Manifest deklarierte Dateien im Paket: {', '.join(extra_files)}")

    # Bands & Registry checks
    band_by_id: Dict[str, Dict[str, Any]] = {}
    for b in bands:
        bid = b["bandId"]
        if bid in band_by_id:
            errors.append(f"Doppelte bandId in bands.json: '{bid}'")
        if not ID_SAFE_RE.match(bid):
            errors.append(f"Ungültige bandId-Zeichen in bands.json: '{bid}'")
        band_by_id[bid] = b
        # Media URL safety check
        if b.get("logoUrl") and not is_secure_https_url(b["logoUrl"]):
            errors.append(f"Unsichere logoUrl für Band '{bid}': {b['logoUrl']}")
        for img in b.get("images") or []:
            if not is_secure_https_url(img.get("url")):
                errors.append(f"Unsichere Bild-URL für Band '{bid}': {img.get('url')}")
            if img.get("isApproved") is True:
                errors.append(f"Unzulässiges Freigabefeld 'isApproved' in bands.json für Band '{bid}'.")
        for src in b.get("sources") or []:
            if src.get("url") and not is_secure_https_url(src["url"]):
                errors.append(f"Unsichere Quell-URL für Band '{bid}': {src['url']}")

    reg_bands: Dict[str, Dict[str, Any]] = {}
    for rb in registry["bands"]:
        bid = rb["bandId"]
        if bid in reg_bands:
            errors.append(f"Doppelte bandId in id_registry.json: '{bid}'")
        if not ID_SAFE_RE.match(bid):
            errors.append(f"Ungültige bandId in id_registry.json: '{bid}'")
        reg_bands[bid] = rb

    reg_events: Dict[str, Dict[str, Any]] = {}
    for re_evt in registry["events"]:
        eid = re_evt["eventId"]
        if eid in reg_events:
            errors.append(f"Doppelte eventId in id_registry.json: '{eid}'")
        if not ID_SAFE_RE.match(eid):
            errors.append(f"Ungültige eventId in id_registry.json: '{eid}'")
        if re_evt["bandId"] not in reg_bands:
            errors.append(f"Registry-Event '{eid}' verweist auf unbekannte Band '{re_evt['bandId']}'.")
        reg_events[eid] = re_evt

    for bid, b in band_by_id.items():
        if bid not in reg_bands:
            errors.append(f"Band '{bid}' in bands.json fehlt in id_registry.json.")
        else:
            rb = reg_bands[bid]
            for ext_key in ("musicBrainzId", "spotifyId", "wikidataId"):
                if b.get(ext_key) and rb.get(ext_key) and b[ext_key] != rb[ext_key]:
                    errors.append(f"Band '{bid}': Abweichende {ext_key} zwischen bands.json und id_registry.json.")

            # Vertrauenskette für dynamisch verifizierte Spotify-Links (Phase 09C)
            sp_url = (b.get("spotifyUrl") or "").strip() or None
            sp_id = (b.get("spotifyId") or "").strip() or None
            if sp_url and not is_secure_https_url(sp_url):
                errors.append(f"Unsichere spotifyUrl für Band '{bid}': '{sp_url}'.")
            if sp_id and sp_url and sp_url.startswith("https://open.spotify.com/artist/"):
                expected_sp_url = f"https://open.spotify.com/artist/{sp_id}"
                if sp_url != expected_sp_url:
                    errors.append(f"Band '{bid}': spotifyUrl '{sp_url}' widerspricht spotifyId '{sp_id}'.")

            sp_ver = b.get("spotifyVerification")
            if sp_ver is not None:
                if not isinstance(sp_ver, dict):
                    errors.append(f"Band '{bid}': spotifyVerification muss ein Objekt sein.")
                elif not sp_id or not sp_url:
                    errors.append(f"Band '{bid}': spotifyVerification ohne vollständige spotifyId und spotifyUrl.")
                else:
                    expected_sp_url = f"https://open.spotify.com/artist/{sp_id}"
                    if sp_ver.get("status") != "VERIFIED":
                        errors.append(f"Band '{bid}': spotifyVerification.status muss 'VERIFIED' sein.")
                    if sp_ver.get("verifiedBandId") != bid:
                        errors.append(f"Band '{bid}': spotifyVerification.verifiedBandId weicht von bandId ab.")
                    if sp_ver.get("verifiedSpotifyId") != sp_id or not SPOTIFY_ARTIST_ID_RE.match(sp_id):
                        errors.append(f"Band '{bid}': spotifyVerification.verifiedSpotifyId ungültig oder abweichend.")
                    if sp_url != expected_sp_url:
                        errors.append(f"Band '{bid}': Verifizierte spotifyUrl muss '{expected_sp_url}' entsprechen.")
                    if rb.get("spotifyId") != sp_id:
                        errors.append(
                            f"Band '{bid}': Verifizierte Spotify-ID '{sp_id}' muss identisch in id_registry.json stehen."
                        )
                    approval_sha = str(sp_ver.get("approvalSha256") or "")
                    if not HEX64_RE.match(approval_sha):
                        errors.append(f"Band '{bid}': Ungültige approvalSha256 in spotifyVerification.")
                    verified_at = str(sp_ver.get("verifiedAt") or "")
                    if not ISO_UTC_RE.match(verified_at):
                        errors.append(f"Band '{bid}': Ungültiger Zeitstempel verifiedAt in spotifyVerification.")
                    src_url = sp_ver.get("sourceUrl")
                    if src_url and not is_secure_https_url(src_url):
                        errors.append(f"Band '{bid}': Unsichere sourceUrl in spotifyVerification: '{src_url}'.")

    # Theme checks
    theme_by_id: Dict[str, Dict[str, Any]] = {}
    for t in themes:
        tid = t["themeId"]
        if tid in theme_by_id:
            errors.append(f"Doppelte themeId in themes.json: '{tid}'")
        theme_by_id[tid] = t
        if t.get("festivalYearRef") is not None and t["festivalYearRef"] not in seen_years:
            errors.append(f"Theme '{tid}' verweist auf Jahr {t['festivalYearRef']}, das nicht im Manifest steht.")

    # Validate each festival year file
    all_events_by_id: Dict[str, Dict[str, Any]] = {}
    manifest_by_fest_id: Dict[str, Dict[str, Any]] = {y["festivalId"]: y for y in years_entries}

    for yr_entry in years_entries:
        data_url = yr_entry["dataUrl"]
        if data_url not in file_map:
            errors.append(f"Referenzierte Jahresdatei fehlt: '{data_url}'")
            continue
        actual_sha = checksums[data_url]
        if actual_sha.lower() != yr_entry["checksumSha256"].lower():
            errors.append(
                f"SHA-256-Abweichung in manifest.json für '{data_url}': "
                f"Manifest={yr_entry['checksumSha256']}, berechnet={actual_sha}"
            )

        ydata = load_and_schema(data_url, "festival_year")
        if ydata is None:
            continue

        year_num = ydata["year"]
        fest_id = ydata["festivalId"]
        expected_fest_id = f"rhz-{year_num}"
        if fest_id != expected_fest_id:
            errors.append(f"{data_url}: festivalId '{fest_id}' != '{expected_fest_id}'")
        if fest_id != yr_entry["festivalId"] or year_num != yr_entry["year"]:
            errors.append(f"{data_url}: Jahr/festivalId weicht von manifest.json ab.")
        if ydata["dataVersion"] != yr_entry["dataVersion"]:
            errors.append(
                f"{data_url}: dataVersion {ydata['dataVersion']} != manifest dataVersion {yr_entry['dataVersion']}"
            )

        if ydata.get("themePresetId") and ydata["themePresetId"] not in theme_by_id:
            errors.append(f"{data_url}: themePresetId '{ydata['themePresetId']}' fehlt in themes.json.")

        # Dates & boundaries
        s_date = date.fromisoformat(ydata["startDate"]) if ydata.get("startDate") else None
        e_date = date.fromisoformat(ydata["endDate"]) if ydata.get("endDate") else None
        if s_date and s_date.year != year_num:
            errors.append(f"{data_url}: startDate {s_date} passt nicht zu Jahr {year_num}")
        if e_date and e_date.year != year_num:
            errors.append(f"{data_url}: endDate {e_date} passt nicht zu Jahr {year_num}")
        if s_date and e_date and e_date < s_date:
            errors.append(f"{data_url}: endDate liegt vor startDate.")

        fest_start = datetime(s_date.year, s_date.month, s_date.day, FESTIVAL_DAY_BOUNDARY_HOUR, 0) if s_date else None
        fest_end = (
            datetime(e_date.year, e_date.month, e_date.day, FESTIVAL_DAY_BOUNDARY_HOUR, 0) + timedelta(days=1)
            if e_date
            else None
        )

        # Duplicate check in bandIds & eventIds
        if len(ydata["bandIds"]) != len(set(ydata["bandIds"])):
            errors.append(f"{data_url}: Doppelte Einträge in bandIds.")
        if len(ydata["eventIds"]) != len(set(ydata["eventIds"])):
            errors.append(f"{data_url}: Doppelte Einträge in eventIds.")

        year_band_set = set(ydata["bandIds"])
        year_event_set = set(ydata["eventIds"])
        for bid in year_band_set:
            if bid not in band_by_id:
                errors.append(f"{data_url}: bandId '{bid}' fehlt in bands.json.")
            if bid not in reg_bands:
                errors.append(f"{data_url}: bandId '{bid}' fehlt in id_registry.json.")

        events = ydata["events"]
        local_events_by_id: Dict[str, Dict[str, Any]] = {}
        for evt in events:
            eid = evt["eventId"]
            if eid in local_events_by_id:
                errors.append(f"{data_url}: Doppelte eventId '{eid}'.")
            local_events_by_id[eid] = evt
            all_events_by_id[eid] = evt

        for eid in year_event_set:
            if eid not in local_events_by_id:
                errors.append(f"{data_url}: eventIds enthält fehlendes Event '{eid}'.")

        replacement_graph: Dict[str, str] = {}
        for evt in events:
            eid = evt["eventId"]
            bid = evt["bandId"]
            if eid not in year_event_set:
                errors.append(f"{data_url}: Event '{eid}' fehlt in yearData.eventIds.")
            if bid not in year_band_set:
                errors.append(f"{data_url}: Event '{eid}' referenziert Band '{bid}' außerhalb yearData.bandIds.")
            if evt["festivalId"] != fest_id:
                errors.append(f"{data_url}: Event '{eid}' hat falsche festivalId '{evt['festivalId']}'.")

            if eid not in reg_events:
                errors.append(f"{data_url}: Event '{eid}' fehlt in id_registry.json.")
            else:
                re_evt = reg_events[eid]
                if re_evt["bandId"] != bid or re_evt["type"] != evt["type"] or re_evt["festivalId"] != fest_id:
                    errors.append(f"{data_url}: Event '{eid}' weicht von id_registry.json ab.")

            st_str = evt.get("startTime")
            et_str = evt.get("endTime")
            st_dt = parse_local_dt(st_str) if st_str else None
            et_dt = parse_local_dt(et_str) if et_str else None

            if st_dt and et_dt and et_dt <= st_dt:
                errors.append(f"{data_url}: Event '{eid}' endTime ({et_str}) <= startTime ({st_str}).")
            if st_dt and fest_start and st_dt < fest_start:
                errors.append(f"{data_url}: Event '{eid}' startTime vor Festivalstart.")
            if st_dt and fest_end and st_dt >= fest_end:
                errors.append(f"{data_url}: Event '{eid}' startTime >= Festivalende.")
            if et_dt and fest_end and et_dt > fest_end:
                errors.append(f"{data_url}: Event '{eid}' endTime > Festivalende.")

            if evt.get("dayDate"):
                dd = date.fromisoformat(evt["dayDate"])
                if dd.year != year_num:
                    errors.append(f"{data_url}: Event '{eid}' dayDate {dd} != Jahr {year_num}.")
                if s_date and dd < s_date:
                    errors.append(f"{data_url}: Event '{eid}' dayDate vor startDate.")
                if e_date and dd > e_date:
                    errors.append(f"{data_url}: Event '{eid}' dayDate nach endDate.")
                if st_dt:
                    expected_dd = derive_festival_day(st_dt)
                    if dd != expected_dd:
                        errors.append(
                            f"{data_url}: Event '{eid}' dayDate ({dd}) widerspricht startTime ({st_str}), "
                            f"erwartet {expected_dd} (06:00-Tagesgrenze)."
                        )

            if ydata["programStatus"] == "FULL_RUNNING_ORDER" and evt["status"] != "CANCELLED":
                if not st_dt or not et_dt or not (evt.get("stage") or "").strip():
                    errors.append(
                        f"{data_url}: Event '{eid}' unvollständig trotz programStatus=FULL_RUNNING_ORDER."
                    )

            repl_id = evt.get("replacedEventId")
            if repl_id is not None:
                if evt["status"] != "CANCELLED":
                    errors.append(
                        f"{data_url}: Event '{eid}' hat replacedEventId ohne status=CANCELLED."
                    )
                if repl_id == eid:
                    errors.append(f"{data_url}: Event '{eid}' Selbstreferenz in replacedEventId.")
                elif repl_id not in local_events_by_id:
                    errors.append(f"{data_url}: Event '{eid}' verweist auf unbekanntes Ersatz-Event '{repl_id}'.")
                else:
                    replacement_graph[eid] = repl_id

            for src in evt.get("sources") or []:
                if src.get("url") and not is_secure_https_url(src["url"]):
                    errors.append(f"{data_url}: Event '{eid}' enthält unsichere Quell-URL '{src['url']}'.")

        # Cycle check
        for node, nxt in replacement_graph.items():
            visited = {node}
            curr: Optional[str] = nxt
            while curr is not None:
                if curr in visited:
                    errors.append(f"{data_url}: Zyklische replacedEventId-Kette bei '{node}'.")
                    break
                visited.add(curr)
                curr = replacement_graph.get(curr)

    # Changelog checks
    seen_change_ids: Set[str] = set()
    for ch in changelog:
        cid = ch["changeId"]
        if cid in seen_change_ids:
            errors.append(f"Doppelte changeId in changelog.json: '{cid}'")
        seen_change_ids.add(cid)
        m_yr = manifest_by_fest_id.get(ch["festivalId"])
        if not m_yr:
            errors.append(f"Changelog '{cid}' verweist auf unbekanntes Festival '{ch['festivalId']}'.")
        elif ch["dataVersion"] > m_yr["dataVersion"]:
            errors.append(
                f"Changelog '{cid}' hat dataVersion {ch['dataVersion']} > Manifest {m_yr['dataVersion']}."
            )
        if ch.get("bandId") and ch["bandId"] not in band_by_id and ch["bandId"] not in reg_bands:
            errors.append(f"Changelog '{cid}' verweist auf unbekannte Band '{ch['bandId']}'.")
        if ch.get("eventId"):
            if ch["eventId"] not in all_events_by_id and ch["eventId"] not in reg_events:
                errors.append(f"Changelog '{cid}' verweist auf unbekanntes Event '{ch['eventId']}'.")
        if ch.get("source") and ch["source"].get("url") and not is_secure_https_url(ch["source"]["url"]):
            errors.append(f"Changelog '{cid}' enthält unsichere Quell-URL '{ch['source']['url']}'.")

    return ValidationReport(
        is_valid=len(errors) == 0,
        errors=errors,
        warnings=warnings,
        checksums=checksums,
    )


def validate_candidate_against_baseline(
    baseline_dir: Path,
    candidate_dir: Path,
    target_year: int,
    expect_data_change: bool,
) -> ValidationReport:
    """
    Enforces Phase-07 safety invariants between baseline and candidate packages:
    1. Identity stability: no existing bandId or eventId removed or altered in immutable identity fields.
    2. Archive protection: all archived / non-target historical festival files are byte-for-byte identical.
    3. Version monotonicity: target year's dataVersion increases by +1 iff changed, otherwise stays equal.
    4. Band profile protection: existing curated metadata fields (description, trivia, country, genre, spotifyId, etc.) are never cleared.
    """
    errors: List[str] = []
    warnings: List[str] = []

    b_manifest = json.loads((baseline_dir / "manifest.json").read_text(encoding="utf-8"))
    c_manifest = json.loads((candidate_dir / "manifest.json").read_text(encoding="utf-8"))

    if c_manifest["latestYear"] < b_manifest["latestYear"]:
        errors.append(
            f"Versionsmonotonie verletzt: latestYear fiel von {b_manifest['latestYear']} auf {c_manifest['latestYear']}."
        )

    b_years = {y["year"]: y for y in b_manifest["years"]}
    c_years = {y["year"]: y for y in c_manifest["years"]}

    # Archive & historical year protection
    for yr, b_entry in b_years.items():
        if yr not in c_years:
            errors.append(f"Historisches Festivaljahr {yr} wurde aus manifest.json entfernt!")
            continue
        c_entry = c_years[yr]
        b_file = baseline_dir / b_entry["dataUrl"]
        c_file = candidate_dir / c_entry["dataUrl"]
        b_ydata = json.loads(b_file.read_text(encoding="utf-8"))

        is_protected_archive = (b_ydata.get("programStatus") == "ARCHIVED") or (yr < target_year)
        if is_protected_archive:
            if b_file.read_bytes() != c_file.read_bytes():
                errors.append(
                    f"Archivschutz verletzt: Historische Datei '{b_entry['dataUrl']}' (Jahr {yr}) wurde verändert!"
                )
            if c_entry["dataVersion"] != b_entry["dataVersion"]:
                errors.append(
                    f"Archivschutz verletzt: dataVersion für Archivjahr {yr} wurde verändert."
                )
        elif yr == target_year:
            if expect_data_change:
                if c_entry["dataVersion"] != b_entry["dataVersion"] + 1:
                    errors.append(
                        f"Versionsmonotonie verletzt für Jahr {yr}: erwartet dataVersion "
                        f"{b_entry['dataVersion'] + 1}, erhalten {c_entry['dataVersion']}."
                    )
            else:
                if c_entry["dataVersion"] != b_entry["dataVersion"]:
                    errors.append(
                        f"dataVersion für Jahr {yr} darf ohne inhaltliche Änderungen nicht erhöht werden."
                    )

    # Strict ID stability in id_registry.json
    b_reg = json.loads((baseline_dir / "id_registry.json").read_text(encoding="utf-8"))
    c_reg = json.loads((candidate_dir / "id_registry.json").read_text(encoding="utf-8"))

    c_reg_bands = {b["bandId"]: b for b in c_reg["bands"]}
    for bb in b_reg["bands"]:
        bid = bb["bandId"]
        if bid not in c_reg_bands:
            errors.append(f"Identitätsstabilität verletzt: Bestehende bandId '{bid}' fehlt im Kandidaten-Register.")

    c_reg_events = {e["eventId"]: e for e in c_reg["events"]}
    for be in b_reg["events"]:
        eid = be["eventId"]
        if eid not in c_reg_events:
            errors.append(f"Identitätsstabilität verletzt: Bestehende eventId '{eid}' fehlt im Kandidaten-Register.")
        else:
            ce = c_reg_events[eid]
            for immut in ("festivalId", "bandId", "type", "slotIndex"):
                if ce[immut] != be[immut]:
                    errors.append(
                        f"Identitätsstabilität verletzt: Event '{eid}' änderte unveränderliches Feld '{immut}' "
                        f"({be[immut]} -> {ce[immut]})."
                    )

    # Curated band profile preservation
    b_bands = {b["bandId"]: b for b in json.loads((baseline_dir / "bands.json").read_text(encoding="utf-8"))}
    c_bands = {b["bandId"]: b for b in json.loads((candidate_dir / "bands.json").read_text(encoding="utf-8"))}
    protected_fields = (
        "name",
        "country",
        "countryCode",
        "foundedYear",
        "genre",
        "subgenres",
        "description",
        "trivia",
        "spotifyUrl",
        "spotifyId",
        "spotifyVerification",
        "musicBrainzId",
        "wikidataId",
    )
    for bid, bb in b_bands.items():
        if bid not in c_bands:
            errors.append(f"Band '{bid}' aus Baseline fehlt in Kandidaten bands.json.")
            continue
        cb = c_bands[bid]
        for fld in protected_fields:
            if bb.get(fld) is not None and bb.get(fld) != [] and cb.get(fld) != bb.get(fld):
                errors.append(
                    f"Bandprofil-Schutz verletzt: Band '{bid}' Feld '{fld}' wurde überschrieben."
                )

    return ValidationReport(is_valid=len(errors) == 0, errors=errors, warnings=warnings)

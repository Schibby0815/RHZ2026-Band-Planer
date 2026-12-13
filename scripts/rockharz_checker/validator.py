"""Schema, domain, security, and candidate-vs-baseline validator mirroring Kotlin validators."""

from __future__ import annotations

import hashlib
import json
import os
import re
import urllib.parse
from dataclasses import dataclass, field
from datetime import date, datetime, timedelta, timezone
from pathlib import Path
from typing import Any, Dict, List, Optional, Set, Tuple

from .config import (
    FESTIVAL_DAY_BOUNDARY_HOUR,
    MAX_CORE_PACKAGE_FILE_COUNT,
    MAX_FILE_SIZE_BYTES,
    MAX_MEDIA_FILES_PER_PACKAGE,
    MAX_PACKAGE_FILE_COUNT,
    MAX_TOTAL_PACKAGE_SIZE_BYTES,
)

HEX64_RE = re.compile(r"^[a-fA-F0-9]{64}$")
ID_SAFE_RE = re.compile(r"^[a-zA-Z0-9_\-]+$")
SPOTIFY_ARTIST_ID_RE = re.compile(r"^[A-Za-z0-9]{22}$")
ISO_UTC_RE = re.compile(r"^\d{4}-\d{2}-\d{2}T\d{2}:\d{2}:\d{2}(?:\.\d+)?(?:Z|[+-]\d{2}:\d{2})$")
STRICT_UTC_Z_RE = re.compile(r"^\d{4}-\d{2}-\d{2}T\d{2}:\d{2}:\d{2}(?:\.\d+)?Z$")
BINARY_MEDIA_PATH_RE = re.compile(r"^band_images/[a-zA-Z0-9._-]+\.(jpg|jpeg|png|webp)$")
MAX_MEDIA_FILE_BYTES = 2 * 1024 * 1024
MEDIA_APPROVAL_DOMAIN = "RHZ-MEDIA-APPROVAL-V1"
SIGNED_INDEX_OPTIONAL_FILES = frozenset({"package_index.json", "package_index.json.sig"})


def parse_iso_utc_timestamp(ts: Optional[str]) -> Optional[datetime]:
    """Parst einen strikten ISO-8601-UTC-Zeitstempel (`...Z`) in ein timezone-aware UTC-datetime."""
    if not ts or not isinstance(ts, str):
        return None
    raw = ts.strip()
    if not STRICT_UTC_Z_RE.match(raw):
        return None
    try:
        return datetime.fromisoformat(raw.replace("Z", "+00:00")).astimezone(timezone.utc)
    except ValueError:
        return None


def is_plausible_real_utc_timestamp(
    ts: Optional[str],
    reference_now: Optional[datetime] = None,
    max_future_skew_seconds: int = 300,
) -> Tuple[bool, Optional[str]]:
    """Prüft, ob ein Prüfzeitstempel striktes UTC-Format (`Z`) hat und nicht in der Zukunft liegt."""
    parsed = parse_iso_utc_timestamp(ts)
    if parsed is None:
        return False, f"Ungültiger UTC-Zeitstempel (erwartet YYYY-MM-DDTHH:MM:SSZ): '{ts}'"
    now_utc = (reference_now or datetime.now(timezone.utc)).astimezone(timezone.utc)
    if parsed > now_utc + timedelta(seconds=max_future_skew_seconds):
        return (
            False,
            f"Prüfzeitstempel '{ts}' liegt in der Zukunft gegenüber aktuellem UTC-Zeitpunkt "
            f"'{now_utc.replace(microsecond=0).isoformat().replace('+00:00', 'Z')}' "
            "(mögliche Verwechslung von Lokalzeit und UTC).",
        )
    return True, None

GENERIC_FORBIDDEN_LICENSE_NAMES = frozenset({
    "attribution",
    "attribution only",
    "unknown",
    "unbekannt",
    "copyright",
    "copyrighted",
    "all rights reserved",
    "fair use",
    "promotional",
    "promo",
    "press",
})

APPROVED_MEDIA_SPDX_LICENSES = frozenset({
    "CC-BY-2.0",
    "CC-BY-2.5",
    "CC-BY-3.0",
    "CC-BY-3.0-DE",
    "CC-BY-4.0",
    "CC-BY-SA-2.0",
    "CC-BY-SA-2.5",
    "CC-BY-SA-3.0",
    "CC-BY-SA-3.0-DE",
    "CC-BY-SA-4.0",
    "CC0-1.0",
    "FAL-1.3",
})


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


def is_safe_image_url(url: Optional[str]) -> bool:
    if not is_secure_https_url(url):
        return False
    parsed = urllib.parse.urlsplit(url or "")
    host = (parsed.hostname or "").lower().rstrip(".")
    if not host or host == "localhost" or host.endswith((".localhost", ".local", ".internal", ".home.arpa")):
        return False
    try:
        import ipaddress
        ip = ipaddress.ip_address(host)
        if ip.is_private or ip.is_loopback or ip.is_link_local or ip.is_multicast or ip.is_reserved or ip.is_unspecified:
            return False
    except ValueError:
        pass
    return True


def is_allowed_binary_media_path(rel_path: Optional[str]) -> bool:
    if not rel_path:
        return False
    if ".." in rel_path or rel_path.startswith("/") or "\\" in rel_path or ":" in rel_path:
        return False
    return bool(BINARY_MEDIA_PATH_RE.match(rel_path))


def detect_image_mime_from_magic_bytes(data: bytes) -> Optional[str]:
    if len(data) < 12:
        return None
    if data[:3] == b"\xff\xd8\xff":
        return "image/jpeg"
    if data[:8] == b"\x89PNG\r\n\x1a\n":
        return "image/png"
    if data[:4] == b"RIFF" and data[8:12] == b"WEBP":
        return "image/webp"
    return None


def is_valid_image_magic_bytes(data: bytes, expected_path_or_mime: Optional[str] = None) -> bool:
    detected = detect_image_mime_from_magic_bytes(data)
    if not detected:
        return False
    if not expected_path_or_mime:
        return True
    lower = expected_path_or_mime.lower()
    if lower == "image/jpeg" or lower.endswith((".jpg", ".jpeg")):
        return detected == "image/jpeg"
    if lower == "image/png" or lower.endswith(".png"):
        return detected == "image/png"
    if lower == "image/webp" or lower.endswith(".webp"):
        return detected == "image/webp"
    return False


def is_license_complete_for_approval(
    license_obj: Optional[Dict[str, Any]],
    author: Optional[str],
    source_url: Optional[str],
) -> bool:
    if not isinstance(license_obj, dict):
        return False
    lic_name = str(license_obj.get("licenseName") or "").strip()
    if not lic_name or lic_name.lower() in GENERIC_FORBIDDEN_LICENSE_NAMES:
        return False
    if not (author or "").strip():
        return False
    if not is_safe_image_url(source_url):
        return False
    spdx = str(license_obj.get("spdxId") or "").strip().upper()
    if spdx not in APPROVED_MEDIA_SPDX_LICENSES:
        return False
    if not is_safe_image_url(license_obj.get("url")):
        return False
    if not str(license_obj.get("attributionText") or "").strip():
        return False
    return True


def compute_media_approval_sha256(band_id: str, image_obj: Dict[str, Any]) -> str:
    """Computes the canonical RHZ-MEDIA-APPROVAL-V1 hash identical to Kotlin MediaVerification.computeApprovalSha256."""
    lic = image_obj.get("license") or {}
    fields = [
        MEDIA_APPROVAL_DOMAIN,
        str(band_id or "").strip(),
        str(image_obj.get("imageId") or "").strip(),
        str(image_obj.get("imageType") or "PHOTO").strip(),
        str(image_obj.get("url") or "").strip(),
        str(image_obj.get("localAssetPath") or "").strip(),
        str(image_obj.get("checksum") or "").strip().lower(),
        str(image_obj.get("author") or "").strip(),
        str(image_obj.get("sourceUrl") or "").strip(),
        str(lic.get("licenseName") or "").strip(),
        str(lic.get("spdxId") or "").strip(),
        str(lic.get("url") or "").strip(),
        str(lic.get("attributionText") or "").strip(),
        str(lic.get("modificationNotice") or "").strip(),
    ]
    canonical = "\n".join(f"{len(f)}:{f}" for f in fields)
    return hashlib.sha256(canonical.encode("utf-8")).hexdigest()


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
    core_file_count = 0
    media_file_count = 0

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
            is_media = is_allowed_binary_media_path(rel)
            if is_media:
                media_file_count += 1
                if media_file_count > MAX_MEDIA_FILES_PER_PACKAGE:
                    errors.append(f"Medien-Dateianzahl überschreitet Maximum von {MAX_MEDIA_FILES_PER_PACKAGE}")
                    break
            else:
                core_file_count += 1
                if core_file_count > MAX_CORE_PACKAGE_FILE_COUNT:
                    errors.append(f"Kern-Dateianzahl überschreitet Maximum von {MAX_CORE_PACKAGE_FILE_COUNT}")
                    break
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
                max_mb = MAX_TOTAL_PACKAGE_SIZE_BYTES // (1024 * 1024)
                errors.append(f"Gesamtgröße des Pakets überschreitet {max_mb} MB.")
                break
            if is_media:
                if len(raw) > MAX_MEDIA_FILE_BYTES:
                    errors.append(f"Bilddatei '{rel}' überschreitet das 2-MB-Medienlimit ({len(raw)} Bytes).")
                    continue
                if not is_valid_image_magic_bytes(raw, rel):
                    errors.append(f"Bilddatei '{rel}' besitzt ungültige Bild-Header (Magic Bytes).")
                    continue
            else:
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

    for b in bands:
        for img in b.get("images") or []:
            lp = img.get("localAssetPath")
            if lp and is_allowed_binary_media_path(lp):
                allowed_files.add(lp)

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
        # Media URL, license, and content-bound approval verification (Phase 09D)
        if b.get("logoUrl") and not is_secure_https_url(b["logoUrl"]):
            errors.append(f"Unsichere logoUrl für Band '{bid}': {b['logoUrl']}")
        seen_image_ids: Set[str] = set()
        for img in b.get("images") or []:
            iid = str(img.get("imageId") or "")
            if iid in seen_image_ids:
                errors.append(f"Band '{bid}': Doppelte imageId '{iid}'.")
            seen_image_ids.add(iid)
            if not is_safe_image_url(img.get("url")):
                errors.append(f"Unsichere Bild-URL für Band '{bid}': {img.get('url')}")
            if img.get("sourceUrl") and not is_safe_image_url(img.get("sourceUrl")):
                errors.append(f"Unsichere Bild-Quell-URL für Band '{bid}': {img.get('sourceUrl')}")
            if img.get("isApproved") is True:
                errors.append(f"Unzulässiges Freigabefeld 'isApproved' in bands.json für Band '{bid}'.")
            lp = img.get("localAssetPath")
            if lp is not None and not is_allowed_binary_media_path(lp):
                errors.append(f"Band '{bid}', Bild '{iid}': Unzulässiger localAssetPath '{lp}'.")
            mver = img.get("mediaVerification")
            if mver is None:
                warnings.append(
                    f"Band '{bid}', Bild '{iid}': Keine mediaVerification vorhanden (wird als unapproved isoliert)."
                )
            elif not isinstance(mver, dict):
                errors.append(f"Band '{bid}', Bild '{iid}': mediaVerification muss ein Objekt sein.")
            else:
                mstatus = mver.get("status")
                if mstatus == "REVOKED":
                    if mver.get("verifiedBandId") != bid or mver.get("verifiedImageId") != iid:
                        errors.append(f"Band '{bid}', Bild '{iid}': Ungültige Bindung im Widerrufsnachweis.")
                    if not HEX64_RE.match(str(mver.get("verifiedSha256") or "")):
                        errors.append(f"Band '{bid}', Bild '{iid}': Ungültige verifiedSha256 im Widerrufsnachweis.")
                    if not HEX64_RE.match(str(mver.get("approvalSha256") or "")):
                        errors.append(f"Band '{bid}', Bild '{iid}': Ungültige approvalSha256 im Widerrufsnachweis.")
                    if not ISO_UTC_RE.match(str(mver.get("verifiedAt") or "")):
                        errors.append(f"Band '{bid}', Bild '{iid}': Ungültiges verifiedAt im Widerrufsnachweis.")
                    rev_at = mver.get("revokedAt")
                    if rev_at and not ISO_UTC_RE.match(str(rev_at)):
                        errors.append(f"Band '{bid}', Bild '{iid}': Ungültiges revokedAt im Widerrufsnachweis.")
                    warnings.append(f"Band '{bid}', Bild '{iid}': Widerrufenes Bild erkannt und gesperrt.")
                elif mstatus == "VERIFIED":
                    if not is_license_complete_for_approval(img.get("license"), img.get("author"), img.get("sourceUrl")):
                        errors.append(
                            f"Band '{bid}', Bild '{iid}': Unvollständige oder generische Lizenz-/Urheberangaben "
                            "(z. B. bloßes 'Attribution' unzulässig)."
                        )
                    img_sha = str(img.get("checksum") or "").strip().lower()
                    if not HEX64_RE.match(img_sha):
                        errors.append(f"Band '{bid}', Bild '{iid}': Fehlende oder ungültige SHA-256 checksum.")
                    if mver.get("verifiedBandId") != bid:
                        errors.append(f"Band '{bid}', Bild '{iid}': mediaVerification.verifiedBandId weicht ab.")
                    if mver.get("verifiedImageId") != iid:
                        errors.append(f"Band '{bid}', Bild '{iid}': mediaVerification.verifiedImageId weicht ab.")
                    if str(mver.get("verifiedSha256") or "").lower() != img_sha:
                        errors.append(f"Band '{bid}', Bild '{iid}': mediaVerification.verifiedSha256 weicht von checksum ab.")
                    if not ISO_UTC_RE.match(str(mver.get("verifiedAt") or "")):
                        errors.append(f"Band '{bid}', Bild '{iid}': Ungültiges verifiedAt in mediaVerification.")
                    if mver.get("sourceUrl") and not is_safe_image_url(mver.get("sourceUrl")):
                        errors.append(f"Band '{bid}', Bild '{iid}': Unsichere sourceUrl in mediaVerification.")
                    expected_approval = compute_media_approval_sha256(bid, img)
                    if str(mver.get("approvalSha256") or "").lower() != expected_approval.lower():
                        errors.append(
                            f"Band '{bid}', Bild '{iid}': Ungültige/manipulierte approvalSha256 in mediaVerification."
                        )
                    if lp:
                        raw_media = file_map.get(lp)
                        if raw_media is None:
                            errors.append(f"Band '{bid}', Bild '{iid}': Referenzierte Paket-Bilddatei '{lp}' fehlt.")
                        else:
                            if len(raw_media) > MAX_MEDIA_FILE_BYTES:
                                errors.append(f"Band '{bid}', Bild '{iid}': Paket-Bilddatei '{lp}' > 2 MB.")
                            if not is_valid_image_magic_bytes(raw_media, lp):
                                errors.append(f"Band '{bid}', Bild '{iid}': Ungültige Magic Bytes in '{lp}'.")
                            if img.get("mimeType") and not is_valid_image_magic_bytes(raw_media, img["mimeType"]):
                                errors.append(f"Band '{bid}', Bild '{iid}': MIME-Typ passt nicht zu '{lp}'.")
                            if checksums.get(lp, "").lower() != img_sha:
                                errors.append(f"Band '{bid}', Bild '{iid}': SHA-256 von '{lp}' weicht von checksum ab.")
                            if img.get("fileSizeBytes") is not None and len(raw_media) != int(img["fileSizeBytes"]):
                                errors.append(f"Band '{bid}', Bild '{iid}': fileSizeBytes weicht von Dateigröße von '{lp}' ab.")
                else:
                    errors.append(f"Band '{bid}', Bild '{iid}': Ungültiger mediaVerification.status '{mstatus}'.")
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

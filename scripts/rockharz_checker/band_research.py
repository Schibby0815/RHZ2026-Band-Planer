"""Permanent automatic band research, reviewable proposals, content-bound approval, and candidate enrichment (Phase 09C).

Pure Python 3.12 standard library only (zero third-party dependencies, zero paid AI APIs).
Never modifies bundled app assets, never overwrites curated Phase 09B profiles, and never publishes automatically.
"""

from __future__ import annotations

import copy
import hashlib
import html
import ipaddress
import json
import os
import re
import shutil
import ssl
import tempfile
import time
import urllib.error
import urllib.parse
import urllib.request
from dataclasses import dataclass, field
from datetime import datetime, timedelta, timezone
from pathlib import Path
from typing import Any, Callable, Dict, Iterable, List, Optional, Protocol, Sequence, Set, Tuple

from .config import MAX_HTTP_RESPONSE_BYTES
from .identity import (
    generate_band_id,
    normalize_band_display_name,
    normalize_compact_key,
    normalize_lookup_key,
)
from .validator import (
    HEX64_RE,
    ISO_UTC_RE,
    SPOTIFY_ARTIST_ID_RE,
    ValidationReport,
    compute_media_approval_sha256,
    is_allowed_binary_media_path,
    is_license_complete_for_approval,
    is_plausible_real_utc_timestamp,
    is_safe_image_url,
    is_secure_https_url,
    validate_package_directory,
)

RESEARCH_SCHEMA_VERSION = 1
_REPO_ROOT = Path(__file__).resolve().parents[2]
_PROTECTED_REPO_SUBDIRS: Tuple[str, ...] = (".git", "app", "docs", "scripts", ".github")
DEFAULT_CACHE_TTL_DAYS = 14
DEFAULT_RESEARCH_TIMEOUT_SECONDS = 15.0
DEFAULT_RESEARCH_MAX_RETRIES = 2
DEFAULT_RESEARCH_BACKOFF_SECONDS = 1.0
DEFAULT_RESEARCH_MAX_REDIRECTS = 3

RESEARCH_USER_AGENT = (
    "RHZ-Band-Planer-BandResearch/1.4.0-alpha.12 "
    "(+https://github.com/Schibby0815/RHZ2026-Band-Planer; polite-research)"
)

HOST_POLITE_DELAYS: Dict[str, float] = {
    "musicbrainz.org": 1.15,
    "www.wikidata.org": 0.5,
    "open.spotify.com": 0.5,
}
DEFAULT_HOST_POLITE_DELAY = 0.5

SPOTIFY_ARTIST_URL_RE = re.compile(
    r"https?://open\.spotify\.com/(?:intl-[a-z]{2}/)?artist/([A-Za-z0-9]{22})(?:[/?#]|$)"
)
WIKIDATA_URL_RE = re.compile(r"https?://(?:www\.)?wikidata\.org/(?:wiki|entity)/(Q\d+)")
YEAR_PREFIX_RE = re.compile(r"^\+?(\d{4})\b")

# Corroborating genre/scene keywords for ROCKHARZ festival context (Metal, Rock, Folk, Punk, Dark, Industrial)
FESTIVAL_SCENE_KEYWORDS: Tuple[str, ...] = (
    "metal",
    "rock",
    "punk",
    "hardcore",
    "gothic",
    "industrial",
    "mittelalter",
    "medieval",
    "folk",
    "ndh",
    "neue deutsche",
    "thrash",
    "death",
    "black",
    "doom",
    "power",
    "symphonic",
    "stoner",
    "grunge",
    "crossover",
    "grindcore",
    "metalcore",
    "deathcore",
    "post-hardcore",
    "darkwave",
    "dark rock",
    "synth rock",
    "melodic",
    "viking",
    "pagan",
    "pirate",
    "speed",
    "heavy",
    "nwobhm",
    "progressive",
    "sludge",
    "groove",
    "ska punk",
    "oi!",
)

NON_BAND_DISAMBIGUATION_HINTS: Tuple[str, ...] = (
    "actor",
    "actress",
    "politician",
    "footballer",
    "soccer",
    "film",
    "movie",
    "novel",
    "video game",
    "municipality",
    "village",
    "city",
    "company",
    "software",
    "composer",
    "classical",
    "hip hop",
    "rapper",
    "dj",
    "comedian",
)

ISO_COUNTRY_DE: Dict[str, str] = {
    "DE": "Deutschland",
    "AT": "Österreich",
    "CH": "Schweiz",
    "SE": "Schweden",
    "NO": "Norwegen",
    "FI": "Finnland",
    "DK": "Dänemark",
    "IS": "Island",
    "FO": "Färöer",
    "GB": "Vereinigtes Königreich",
    "UK": "Vereinigtes Königreich",
    "IE": "Irland",
    "US": "USA",
    "CA": "Kanada",
    "NL": "Niederlande",
    "BE": "Belgien",
    "FR": "Frankreich",
    "IT": "Italien",
    "ES": "Spanien",
    "PT": "Portugal",
    "PL": "Polen",
    "CZ": "Tschechien",
    "SK": "Slowakei",
    "HU": "Ungarn",
    "GR": "Griechenland",
    "UA": "Ukraine",
    "AU": "Australien",
    "NZ": "Neuseeland",
    "JP": "Japan",
    "BR": "Brasilien",
    "MX": "Mexiko",
    "AR": "Argentinien",
    "ZA": "Südafrika",
    "IL": "Israel",
    "MN": "Mongolei",
    "TW": "Taiwan",
    "RO": "Rumänien",
    "BG": "Bulgarien",
    "HR": "Kroatien",
    "SI": "Slowenien",
    "RS": "Serbien",
    "EE": "Estland",
    "LV": "Lettland",
    "LT": "Litauen",
    "LU": "Luxemburg",
}

WIKIDATA_COUNTRY_QID_TO_ISO: Dict[str, str] = {
    "Q183": "DE",
    "Q40": "AT",
    "Q39": "CH",
    "Q34": "SE",
    "Q20": "NO",
    "Q33": "FI",
    "Q35": "DK",
    "Q189": "IS",
    "Q4628": "FO",
    "Q145": "GB",
    "Q21": "GB",
    "Q22": "GB",
    "Q25": "GB",
    "Q26": "GB",
    "Q27": "IE",
    "Q30": "US",
    "Q16": "CA",
    "Q55": "NL",
    "Q29999": "NL",
    "Q31": "BE",
    "Q142": "FR",
    "Q38": "IT",
    "Q29": "ES",
    "Q45": "PT",
    "Q36": "PL",
    "Q213": "CZ",
    "Q214": "SK",
    "Q28": "HU",
    "Q41": "GR",
    "Q212": "UA",
    "Q408": "AU",
    "Q664": "NZ",
    "Q17": "JP",
    "Q155": "BR",
    "Q96": "MX",
    "Q414": "AR",
    "Q258": "ZA",
    "Q801": "IL",
    "Q711": "MN",
    "Q865": "TW",
    "Q218": "RO",
    "Q219": "BG",
    "Q224": "HR",
    "Q215": "SI",
    "Q403": "RS",
    "Q191": "EE",
    "Q211": "LV",
    "Q37": "LT",
    "Q32": "LU",
}

# Wikidata P31 (instance of) QIDs distinguishing human solo artists vs musical groups
WIKIDATA_HUMAN_QIDS: Set[str] = {"Q5"}
WIKIDATA_MUSICAL_GROUP_QIDS: Set[str] = {
    "Q215380",     # musical group
    "Q5741069",    # rock band
    "Q2088357",    # musical ensemble
    "Q56816954",   # heavy metal band
    "Q9212979",    # musical duo
    "Q281643",     # musical trio
    "Q105756498",  # musical project
}

GENRE_CANONICAL_MAP: Dict[str, str] = {
    "heavy metal": "Heavy Metal",
    "power metal": "Power Metal",
    "symphonic metal": "Symphonic Metal",
    "symphonic power metal": "Symphonic Power Metal",
    "folk metal": "Folk Metal",
    "melodic death metal": "Melodic Death Metal",
    "death metal": "Death Metal",
    "thrash metal": "Thrash Metal",
    "black metal": "Black Metal",
    "gothic metal": "Gothic Metal",
    "gothic rock": "Gothic Rock",
    "industrial metal": "Industrial Metal",
    "industrial rock": "Industrial Rock",
    "neue deutsche härte": "Neue Deutsche Härte",
    "ndh": "Neue Deutsche Härte",
    "metalcore": "Metalcore",
    "melodic metalcore": "Melodic Metalcore",
    "deathcore": "Deathcore",
    "hardcore": "Hardcore",
    "hardcore punk": "Hardcore Punk",
    "punk rock": "Punk Rock",
    "punk": "Punk",
    "hard rock": "Hard Rock",
    "classic rock": "Classic Rock",
    "alternative metal": "Alternative Metal",
    "alternative rock": "Alternative Rock",
    "nu metal": "Nu Metal",
    "groove metal": "Groove Metal",
    "doom metal": "Doom Metal",
    "stoner metal": "Stoner Metal",
    "stoner rock": "Stoner Rock",
    "progressive metal": "Progressive Metal",
    "progressive rock": "Progressive Rock",
    "speed metal": "Speed Metal",
    "viking metal": "Viking Metal",
    "pagan metal": "Pagan Metal",
    "pirate metal": "Pirate Metal",
    "medieval metal": "Mittelalter-Metal",
    "mittelalter-metal": "Mittelalter-Metal",
    "medieval rock": "Mittelalter-Rock",
    "mittelalter-rock": "Mittelalter-Rock",
    "dark rock": "Dark Rock",
    "dark metal": "Dark Metal",
    "glam metal": "Glam Metal",
    "sleaze rock": "Sleaze Rock",
    "southern rock": "Southern Rock",
    "folk rock": "Folk Rock",
    "celtic punk": "Celtic Punk",
    "ska punk": "Ska Punk",
    "post-metal": "Post-Metal",
    "post-hardcore": "Post-Hardcore",
    "sludge metal": "Sludge Metal",
    "grindcore": "Grindcore",
    "crossover thrash": "Crossover Thrash",
    "technical death metal": "Technical Death Metal",
    "melodic black metal": "Melodic Black Metal",
    "melodic heavy metal": "Melodic Heavy Metal",
    "nwobhm": "Heavy Metal (NWOBHM)",
    "metal": "Metal",
    "rock": "Rock",
}

WIKIDATA_GENRE_QID_MAP: Dict[str, str] = {
    "Q38848": "Heavy Metal",
    "Q57143": "Power Metal",
    "Q180798": "Power Metal",
    "Q201786": "Symphonic Metal",
    "Q486415": "Symphonic Metal",
    "Q206760": "Folk Metal",
    "Q485432": "Folk Metal",
    "Q207958": "Melodic Death Metal",
    "Q483251": "Death Metal",
    "Q483352": "Thrash Metal",
    "Q187760": "Thrash Metal",
    "Q132438": "Black Metal",
    "Q211888": "Gothic Metal",
    "Q192638": "Industrial Metal",
    "Q159714": "Neue Deutsche Härte",
    "Q183862": "Metalcore",
    "Q186472": "Hardcore Punk",
    "Q3071": "Punk Rock",
    "Q83270": "Hard Rock",
    "Q188450": "Alternative Metal",
    "Q206159": "Groove Metal",
    "Q186263": "Doom Metal",
    "Q203200": "Progressive Metal",
    "Q205692": "Speed Metal",
    "Q210105": "Viking Metal",
    "Q466840": "Mittelalter-Metal",
    "Q1426630": "Mittelalter-Rock",
    "Q468670": "Dark Rock",
    "Q210945": "Gothic Rock",
    "Q186425": "Nu Metal",
    "Q213275": "Stoner Rock",
    "Q263734": "Deathcore",
    "Q377910": "Symphonic Power Metal",
    "Q270778": "Pagan Metal",
    "Q11399": "Rock",
}


class ResearchError(Exception):
    """Base error for automatic band research and proposal operations."""


class UnsafeResearchUrlError(ResearchError):
    """Raised when a URL violates HTTPS, credential, or non-private-host security checks."""


class ResearchFetchError(ResearchError):
    """Raised when an external research HTTP request fails."""


class ProposalApprovalError(ResearchError):
    """Raised when a proposal approval is missing, invalid, or invalidated by later edits."""


@dataclass(frozen=True)
class ResearchHttpResponse:
    url: str
    final_url: str
    status_code: int
    content_type: str
    body_text: str
    fetched_at: str
    from_cache: bool = False


class ResearchFetcher(Protocol):
    def fetch_text(self, url: str, expect_json: bool = False) -> ResearchHttpResponse:
        ...

    def fetch_json(self, url: str) -> Tuple[ResearchHttpResponse, Any]:
        ...


def utc_now_iso(override: Optional[str] = None) -> str:
    if override:
        return override
    return datetime.now(timezone.utc).replace(microsecond=0).isoformat().replace("+00:00", "Z")


def canonical_json_bytes(obj: Any) -> bytes:
    return (json.dumps(obj, ensure_ascii=False, indent=2) + "\n").encode("utf-8")


def validate_research_url(url: str) -> urllib.parse.SplitResult:
    """Enforces HTTPS-only, no credentials, no private/local hosts, no path traversal."""
    if not url or any(ch.isspace() for ch in url):
        raise UnsafeResearchUrlError(f"Ungültige oder leerzeichenhaltige URL abgelehnt: {url!r}")
    parsed = urllib.parse.urlsplit(url)
    if (parsed.scheme or "").lower() != "https":
        raise UnsafeResearchUrlError(f"Nur HTTPS erlaubt, erhalten: {url}")
    if parsed.username is not None or parsed.password is not None:
        raise UnsafeResearchUrlError(f"URL mit eingebetteten Zugangsdaten abgelehnt: {url}")
    if parsed.port is not None and parsed.port != 443:
        raise UnsafeResearchUrlError(f"Unzulässiger Port {parsed.port} für HTTPS-URL: {url}")
    host = (parsed.hostname or "").strip().lower()
    if not host:
        raise UnsafeResearchUrlError(f"Fehlender Hostname in URL: {url}")
    if host in ("localhost", "ip6-localhost") or host.endswith((".local", ".internal", ".invalid", ".localhost")):
        raise UnsafeResearchUrlError(f"Lokaler/reservierter Host abgelehnt: {host}")
    try:
        ip = ipaddress.ip_address(host)
        if ip.is_private or ip.is_loopback or ip.is_link_local or ip.is_multicast or ip.is_reserved or ip.is_unspecified:
            raise UnsafeResearchUrlError(f"Nicht-öffentliche IP-Adresse abgelehnt: {host}")
    except ValueError:
        # Domain name (not raw IP literal)
        if "." not in host:
            raise UnsafeResearchUrlError(f"Unqualifizierter Hostname abgelehnt: {host}")
    if ".." in parsed.path.split("/"):
        raise UnsafeResearchUrlError(f"Path-Traversal in URL abgelehnt: {url}")
    return parsed


class _SafeResearchRedirectHandler(urllib.request.HTTPRedirectHandler):
    def __init__(self, max_redirects: int) -> None:
        super().__init__()
        self._max_redirects = max_redirects

    def redirect_request(self, req, fp, code, msg, headers, newurl):
        count = getattr(req, "_rhz_research_redirects", 0) + 1
        if count > self._max_redirects:
            raise UnsafeResearchUrlError(f"Maximale Weiterleitungen ({self._max_redirects}) überschritten: {newurl}")
        resolved = urllib.parse.urljoin(req.full_url, newurl)
        validate_research_url(resolved)
        new_req = super().redirect_request(req, fp, code, msg, headers, resolved)
        if new_req is not None:
            new_req._rhz_research_redirects = count
        return new_req


class ResearchCache:
    """Persistent JSON cache for research HTTP fetches to prevent redundant requests on repeated runs."""

    def __init__(
        self,
        cache_path: Optional[Path] = None,
        ttl_days: int = DEFAULT_CACHE_TTL_DAYS,
    ) -> None:
        self._cache_path = Path(cache_path) if cache_path is not None else None
        self._ttl_days = max(0, ttl_days)
        self._entries: Dict[str, Dict[str, Any]] = {}
        self.hits = 0
        self.misses = 0
        if self._cache_path is not None and self._cache_path.is_file():
            try:
                raw = json.loads(self._cache_path.read_text(encoding="utf-8"))
                if isinstance(raw, dict) and isinstance(raw.get("entries"), dict):
                    self._entries = dict(raw["entries"])
            except Exception:
                self._entries = {}

    def get(self, url: str, now_iso: Optional[str] = None) -> Optional[ResearchHttpResponse]:
        entry = self._entries.get(url)
        if not entry or entry.get("isError"):
            self.misses += 1
            return None
        fetched_at = str(entry.get("fetchedAt") or "")
        if not fetched_at:
            self.misses += 1
            return None
        if self._ttl_days > 0:
            try:
                fetched_dt = datetime.fromisoformat(fetched_at.replace("Z", "+00:00"))
                now_dt = datetime.fromisoformat(utc_now_iso(now_iso).replace("Z", "+00:00"))
                if now_dt - fetched_dt > timedelta(days=self._ttl_days):
                    self.misses += 1
                    return None
            except ValueError:
                self.misses += 1
                return None
        self.hits += 1
        return ResearchHttpResponse(
            url=url,
            final_url=str(entry.get("finalUrl") or url),
            status_code=int(entry.get("statusCode") or 200),
            content_type=str(entry.get("contentType") or ""),
            body_text=str(entry.get("bodyText") or ""),
            fetched_at=fetched_at,
            from_cache=True,
        )

    def put(self, response: ResearchHttpResponse) -> None:
        self._entries[response.url] = {
            "finalUrl": response.final_url,
            "statusCode": response.status_code,
            "contentType": response.content_type,
            "bodyText": response.body_text,
            "fetchedAt": response.fetched_at,
            "isError": False,
        }

    def save(self) -> None:
        if self._cache_path is None:
            return
        self._cache_path.parent.mkdir(parents=True, exist_ok=True)
        payload = {
            "schemaVersion": RESEARCH_SCHEMA_VERSION,
            "updatedAt": utc_now_iso(),
            "entries": dict(sorted(self._entries.items())),
        }
        self._cache_path.write_bytes(canonical_json_bytes(payload))


class SafeResearchHttpFetcher:
    """Polite, bounded, HTTPS-only research HTTP client with caching and per-host rate limiting."""

    def __init__(
        self,
        cache: Optional[ResearchCache] = None,
        timeout_seconds: float = DEFAULT_RESEARCH_TIMEOUT_SECONDS,
        max_retries: int = DEFAULT_RESEARCH_MAX_RETRIES,
        backoff_seconds: float = DEFAULT_RESEARCH_BACKOFF_SECONDS,
        max_redirects: int = DEFAULT_RESEARCH_MAX_REDIRECTS,
        max_response_bytes: int = MAX_HTTP_RESPONSE_BYTES,
        user_agent: str = RESEARCH_USER_AGENT,
        sleep_fn: Callable[[float], None] = time.sleep,
        now_iso_fn: Callable[[], str] = utc_now_iso,
        bypass_cache: bool = False,
    ) -> None:
        self._cache = cache
        self._timeout = timeout_seconds
        self._max_retries = max_retries
        self._backoff = backoff_seconds
        self._max_bytes = max_response_bytes
        self._user_agent = user_agent
        self._sleep = sleep_fn
        self._now_iso_fn = now_iso_fn
        self._bypass_cache = bypass_cache
        self._last_host_monotonic: Dict[str, float] = {}
        self._ssl_ctx = ssl.create_default_context()
        self._opener = urllib.request.build_opener(
            _SafeResearchRedirectHandler(max_redirects),
            urllib.request.HTTPSHandler(context=self._ssl_ctx),
        )

    def _polite_wait_host(self, host: str) -> None:
        delay = HOST_POLITE_DELAYS.get(host, DEFAULT_HOST_POLITE_DELAY)
        last_ts = self._last_host_monotonic.get(host)
        if last_ts is not None and delay > 0:
            elapsed = time.monotonic() - last_ts
            if elapsed < delay:
                self._sleep(delay - elapsed)
        self._last_host_monotonic[host] = time.monotonic()

    def _read_bounded(self, resp: Any, url: str) -> bytes:
        chunks: List[bytes] = []
        total = 0
        while True:
            chunk = resp.read(65536)
            if not chunk:
                break
            total += len(chunk)
            if total > self._max_bytes:
                raise ResearchFetchError(f"Antwort von {url} überschreitet {self._max_bytes} Bytes.")
            chunks.append(chunk)
        return b"".join(chunks)

    def fetch_text(self, url: str, expect_json: bool = False) -> ResearchHttpResponse:
        parsed = validate_research_url(url)
        host = (parsed.hostname or "").lower()

        if self._cache is not None and not self._bypass_cache:
            cached = self._cache.get(url, now_iso=self._now_iso_fn())
            if cached is not None:
                return cached

        last_err: Optional[Exception] = None
        attempts = max(1, self._max_retries + 1)

        for attempt in range(attempts):
            self._polite_wait_host(host)
            accept_hdr = "application/json" if expect_json else "text/html, application/json;q=0.9, text/plain;q=0.5"
            req = urllib.request.Request(
                url,
                headers={
                    "User-Agent": self._user_agent,
                    "Accept": accept_hdr,
                    "Accept-Language": "de-DE,de;q=0.9,en;q=0.6",
                },
                method="GET",
            )
            try:
                with self._opener.open(req, timeout=self._timeout) as resp:
                    final_url = resp.geturl()
                    validate_research_url(final_url)
                    cl_hdr = resp.headers.get("Content-Length")
                    if cl_hdr is not None:
                        try:
                            if int(cl_hdr) > self._max_bytes:
                                raise ResearchFetchError(f"Content-Length zu groß für {url}")
                        except ValueError:
                            pass
                    raw = self._read_bounded(resp, url)
                    body_text = raw.decode("utf-8", errors="replace")
                    if not body_text.strip():
                        raise ResearchFetchError(f"Leere Antwort von {url}")
                    result = ResearchHttpResponse(
                        url=url,
                        final_url=final_url,
                        status_code=int(getattr(resp, "status", 200)),
                        content_type=str(resp.headers.get("Content-Type", "")),
                        body_text=body_text,
                        fetched_at=self._now_iso_fn(),
                        from_cache=False,
                    )
                    if self._cache is not None:
                        self._cache.put(result)
                    return result
            except UnsafeResearchUrlError:
                raise
            except urllib.error.HTTPError as exc:
                status = int(exc.code)
                if status in (429, 500, 502, 503, 504) and attempt + 1 < attempts:
                    last_err = ResearchFetchError(f"HTTP {status} von {url}")
                    self._sleep(self._backoff * (2 ** attempt))
                    continue
                raise ResearchFetchError(f"HTTP-Fehler {status} bei {url}: {exc.reason}") from exc
            except (urllib.error.URLError, TimeoutError, OSError) as exc:
                last_err = ResearchFetchError(f"Netzwerkfehler bei {url}: {exc}")
                if attempt + 1 < attempts:
                    self._sleep(self._backoff * (2 ** attempt))
                    continue
                raise last_err from exc

        raise last_err or ResearchFetchError(f"Unbekannter Abruffehler bei {url}")

    def fetch_json(self, url: str) -> Tuple[ResearchHttpResponse, Any]:
        resp = self.fetch_text(url, expect_json=True)
        try:
            data = json.loads(resp.body_text)
        except json.JSONDecodeError as exc:
            raise ResearchFetchError(f"Ungültiges JSON von {url}: {exc}") from exc
        return resp, data


class CuratedProfileGuard:
    """Protects already-researched Phase 09B band profiles and conflict decisions from silent overwrites."""

    def __init__(
        self,
        baseline_bands: Optional[Sequence[Dict[str, Any]]] = None,
        curated_research_dir: Optional[Path] = None,
    ) -> None:
        self._curated_band_ids: Set[str] = set()
        self._conflict_resolved_band_ids: Set[str] = set()
        self._baseline_by_id: Dict[str, Dict[str, Any]] = {}

        for b in baseline_bands or []:
            bid = str(b.get("bandId") or "").strip()
            if not bid:
                continue
            self._baseline_by_id[bid] = b
            if self._looks_curated(b):
                self._curated_band_ids.add(bid)

        if curated_research_dir is not None and curated_research_dir.is_dir():
            for fname in ("band_profiles_2025.json", "band_profiles_2026.json", "band_profiles_2027.json"):
                fpath = curated_research_dir / fname
                if fpath.is_file():
                    try:
                        arr = json.loads(fpath.read_text(encoding="utf-8"))
                        if isinstance(arr, list):
                            for item in arr:
                                bid = str(item.get("bandId") or "").strip()
                                if bid:
                                    self._curated_band_ids.add(bid)
                    except Exception:
                        pass
            conflict_file = curated_research_dir / "source_conflict_resolutions.json"
            if conflict_file.is_file():
                try:
                    raw = json.loads(conflict_file.read_text(encoding="utf-8"))
                    for res in raw.get("resolutions") or []:
                        bid = str(res.get("bandId") or "").strip()
                        if bid:
                            self._conflict_resolved_band_ids.add(bid)
                            self._curated_band_ids.add(bid)
                except Exception:
                    pass

    @staticmethod
    def _looks_curated(band: Dict[str, Any]) -> bool:
        filled_signals = 0
        for key in ("country", "countryCode", "genre", "description", "trivia", "spotifyId", "musicBrainzId", "wikidataId"):
            val = band.get(key)
            if val is not None and str(val).strip() != "":
                filled_signals += 1
        return filled_signals >= 3

    def is_protected(self, band_id: str) -> bool:
        return band_id in self._curated_band_ids

    def has_conflict_resolution(self, band_id: str) -> bool:
        return band_id in self._conflict_resolved_band_ids

    def protected_ids(self) -> Set[str]:
        return set(self._curated_band_ids)


def compute_proposal_content_sha256(proposed_profile: Dict[str, Any]) -> str:
    """Deterministic SHA-256 bound to the exact reviewed proposed band profile."""
    canonical = json.dumps(proposed_profile, ensure_ascii=False, sort_keys=True, separators=(",", ":"))
    return hashlib.sha256(canonical.encode("utf-8")).hexdigest()


def _parse_year(raw: Optional[str]) -> Optional[int]:
    if not raw:
        return None
    m = YEAR_PREFIX_RE.match(str(raw).strip())
    if not m:
        return None
    yr = int(m.group(1))
    if 1900 <= yr <= 2100:
        return yr
    return None


def _normalize_genre_name(raw_tag: str) -> Optional[str]:
    cleaned = re.sub(r"\s+", " ", (raw_tag or "").strip().lower())
    if not cleaned:
        return None
    if cleaned in GENRE_CANONICAL_MAP:
        return GENRE_CANONICAL_MAP[cleaned]
    return None


def _has_festival_scene_signal(tags: Iterable[str], disambiguation: str = "") -> bool:
    haystack = " ".join(str(t).lower() for t in tags) + " " + (disambiguation or "").lower()
    return any(kw in haystack for kw in FESTIVAL_SCENE_KEYWORDS)


def _has_non_band_disambiguation_hint(disambiguation: str) -> bool:
    low = (disambiguation or "").lower()
    return any(h in low for h in NON_BAND_DISAMBIGUATION_HINTS)


def _names_match_strictly(target_name: str, candidate_names: Iterable[str]) -> bool:
    target_norm = normalize_lookup_key(target_name)
    target_compact = normalize_compact_key(target_name)
    if not target_norm:
        return False
    for cand in candidate_names:
        if not cand:
            continue
        if normalize_lookup_key(cand) == target_norm or normalize_compact_key(cand) == target_compact:
            return True
    return False


def _extract_spotify_id_from_url(url: Optional[str]) -> Optional[str]:
    if not url:
        return None
    m = SPOTIFY_ARTIST_URL_RE.search(url.strip())
    return m.group(1) if m else None


def _extract_wikidata_qid_from_url(url: Optional[str]) -> Optional[str]:
    if not url:
        return None
    m = WIKIDATA_URL_RE.search(url.strip())
    return m.group(1) if m else None


def _build_factual_german_description(
    country_de: Optional[str],
    genre: Optional[str],
    founded_year: Optional[int],
    is_solo_artist: bool,
) -> Optional[str]:
    """Constructs a strictly factual, non-speculative German minimal summary from verified facts only."""
    if not country_de and not genre and founded_year is None:
        return None
    entity_noun = "Soloprojekt" if is_solo_artist else "Band"
    if genre:
        genre_comp = genre.replace(" ", "-")
        subject = f"{genre_comp}-{entity_noun}"
    else:
        subject = entity_noun
    parts = [subject]
    if country_de:
        parts.append(f"aus {country_de}")
    sentence = " ".join(parts)
    if founded_year is not None and not is_solo_artist:
        sentence += f" (gegründet {founded_year})"
    return sentence + "."


def _dedupe_preserve_order(items: Iterable[str]) -> List[str]:
    seen: Set[str] = set()
    out: List[str] = []
    for item in items:
        clean = normalize_band_display_name(item)
        if not clean:
            continue
        key = clean.lower()
        if key not in seen:
            seen.add(key)
            out.append(clean)
    return out


def _score_musicbrainz_candidate(band_name: str, cand: Dict[str, Any]) -> Tuple[int, bool, bool]:
    """Returns (score_rank, name_matches, has_scene_signal)."""
    cand_name = str(cand.get("name") or "")
    aliases = [str(a.get("name") or "") for a in (cand.get("aliases") or []) if isinstance(a, dict)]
    disambig = str(cand.get("disambiguation") or "")
    tags = [str(t.get("name") or "") for t in (cand.get("tags") or []) if isinstance(t, dict)]
    mb_score = int(cand.get("score") or 0)
    cand_type = str(cand.get("type") or "")

    exact_name_match = _names_match_strictly(band_name, [cand_name])
    alias_match = _names_match_strictly(band_name, aliases)
    name_matches = exact_name_match or alias_match
    scene_signal = _has_festival_scene_signal(tags, disambig)
    non_band_hint = _has_non_band_disambiguation_hint(disambig)

    rank = mb_score
    if exact_name_match:
        rank += 40
    elif alias_match:
        rank += 20
    if cand_type == "Group":
        rank += 15
    if scene_signal:
        rank += 35
    if non_band_hint:
        rank -= 50
    return rank, name_matches, scene_signal


def _parse_wikidata_entity(
    qid: str,
    entity: Dict[str, Any],
    fetched_at: str,
) -> Dict[str, Any]:
    """Extracts verified structured metadata from a Wikidata entity JSON block."""
    labels = entity.get("labels") or {}
    de_label = (labels.get("de") or {}).get("value")
    en_label = (labels.get("en") or {}).get("value")

    aliases_out: List[str] = []
    for lang in ("de", "en"):
        for a in (entity.get("aliases") or {}).get(lang) or []:
            val = a.get("value")
            if val:
                aliases_out.append(str(val))

    claims = entity.get("claims") or {}

    def claim_entity_ids(prop: str) -> List[str]:
        ids: List[str] = []
        for stmt in claims.get(prop) or []:
            if stmt.get("rank") == "deprecated":
                continue
            dv = ((stmt.get("mainsnak") or {}).get("datavalue") or {}).get("value")
            if isinstance(dv, dict) and dv.get("id"):
                ids.append(str(dv["id"]))
        return ids

    def claim_strings(prop: str) -> List[str]:
        vals: List[str] = []
        for stmt in claims.get(prop) or []:
            if stmt.get("rank") == "deprecated":
                continue
            dv = ((stmt.get("mainsnak") or {}).get("datavalue") or {}).get("value")
            if isinstance(dv, str) and dv.strip():
                vals.append(dv.strip())
        return vals

    def claim_years(prop: str) -> List[int]:
        yrs: List[int] = []
        for stmt in claims.get(prop) or []:
            if stmt.get("rank") == "deprecated":
                continue
            dv = ((stmt.get("mainsnak") or {}).get("datavalue") or {}).get("value")
            if isinstance(dv, dict) and dv.get("time"):
                yr = _parse_year(str(dv["time"]))
                if yr is not None and yr not in yrs:
                    yrs.append(yr)
        return yrs

    instance_of = set(claim_entity_ids("P31"))
    is_human = bool(instance_of & WIKIDATA_HUMAN_QIDS)
    is_group = bool(instance_of & WIKIDATA_MUSICAL_GROUP_QIDS)

    country_iso: Optional[str] = None
    for cid in claim_entity_ids("P495") + claim_entity_ids("P27"):
        if cid in WIKIDATA_COUNTRY_QID_TO_ISO:
            country_iso = WIKIDATA_COUNTRY_QID_TO_ISO[cid]
            break

    # NEVER use P569 (date of birth) as foundedYear!
    inception_years = [] if is_human else claim_years("P571")
    birth_years = claim_years("P569") if is_human else []

    genres: List[str] = []
    for gid in claim_entity_ids("P136"):
        if gid in WIKIDATA_GENRE_QID_MAP:
            g = WIKIDATA_GENRE_QID_MAP[gid]
            if g not in genres:
                genres.append(g)

    official_websites = [u for u in claim_strings("P856") if is_secure_https_url(u)]
    spotify_ids = [sid for sid in claim_strings("P1902") if SPOTIFY_ARTIST_ID_RE.match(sid)]
    mbids = claim_strings("P434")

    sitelinks = entity.get("sitelinks") or {}
    dewiki_title = (sitelinks.get("dewiki") or {}).get("title")
    enwiki_title = (sitelinks.get("enwiki") or {}).get("title")

    return {
        "qid": qid,
        "url": f"https://www.wikidata.org/wiki/{qid}",
        "fetchedAt": fetched_at,
        "labelDe": de_label,
        "labelEn": en_label,
        "aliases": _dedupe_preserve_order(aliases_out),
        "isHuman": is_human,
        "isGroup": is_group,
        "countryCode": country_iso,
        "inceptionYears": inception_years,
        "birthYearsIgnored": birth_years,
        "genres": genres,
        "officialWebsites": official_websites,
        "spotifyIds": spotify_ids,
        "musicBrainzIds": mbids,
        "dewikiUrl": (
            f"https://de.wikipedia.org/wiki/{urllib.parse.quote(str(dewiki_title).replace(' ', '_'))}"
            if dewiki_title
            else None
        ),
        "enwikiUrl": (
            f"https://en.wikipedia.org/wiki/{urllib.parse.quote(str(enwiki_title).replace(' ', '_'))}"
            if enwiki_title
            else None
        ),
    }


def research_single_band(
    band_name: str,
    band_id: Optional[str],
    fetcher: ResearchFetcher,
    now_iso: Optional[str] = None,
    check_official_website: bool = True,
) -> Dict[str, Any]:
    """
    Researches a single unknown band from MusicBrainz, Wikidata, official website, and Spotify oEmbed.
    Never invents facts, never guesses homonyms, never adopts solo artist birth years, and never
    auto-assigns unverified Spotify links.
    """
    clean_name = normalize_band_display_name(band_name)
    resolved_band_id = (band_id or "").strip() or generate_band_id(clean_name)
    run_ts = utc_now_iso(now_iso)

    sources: List[Dict[str, Any]] = []
    conflicts: List[Dict[str, Any]] = []
    open_questions: List[str] = []
    warnings: List[str] = []
    candidate_matches: List[Dict[str, Any]] = []

    def add_source(source_id: str, source_name: str, url: Optional[str], fetched_at: str) -> None:
        if url and not is_secure_https_url(url):
            return
        for s in sources:
            if s.get("url") == url and s.get("sourceName") == source_name:
                return
        entry: Dict[str, Any] = {
            "sourceId": source_id,
            "sourceName": source_name,
            "fetchedAt": fetched_at,
        }
        if url:
            entry["url"] = url
        sources.append(entry)

    mb_detail: Optional[Dict[str, Any]] = None
    mb_detail_fetched_at: Optional[str] = None
    mb_id: Optional[str] = None
    mb_ambiguous = False
    mb_network_error = False

    # 1. MusicBrainz Artist Search
    mb_query = urllib.parse.quote(f'artist:"{clean_name}"')
    mb_search_url = f"https://musicbrainz.org/ws/2/artist/?query={mb_query}&fmt=json&limit=8"
    try:
        mb_resp, mb_data = fetcher.fetch_json(mb_search_url)
        artists = mb_data.get("artists") if isinstance(mb_data, dict) else []
        scored: List[Tuple[int, bool, bool, Dict[str, Any]]] = []
        for art in artists or []:
            if not isinstance(art, dict):
                continue
            rank, name_ok, scene_ok = _score_musicbrainz_candidate(clean_name, art)
            if name_ok:
                scored.append((rank, name_ok, scene_ok, art))
        scored.sort(key=lambda x: x[0], reverse=True)

        for rank, _, scene_ok, art in scored[:5]:
            candidate_matches.append({
                "source": "MusicBrainz",
                "id": art.get("id"),
                "name": art.get("name"),
                "type": art.get("type"),
                "country": art.get("country"),
                "disambiguation": art.get("disambiguation"),
                "score": art.get("score"),
                "sceneSignal": scene_ok,
                "url": f"https://musicbrainz.org/artist/{art.get('id')}" if art.get("id") else None,
            })

        if len(scored) == 0:
            open_questions.append("Kein exakter Treffer bei MusicBrainz gefunden – manuelle Recherche erforderlich.")
        else:
            top_rank, _, top_scene, top_art = scored[0]
            # Disambiguation check: multiple matching artists with comparable plausibility
            plausible_rivals = [
                item for item in scored[1:]
                if (item[2] or item[3].get("type") == "Group") and (top_rank - item[0] <= 25)
            ]
            if plausible_rivals:
                mb_ambiguous = True
                conflicts.append({
                    "code": "HOMONYM_OR_AMBIGUOUS_ARTIST",
                    "field": "identity",
                    "message": (
                        f"Mehrere plausible MusicBrainz-Treffer für '{clean_name}' erkannt "
                        f"({len(plausible_rivals) + 1} Kandidaten). Keine automatische Zuordnung."
                    ),
                    "candidates": [c["id"] for c in candidate_matches if c.get("source") == "MusicBrainz"],
                    "sourceUrls": [mb_search_url],
                    "fetchedAt": [mb_resp.fetched_at],
                })
            elif not top_scene and len(scored) > 1:
                mb_ambiguous = True
                conflicts.append({
                    "code": "UNCORROBORATED_NAME_MATCH",
                    "field": "identity",
                    "message": (
                        f"Namensgleichheit für '{clean_name}' ohne stützende Genre-/Szenemerkmale bei "
                        f"mehreren MusicBrainz-Einträgen. Manuelle Prüfung erforderlich."
                    ),
                    "sourceUrls": [mb_search_url],
                    "fetchedAt": [mb_resp.fetched_at],
                })
            elif not top_scene and _has_non_band_disambiguation_hint(str(top_art.get("disambiguation") or "")):
                mb_ambiguous = True
                conflicts.append({
                    "code": "NON_BAND_HOMONYM_REJECTED",
                    "field": "identity",
                    "message": (
                        f"MusicBrainz-Treffer für '{clean_name}' deutet auf fachfremde Entität hin "
                        f"('{top_art.get('disambiguation')}'). Keine automatische Übernahme."
                    ),
                    "sourceUrls": [mb_search_url],
                    "fetchedAt": [mb_resp.fetched_at],
                })
            else:
                mb_id = str(top_art.get("id") or "").strip() or None
                if mb_id:
                    mb_detail_url = (
                        f"https://musicbrainz.org/ws/2/artist/{mb_id}?inc=url-rels+tags+aliases&fmt=json"
                    )
                    det_resp, det_data = fetcher.fetch_json(mb_detail_url)
                    if isinstance(det_data, dict):
                        mb_detail = det_data
                        mb_detail_fetched_at = det_resp.fetched_at
                        add_source(
                            f"src_{resolved_band_id}_musicbrainz",
                            "MusicBrainz",
                            f"https://musicbrainz.org/artist/{mb_id}",
                            det_resp.fetched_at,
                        )
    except (ResearchFetchError, UnsafeResearchUrlError) as exc:
        mb_network_error = True
        warnings.append(f"MusicBrainz-Abruf fehlgeschlagen: {exc}")

    # Extract MusicBrainz fields
    mb_type: Optional[str] = None
    mb_country_code: Optional[str] = None
    mb_founded_year: Optional[int] = None
    mb_tags: List[str] = []
    mb_aliases: List[str] = []
    mb_official_urls: List[str] = []
    mb_spotify_ids: List[str] = []
    mb_wikidata_qid: Optional[str] = None
    mb_disambiguation: str = ""

    if mb_detail is not None:
        mb_type = str(mb_detail.get("type") or "").strip() or None
        mb_disambiguation = str(mb_detail.get("disambiguation") or "").strip()
        raw_country = str(mb_detail.get("country") or "").strip().upper()
        if len(raw_country) == 2 and raw_country.isalpha():
            mb_country_code = raw_country
        else:
            area = mb_detail.get("area") or {}
            iso_list = area.get("iso-3166-1-codes") or []
            if iso_list and isinstance(iso_list[0], str) and len(iso_list[0]) == 2:
                mb_country_code = iso_list[0].upper()

        life_span = mb_detail.get("life-span") or {}
        raw_begin = life_span.get("begin")
        if mb_type == "Person":
            if _parse_year(raw_begin) is not None:
                conflicts.append({
                    "code": "SOLO_ARTIST_NO_BIRTH_YEAR",
                    "field": "foundedYear",
                    "message": (
                        f"Solokünstler erkannt (MusicBrainz-Typ 'Person'): Geburts-/Lebensdatum '{raw_begin}' "
                        "wird gemäß Phase-09B-Regel niemals als Gründungsjahr übernommen."
                    ),
                    "sourceUrls": [f"https://musicbrainz.org/artist/{mb_id}"] if mb_id else [],
                    "fetchedAt": [mb_detail_fetched_at or run_ts],
                })
        else:
            mb_founded_year = _parse_year(raw_begin)

        raw_tags = sorted(
            [t for t in (mb_detail.get("tags") or []) if isinstance(t, dict)],
            key=lambda t: int(t.get("count") or 0),
            reverse=True,
        )
        for t in raw_tags:
            tname = str(t.get("name") or "").strip()
            if tname:
                mb_tags.append(tname)

        for a in mb_detail.get("aliases") or []:
            if isinstance(a, dict) and a.get("name"):
                mb_aliases.append(str(a["name"]))

        for rel in mb_detail.get("relations") or []:
            if not isinstance(rel, dict):
                continue
            rel_type = str(rel.get("type") or "").lower()
            res_url = str(((rel.get("url") or {}).get("resource")) or "").strip()
            if not res_url:
                continue
            if rel_type == "wikidata":
                qid = _extract_wikidata_qid_from_url(res_url)
                if qid:
                    mb_wikidata_qid = qid
            elif rel_type == "official homepage" and is_secure_https_url(res_url):
                if res_url not in mb_official_urls:
                    mb_official_urls.append(res_url)
            sp_id = _extract_spotify_id_from_url(res_url)
            if sp_id and sp_id not in mb_spotify_ids:
                mb_spotify_ids.append(sp_id)

    # 2. Wikidata Lookup (prefer linked QID from MusicBrainz; fallback to search ONLY if not already ambiguous)
    wd_parsed: Optional[Dict[str, Any]] = None
    wd_ambiguous = False
    wd_network_error = False

    def fetch_wikidata_entity(qid: str) -> Optional[Dict[str, Any]]:
        wd_url = f"https://www.wikidata.org/wiki/Special:EntityData/{qid}.json"
        resp, data = fetcher.fetch_json(wd_url)
        entities = data.get("entities") if isinstance(data, dict) else {}
        ent = entities.get(qid) if isinstance(entities, dict) else None
        if not isinstance(ent, dict):
            return None
        return _parse_wikidata_entity(qid, ent, resp.fetched_at)

    try:
        if mb_wikidata_qid and not mb_ambiguous:
            wd_parsed = fetch_wikidata_entity(mb_wikidata_qid)
            if wd_parsed is not None:
                add_source(
                    f"src_{resolved_band_id}_wikidata",
                    f"Wikidata ({mb_wikidata_qid})",
                    wd_parsed["url"],
                    wd_parsed["fetchedAt"],
                )
        elif not mb_ambiguous:
            wd_search_url = (
                "https://www.wikidata.org/w/api.php?action=wbsearchentities"
                f"&search={urllib.parse.quote(clean_name)}&language=de&uselang=de&format=json&limit=6"
            )
            ws_resp, ws_data = fetcher.fetch_json(wd_search_url)
            hits = ws_data.get("search") if isinstance(ws_data, dict) else []
            music_hits: List[Dict[str, Any]] = []
            for h in hits or []:
                if not isinstance(h, dict):
                    continue
                h_label = str(h.get("label") or "")
                h_desc = str(h.get("description") or "")
                h_aliases = [str(a) for a in (h.get("aliases") or [])]
                if not _names_match_strictly(clean_name, [h_label] + h_aliases):
                    continue
                desc_low = h_desc.lower()
                is_band_desc = any(
                    k in desc_low
                    for k in ("band", "musikgruppe", "metal", "rock", "musiker", "sänger", "projekt", "musical group")
                )
                if is_band_desc and not _has_non_band_disambiguation_hint(h_desc):
                    music_hits.append(h)
                    candidate_matches.append({
                        "source": "Wikidata",
                        "id": h.get("id"),
                        "name": h_label,
                        "disambiguation": h_desc,
                        "url": f"https://www.wikidata.org/wiki/{h.get('id')}" if h.get("id") else None,
                    })
            if len(music_hits) == 1:
                qid = str(music_hits[0]["id"])
                wd_parsed = fetch_wikidata_entity(qid)
                if wd_parsed is not None:
                    # Cross-check MBID if both exist
                    if mb_id and wd_parsed["musicBrainzIds"] and mb_id not in wd_parsed["musicBrainzIds"]:
                        wd_ambiguous = True
                        conflicts.append({
                            "code": "MUSICBRAINZ_WIKIDATA_ID_MISMATCH",
                            "field": "identity",
                            "message": (
                                f"Wikidata-Eintrag {qid} verweist auf andere MusicBrainz-ID "
                                f"({wd_parsed['musicBrainzIds']} vs {mb_id}). Manuelle Prüfung erforderlich."
                            ),
                            "sourceUrls": [wd_parsed["url"], f"https://musicbrainz.org/artist/{mb_id}"],
                            "fetchedAt": [wd_parsed["fetchedAt"], mb_detail_fetched_at or run_ts],
                        })
                        wd_parsed = None
                    else:
                        add_source(
                            f"src_{resolved_band_id}_wikidata",
                            f"Wikidata ({qid})",
                            wd_parsed["url"],
                            wd_parsed["fetchedAt"],
                        )
            elif len(music_hits) > 1:
                wd_ambiguous = True
                conflicts.append({
                    "code": "HOMONYM_OR_AMBIGUOUS_ARTIST",
                    "field": "identity",
                    "message": (
                        f"Mehrere passende Musik-Einträge bei Wikidata für '{clean_name}' "
                        f"({', '.join(str(h.get('id')) for h in music_hits)}). Keine automatische Zuordnung."
                    ),
                    "sourceUrls": [wd_search_url],
                    "fetchedAt": [ws_resp.fetched_at],
                })
    except (ResearchFetchError, UnsafeResearchUrlError) as exc:
        wd_network_error = True
        warnings.append(f"Wikidata-Abruf fehlgeschlagen: {exc}")

    # Determine overall identity status
    if mb_ambiguous or wd_ambiguous:
        identity_status = "AMBIGUOUS"
    elif mb_detail is None and wd_parsed is None:
        identity_status = "NETWORK_ERROR" if (mb_network_error or wd_network_error) else "NOT_FOUND"
    else:
        # Require at least ONE corroborating non-name attribute (scene genre, musical group type, cross-link, or official site)
        all_signal_tags = list(mb_tags) + (wd_parsed["genres"] if wd_parsed else [])
        has_corroboration = (
            _has_festival_scene_signal(all_signal_tags, mb_disambiguation)
            or (mb_detail is not None and wd_parsed is not None)
            or bool(mb_official_urls)
            or bool(wd_parsed and wd_parsed["officialWebsites"])
            or bool(wd_parsed and wd_parsed["isGroup"])
            or (mb_type == "Group" and bool(mb_country_code) and mb_founded_year is not None)
        )
        if has_corroboration:
            identity_status = "UNIQUE"
        else:
            identity_status = "AMBIGUOUS"
            conflicts.append({
                "code": "INSUFFICIENT_CORROBORATION",
                "field": "identity",
                "message": (
                    f"Für '{clean_name}' liegt nur ein Namensabgleich ohne ausreichende stützende "
                    "Band-/Genre-/Querverweis-Merkmale vor. Manuelle Identitätsprüfung erforderlich."
                ),
                "sourceUrls": [s["url"] for s in sources if s.get("url")],
                "fetchedAt": [run_ts],
            })

    # Solo artist guard on Wikidata P31=Q5
    is_solo_artist = (mb_type == "Person") or bool(wd_parsed and wd_parsed["isHuman"])
    if wd_parsed and wd_parsed["isHuman"] and wd_parsed["birthYearsIgnored"]:
        if not any(c["code"] == "SOLO_ARTIST_NO_BIRTH_YEAR" for c in conflicts):
            conflicts.append({
                "code": "SOLO_ARTIST_NO_BIRTH_YEAR",
                "field": "foundedYear",
                "message": (
                    f"Wikidata weist '{clean_name}' als Person (Q5) aus: Geburtsjahr "
                    f"{wd_parsed['birthYearsIgnored']} wird niemals als Gründungsjahr übernommen."
                ),
                "sourceUrls": [wd_parsed["url"]],
                "fetchedAt": [wd_parsed["fetchedAt"]],
            })

    # Reconcile country, foundedYear, genres, aliases, official website ONLY when identity is UNIQUE
    country_code: Optional[str] = None
    country_de: Optional[str] = None
    founded_year: Optional[int] = None
    primary_genre: Optional[str] = None
    subgenres: List[str] = []
    official_website: Optional[str] = None
    alternative_names: List[str] = [clean_name]
    spotify_id: Optional[str] = None
    spotify_url: Optional[str] = None
    spotify_status = "NONE"
    spotify_source_url: Optional[str] = None
    spotify_oembed_title: Optional[str] = None

    if identity_status == "UNIQUE":
        # Country reconciliation
        wd_cc = wd_parsed["countryCode"] if wd_parsed else None
        if mb_country_code and wd_cc and mb_country_code != wd_cc:
            conflicts.append({
                "code": "COUNTRY_CONFLICT",
                "field": "countryCode",
                "message": f"Abweichendes Herkunftsland: MusicBrainz={mb_country_code} vs Wikidata={wd_cc}.",
                "values": {"musicBrainz": mb_country_code, "wikidata": wd_cc},
                "sourceUrls": [s["url"] for s in sources if s.get("url")],
                "fetchedAt": [run_ts],
            })
        else:
            country_code = mb_country_code or wd_cc
            if country_code == "UK":
                country_code = "GB"
            if country_code:
                country_de = ISO_COUNTRY_DE.get(country_code)

        # Founding year reconciliation (strict conflict & solo-artist protection)
        if not is_solo_artist:
            wd_years = wd_parsed["inceptionYears"] if wd_parsed else []
            distinct_years: Set[int] = set(wd_years)
            if mb_founded_year is not None:
                distinct_years.add(mb_founded_year)

            if len(distinct_years) == 1:
                founded_year = next(iter(distinct_years))
            elif len(distinct_years) > 1:
                conflicts.append({
                    "code": "YEAR_CONFLICT",
                    "field": "foundedYear",
                    "message": (
                        f"Widersprüchliches Gründungsjahr für '{clean_name}' "
                        f"(MusicBrainz={mb_founded_year}, Wikidata={wd_years}). "
                        "Bitte Gründung, Vorgängerprojekt, Umbenennung und Debüt manuell abgrenzen."
                    ),
                    "values": {"musicBrainz": mb_founded_year, "wikidata": wd_years},
                    "sourceUrls": [s["url"] for s in sources if s.get("url")],
                    "fetchedAt": [run_ts],
                })
                founded_year = None

        # Genres reconciliation
        canonical_genres: List[str] = []
        for g in (wd_parsed["genres"] if wd_parsed else []):
            if g not in canonical_genres:
                canonical_genres.append(g)
        for tag in mb_tags:
            norm_g = _normalize_genre_name(tag)
            if norm_g and norm_g not in canonical_genres:
                canonical_genres.append(norm_g)
        if canonical_genres:
            primary_genre = canonical_genres[0]
            subgenres = canonical_genres[1:4]

        # Aliases
        all_aliases = [clean_name] + mb_aliases + (wd_parsed["aliases"] if wd_parsed else [])
        alternative_names = _dedupe_preserve_order(all_aliases)[:8]

        # Official website
        candidate_sites = list(mb_official_urls) + (wd_parsed["officialWebsites"] if wd_parsed else [])
        for site in candidate_sites:
            if is_secure_https_url(site):
                official_website = site
                break

        if official_website and check_official_website:
            try:
                site_resp = fetcher.fetch_text(official_website, expect_json=False)
                if 200 <= site_resp.status_code < 400:
                    add_source(
                        f"src_{resolved_band_id}_official",
                        f"{clean_name} Offizielle Website",
                        site_resp.final_url if is_secure_https_url(site_resp.final_url) else official_website,
                        site_resp.fetched_at,
                    )
                    # Check if official site links directly to Spotify artist (additional corroboration)
                    site_sp_id = _extract_spotify_id_from_url(site_resp.body_text)
                    if site_sp_id and site_sp_id not in mb_spotify_ids:
                        mb_spotify_ids.append(site_sp_id)
            except (ResearchFetchError, UnsafeResearchUrlError) as exc:
                warnings.append(f"Offizielle Website '{official_website}' nicht abrufbar: {exc}")

        if wd_parsed and wd_parsed.get("dewikiUrl"):
            add_source(
                f"src_{resolved_band_id}_dewiki",
                "Wikipedia (DE)",
                wd_parsed["dewikiUrl"],
                wd_parsed["fetchedAt"],
            )

        # 3. Strict Spotify Cross-Evidence + oEmbed Verification
        wd_sp_ids = wd_parsed["spotifyIds"] if wd_parsed else []
        all_candidate_sp_ids = list(dict.fromkeys(mb_spotify_ids + wd_sp_ids))

        if len(all_candidate_sp_ids) > 1:
            spotify_status = "MANUAL_REVIEW"
            conflicts.append({
                "code": "SPOTIFY_ID_CONFLICT",
                "field": "spotifyId",
                "message": (
                    f"Widersprüchliche Spotify-Künstler-IDs aus verschiedenen Quellen: {all_candidate_sp_ids}. "
                    "Keine automatische Verlinkung."
                ),
                "values": {"musicBrainzOrSite": mb_spotify_ids, "wikidata": wd_sp_ids},
                "sourceUrls": [s["url"] for s in sources if s.get("url")],
                "fetchedAt": [run_ts],
            })
        elif len(all_candidate_sp_ids) == 1:
            cand_sp_id = all_candidate_sp_ids[0]
            cand_sp_url = f"https://open.spotify.com/artist/{cand_sp_id}"
            oembed_url = f"https://open.spotify.com/oembed?url={urllib.parse.quote(cand_sp_url, safe='')}"
            try:
                oe_resp, oe_data = fetcher.fetch_json(oembed_url)
                oe_title = html.unescape(str(oe_data.get("title") or "")).strip() if isinstance(oe_data, dict) else ""
                spotify_oembed_title = oe_title or None
                valid_names = list(alternative_names)
                if wd_parsed and wd_parsed.get("labelDe"):
                    valid_names.append(str(wd_parsed["labelDe"]))
                if wd_parsed and wd_parsed.get("labelEn"):
                    valid_names.append(str(wd_parsed["labelEn"]))

                if oe_title and _names_match_strictly(oe_title, valid_names):
                    spotify_id = cand_sp_id
                    spotify_url = cand_sp_url
                    spotify_status = "VERIFIED_CANDIDATE"
                    spotify_source_url = cand_sp_url
                    add_source(
                        f"src_{resolved_band_id}_spotify",
                        "Spotify Artist (oEmbed verifiziert)",
                        cand_sp_url,
                        oe_resp.fetched_at,
                    )
                else:
                    spotify_status = "MANUAL_REVIEW"
                    conflicts.append({
                        "code": "SPOTIFY_TITLE_MISMATCH",
                        "field": "spotifyId",
                        "message": (
                            f"Spotify-oEmbed-Titel '{oe_title}' für ID '{cand_sp_id}' stimmt nicht eindeutig "
                            f"mit '{clean_name}'/Aliasen überein. Fallback auf Suche bis zur manuellen Klärung."
                        ),
                        "sourceUrls": [cand_sp_url, oembed_url],
                        "fetchedAt": [oe_resp.fetched_at],
                    })
            except (ResearchFetchError, UnsafeResearchUrlError) as exc:
                spotify_status = "UNVERIFIED_FALLBACK"
                warnings.append(f"Spotify-oEmbed-Prüfung für '{cand_sp_id}' fehlgeschlagen: {exc}")
                open_questions.append(
                    f"Spotify-ID '{cand_sp_id}' konnte per oEmbed nicht verifiziert werden – bleibt Such-Fallback."
                )
        else:
            spotify_status = "UNVERIFIED_FALLBACK"
            open_questions.append(
                "Keine belegte Spotify-Künstler-ID über MusicBrainz/Wikidata/offizielle Website gefunden (Such-Fallback)."
            )
    else:
        spotify_status = "MANUAL_REVIEW" if identity_status == "AMBIGUOUS" else "UNVERIFIED_FALLBACK"

    description = _build_factual_german_description(country_de, primary_genre, founded_year, is_solo_artist)

    # Open questions for transparency (never silently invent missing fields)
    if country_code is None or country_de is None:
        open_questions.append("Herkunftsland/ISO-Code fehlt oder ist unklar.")
    if founded_year is None:
        open_questions.append("Gründungsjahr offen (manuell anhand Primärquelle prüfen).")
    if primary_genre is None:
        open_questions.append("Hauptgenre fehlt – bitte manuell ergänzen.")
    if description is None:
        open_questions.append("Deutschsprachige Kurzbeschreibung fehlt – bitte redaktionell verfassen.")
    else:
        open_questions.append(
            "Kurzbeschreibung wurde minimal aus belegten Fakten erzeugt – optional redaktionell verfeinern."
        )
    open_questions.append("Wissenswertes/Trivia wird nicht automatisch erfunden – optional redaktionell ergänzen.")

    resolved_mb_id: Optional[str] = None
    if identity_status == "UNIQUE":
        resolved_mb_id = mb_id
        if not resolved_mb_id and wd_parsed and len(wd_parsed.get("musicBrainzIds") or []) == 1:
            resolved_mb_id = wd_parsed["musicBrainzIds"][0]
            add_source(
                f"src_{resolved_band_id}_musicbrainz",
                "MusicBrainz (via Wikidata P434)",
                f"https://musicbrainz.org/artist/{resolved_mb_id}",
                wd_parsed["fetchedAt"],
            )

    proposed_profile: Dict[str, Any] = {
        "bandId": resolved_band_id,
        "name": clean_name,
        "alternativeNames": alternative_names,
        "country": country_de,
        "countryCode": country_code,
        "foundedYear": founded_year,
        "genre": primary_genre,
        "subgenres": subgenres,
        "description": description,
        "trivia": None,
        "officialWebsite": official_website,
        "spotifyUrl": spotify_url,
        "spotifyId": spotify_id,
        "spotifyStatus": spotify_status,
        "spotifySourceUrl": spotify_source_url,
        "spotifyOembedTitle": spotify_oembed_title,
        "musicBrainzId": resolved_mb_id,
        "wikidataId": wd_parsed["qid"] if (identity_status == "UNIQUE" and wd_parsed) else None,
        "sources": sources,
    }

    content_sha = compute_proposal_content_sha256(proposed_profile)
    requires_manual = identity_status != "UNIQUE" or len(conflicts) > 0
    status = "MANUAL_REVIEW_REQUIRED" if requires_manual else "PENDING_REVIEW"

    return {
        "bandId": resolved_band_id,
        "bandName": clean_name,
        "status": status,
        "identityStatus": identity_status,
        "spotifyStatus": spotify_status,
        "isSoloArtist": is_solo_artist,
        "proposalContentSha256": content_sha,
        "proposedProfile": proposed_profile,
        "candidateMatches": candidate_matches,
        "conflicts": conflicts,
        "openQuestions": open_questions,
        "researchWarnings": warnings,
        "researchedAt": run_ts,
        "lastUpdatedAt": run_ts,
        "review": {
            "status": "UNREVIEWED",
            "approvedContentSha256": None,
            "reviewedBy": None,
            "reviewedAt": None,
            "note": None,
        },
    }


def load_proposal_store(store_path: Path) -> Dict[str, Any]:
    if store_path.is_file():
        raw = json.loads(store_path.read_text(encoding="utf-8"))
        if isinstance(raw, dict) and isinstance(raw.get("proposals"), dict):
            return raw
    return {
        "schemaVersion": RESEARCH_SCHEMA_VERSION,
        "updatedAt": utc_now_iso(),
        "proposals": {},
    }


def save_proposal_store(store_path: Path, store: Dict[str, Any], now_iso: Optional[str] = None) -> None:
    store["schemaVersion"] = RESEARCH_SCHEMA_VERSION
    store["updatedAt"] = utc_now_iso(now_iso)
    store["proposals"] = dict(sorted((store.get("proposals") or {}).items()))
    store_path.parent.mkdir(parents=True, exist_ok=True)
    fd, tmp_name = tempfile.mkstemp(prefix=".band_research_store_", suffix=".tmp", dir=str(store_path.parent))
    tmp_path = Path(tmp_name)
    try:
        with os.fdopen(fd, "wb") as handle:
            handle.write(canonical_json_bytes(store))
        os.replace(tmp_path, store_path)
    finally:
        if tmp_path.exists():
            try:
                tmp_path.unlink()
            except OSError:
                pass


def verify_proposal_approval(
    proposal: Dict[str, Any],
    expected_band_id: Optional[str] = None,
    allow_applied: bool = False,
) -> Tuple[bool, Optional[str]]:
    """
    Strictly verifies that a proposal is APPROVED (or APPLIED when allow_applied=True),
    every identity field (store key, outer bandId, proposedProfile.bandId, review.approvedBandId,
    and bandName/profile.name) is mutually consistent, AND the current proposedProfile SHA-256
    matches the exact approvedContentSha256 recorded at review time.
    """
    if not isinstance(proposal, dict):
        return False, "Ungültiges Vorschlagsformat (kein Objekt)."

    status = str(proposal.get("status") or "")
    review = proposal.get("review") or {}
    allowed_statuses = ("APPROVED", "APPLIED") if allow_applied else ("APPROVED",)
    if status not in allowed_statuses or review.get("status") != "APPROVED":
        return False, f"Vorschlag '{proposal.get('bandId')}' hat Status '{status}' (nicht freigegeben)."

    profile = proposal.get("proposedProfile")
    if not isinstance(profile, dict):
        return False, f"Vorschlag '{proposal.get('bandId')}' besitzt kein gültiges proposedProfile."

    outer_band_id = str(proposal.get("bandId") or "").strip()
    profile_band_id = str(profile.get("bandId") or "").strip()
    if not outer_band_id or not profile_band_id:
        return False, "Vorschlag besitzt keine vollständige bandId-Bindung."
    if outer_band_id != profile_band_id:
        return (
            False,
            f"Identitätsbindung verletzt (IDENTITY_MISMATCH): äußere bandId '{outer_band_id}' "
            f"weicht von proposedProfile.bandId '{profile_band_id}' ab.",
        )
    if expected_band_id is not None:
        clean_expected = str(expected_band_id).strip()
        if clean_expected != outer_band_id or clean_expected != profile_band_id:
            return (
                False,
                f"Identitätsbindung verletzt (IDENTITY_MISMATCH): Schlüssel '{clean_expected}' "
                f"weicht von Zielband '{profile_band_id}' ab.",
            )

    approved_band_id = review.get("approvedBandId")
    if approved_band_id is not None and str(approved_band_id).strip() != profile_band_id:
        return (
            False,
            f"Identitätsbindung verletzt (IDENTITY_MISMATCH): review.approvedBandId '{approved_band_id}' "
            f"weicht von Zielband '{profile_band_id}' ab.",
        )

    profile_name = str(profile.get("name") or "").strip()
    outer_name = str(proposal.get("bandName") or "").strip()
    if not profile_name:
        return False, f"Vorschlag '{profile_band_id}' besitzt keinen Bandnamen im proposedProfile."
    if outer_name and outer_name != profile_name:
        return (
            False,
            f"Identitätsbindung verletzt (IDENTITY_MISMATCH): äußerer bandName '{outer_name}' "
            f"weicht von proposedProfile.name '{profile_name}' ab.",
        )

    approved_sha = str(review.get("approvedContentSha256") or "")
    if not HEX64_RE.match(approved_sha):
        return False, f"Vorschlag '{profile_band_id}' besitzt keinen gültigen Freigabe-Hash."
    current_sha = compute_proposal_content_sha256(profile)
    if current_sha != approved_sha:
        return (
            False,
            f"Freigabe für '{profile_band_id}' ist ungültig (APPROVAL_INVALIDATED): "
            f"Inhalt wurde nach Freigabe geändert ({approved_sha[:12]} != {current_sha[:12]}).",
        )
    recorded_sha = proposal.get("proposalContentSha256")
    if recorded_sha is not None and str(recorded_sha) != current_sha:
        return (
            False,
            f"Freigabe für '{profile_band_id}' ist inkonsistent (APPROVAL_INVALIDATED): "
            "proposalContentSha256 weicht vom aktuellen Profilinhalt ab.",
        )

    reviewed_at = str(review.get("reviewedAt") or "")
    if not ISO_UTC_RE.match(reviewed_at):
        return False, f"Vorschlag '{profile_band_id}' hat keinen gültigen Freigabe-Zeitstempel."

    sp_status = str(profile.get("spotifyStatus") or proposal.get("spotifyStatus") or "NONE")
    if sp_status in ("VERIFIED_CANDIDATE", "VERIFIED_MANUAL"):
        sp_id = str(profile.get("spotifyId") or "").strip()
        sp_url = str(profile.get("spotifyUrl") or "").strip()
        if not SPOTIFY_ARTIST_ID_RE.match(sp_id) or sp_url != f"https://open.spotify.com/artist/{sp_id}":
            return False, f"Verifizierter Spotify-Status für '{profile_band_id}' ist inkonsistent."

    return True, None


def edit_proposal(
    store: Dict[str, Any],
    band_id: str,
    updates: Dict[str, Any],
    editor: str = "manual",
    note: Optional[str] = None,
    now_iso: Optional[str] = None,
    resolve_conflict_codes: Optional[Iterable[str]] = None,
) -> Dict[str, Any]:
    """
    Updates fields on a proposal's proposedProfile, recomputes proposalContentSha256, and
    AUTOMATICALLY invalidates any prior approval if the content hash changed.
    """
    proposals = store.setdefault("proposals", {})
    if band_id not in proposals:
        raise ResearchError(f"Kein Recherchevorschlag für bandId '{band_id}' gefunden.")
    prop = proposals[band_id]
    profile = prop["proposedProfile"]
    if str(prop.get("bandId") or "").strip() != band_id or str(profile.get("bandId") or "").strip() != band_id:
        raise ResearchError(
            f"Identitätsbindung verletzt (IDENTITY_MISMATCH) beim Bearbeiten von '{band_id}'."
        )
    old_sha = compute_proposal_content_sha256(profile)
    ts = utc_now_iso(now_iso)

    allowed_fields = {
        "name",
        "alternativeNames",
        "country",
        "countryCode",
        "foundedYear",
        "genre",
        "subgenres",
        "description",
        "trivia",
        "officialWebsite",
        "spotifyId",
        "spotifyUrl",
        "spotifyStatus",
        "spotifySourceUrl",
        "musicBrainzId",
        "wikidataId",
        "sources",
    }
    for key, val in updates.items():
        if key not in allowed_fields:
            raise ResearchError(f"Feld '{key}' darf nicht über edit_proposal geändert werden.")
        if key == "countryCode" and val is not None:
            cc = str(val).strip().upper()
            profile["countryCode"] = cc
            if "country" not in updates and cc in ISO_COUNTRY_DE:
                profile["country"] = ISO_COUNTRY_DE[cc]
        elif key == "spotifyId":
            if val is None or str(val).strip() == "":
                profile["spotifyId"] = None
                profile["spotifyUrl"] = None
                if "spotifyStatus" not in updates:
                    profile["spotifyStatus"] = "UNVERIFIED_FALLBACK"
            else:
                sp_id = str(val).strip()
                if not SPOTIFY_ARTIST_ID_RE.match(sp_id):
                    raise ResearchError(f"Ungültige Spotify-Künstler-ID: '{sp_id}'")
                profile["spotifyId"] = sp_id
                if "spotifyUrl" not in updates:
                    profile["spotifyUrl"] = f"https://open.spotify.com/artist/{sp_id}"
                if "spotifySourceUrl" not in updates:
                    profile["spotifySourceUrl"] = f"https://open.spotify.com/artist/{sp_id}"
        else:
            profile[key] = val

    if "name" in updates and profile.get("name"):
        prop["bandName"] = str(profile["name"])

    if "spotifyStatus" in updates:
        prop["spotifyStatus"] = str(updates["spotifyStatus"])
    else:
        prop["spotifyStatus"] = str(profile.get("spotifyStatus") or prop.get("spotifyStatus") or "NONE")

    if resolve_conflict_codes:
        codes_set = set(resolve_conflict_codes)
        prop["conflicts"] = [c for c in (prop.get("conflicts") or []) if c.get("code") not in codes_set]
        if prop.get("identityStatus") == "AMBIGUOUS" and not any(
            c.get("field") == "identity" for c in prop["conflicts"]
        ):
            prop["identityStatus"] = "UNIQUE"

    new_sha = compute_proposal_content_sha256(profile)
    prop["proposalContentSha256"] = new_sha
    prop["lastUpdatedAt"] = ts

    was_approved = prop.get("status") == "APPROVED" or (prop.get("review") or {}).get("status") == "APPROVED"
    if was_approved and new_sha != old_sha:
        prop["status"] = "APPROVAL_INVALIDATED"
        prop["review"] = {
            "status": "INVALIDATED_BY_EDIT",
            "approvedBandId": (prop.get("review") or {}).get("approvedBandId"),
            "approvedContentSha256": (prop.get("review") or {}).get("approvedContentSha256"),
            "reviewedBy": editor,
            "reviewedAt": ts,
            "note": note or "Inhalt nach vorheriger Freigabe bearbeitet – erneute Prüfung und Freigabe erforderlich.",
        }
    elif prop.get("status") not in ("APPROVED", "APPLIED"):
        prop["status"] = "MANUAL_REVIEW_REQUIRED" if prop.get("conflicts") else "PENDING_REVIEW"

    return prop


def approve_proposal(
    store: Dict[str, Any],
    band_id: str,
    reviewer: str,
    note: Optional[str] = None,
    now_iso: Optional[str] = None,
    allow_with_open_conflicts: bool = False,
) -> Dict[str, Any]:
    """Approves a reviewed band proposal and cryptographically binds approval to target bandId + proposalContentSha256."""
    proposals = store.setdefault("proposals", {})
    if band_id not in proposals:
        raise ResearchError(f"Kein Recherchevorschlag für bandId '{band_id}' gefunden.")
    if not reviewer or not reviewer.strip():
        raise ProposalApprovalError("Freigabe erfordert einen gültigen Prüfernamen (--reviewer).")

    prop = proposals[band_id]
    profile = prop.get("proposedProfile")
    if not isinstance(profile, dict):
        raise ProposalApprovalError(f"Vorschlag '{band_id}' besitzt kein gültiges proposedProfile.")
    if str(prop.get("bandId") or "").strip() != band_id or str(profile.get("bandId") or "").strip() != band_id:
        raise ProposalApprovalError(
            f"Identitätsbindung verletzt (IDENTITY_MISMATCH): Vorschlag '{band_id}' hat abweichende bandId-Angaben."
        )

    if prop.get("conflicts") and not allow_with_open_conflicts:
        codes = ", ".join(str(c.get("code")) for c in prop["conflicts"])
        raise ProposalApprovalError(
            f"Vorschlag '{band_id}' hat noch ungelöste Konflikte ({codes}). "
            "Bitte zuerst per 'edit' klären und Konflikte auflösen."
        )

    # Sanity-check Spotify fields if verified candidate is approved
    sp_status = str(profile.get("spotifyStatus") or prop.get("spotifyStatus") or "NONE")
    sp_id = profile.get("spotifyId")
    sp_url = profile.get("spotifyUrl")
    if sp_status in ("VERIFIED_CANDIDATE", "VERIFIED_MANUAL"):
        if not sp_id or not SPOTIFY_ARTIST_ID_RE.match(str(sp_id)):
            raise ProposalApprovalError(f"Verifizierter Spotify-Status erfordert gültige 22-stellige spotifyId für '{band_id}'.")
        expected_url = f"https://open.spotify.com/artist/{sp_id}"
        if sp_url != expected_url:
            raise ProposalApprovalError(f"spotifyUrl muss '{expected_url}' entsprechen.")

    ts = utc_now_iso(now_iso)
    current_sha = compute_proposal_content_sha256(profile)
    prop["proposalContentSha256"] = current_sha
    prop["status"] = "APPROVED"
    prop["lastUpdatedAt"] = ts
    prop["review"] = {
        "status": "APPROVED",
        "approvedBandId": band_id,
        "approvedContentSha256": current_sha,
        "reviewedBy": reviewer.strip(),
        "reviewedAt": ts,
        "note": (note or "Manuell geprüft und freigegeben.").strip(),
    }
    return prop


def reject_proposal(
    store: Dict[str, Any],
    band_id: str,
    reviewer: str,
    reason: str,
    now_iso: Optional[str] = None,
) -> Dict[str, Any]:
    """Marks a proposal as REJECTED so it will not be applied or silently re-proposed."""
    proposals = store.setdefault("proposals", {})
    if band_id not in proposals:
        raise ResearchError(f"Kein Recherchevorschlag für bandId '{band_id}' gefunden.")
    if not reviewer or not reviewer.strip():
        raise ProposalApprovalError("Ablehnung erfordert einen Prüfernamen (--reviewer).")
    ts = utc_now_iso(now_iso)
    prop = proposals[band_id]
    prop["status"] = "REJECTED"
    prop["lastUpdatedAt"] = ts
    prop["review"] = {
        "status": "REJECTED",
        "approvedContentSha256": None,
        "reviewedBy": reviewer.strip(),
        "reviewedAt": ts,
        "note": (reason or "Abgelehnt.").strip(),
    }
    return prop


def discover_unresearched_bands(
    candidate_dir: Optional[Path] = None,
    baseline_dir: Optional[Path] = None,
    curated_research_dir: Optional[Path] = None,
    explicit_bands: Optional[Sequence[Tuple[str, Optional[str]]]] = None,
    force_band_ids: Optional[Set[str]] = None,
) -> Tuple[List[Tuple[str, str]], List[str]]:
    """
    Discovers bands needing automatic research while strictly skipping curated Phase 09B profiles.
    Returns (list of (bandId, bandName), list of skipped protected bandIds).
    """
    baseline_bands: List[Dict[str, Any]] = []
    if baseline_dir is not None and (baseline_dir / "bands.json").is_file():
        baseline_bands = json.loads((baseline_dir / "bands.json").read_text(encoding="utf-8"))

    guard = CuratedProfileGuard(baseline_bands=baseline_bands, curated_research_dir=curated_research_dir)
    baseline_ids = {b["bandId"] for b in baseline_bands}
    force_ids = set(force_band_ids or set())

    discovered: List[Tuple[str, str]] = []
    seen: Set[str] = set()
    skipped_protected: List[str] = []

    if candidate_dir is not None and (candidate_dir / "bands.json").is_file():
        cand_bands = json.loads((candidate_dir / "bands.json").read_text(encoding="utf-8"))
        for b in cand_bands:
            bid = str(b.get("bandId") or "").strip()
            bname = str(b.get("name") or "").strip()
            if not bid or not bname or bid in seen:
                continue
            is_new_vs_baseline = bid not in baseline_ids
            is_incomplete = not CuratedProfileGuard._looks_curated(b)
            if guard.is_protected(bid) and bid not in force_ids:
                if is_new_vs_baseline or is_incomplete:
                    skipped_protected.append(bid)
                continue
            if is_new_vs_baseline or is_incomplete or bid in force_ids:
                discovered.append((bid, bname))
                seen.add(bid)

    for raw_name, opt_bid in explicit_bands or []:
        clean = normalize_band_display_name(raw_name)
        if not clean:
            continue
        bid = (opt_bid or "").strip() or generate_band_id(clean)
        if bid in seen:
            continue
        if guard.is_protected(bid) and bid not in force_ids:
            skipped_protected.append(bid)
            continue
        discovered.append((bid, clean))
        seen.add(bid)

    return discovered, skipped_protected


def render_research_report_markdown(
    store: Dict[str, Any],
    skipped_protected: Optional[Sequence[str]] = None,
    cache_stats: Optional[Dict[str, int]] = None,
) -> str:
    """Renders a clear, human-readable German review report (.md) for all researched band proposals."""
    proposals = store.get("proposals") or {}
    counts: Dict[str, int] = {}
    for bid, prop in proposals.items():
        st = str(prop.get("status") or "UNKNOWN")
        # Also detect tampering or identity mismatch on disk!
        if st == "APPROVED":
            ok, _ = verify_proposal_approval(prop, expected_band_id=bid)
            if not ok:
                st = "APPROVAL_INVALIDATED"
        counts[st] = counts.get(st, 0) + 1

    lines: List[str] = [
        "# Automatische Bandrecherche – Prüfbericht (Phase 09C)",
        "",
        f"- **Aktualisiert (UTC):** `{store.get('updatedAt')}`",
        f"- **Vorschläge gesamt:** {len(proposals)}",
        f"- **Prüfung ausstehend (`PENDING_REVIEW`):** {counts.get('PENDING_REVIEW', 0)}",
        f"- **Manuelle Klärung erforderlich (`MANUAL_REVIEW_REQUIRED`):** {counts.get('MANUAL_REVIEW_REQUIRED', 0)}",
        f"- **Freigegeben (`APPROVED`):** {counts.get('APPROVED', 0)}",
        f"- **Freigabe ungültig/geändert (`APPROVAL_INVALIDATED`):** {counts.get('APPROVAL_INVALIDATED', 0)}",
        f"- **Abgelehnt (`REJECTED`):** {counts.get('REJECTED', 0)}",
        f"- **Übernommen (`APPLIED`):** {counts.get('APPLIED', 0)}",
    ]
    if skipped_protected:
        lines.append(
            f"- **Geschützte kuratierte Bestandsprofile übersprungen:** {len(skipped_protected)} "
            f"({', '.join(sorted(skipped_protected)[:10])})"
        )
    if cache_stats:
        lines.append(
            f"- **HTTP-Cache:** {cache_stats.get('hits', 0)} Treffer, {cache_stats.get('misses', 0)} Neuabrufe"
        )
    lines.append("")

    if not proposals:
        lines.append("Keine offenen oder neuen Band-Recherchevorschläge vorhanden.")
        return "\n".join(lines) + "\n"

    for bid, prop in sorted(proposals.items()):
        prof = prop.get("proposedProfile") or {}
        eff_status = str(prop.get("status") or "UNKNOWN")
        tamper_note = None
        if eff_status == "APPROVED":
            ok, reason = verify_proposal_approval(prop, expected_band_id=bid)
            if not ok:
                eff_status = "APPROVAL_INVALIDATED"
                tamper_note = reason

        lines.extend([
            f"## {prof.get('name') or prop.get('bandName')} (`{bid}`)",
            "",
            f"- **Status:** `{eff_status}` | **Identität:** `{prop.get('identityStatus')}` | **Spotify:** `{prop.get('spotifyStatus')}`",
            f"- **Inhalts-Hash (SHA-256):** `{compute_proposal_content_sha256(prof)}`",
            f"- **Recherchiert (UTC):** `{prop.get('researchedAt')}` | **Aktualisiert:** `{prop.get('lastUpdatedAt')}`",
        ])
        if tamper_note:
            lines.append(f"- **WARNUNG:** {tamper_note}")

        lines.extend([
            "",
            "| Feld | Vorgeschlagener Wert |",
            "|---|---|",
            f"| Herkunftsland | {prof.get('country') or '*(offen)*'} (`{prof.get('countryCode') or '-'}`) |",
            f"| Gründungsjahr | {prof.get('foundedYear') if prof.get('foundedYear') is not None else '*(offen)*'} |",
            f"| Hauptgenre | {prof.get('genre') or '*(offen)*'} |",
            f"| Subgenres | {', '.join(prof.get('subgenres') or []) or '*(keine)*'} |",
            f"| Offizielle Website | {prof.get('officialWebsite') or '*(offen)*'} |",
            f"| Spotify-ID / Link | `{prof.get('spotifyId') or '-'}` / {prof.get('spotifyUrl') or '*(Such-Fallback)*'} |",
            f"| MusicBrainz-ID | `{prof.get('musicBrainzId') or '-'}` |",
            f"| Wikidata-ID | `{prof.get('wikidataId') or '-'}` |",
            f"| Kurzbeschreibung | {prof.get('description') or '*(offen)*'} |",
            f"| Wissenswertes / Trivia | {prof.get('trivia') or '*(offen – redaktionell ergänzen)*'} |",
            "",
        ])

        if prop.get("conflicts"):
            lines.append("### Konflikte & Prüfpunkte")
            for c in prop["conflicts"]:
                lines.append(f"- **`{c.get('code')}`** ({c.get('field')}): {c.get('message')}")
            lines.append("")

        if prop.get("candidateMatches") and prop.get("identityStatus") == "AMBIGUOUS":
            lines.append("### Mehrdeutige Kandidaten")
            for cm in prop["candidateMatches"]:
                lines.append(
                    f"- [{cm.get('source')}] **{cm.get('name')}** (`{cm.get('id')}`, "
                    f"Typ={cm.get('type') or '-'}, Land={cm.get('country') or '-'}, "
                    f"Hinweis={cm.get('disambiguation') or '-'}) – {cm.get('url') or ''}"
                )
            lines.append("")

        if prop.get("openQuestions"):
            lines.append("### Offene Fragen / Redaktionelle Hinweise")
            for q in prop["openQuestions"]:
                lines.append(f"- {q}")
            lines.append("")

        if prop.get("researchWarnings"):
            lines.append("### Abruf-Warnungen")
            for w in prop["researchWarnings"]:
                lines.append(f"- {w}")
            lines.append("")

        if prof.get("sources"):
            lines.append("### Belegte Quellen")
            for s in prof["sources"]:
                lines.append(
                    f"- {s.get('sourceName')}: {s.get('url') or '*(ohne URL)*'} "
                    f"(Abruf: `{s.get('fetchedAt') or '-'}`)"
                )
            lines.append("")

        rev = prop.get("review") or {}
        if rev.get("status") and rev.get("status") != "UNREVIEWED":
            lines.extend([
                "### Prüf-/Freigabevermerk",
                f"- **Entscheidung:** `{rev.get('status')}` durch `{rev.get('reviewedBy')}` am `{rev.get('reviewedAt')}`",
                f"- **Freigegebener Inhalts-Hash:** `{rev.get('approvedContentSha256') or '-'}`",
                f"- **Notiz:** {rev.get('note') or '-'}",
                "",
            ])

    return "\n".join(lines) + "\n"


@dataclass
class ResearchBatchResult:
    store_path: Path
    report_path: Path
    researched_band_ids: List[str] = field(default_factory=list)
    skipped_existing_band_ids: List[str] = field(default_factory=list)
    skipped_protected_band_ids: List[str] = field(default_factory=list)
    cache_hits: int = 0
    cache_misses: int = 0


def run_band_research_batch(
    output_dir: Path,
    candidate_dir: Optional[Path] = None,
    baseline_dir: Optional[Path] = None,
    curated_research_dir: Optional[Path] = None,
    explicit_bands: Optional[Sequence[Tuple[str, Optional[str]]]] = None,
    fetcher: Optional[ResearchFetcher] = None,
    force_band_ids: Optional[Set[str]] = None,
    refresh_pending: bool = False,
    now_iso: Optional[str] = None,
    check_official_website: bool = True,
) -> ResearchBatchResult:
    """
    Runs idempotent automatic research for newly detected / requested bands and persists
    band_research_proposals.json, band_research_report.md, and research_cache.json.
    """
    output_dir = Path(output_dir)
    output_dir.mkdir(parents=True, exist_ok=True)
    store_path = output_dir / "band_research_proposals.json"
    report_path = output_dir / "band_research_report.md"
    cache_path = output_dir / "research_cache.json"

    store = load_proposal_store(store_path)
    proposals = store.setdefault("proposals", {})

    targets, skipped_protected = discover_unresearched_bands(
        candidate_dir=candidate_dir,
        baseline_dir=baseline_dir,
        curated_research_dir=curated_research_dir,
        explicit_bands=explicit_bands,
        force_band_ids=force_band_ids,
    )

    cache = ResearchCache(cache_path=cache_path)
    active_fetcher: ResearchFetcher = fetcher or SafeResearchHttpFetcher(
        cache=cache,
        now_iso_fn=lambda: utc_now_iso(now_iso),
    )

    researched_ids: List[str] = []
    skipped_existing: List[str] = []
    force_ids = set(force_band_ids or set())

    for bid, bname in targets:
        existing = proposals.get(bid)
        if existing is not None and bid not in force_ids:
            ex_status = str(existing.get("status") or "")
            if ex_status in ("APPROVED", "REJECTED", "APPLIED"):
                skipped_existing.append(bid)
                continue
            if not refresh_pending and ex_status in ("PENDING_REVIEW", "MANUAL_REVIEW_REQUIRED"):
                skipped_existing.append(bid)
                continue

        proposal = research_single_band(
            band_name=bname,
            band_id=bid,
            fetcher=active_fetcher,
            now_iso=now_iso,
            check_official_website=check_official_website,
        )
        proposals[bid] = proposal
        researched_ids.append(bid)

    if fetcher is None:
        cache.save()

    save_proposal_store(store_path, store, now_iso=now_iso)
    md = render_research_report_markdown(
        store=store,
        skipped_protected=skipped_protected,
        cache_stats={"hits": cache.hits, "misses": cache.misses},
    )
    report_path.write_bytes(md.encode("utf-8"))

    return ResearchBatchResult(
        store_path=store_path,
        report_path=report_path,
        researched_band_ids=researched_ids,
        skipped_existing_band_ids=skipped_existing,
        skipped_protected_band_ids=skipped_protected,
        cache_hits=cache.hits,
        cache_misses=cache.misses,
    )


@dataclass
class ApplyResult:
    applied_band_ids: List[str]
    skipped_band_ids: List[str]
    rejected_errors: List[str]
    output_dir: Path
    validation_report: ValidationReport


def _is_symlink_or_junction(path: Path) -> bool:
    if path.is_symlink():
        return True
    is_junction_fn = getattr(os.path, "isjunction", None)
    if callable(is_junction_fn):
        try:
            if is_junction_fn(path):
                return True
        except OSError:
            pass
    return False


def _norm_resolved(path: Path) -> Path:
    return Path(os.path.normcase(os.path.realpath(str(path))))


def _paths_overlap(path_a: Path, path_b: Path) -> bool:
    ra = _norm_resolved(path_a)
    rb = _norm_resolved(path_b)
    if ra == rb:
        return True
    try:
        ra.relative_to(rb)
        return True
    except ValueError:
        pass
    try:
        rb.relative_to(ra)
        return True
    except ValueError:
        pass
    return False


def _contains_symlink_or_junction(root_dir: Path) -> Optional[Path]:
    for dirpath, dirnames, filenames in os.walk(str(root_dir), followlinks=False):
        base = Path(dirpath)
        for name in list(dirnames) + list(filenames):
            entry = base / name
            if _is_symlink_or_junction(entry):
                return entry
    return None


def _validate_apply_paths(
    store_path: Path,
    source_package_dir: Path,
    output_package_dir: Path,
    schema_dir: Path,
    baseline_dir: Optional[Path] = None,
    curated_research_dir: Optional[Path] = None,
) -> None:
    """Strictly protects input packages, research data, symlinks/junctions, and repository files."""
    if _is_symlink_or_junction(source_package_dir):
        raise ResearchError(
            f"Unsicherer Quellpfad abgelehnt (Symlink/Verknüpfung): {source_package_dir}"
        )
    if not source_package_dir.exists() or not source_package_dir.is_dir():
        raise ResearchError(f"Quellpaket-Verzeichnis existiert nicht: {source_package_dir}")
    src_link = _contains_symlink_or_junction(source_package_dir)
    if src_link is not None:
        raise ResearchError(
            f"Quellpaket enthält unzulässige Verknüpfung/Symlink: {src_link}"
        )

    if _is_symlink_or_junction(output_package_dir):
        raise ResearchError(
            f"Unsicherer Ausgabepfad abgelehnt (Symlink/Verknüpfung): {output_package_dir}"
        )
    if _is_symlink_or_junction(output_package_dir.parent):
        raise ResearchError(
            f"Unsicherer Elternpfad der Ausgabe abgelehnt (Symlink/Verknüpfung): {output_package_dir.parent}"
        )
    if output_package_dir.exists():
        if not output_package_dir.is_dir():
            raise ResearchError(f"Ausgabepfad ist kein Verzeichnis: {output_package_dir}")
        out_link = _contains_symlink_or_junction(output_package_dir)
        if out_link is not None:
            raise ResearchError(
                f"Ausgabeverzeichnis enthält unzulässige Verknüpfung/Symlink: {out_link}"
            )

    out_res = _norm_resolved(output_package_dir)
    if out_res == out_res.parent:
        raise ResearchError(f"Dateisystem-Wurzelverzeichnis darf nicht als Ausgabepfad verwendet werden: {output_package_dir}")
    try:
        home_res = _norm_resolved(Path.home())
        if out_res == home_res or _paths_overlap(out_res, home_res) and out_res == home_res:
            raise ResearchError(f"Benutzer-Homeverzeichnis darf nicht als Ausgabepfad verwendet werden: {output_package_dir}")
    except RuntimeError:
        pass

    protected_pairs: List[Tuple[str, Path]] = [
        ("Quellpaket", source_package_dir),
        ("Recherche-Speicher", store_path),
        ("Recherche-Verzeichnis", store_path.parent),
        ("Schema-Verzeichnis", schema_dir),
    ]
    if baseline_dir is not None:
        protected_pairs.append(("Baseline-Verzeichnis", baseline_dir))
    if curated_research_dir is not None:
        protected_pairs.append(("Kuratierter Recherchebestand", curated_research_dir))

    for label, protected in protected_pairs:
        if _paths_overlap(output_package_dir, protected):
            raise ResearchError(
                f"Unsicherer Ausgabepfad abgelehnt: '{output_package_dir}' ist identisch mit oder überlappt '{label}' ({protected})."
            )

    repo_res = _norm_resolved(_REPO_ROOT)
    if out_res == repo_res:
        raise ResearchError(f"Repository-Wurzelverzeichnis darf nicht als Ausgabepfad verwendet werden: {output_package_dir}")
    try:
        repo_res.relative_to(out_res)
        raise ResearchError(
            f"Ausgabepfad '{output_package_dir}' enthält das Projekt-Repository ({_REPO_ROOT}) und wird abgelehnt."
        )
    except ValueError:
        pass

    for subdir in _PROTECTED_REPO_SUBDIRS:
        protected_repo_path = _REPO_ROOT / subdir
        if _paths_overlap(output_package_dir, protected_repo_path):
            raise ResearchError(
                f"Ausgabepfad '{output_package_dir}' überlappt geschützten Projektbestand ({protected_repo_path})."
            )

    # Protect non-empty unrelated directories from accidental recursive deletion
    if output_package_dir.exists():
        existing_entries = list(output_package_dir.iterdir())
        if existing_entries:
            looks_like_package = (
                (output_package_dir / "manifest.json").is_file()
                and (output_package_dir / "bands.json").is_file()
            )
            if not looks_like_package:
                raise ResearchError(
                    f"Ausgabeverzeichnis '{output_package_dir}' ist nicht leer und enthält kein gültiges "
                    "Datenpaket (manifest.json + bands.json fehlen). Abbruch zum Schutz fremder Dateien."
                )


def apply_approved_proposals(
    store_path: Path,
    source_package_dir: Path,
    output_package_dir: Path,
    schema_dir: Path,
    baseline_dir: Optional[Path] = None,
    curated_research_dir: Optional[Path] = None,
    target_band_ids: Optional[Set[str]] = None,
    add_missing_bands: bool = False,
    mark_applied_in_store: bool = True,
    now_iso: Optional[str] = None,
) -> ApplyResult:
    """
    Applies ONLY cryptographically identity- and content-bound APPROVED proposals into a staged
    package directory, preserves previously APPLIED proposals across repeated runs, emits verified
    spotifyVerification records, synchronizes id_registry.json, validates the resulting package
    completely, and transactionally replaces output_package_dir with automatic rollback on failure.
    """
    store_path = Path(store_path)
    source_package_dir = Path(source_package_dir)
    output_package_dir = Path(output_package_dir)
    schema_dir = Path(schema_dir)
    baseline_path = Path(baseline_dir) if baseline_dir is not None else None
    curated_path = Path(curated_research_dir) if curated_research_dir is not None else None

    # 1. Path & symlink/overlap safety BEFORE touching any file or store
    _validate_apply_paths(
        store_path=store_path,
        source_package_dir=source_package_dir,
        output_package_dir=output_package_dir,
        schema_dir=schema_dir,
        baseline_dir=baseline_path,
        curated_research_dir=curated_path,
    )

    store = load_proposal_store(store_path)
    proposals = store.get("proposals") or {}

    baseline_bands: List[Dict[str, Any]] = []
    if baseline_path is not None and (baseline_path / "bands.json").is_file():
        baseline_bands = json.loads((baseline_path / "bands.json").read_text(encoding="utf-8"))
    guard = CuratedProfileGuard(baseline_bands=baseline_bands, curated_research_dir=curated_path)

    existing_output_band_ids: Set[str] = set()
    if output_package_dir.is_dir() and (output_package_dir / "bands.json").is_file():
        try:
            prev_out_bands = json.loads((output_package_dir / "bands.json").read_text(encoding="utf-8"))
            if isinstance(prev_out_bands, list):
                existing_output_band_ids = {
                    str(b.get("bandId") or "").strip() for b in prev_out_bands if isinstance(b, dict)
                }
        except Exception:
            existing_output_band_ids = set()

    selected_ids = sorted(target_band_ids) if target_band_ids else sorted(proposals.keys())
    newly_approved_to_apply: List[Dict[str, Any]] = []
    previously_applied_to_preserve: List[Dict[str, Any]] = []
    preserved_ids_set: Set[str] = set()
    skipped: List[str] = []
    errors: List[str] = []

    for bid in selected_ids:
        prop = proposals.get(bid)
        if prop is None:
            errors.append(f"Unbekannter Vorschlag '{bid}' angefordert.")
            continue
        status = str(prop.get("status") or "")
        if status == "REJECTED":
            skipped.append(bid)
            continue
        if status == "APPLIED":
            ok, err_msg = verify_proposal_approval(prop, expected_band_id=bid, allow_applied=True)
            if not ok:
                errors.append(err_msg or f"Ungültige Freigabe für bereits angewendeten Vorschlag '{bid}'.")
                continue
            prof_bid = str((prop.get("proposedProfile") or {}).get("bandId") or "").strip()
            if guard.is_protected(bid) or guard.is_protected(prof_bid):
                errors.append(
                    f"Bestandsschutz verletzt: Kuratierte Bestandsband '{bid}' darf nicht überschrieben werden."
                )
                continue
            previously_applied_to_preserve.append(prop)
            preserved_ids_set.add(bid)
            skipped.append(bid)
            continue
        if target_band_ids is None and status in ("PENDING_REVIEW", "MANUAL_REVIEW_REQUIRED"):
            skipped.append(bid)
            continue
        ok, err_msg = verify_proposal_approval(prop, expected_band_id=bid, allow_applied=False)
        if not ok:
            errors.append(err_msg or f"Ungültige Freigabe für '{bid}'.")
            continue
        prof_bid = str((prop.get("proposedProfile") or {}).get("bandId") or "").strip()
        if guard.is_protected(bid) or guard.is_protected(prof_bid):
            errors.append(
                f"Bestandsschutz verletzt: Kuratierte Bestandsband '{bid}' darf nicht überschrieben werden."
            )
            continue
        newly_approved_to_apply.append(prop)

    # If applying a targeted subset onto an existing output dir, also preserve previously APPLIED
    # bands already present in that output dir so partial re-runs never lose prior results.
    if target_band_ids is not None and existing_output_band_ids:
        for bid, prop in sorted(proposals.items()):
            if bid in preserved_ids_set or bid in target_band_ids:
                continue
            if str(prop.get("status") or "") == "APPLIED" and bid in existing_output_band_ids:
                ok, err_msg = verify_proposal_approval(prop, expected_band_id=bid, allow_applied=True)
                if not ok:
                    errors.append(err_msg or f"Ungültige Freigabe für bestehenden Vorschlag '{bid}'.")
                    continue
                if guard.is_protected(bid):
                    continue
                previously_applied_to_preserve.append(prop)
                preserved_ids_set.add(bid)

    if errors:
        raise ProposalApprovalError("; ".join(errors))

    output_package_dir.parent.mkdir(parents=True, exist_ok=True)
    staging_dir = Path(tempfile.mkdtemp(prefix="rhz_research_apply_", dir=str(output_package_dir.parent)))
    try:
        # Copy source package excluding any stale signature index files
        for item in source_package_dir.iterdir():
            if item.name in ("package_index.json", "package_index.json.sig"):
                continue
            dest = staging_dir / item.name
            if item.is_dir():
                shutil.copytree(item, dest, symlinks=False)
            else:
                shutil.copy2(item, dest)

        bands: List[Dict[str, Any]] = json.loads((staging_dir / "bands.json").read_text(encoding="utf-8"))
        registry: Dict[str, Any] = json.loads((staging_dir / "id_registry.json").read_text(encoding="utf-8"))
        bands_by_id = {b["bandId"]: b for b in bands}
        reg_by_id = {b["bandId"]: b for b in registry["bands"]}

        applied_ids: List[str] = []

        def _merge_proposal_into_package(prop: Dict[str, Any], allow_add_if_missing: bool) -> bool:
            bid = str(prop["bandId"])
            prof = prop["proposedProfile"]
            review = prop["review"]
            approved_sha = str(review["approvedContentSha256"])
            verified_at = str(review["reviewedAt"])

            existing_band = bands_by_id.get(bid)
            if existing_band is None:
                if not allow_add_if_missing:
                    return False
                existing_band = {
                    "bandId": bid,
                    "name": prof["name"],
                    "alternativeNames": [],
                    "country": None,
                    "countryCode": None,
                    "foundedYear": None,
                    "genre": None,
                    "subgenres": [],
                    "description": None,
                    "trivia": None,
                    "spotifyUrl": None,
                    "spotifyId": None,
                    "musicBrainzId": None,
                    "wikidataId": None,
                    "logoUrl": None,
                    "images": [],
                    "sources": [],
                }
                bands.append(existing_band)
                bands_by_id[bid] = existing_band

            # Apply approved profile fields without changing bandId
            existing_band["name"] = prof["name"]
            existing_band["alternativeNames"] = _dedupe_preserve_order(
                list(existing_band.get("alternativeNames") or []) + list(prof.get("alternativeNames") or [])
            )
            existing_band["country"] = prof.get("country")
            existing_band["countryCode"] = prof.get("countryCode")
            existing_band["foundedYear"] = prof.get("foundedYear")
            existing_band["genre"] = prof.get("genre")
            existing_band["subgenres"] = list(prof.get("subgenres") or [])
            existing_band["description"] = prof.get("description")
            existing_band["trivia"] = prof.get("trivia")
            existing_band["musicBrainzId"] = prof.get("musicBrainzId")
            existing_band["wikidataId"] = prof.get("wikidataId")

            # Spotify trust chain: emit spotifyVerification ONLY when verified & approved!
            sp_status = str(prof.get("spotifyStatus") or prop.get("spotifyStatus") or "NONE")
            sp_id = prof.get("spotifyId")
            sp_url = prof.get("spotifyUrl")
            if sp_status in ("VERIFIED_CANDIDATE", "VERIFIED_MANUAL") and sp_id and sp_url:
                existing_band["spotifyId"] = sp_id
                existing_band["spotifyUrl"] = sp_url
                sp_ver: Dict[str, Any] = {
                    "status": "VERIFIED",
                    "verifiedBandId": bid,
                    "verifiedSpotifyId": sp_id,
                    "verifiedAt": verified_at,
                    "approvalSha256": approved_sha,
                    "sourceUrl": prof.get("spotifySourceUrl") or sp_url,
                }
                existing_band["spotifyVerification"] = sp_ver
            else:
                existing_band["spotifyId"] = None
                existing_band["spotifyUrl"] = None
                existing_band.pop("spotifyVerification", None)

            # Merge provenance sources safely
            merged_sources = list(existing_band.get("sources") or [])
            seen_src_keys = {(s.get("sourceId"), s.get("url")) for s in merged_sources}
            for src in prof.get("sources") or []:
                skey = (src.get("sourceId"), src.get("url"))
                if skey not in seen_src_keys:
                    merged_sources.append(copy.deepcopy(src))
                    seen_src_keys.add(skey)
            existing_band["sources"] = merged_sources

            # Sync Central ID Registry
            reg_entry = reg_by_id.get(bid)
            if reg_entry is None:
                reg_entry = {
                    "bandId": bid,
                    "canonicalName": prof["name"],
                    "knownAliases": list(existing_band["alternativeNames"]),
                    "internalSourceKey": f"src_phase09c_{bid}",
                    "requiresManualReview": False,
                }
                registry["bands"].append(reg_entry)
                reg_by_id[bid] = reg_entry
            else:
                reg_entry["knownAliases"] = _dedupe_preserve_order(
                    list(reg_entry.get("knownAliases") or []) + list(existing_band["alternativeNames"])
                )
            if existing_band.get("musicBrainzId"):
                reg_entry["musicBrainzId"] = existing_band["musicBrainzId"]
            if existing_band.get("wikidataId"):
                reg_entry["wikidataId"] = existing_band["wikidataId"]
            if existing_band.get("spotifyId"):
                reg_entry["spotifyId"] = existing_band["spotifyId"]
            return True

        # Preserve previously APPLIED proposals first so repeated runs remain idempotent
        for prop in previously_applied_to_preserve:
            bid = str(prop["bandId"])
            _merge_proposal_into_package(
                prop,
                allow_add_if_missing=(add_missing_bands or bid in existing_output_band_ids),
            )

        for prop in newly_approved_to_apply:
            bid = str(prop["bandId"])
            if _merge_proposal_into_package(prop, allow_add_if_missing=add_missing_bands):
                applied_ids.append(bid)
            else:
                skipped.append(bid)

        (staging_dir / "bands.json").write_bytes(canonical_json_bytes(bands))
        (staging_dir / "id_registry.json").write_bytes(canonical_json_bytes(registry))

        val_report = validate_package_directory(
            package_dir=staging_dir,
            schema_dir=schema_dir,
            allow_signed_index_files=False,
        )
        if not val_report.is_valid:
            raise ResearchError(
                "Validierung nach Übernahme freigegebener Bandprofile fehlgeschlagen: "
                + "; ".join(val_report.errors)
            )

        # Transactional swap: keep backup of previous valid output and restore on failure
        backup_dir: Optional[Path] = None
        if output_package_dir.exists():
            backup_placeholder = Path(
                tempfile.mkdtemp(prefix=".rhz_research_backup_", dir=str(output_package_dir.parent))
            )
            backup_placeholder.rmdir()
            backup_dir = backup_placeholder
            shutil.move(str(output_package_dir), str(backup_dir))

        try:
            shutil.move(str(staging_dir), str(output_package_dir))
        except Exception:
            if backup_dir is not None and backup_dir.exists() and not output_package_dir.exists():
                try:
                    shutil.move(str(backup_dir), str(output_package_dir))
                except Exception:
                    pass
            raise
        else:
            if backup_dir is not None and backup_dir.exists():
                shutil.rmtree(backup_dir, ignore_errors=True)

        if mark_applied_in_store and applied_ids:
            ts = utc_now_iso(now_iso)
            for bid in applied_ids:
                proposals[bid]["status"] = "APPLIED"
                proposals[bid]["lastUpdatedAt"] = ts
            save_proposal_store(store_path, store, now_iso=ts)

        return ApplyResult(
            applied_band_ids=applied_ids,
            skipped_band_ids=skipped,
            rejected_errors=[],
            output_dir=output_package_dir,
            validation_report=val_report,
        )
    finally:
        if staging_dir.exists():
            shutil.rmtree(staging_dir, ignore_errors=True)


# ---------------------------------------------------------------------------
# Phase 09D: Vorbereitung der Bild- & Lizenz-Recherche-Schnittstelle
# (Erzeugt prüfbare Bildvorschläge; niemals automatische Freigabe/Publikation)
# ---------------------------------------------------------------------------


@dataclass(frozen=True)
class ImageResearchCandidate:
    """Strukturierter Bild- & Lizenz-Recherchevorschlag für den manuellen Prüf- und Freigabeprozess."""

    band_id: str
    band_name: str
    image_id: str
    title: str
    caption: str
    author: str
    source_url: str
    image_url: str
    license_name: str
    spdx_id: str
    license_url: str
    attribution_text: str
    modification_notice: Optional[str] = None
    local_asset_path: Optional[str] = None
    checksum_sha256: Optional[str] = None
    mime_type: Optional[str] = None
    width: Optional[int] = None
    height: Optional[int] = None
    file_size_bytes: Optional[int] = None
    focal_bias_y: Optional[float] = None
    image_type: str = "PHOTO"
    is_auto_publishable: bool = False  # Bewusste Sicherheitssperre: Bildvorschläge erfordern stets manuelle Freigabe

    def to_unapproved_band_image_dict(self) -> Dict[str, Any]:
        """Erzeugt einen Schema-konformen unfreigegebenen Bildvorschlag (ohne mediaVerification)."""
        return {
            "imageId": self.image_id,
            "imageType": self.image_type,
            "url": self.image_url,
            "title": self.title,
            "caption": self.caption,
            "author": self.author,
            "sourceUrl": self.source_url,
            "localAssetPath": self.local_asset_path,
            "checksum": self.checksum_sha256,
            "mimeType": self.mime_type,
            "width": self.width,
            "height": self.height,
            "fileSizeBytes": self.file_size_bytes,
            "focalBiasY": self.focal_bias_y,
            "license": {
                "licenseName": self.license_name,
                "spdxId": self.spdx_id,
                "url": self.license_url,
                "attributionText": self.attribution_text,
                "modificationNotice": self.modification_notice,
            },
        }


def evaluate_image_candidate_for_review(candidate: ImageResearchCandidate) -> Tuple[bool, List[str]]:
    """
    Prüft vorab, ob ein recherchierter Bildkandidat alle fachlichen, lizenzrechtlichen und
    technischen Voraussetzungen für eine manuelle Freigabe erfüllt.
    Führt KEINE automatische Freigabe durch.
    """
    issues: List[str] = []
    if candidate.is_auto_publishable:
        issues.append("Sicherheitsverstoß: Bildkandidaten dürfen niemals als automatisch veröffentlichbar markiert sein.")
    if candidate.image_type not in ("PHOTO", "BANNER", "LOGO"):
        issues.append(f"Ungültiger imageType: {candidate.image_type!r}")
    if not is_safe_image_url(candidate.image_url):
        issues.append(f"Unsichere Bild-URL: {candidate.image_url!r}")
    if not is_safe_image_url(candidate.source_url):
        issues.append(f"Unsichere Quell-URL: {candidate.source_url!r}")
    license_dict = {
        "licenseName": candidate.license_name,
        "spdxId": candidate.spdx_id,
        "url": candidate.license_url,
        "attributionText": candidate.attribution_text,
        "modificationNotice": candidate.modification_notice,
    }
    if not is_license_complete_for_approval(license_dict, candidate.author, candidate.source_url):
        issues.append(
            "Lizenz- oder Urheberangaben unvollständig bzw. unzulässig "
            "(z. B. generisches 'Attribution' ohne standardisierte SPDX-/Lizenz-URL)."
        )
    if candidate.local_asset_path and not is_allowed_binary_media_path(candidate.local_asset_path):
        issues.append(f"Unzulässiger localAssetPath: {candidate.local_asset_path!r}")
    if not candidate.checksum_sha256 or not HEX64_RE.match(candidate.checksum_sha256):
        issues.append("Gültige 64-stellige SHA-256-Prüfsumme der tatsächlichen Bilddatei fehlt.")
    if candidate.width is not None and not (1 <= candidate.width <= 2048):
        issues.append(f"Bildbreite außerhalb 1..2048 px: {candidate.width}")
    if candidate.height is not None and not (1 <= candidate.height <= 2048):
        issues.append(f"Bildhöhe außerhalb 1..2048 px: {candidate.height}")
    if candidate.file_size_bytes is not None and not (1 <= candidate.file_size_bytes <= 2 * 1024 * 1024):
        issues.append(f"Dateigröße außerhalb 1..2097152 Bytes: {candidate.file_size_bytes}")
    return len(issues) == 0, issues


def build_verified_media_entry(
    candidate: ImageResearchCandidate,
    verified_at: Optional[str] = None,
    allow_future_override: bool = False,
) -> Dict[str, Any]:
    """
    Erzeugt nach ausdrücklicher manueller Rechte- und Sichtprüfung einen vollständig
    inhaltsgebundenen `BandImage`-Eintrag inklusive `mediaVerification` (`status = VERIFIED`).

    `verified_at` wird standardmäßig aus der echten UTC-Systemzeit (`datetime.now(timezone.utc)`)
    erzeugt und gegen fehlende Zeitzonen-Umrechnung (Zukunfts-Zeitstempel) abgesichert.
    """
    ok, issues = evaluate_image_candidate_for_review(candidate)
    if not ok:
        raise ProposalApprovalError(
            "Bildkandidat kann nicht freigegeben werden: " + "; ".join(issues)
        )
    ts = utc_now_iso(verified_at)
    if not allow_future_override:
        ts_ok, ts_err = is_plausible_real_utc_timestamp(ts)
        if not ts_ok:
            raise ProposalApprovalError(ts_err or f"Ungültiger verifiedAt-Zeitstempel: '{ts}'")
    entry = candidate.to_unapproved_band_image_dict()
    approval_hash = compute_media_approval_sha256(candidate.band_id, entry)
    entry["mediaVerification"] = {
        "status": "VERIFIED",
        "verifiedBandId": candidate.band_id,
        "verifiedImageId": candidate.image_id,
        "verifiedSha256": str(candidate.checksum_sha256).lower(),
        "verifiedAt": ts,
        "approvalSha256": approval_hash,
        "sourceUrl": candidate.source_url,
    }
    return entry


def build_revoked_media_entry(
    existing_image: Dict[str, Any],
    band_id: str,
    revocation_reason: str,
    revoked_at: Optional[str] = None,
) -> Dict[str, Any]:
    """
    Markiert ein zuvor freigegebenes Bandbild verbindlich als widerrufen (`status = REVOKED`),
    sodass die App es sofort sperrt und aus RAM, Temp-Cache und Offline-Speicher entfernt.
    """
    if not (revocation_reason or "").strip():
        raise ProposalApprovalError("Widerruf erfordert eine nachvollziehbare Begründung.")
    ts = utc_now_iso(revoked_at)
    revoked = copy.deepcopy(existing_image)
    old_ver = revoked.get("mediaVerification") or {}
    img_sha = str(revoked.get("checksum") or old_ver.get("verifiedSha256") or "").lower()
    if not HEX64_RE.match(img_sha):
        raise ProposalApprovalError("Widerruf erfordert eine gültige SHA-256-Prüfsumme des Bildes.")
    approval_hash = str(old_ver.get("approvalSha256") or compute_media_approval_sha256(band_id, revoked))
    revoked["localAssetPath"] = None
    revoked["mediaVerification"] = {
        "status": "REVOKED",
        "verifiedBandId": band_id,
        "verifiedImageId": str(revoked.get("imageId") or ""),
        "verifiedSha256": img_sha,
        "verifiedAt": str(old_ver.get("verifiedAt") or ts),
        "approvalSha256": approval_hash,
        "sourceUrl": old_ver.get("sourceUrl") or revoked.get("sourceUrl"),
        "revokedAt": ts,
        "revocationReason": revocation_reason.strip(),
    }
    return revoked

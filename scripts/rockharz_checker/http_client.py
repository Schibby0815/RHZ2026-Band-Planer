"""Hardened HTTP client with allowlist, redirect guard, robots.txt compliance, and size limits."""

from __future__ import annotations

import hashlib
import json
import ssl
import time
import urllib.error
import urllib.parse
import urllib.request
import urllib.robotparser
from dataclasses import dataclass
from pathlib import Path
from typing import Any, Callable, Dict, Optional, Protocol

from .config import (
    ALLOWED_HOSTS,
    ALLOWED_SCHEMES,
    CheckerConfig,
    ROBOTS_TXT_URL,
)


class FetchError(Exception):
    """Raised when an HTTP fetch fails or violates security constraints."""


class DisallowedUrlError(FetchError):
    """Raised when a URL or redirect target violates the official host/scheme allowlist."""


class RobotsDisallowedError(FetchError):
    """Raised when robots.txt forbids accessing the requested path."""


class ResponseTooLargeError(FetchError):
    """Raised when an HTTP response exceeds the configured byte cap."""


@dataclass(frozen=True)
class FetchResponse:
    url: str
    final_url: str
    status_code: int
    content_type: str
    body_text: str


class Fetcher(Protocol):
    def fetch_text(self, url: str, expect_json: bool = False) -> FetchResponse:
        ...

    def fetch_json(self, url: str) -> tuple[FetchResponse, Any]:
        ...


def validate_official_url(url: str) -> urllib.parse.ParseResult:
    """Strictly validates that a URL uses HTTPS, an allowlisted official host, and no credentials."""
    if not url or any(ch.isspace() for ch in url):
        raise DisallowedUrlError(f"Ungültige oder leerzeichenhaltige URL abgelehnt: {url!r}")

    parsed = urllib.parse.urlsplit(url)
    scheme = (parsed.scheme or "").lower()
    if scheme not in ALLOWED_SCHEMES:
        raise DisallowedUrlError(f"Unzulässiges URL-Schema '{scheme}' (erlaubt: https): {url}")

    if parsed.username is not None or parsed.password is not None:
        raise DisallowedUrlError(f"URL mit eingebetteten Zugangsdaten abgelehnt: {url}")

    hostname = (parsed.hostname or "").lower()
    if hostname not in ALLOWED_HOSTS:
        raise DisallowedUrlError(
            f"Host '{hostname}' ist nicht in der offiziellen Allowlist {sorted(ALLOWED_HOSTS)}: {url}"
        )

    if parsed.port is not None and parsed.port != 443:
        raise DisallowedUrlError(f"Unzulässiger Port {parsed.port} für HTTPS-Quelle: {url}")

    if ".." in parsed.path.split("/"):
        raise DisallowedUrlError(f"Path-Traversal in URL-Pfad abgelehnt: {url}")

    return parsed


class _AllowlistedRedirectHandler(urllib.request.HTTPRedirectHandler):
    def __init__(self, max_redirects: int, check_redirect=None) -> None:
        super().__init__()
        self._max_redirects = max_redirects
        self._check_redirect = check_redirect

    def redirect_request(self, req, fp, code, msg, headers, newurl):
        redirect_count = getattr(req, "_rhz_redirect_count", 0) + 1
        if redirect_count > self._max_redirects:
            raise DisallowedUrlError(
                f"Maximale Weiterleitungsanzahl ({self._max_redirects}) überschritten bei: {newurl}"
            )
        resolved = urllib.parse.urljoin(req.full_url, newurl)
        validate_official_url(resolved)
        if self._check_redirect is not None:
            self._check_redirect(resolved)
        new_req = super().redirect_request(req, fp, code, msg, headers, resolved)
        if new_req is not None:
            if req.get_method() == "HEAD":
                new_req.method = "HEAD"
            new_req._rhz_redirect_count = redirect_count
        return new_req


class CheckedSources:
    """Track requests independently of parsing so failures retain their source URL."""

    def __init__(self, fetcher: Fetcher):
        self.fetcher = fetcher
        self.requests: list[dict] = []

    def fetch_json(self, url: str) -> tuple[FetchResponse, Any]:
        try:
            response, rows = self.fetcher.fetch_json(url)
            if not isinstance(rows, list) or any(
                not isinstance(row, dict)
                or not isinstance(row.get("content"), dict)
                or not isinstance(row["content"].get("rendered"), str)
                or not isinstance(row.get("title"), dict)
                or not isinstance(row["title"].get("rendered"), str)
                for row in rows
            ):
                raise FetchError(f"Unerwartete WordPress-Datenstruktur bei {url}")
            for row in rows:
                if row.get("link"):
                    validate_official_url(row["link"])
        except (FetchError, ValueError, TypeError) as exc:
            self.requests.append({"url": url, "error": str(exc)})
            raise FetchError(f"{url}: {exc}") from exc
        self.requests.append({"url": response.final_url, "status": response.status_code})
        return response, rows


class SafeHttpFetcher:
    """Polite, allowlisted, robots.txt-compliant HTTPS fetcher."""

    def __init__(
        self,
        config: CheckerConfig = CheckerConfig(),
        sleep_fn: Callable[[float], None] = time.sleep,
    ) -> None:
        self._config = config
        self._sleep = sleep_fn
        self._ssl_ctx = ssl.create_default_context()
        self._opener = urllib.request.build_opener(
            _AllowlistedRedirectHandler(config.max_redirects, self._check_robots),
            urllib.request.HTTPSHandler(context=self._ssl_ctx),
        )
        self._last_request_monotonic: Optional[float] = None
        self._robots_parser: Optional[urllib.robotparser.RobotFileParser] = None
        self._robots_loaded = False

    def _polite_wait(self) -> None:
        if self._last_request_monotonic is not None and self._config.polite_delay_seconds > 0:
            elapsed = time.monotonic() - self._last_request_monotonic
            remaining = self._config.polite_delay_seconds - elapsed
            if remaining > 0:
                self._sleep(remaining)
        self._last_request_monotonic = time.monotonic()

    def _ensure_robots_loaded(self) -> None:
        if self._robots_loaded or not self._config.respect_robots_txt:
            return
        self._robots_loaded = True
        try:
            resp = self._fetch_raw(ROBOTS_TXT_URL, skip_robots=True)
            rp = urllib.robotparser.RobotFileParser()
            rp.set_url(ROBOTS_TXT_URL)
            rp.parse(resp.body_text.splitlines())
            self._robots_parser = rp
        except FetchError:
            # Conservative fallback: if robots.txt cannot be loaded due to transient network error,
            # propagate error so checker aborts cleanly instead of ignoring robots.txt.
            self._robots_loaded = False
            raise

    def _check_robots(self, url: str) -> None:
        if not self._config.respect_robots_txt:
            return
        self._ensure_robots_loaded()
        if self._robots_parser is not None:
            if not self._robots_parser.can_fetch(self._config.user_agent, url):
                raise RobotsDisallowedError(
                    f"Zugriff durch robots.txt untersagt für User-Agent '{self._config.user_agent}': {url}"
                )

    def _read_bounded(self, resp: Any, url: str) -> bytes:
        chunks = []
        total = 0
        limit = self._config.max_response_bytes
        while True:
            chunk = resp.read(65536)
            if not chunk:
                break
            total += len(chunk)
            if total > limit:
                raise ResponseTooLargeError(
                    f"Antwort von {url} überschreitet das Limit von {limit} Bytes."
                )
            chunks.append(chunk)
        return b"".join(chunks)

    def attachment_revision(self, url: str) -> Optional[str]:
        validate_official_url(url)
        self._check_robots(url)
        self._polite_wait()
        request = urllib.request.Request(url, method="HEAD", headers={"User-Agent": self._config.user_agent})
        try:
            with self._opener.open(request, timeout=self._config.timeout_seconds) as response:
                validate_official_url(response.geturl())
                etag = response.headers.get("ETag")
                modified = response.headers.get("Last-Modified")
                if not etag and not modified:
                    return None
                validators = (etag, modified, response.headers.get("Content-Length"))
                return hashlib.sha256(json.dumps(validators).encode()).hexdigest()
        except (urllib.error.URLError, OSError) as exc:
            raise FetchError("Anhang-Metadaten nicht abrufbar.") from exc

    def _fetch_raw(self, url: str, skip_robots: bool = False) -> FetchResponse:
        validate_official_url(url)
        if not skip_robots:
            self._check_robots(url)

        last_err: Optional[Exception] = None
        attempts = max(1, self._config.max_retries + 1)

        for attempt in range(attempts):
            self._polite_wait()
            req = urllib.request.Request(
                url,
                headers={
                    "User-Agent": self._config.user_agent,
                    "Accept": "application/json, application/xml, text/html;q=0.9, text/plain;q=0.8",
                    "Accept-Language": "de-DE,de;q=0.9,en;q=0.5",
                },
                method="GET",
            )
            try:
                with self._opener.open(req, timeout=self._config.timeout_seconds) as resp:
                    final_url = resp.geturl()
                    validate_official_url(final_url)
                    content_length_hdr = resp.headers.get("Content-Length")
                    if content_length_hdr is not None:
                        try:
                            declared = int(content_length_hdr)
                            if declared > self._config.max_response_bytes:
                                raise ResponseTooLargeError(
                                    f"Content-Length ({declared} Bytes) überschreitet Limit für {url}"
                                )
                        except ValueError:
                            pass
                    raw = self._read_bounded(resp, url)
                    try:
                        text = raw.decode("utf-8")
                    except UnicodeDecodeError as exc:
                        raise FetchError(f"Ungültige UTF-8-Antwort von {url}: {exc}") from exc
                    return FetchResponse(
                        url=url,
                        final_url=final_url,
                        status_code=getattr(resp, "status", 200),
                        content_type=resp.headers.get("Content-Type", ""),
                        body_text=text,
                    )
            except (DisallowedUrlError, RobotsDisallowedError, ResponseTooLargeError):
                raise
            except urllib.error.HTTPError as exc:
                status = exc.code
                if status in (429, 500, 502, 503, 504) and attempt + 1 < attempts:
                    last_err = FetchError(f"HTTP {status} von {url}")
                    self._sleep(self._config.backoff_seconds * (2 ** attempt))
                    continue
                raise FetchError(f"HTTP-Fehler {status} beim Abruf von {url}: {exc.reason}") from exc
            except (urllib.error.URLError, TimeoutError, OSError) as exc:
                last_err = FetchError(f"Netzwerkfehler beim Abruf von {url}: {exc}")
                if attempt + 1 < attempts:
                    self._sleep(self._config.backoff_seconds * (2 ** attempt))
                    continue
                raise last_err from exc

        raise last_err or FetchError(f"Unbekannter Fehler beim Abruf von {url}")

    def fetch_text(self, url: str, expect_json: bool = False) -> FetchResponse:
        resp = self._fetch_raw(url)
        if not resp.body_text.strip():
            raise FetchError(f"Leere Antwort von {url}")
        if expect_json and "json" not in resp.content_type.lower():
            # Allow strict JSON parsing check to verify format, but warn/reject HTML error pages
            stripped = resp.body_text.lstrip()
            if not (stripped.startswith("{") or stripped.startswith("[")):
                raise FetchError(
                    f"Erwartetes JSON-Format, aber Content-Type '{resp.content_type}' erhalten von {url}"
                )
        return resp

    def fetch_json(self, url: str) -> tuple[FetchResponse, Any]:
        resp = self.fetch_text(url, expect_json=True)
        try:
            data = json.loads(resp.body_text)
        except json.JSONDecodeError as exc:
            raise FetchError(f"Ungültiges JSON von {url}: {exc}") from exc
        return resp, data


class FixtureFetcher:
    """Offline deterministic fetcher reading URL -> file mappings from a fixture directory."""

    def __init__(self, fixture_dir: Path, config: CheckerConfig = CheckerConfig()) -> None:
        self._fixture_dir = Path(fixture_dir)
        self._config = config
        index_path = self._fixture_dir / "index.json"
        if not index_path.is_file():
            raise FetchError(f"Fixture-Index fehlt: {index_path}")
        self._index: Dict[str, Any] = json.loads(index_path.read_text(encoding="utf-8"))

    def fetch_text(self, url: str, expect_json: bool = False) -> FetchResponse:
        validate_official_url(url)
        entry = self._index.get(url)
        if entry is None:
            raise FetchError(f"HTTP-Fehler 404 (Fixture nicht vorhanden) für {url}")
        if isinstance(entry, dict) and entry.get("error"):
            raise FetchError(str(entry["error"]))
        if isinstance(entry, dict) and entry.get("redirect_to"):
            validate_official_url(str(entry["redirect_to"]))
        rel_file = entry["file"] if isinstance(entry, dict) else str(entry)
        target = (self._fixture_dir / rel_file).resolve()
        base = self._fixture_dir.resolve()
        if not target.is_relative_to(base):
            raise FetchError(f"Ungültiger Fixture-Pfad außerhalb des Verzeichnisses: {rel_file}")
        raw = target.read_bytes()
        if len(raw) > self._config.max_response_bytes:
            raise ResponseTooLargeError(f"Fixture-Datei überschreitet Größenlimit: {rel_file}")
        text = raw.decode("utf-8")
        if not text.strip():
            raise FetchError(f"Leere Fixture-Antwort für {url}")
        ct = entry.get("content_type", "application/json" if expect_json else "text/html") if isinstance(entry, dict) else (
            "application/json" if expect_json else "text/html"
        )
        status = entry.get("status", 200) if isinstance(entry, dict) else 200
        if status >= 400:
            raise FetchError(f"HTTP-Fehler {status} für {url}")
        return FetchResponse(url=url, final_url=url, status_code=status, content_type=ct, body_text=text)

    def fetch_json(self, url: str) -> tuple[FetchResponse, Any]:
        resp = self.fetch_text(url, expect_json=True)
        try:
            data = json.loads(resp.body_text)
        except json.JSONDecodeError as exc:
            raise FetchError(f"Ungültiges JSON in Fixture für {url}: {exc}") from exc
        return resp, data

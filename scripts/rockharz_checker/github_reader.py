"""Bounded GET-only GitHub REST transport. Credentials never accompany a storage redirect."""
import json
import os
import subprocess
import time
from urllib.error import HTTPError, URLError
from urllib.parse import urlsplit
from urllib.request import build_opener, HTTPRedirectHandler, Request


class EvidenceError(ValueError):
    """The evidence is unavailable, incomplete or contradicts the selected identity."""


def field(obj, key, kind):
    if not isinstance(obj, dict) or type(obj.get(key)) is not kind:
        raise EvidenceError(f"Feld {key} fehlt oder hat einen ungültigen JSON-Typ.")
    return obj[key]


def integer(obj, key, minimum=1):
    value = field(obj, key, int)
    if value < minimum:
        raise EvidenceError(f"Feld {key} unterschreitet den zulässigen Mindestwert.")
    return value


def parse_json(raw):
    def unique(pairs):
        obj = {}
        for key, value in pairs:
            if key in obj:
                raise EvidenceError("Doppelter JSON-Schlüssel.")
            obj[key] = value
        return obj

    def invalid_constant(_):
        raise EvidenceError("Ungültige JSON-Zahl.")

    try:
        return json.loads(raw, object_pairs_hook=unique, parse_constant=invalid_constant)
    except EvidenceError:
        raise
    except (ValueError, RecursionError) as exc:
        raise EvidenceError("Ungültiges JSON-Dokument oder ungültige Textkodierung.") from exc


class StorageRedirect(HTTPRedirectHandler):
    def redirect_request(self, req, fp, code, msg, headers, newurl):
        url = urlsplit(newurl)
        host = url.hostname or ""
        if (url.scheme != "https" or url.username or url.password or url.port not in (443, None)
                or not (host.endswith(".blob.core.windows.net") or host.endswith(".githubusercontent.com")
                        or host == "github.com" or host.endswith(".actions.githubusercontent.com"))):
            raise EvidenceError("Nicht zugelassenes GitHub-Downloadziel.")
        new = super().redirect_request(req, fp, code, msg, headers, newurl)
        if new:
            new.remove_header("Authorization")
        return new


def existing_credential():
    value = os.getenv("GH_TOKEN") or os.getenv("GITHUB_TOKEN")
    if value:
        return value
    env = {**os.environ, "GIT_TERMINAL_PROMPT": "0", "GCM_INTERACTIVE": "Never"}
    p = subprocess.run(["git", "-c", "credential.interactive=false", "credential", "fill"],
                       input="protocol=https\nhost=github.com\n\n", capture_output=True,
                       text=True, timeout=15, env=env)
    if p.returncode == 0:
        return dict(line.split("=", 1) for line in p.stdout.splitlines() if "=" in line).get("password")
    return None


class Reader:
    def __init__(self, token=None, opener=None, pause=time.sleep):
        self.token = token
        self.open = (opener or build_opener(StorageRedirect())).open
        self.pause = pause

    def raw(self, route, limit=8 << 20):
        if not route.startswith("repos/") or any(c in route for c in ("..", "#", "\\", "\n", "\r", "://")):
            raise EvidenceError("Ungültiger API-Pfad.")
        request = Request("https://api.github.com/" + route, headers={"Accept": "application/vnd.github+json",
                          "User-Agent": "RHZ-provenance-readonly", "X-GitHub-Api-Version": "2022-11-28"})
        if self.token:
            request.add_unredirected_header("Authorization", "Bearer " + self.token)
        for attempt in range(3):
            try:
                with self.open(request, timeout=15) as response:
                    data = response.read(limit + 1)
                if len(data) > limit:
                    raise EvidenceError("Antwort überschreitet die Größenbegrenzung.")
                return data
            except HTTPError as exc:
                if exc.code not in (502, 503, 504) or attempt == 2:
                    raise EvidenceError(f"GitHub-GET meldet HTTP {exc.code}.") from None
            except (TimeoutError, URLError, ConnectionError) as exc:
                if attempt == 2:
                    raise EvidenceError(f"GitHub nach drei Versuchen unerreichbar ({type(exc).__name__}).") from None
            self.pause(attempt + 1)

    def json(self, route):
        return parse_json(self.raw(route))

    def pages(self, route, field):
        items = []
        for page in range(1, 101):
            sep = "&" if "?" in route else "?"
            obj = self.json(f"{route}{sep}per_page=100&page={page}")
            if not isinstance(obj, dict) or not isinstance(obj.get(field), list):
                raise EvidenceError("Ungültige GitHub-Liste.")
            total = integer(obj, "total_count", minimum=0)
            chunk = obj[field]
            items.extend(chunk)
            if len(items) == total and len({integer(i, "id") for i in items}) == len(items):
                return items
            if len(chunk) < 100:
                break
        raise EvidenceError("Unvollständige oder während des Lesens geänderte GitHub-Liste.")

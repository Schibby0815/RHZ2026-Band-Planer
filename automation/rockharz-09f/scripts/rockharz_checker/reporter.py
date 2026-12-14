"""JSON and Markdown reporting for ROCKHARZ data checker runs."""

from __future__ import annotations

import html
import json
from urllib.parse import urlsplit
from pathlib import Path
from typing import Any, Dict, List, Optional

from .diff_engine import DiffOutcome
from .models import CheckerStatus, OfficialSnapshot
from .validator import ValidationReport


def build_report_payload(
    status: CheckerStatus,
    dry_run: bool,
    snapshot: Optional[OfficialSnapshot] = None,
    diff_outcome: Optional[DiffOutcome] = None,
    validation_report: Optional[ValidationReport] = None,
    baseline_guard_report: Optional[ValidationReport] = None,
    candidate_dir: Optional[Path] = None,
    error_message: Optional[str] = None,
) -> Dict[str, Any]:
    has_valid_candidate = candidate_dir is not None and diff_outcome is not None and diff_outcome.has_changes
    return {
        "mode": "DRY_RUN" if dry_run else "CANDIDATE_ONLY",
        "autoPublishEnabled": False,
        "status": status.to_dict(),
        "timestamps": {
            "lastCheck": status.last_check_at,
            "lastSuccessfulCheck": status.last_successful_check_at,
            "lastDataChange": status.last_data_change_at,
            "lastPublication": status.last_published_at,
        },
        "targetYear": snapshot.target_year if snapshot else status.target_year,
        "yearDeterminationSource": snapshot.year_source if snapshot else None,
        "sourcesChecked": snapshot.sources_checked if snapshot else [],
        "hasChanges": diff_outcome.has_changes if diff_outcome else False,
        "baselineDataVersion": diff_outcome.baseline_data_version if diff_outcome else status.baseline_data_version,
        "candidateDataVersion": diff_outcome.candidate_data_version if diff_outcome else status.candidate_data_version,
        "candidatePublishedAt": None,
        "changesCount": len(diff_outcome.changes) if diff_outcome else 0,
        "changes": [c.to_report_dict() for c in diff_outcome.changes] if diff_outcome else [],
        "metadataChangesCount": len(diff_outcome.metadata_changes) if diff_outcome else 0,
        "metadataChanges": [m.to_report_dict() for m in diff_outcome.metadata_changes] if diff_outcome else [],
        "reviewHintsCount": len(diff_outcome.review_hints) if diff_outcome else (
            len(snapshot.review_hints) if snapshot else 0
        ),
        "reviewHints": [
            h.to_dict()
            for h in (diff_outcome.review_hints if diff_outcome else (snapshot.review_hints if snapshot else []))
        ],
        "candidatePackageDir": str(candidate_dir) if has_valid_candidate else None,
        "candidateChecksumsSha256": diff_outcome.candidate_checksums if has_valid_candidate else {},
        "integrityNote": (
            "SHA-256-Prüfsummen sichern ausschließlich die technische Datei-Integrität und stellen "
            "keinen kryptografischen Authentizitätsnachweis des Herausgebers dar. "
            "manifest.json bindet aktuell nur Jahresdateien; eine spätere Signierung (Phase 08) "
            "erfordert einen vollständigen signierten Paketindex über alle Paketdateien."
        ),
        "validation": {
            "packageValid": validation_report.is_valid if validation_report else None,
            "packageErrors": validation_report.errors if validation_report else [],
            "packageWarnings": validation_report.warnings if validation_report else [],
            "baselineGuardValid": baseline_guard_report.is_valid if baseline_guard_report else None,
            "baselineGuardErrors": baseline_guard_report.errors if baseline_guard_report else [],
        },
        "error": error_message,
    }


def render_markdown_report(payload: Dict[str, Any]) -> str:
    def display(value, key=""):
        if isinstance(value, dict):
            return {k: display(v, k) for k, v in value.items()}
        if isinstance(value, list):
            return [display(v) for v in value]
        if isinstance(value, str):
            if key in ("url", "sourceUrl"):
                u = urlsplit(value)
                if u.scheme != "https" or u.hostname != "www.rockharz-festival.com":
                    return None
                return value.replace("(", "%28").replace(")", "%29")
            value = html.escape(" ".join(value.splitlines()))
            return "".join(f"&#{ord(c)};" if c in "|[]()*`@!" else c for c in value)
        return value

    payload = display(payload)
    lines: List[str] = []
    ts = payload["timestamps"]
    lines.append("# ROCKHARZ Datenchecker – Prüf- und Änderungsbericht")
    lines.append("")
    lines.append(f"- **Modus:** `{payload['mode']}` (Automatische Veröffentlichung: deaktiviert)")
    lines.append(f"- **Ergebnis:** `{payload['status']['lastResult']}`")
    lines.append(
        f"- **Zieljahr:** `{payload['targetYear']}` "
        f"(Bestimmung: {payload.get('yearDeterminationSource') or 'n/a'})"
    )
    lines.append(
        f"- **Datenversion:** Baseline `v{payload.get('baselineDataVersion')}` -> "
        f"Kandidat `v{payload.get('candidateDataVersion')}` (Kandidat unveröffentlicht, `publishedAt = null`)"
    )
    lines.append("")
    lines.append("## Zeitstempel")
    lines.append("")
    lines.append("| Kennzahl | Zeitstempel (UTC) |")
    lines.append("| :--- | :--- |")
    lines.append(f"| Letzte Prüfung | `{ts.get('lastCheck') or '—'}` |")
    lines.append(f"| Letzte erfolgreiche Prüfung | `{ts.get('lastSuccessfulCheck') or '—'}` |")
    lines.append(f"| Letzte tatsächliche Datenänderung | `{ts.get('lastDataChange') or '—'}` |")
    lines.append(f"| Letzte Veröffentlichung | `{ts.get('lastPublication') or '—'}` |")
    lines.append("")

    if payload.get("error"):
        lines.append("## Fehlerabbruch")
        lines.append("")
        lines.append(f"> **Fehler:** {payload['error']}")
        lines.append("> Der letzte gültige Datenbestand blieb unverändert erhalten; kein Kandidat erzeugt.")
        lines.append("")

    sources = payload.get("sourcesChecked") or []
    if sources:
        lines.append("## Geprüfte offizielle Quellen")
        lines.append("")
        lines.append("| Quelle | Status | Einträge | Letzte Änderung (WP GMT) |")
        lines.append("| :--- | :--- | :---: | :--- |")
        for s in sources:
            lines.append(
                f"| {s.get('name')} | `{s.get('status')}` | {s.get('itemsParsed', '—')} | "
                f"`{s.get('modifiedGmt') or '—'}` |"
            )
        lines.append("")

    changes = payload.get("changes") or []
    meta_changes = payload.get("metadataChanges") or []
    lines.append(f"## Erkannte Programmänderungen ({len(changes)})")
    lines.append("")
    if not changes:
        if payload.get("error"):
            lines.append("Änderungen konnten nicht verlässlich ermittelt werden.")
        elif payload["status"]["lastResult"] == "MANUAL_SOURCE_REVIEW":
            lines.append("Veröffentlichte Quelle muss redaktionell geprüft werden.")
        else:
            lines.append("Keine automatisch zuordenbare Programmänderung erkannt.")
        lines.append("")
    else:
        lines.append("| Kategorie | Typ | Band / Event | Alt | Neu | Quelle | Erkannt am |")
        lines.append("| :--- | :--- | :--- | :--- | :--- | :--- | :--- |")
        for c in changes:
            src_name = (c.get("source") or {}).get("sourceName") or "—"
            src_url = (c.get("source") or {}).get("url")
            src_cell = f"[{src_name}]({src_url})" if src_url else src_name
            lines.append(
                f"| {c['category']} | `{c['type']}` | {c['bandName']} (`{c.get('eventId') or c.get('bandId')}`) | "
                f"`{c.get('oldValue') or '—'}` | `{c.get('newValue') or '—'}` | {src_cell} | `{c['detectedAt']}` |"
            )
        lines.append("")

    if meta_changes:
        lines.append(f"## Änderungen an Festival-Metadaten / Programmstatus ({len(meta_changes)})")
        lines.append("")
        lines.append("| Kategorie | Feld | Alt | Neu | Quelle | Erkannt am |")
        lines.append("| :--- | :--- | :--- | :--- | :--- | :--- |")
        for m in meta_changes:
            src_name = (m.get("source") or {}).get("sourceName") or "—"
            src_url = (m.get("source") or {}).get("url")
            src_cell = f"[{src_name}]({src_url})" if src_url else src_name
            lines.append(
                f"| {m['category']} | `{m['field']}` | `{m.get('oldValue') or '—'}` | "
                f"`{m.get('newValue') or '—'}` | {src_cell} | `{m['detectedAt']}` |"
            )
        lines.append("")

    hints = payload.get("reviewHints") or []
    lines.append(f"## Prüfhinweise ({len(hints)})")
    lines.append("")
    if not hints:
        lines.append("Keine Prüfhinweise.")
        lines.append("")
    else:
        for h in hints:
            src_part = f" ([Quelle]({h['sourceUrl']}))" if h.get("sourceUrl") else ""
            decision = f" / {h['reviewStatus']}" if h.get("reviewStatus") else ""
            lines.append(f"- **[{h['severity']}{decision}] `{h['code']}`:** {h['message']}{src_part}")
        lines.append("")

    lines.append("## Vergleich und redaktionelle Prüfung")
    lines.append("")
    lines.append(f"- Bekannte Bands im Zieljahr: {payload.get('knownBandCount', 'unbekannt')}")
    lines.append(f"- Aktuell auf der Bandseite erkannt: {payload.get('observedBandCount', 'unbekannt')}")
    lines.append(f"- Neue Beobachtungen: {len(payload.get('newObservationIds', []))}")
    lines.append(f"- Offene Entscheidungen im aktuellen Befund: {len(payload.get('openReviewIds', []))}")
    if payload.get("retainedObservationIds"):
        lines.append("- Weitergeführte Meldungen außerhalb des aktuellen Artikel-Prüfstapels: "
                     + ", ".join(f"`{key}`" for key in payload["retainedObservationIds"])
                     + ". Ihr bisheriger Prüfstatus bleibt erhalten; erneuter Abruf folgt in einem späteren Stapel.")
    if payload.get("candidateBlockedBy"):
        lines.append("- Paket wegen einer redaktionell abgelehnten Änderung gesperrt.")
    for request in payload.get("sourceRequests", []):
        if request.get("error"):
            lines.append(f"- Quelle fehlgeschlagen: {request['url']} – {request['error']}")
    research = payload.get("bandResearch") or {}
    if research:
        lines.append(f"- Recherchevorschläge: {', '.join(research.get('researchedBandIds', [])) or 'keine neuen'}")
        lines.append(f"- Vorliegende Vorschläge: {', '.join(research.get('skippedExistingBandIds', [])) or 'keine'}")
        if research.get("warning"):
            lines.append(f"- Recherche offen: {research['warning']}")
    lines.append("")

    checksums = payload.get("candidateChecksumsSha256") or {}
    if checksums:
        lines.append("## Validierter Datenpaket-Kandidat (unveröffentlicht)")
        lines.append("")
        val = payload.get("validation") or {}
        lines.append(f"- **Schema- & Paketvalidierung:** `{'OK' if val.get('packageValid') else 'FEHLER'}`")
        lines.append(
            f"- **Identitäts-, Archiv- & Monotonieschutz:** "
            f"`{'OK' if val.get('baselineGuardValid') else 'FEHLER'}`"
        )
        lines.append(f"- **Veröffentlichungsstatus:** Unveröffentlichter Kandidat (`publishedAt: null`)")
        lines.append(f"- **Hinweis:** {payload['integrityNote']}")
        lines.append("")
        lines.append("| Datei | SHA-256 |")
        lines.append("| :--- | :--- |")
        for rel, digest in checksums.items():
            lines.append(f"| `{rel}` | `{digest}` |")
        lines.append("")

    return "\n".join(lines)


def write_reports(
    output_dir: Path,
    payload: Dict[str, Any],
    status: CheckerStatus,
    state_file: Optional[Path] = None,
) -> tuple[Path, Path, Path]:
    output_dir.mkdir(parents=True, exist_ok=True)
    json_path = output_dir / "change_report.json"
    md_path = output_dir / "change_report.md"
    status_path = state_file or (output_dir / "checker_status.json")

    json_path.write_text(json.dumps(payload, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    md_path.write_text(render_markdown_report(payload), encoding="utf-8")
    status_path.parent.mkdir(parents=True, exist_ok=True)
    status_path.write_text(json.dumps(status.to_dict(), ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    return json_path, md_path, status_path

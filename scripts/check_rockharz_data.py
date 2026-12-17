#!/usr/bin/env python3
"""
Automatischer ROCKHARZ-Datenchecker (Phase 07).

Führt standardmäßig ausschließlich einen schonenden Dry-Run mit optionaler
Kandidatenpaket-Erzeugung durch. Verändert niemals gebündelte App-Assets und
veröffentlicht niemals automatisch.
"""

from __future__ import annotations

import argparse
import json
from xml.etree import ElementTree
import sys
from pathlib import Path

# Allow execution from repository root or scripts/ directory
_SCRIPTS_DIR = Path(__file__).resolve().parent
if str(_SCRIPTS_DIR) not in sys.path:
    sys.path.insert(0, str(_SCRIPTS_DIR))

from rockharz_checker.config import CheckerConfig
from rockharz_checker.runner import execute_check


def build_arg_parser() -> argparse.ArgumentParser:
    repo_root = _SCRIPTS_DIR.parent
    parser = argparse.ArgumentParser(
        description="ROCKHARZ-Festival automatischer Datenchecker (Dry-Run & Kandidatenerzeugung)."
    )
    parser.add_argument(
        "--baseline-dir",
        type=Path,
        default=repo_root / "app" / "src" / "main" / "assets",
        help="Fallback-Pfad zum gebündelten Datenpaket (Standard: app/src/main/assets).",
    )
    parser.add_argument(
        "--published-baseline-dir",
        type=Path,
        default=None,
        help="Optionaler Pfad zum zuletzt veröffentlichten Datenpaket (hat Vorrang vor --baseline-dir).",
    )
    parser.add_argument(
        "--schema-dir",
        type=Path,
        default=repo_root / "app" / "src" / "main" / "resources" / "schema",
        help="Pfad zu den JSON-Schemadateien (Standard: app/src/main/resources/schema).",
    )
    parser.add_argument(
        "--output-dir",
        type=Path,
        default=repo_root / "build" / "rockharz-checker",
        help="Ausgabeordner für Berichte und Datenpaket-Kandidaten (Standard: build/rockharz-checker).",
    )
    parser.add_argument(
        "--state-file",
        type=Path,
        default=None,
        help="Optionaler Pfad zu checker_status.json zur Fortschreibung der 4 Zeitstempel.",
    )
    parser.add_argument(
        "--overrides-file",
        type=Path,
        default=None,
        help="Optionaler Pfad zu manual_overrides.json zum Schutz manueller Korrekturen.",
    )
    parser.add_argument(
        "--year",
        type=int,
        default=None,
        help="Optionales Festivaljahr (sonst dynamisch aus offiziellen Quellen ermittelt).",
    )
    parser.add_argument(
        "--fixture-dir",
        type=Path,
        default=None,
        help="Optionaler lokaler Fixture-Ordner statt Live-HTTP-Abruf (für Offline-Tests).",
    )
    parser.add_argument(
        "--now",
        type=str,
        default=None,
        help="Optionaler UTC-Zeitstempel (ISO-8601, z. B. 2026-12-10T20:00:00Z) für deterministische Tests.",
    )
    parser.add_argument(
        "--timeout",
        type=float,
        default=15.0,
        help="HTTP-Timeout in Sekunden (Standard: 15.0).",
    )
    parser.add_argument(
        "--polite-delay",
        type=float,
        default=0.6,
        help="Schonende Pause zwischen HTTP-Anfragen in Sekunden (Standard: 0.6).",
    )
    parser.add_argument(
        "--dry-run",
        action="store_true",
        default=True,
        help="Dry-Run & Kandidatenerzeugung ohne Veröffentlichung (in Phase 07 immer aktiv).",
    )
    parser.add_argument(
        "--research-new-bands",
        action="store_true",
        default=False,
        help="Startet bei neu erkannten Bands zusätzlich die automatische Bandrecherche (Phase 09C, fehlerisoliert).",
    )
    parser.add_argument(
        "--research-dir",
        type=Path,
        default=None,
        help="Optionaler Ausgabeordner für Bandrecherche-Vorschläge und Prüfbericht.",
    )
    parser.add_argument("--research-seconds", type=int, choices=range(0, 241), default=0, metavar="0..240",
                        help="Separates Zeitbudget für ergänzende Recherche auf Linux-Runnern.")
    parser.add_argument("--source-inventory", action="store_true", help="Startseite, WP-Index und RSS zusätzlich prüfen.")
    parser.add_argument("--record-provenance", action="store_true", help="Herkunft für eine spätere lokale Paketfreigabe erfassen.")
    parser.add_argument("--editorial-file", type=Path, help="Entscheidungsregister für diesen Monitorlauf.")
    return parser


def main(argv: list[str] | None = None) -> int:
    parser = build_arg_parser()
    args = parser.parse_args(argv)

    config = CheckerConfig(
        timeout_seconds=args.timeout,
        polite_delay_seconds=args.polite_delay,
    )

    if args.record_provenance:
        from rockharz_checker.release_gate import monitor_origin, write_origin
        origin = monitor_origin(args.published_baseline_dir or args.baseline_dir)
    result = execute_check(
        baseline_dir=args.baseline_dir,
        schema_dir=args.schema_dir,
        output_dir=args.output_dir,
        state_file=args.state_file,
        editorial_file=args.editorial_file,
        overrides_file=args.overrides_file,
        explicit_year=args.year,
        dry_run=True,
        fixture_dir=args.fixture_dir,
        config=config,
        now_iso=args.now,
        published_baseline_dir=args.published_baseline_dir,
        research_new_bands=args.research_new_bands,
        research_dir=args.research_dir,
        research_seconds=args.research_seconds,
    )

    if args.record_provenance and result.exit_code == 0 and result.candidate_dir:
        write_origin(args.output_dir, origin, args.published_baseline_dir or args.baseline_dir)

    if args.source_inventory and not args.fixture_dir and result.report_json_path:
        from rockharz_checker.config import BASE_URL, RSS_FEED_URL, ROBOTS_TXT_URL
        from rockharz_checker.http_client import FetchError, SafeHttpFetcher
        fetcher = SafeHttpFetcher(config)
        inventory = []
        for url in (ROBOTS_TXT_URL, BASE_URL + "/", BASE_URL + "/wp-json/", RSS_FEED_URL):
            row = {"url": url}
            try:
                response = fetcher.fetch_text(url)
                row.update(status=response.status_code, mime=response.content_type, finalUrl=response.final_url)
                if url == RSS_FEED_URL:
                    row["feedItems"] = len(ElementTree.fromstring(response.body_text).findall("./channel/item"))
                elif url.endswith("wp-json/"):
                    row["wordpressV2"] = "wp/v2" in json.loads(response.body_text).get("namespaces", [])
                elif url == ROBOTS_TXT_URL:
                    row["rules"] = response.body_text[:2000]
            except (FetchError, ValueError, ElementTree.ParseError) as exc:
                row["error"] = str(exc)
            inventory.append(row)
        (args.output_dir / "source_inventory.json").write_text(json.dumps({
            "checkedAt": result.status.last_check_at, "sources": inventory
        }, ensure_ascii=False, indent=2), encoding="utf-8")

    print("=== ROCKHARZ Datenchecker Ergebnis ===")
    print(f"Status:       {result.status.last_result}")
    print(f"Zieljahr:     {result.status.target_year}")
    print(
        f"Datenversion: Baseline v{result.status.baseline_data_version} -> "
        f"Kandidat v{result.status.candidate_data_version}"
    )
    print(f"Änderungen:   {result.report_payload.get('changesCount', 0)}")
    meta_count = result.report_payload.get("metadataChangesCount", 0)
    if meta_count:
        print(f"Metadaten:    {meta_count}")
    print(f"Prüfhinweise: {result.report_payload.get('reviewHintsCount', 0)}")
    if result.report_md_path:
        print(f"Bericht (MD): {result.report_md_path}")
    if result.report_json_path:
        print(f"Bericht (JS): {result.report_json_path}")
    if result.status_path:
        print(f"Statusdatei:  {result.status_path}")
    if result.candidate_dir:
        print(f"Kandidat:     {result.candidate_dir}")
    if result.research_report_path:
        print(f"Bandrecherche:{result.research_report_path}")
    if result.research_warning:
        print(f"Warnung:      {result.research_warning}", file=sys.stderr)
    if result.status.last_error:
        print(f"Fehler:       {result.status.last_error}", file=sys.stderr)

    return result.exit_code


if __name__ == "__main__":
    raise SystemExit(main())

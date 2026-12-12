#!/usr/bin/env python3
"""
Automatische Bandrecherche, Prüfung, inhaltsgebundene Freigabe und Kandidatenübernahme (Phase 09C).

Reine Python-3.12-Standardbibliothek. Verändert niemals gebündelte App-Assets, überschreibt niemals
kuratierte Phase-09B-Bestandsprofile und veröffentlicht niemals automatisch.

Unterbefehle:
  research  – Neue/offene Bands recherchieren und Prüfbericht + Vorschlagsdatei erzeugen
  status    – Übersicht über alle Recherchevorschläge anzeigen
  edit      – Einzelne Felder eines Vorschlags korrigieren/ergänzen (invalidiert frühere Freigabe!)
  approve   – Geprüften Vorschlag inhaltsgebunden (SHA-256) freigeben
  reject    – Vorschlag mit Begründung ablehnen
  apply     – Nur gültig freigegebene Vorschläge in ein validiertes Datenpaket übernehmen
"""

from __future__ import annotations

import argparse
import json
import sys
from pathlib import Path
from typing import Any, Dict, List, Optional, Tuple

_SCRIPTS_DIR = Path(__file__).resolve().parent
if str(_SCRIPTS_DIR) not in sys.path:
    sys.path.insert(0, str(_SCRIPTS_DIR))

from rockharz_checker.band_research import (
    ProposalApprovalError,
    ResearchError,
    apply_approved_proposals,
    approve_proposal,
    compute_proposal_content_sha256,
    edit_proposal,
    load_proposal_store,
    reject_proposal,
    render_research_report_markdown,
    run_band_research_batch,
    save_proposal_store,
    verify_proposal_approval,
)


def _repo_root() -> Path:
    return _SCRIPTS_DIR.parent


def _default_research_dir() -> Path:
    return _repo_root() / "build" / "rockharz-checker" / "band_research"


def _cmd_research(args: argparse.Namespace) -> int:
    explicit_bands: List[Tuple[str, Optional[str]]] = []
    if args.band_name:
        if args.band_id and len(args.band_name) != 1:
            print("FEHLER: --band-id darf nur zusammen mit genau einem --band-name verwendet werden.", file=sys.stderr)
            return 2
        for idx, bname in enumerate(args.band_name):
            bid = args.band_id if idx == 0 else None
            explicit_bands.append((bname, bid))

    force_ids = set(args.force_band or [])
    result = run_band_research_batch(
        output_dir=args.research_dir,
        candidate_dir=args.candidate_dir,
        baseline_dir=args.baseline_dir,
        curated_research_dir=args.curated_research_dir,
        explicit_bands=explicit_bands,
        force_band_ids=force_ids,
        refresh_pending=args.refresh_pending,
        now_iso=args.now,
        check_official_website=not args.skip_website_check,
    )

    print("=== Automatische Bandrecherche (Phase 09C) ===")
    print(f"Neu recherchiert:       {len(result.researched_band_ids)}")
    print(f"Bereits vorhanden:      {len(result.skipped_existing_band_ids)}")
    print(f"Bestandsprofile gesch.: {len(result.skipped_protected_band_ids)}")
    print(f"HTTP-Cache (Hit/Miss):  {result.cache_hits} / {result.cache_misses}")
    print(f"Vorschlagsdatei (JSON): {result.store_path}")
    print(f"Prüfbericht (MD):       {result.report_path}")
    return 0


def _cmd_status(args: argparse.Namespace) -> int:
    store_path = args.research_dir / "band_research_proposals.json"
    if not store_path.is_file():
        print(f"Keine Vorschlagsdatei gefunden unter: {store_path}")
        return 0
    store = load_proposal_store(store_path)
    proposals = store.get("proposals") or {}
    print(f"=== Bandrecherche-Status ({len(proposals)} Vorschläge) ===")
    for bid, prop in sorted(proposals.items()):
        prof = prop.get("proposedProfile") or {}
        eff_status = str(prop.get("status") or "UNKNOWN")
        if eff_status == "APPROVED":
            ok, _ = verify_proposal_approval(prop, expected_band_id=bid)
            if not ok:
                eff_status = "APPROVAL_INVALIDATED"
        sha = compute_proposal_content_sha256(prof)[:12]
        print(
            f"- {bid:32s} | {eff_status:22s} | ID={prop.get('identityStatus'):10s} "
            f"| Spotify={prop.get('spotifyStatus'):19s} | sha={sha}"
        )
    return 0


def _cmd_edit(args: argparse.Namespace) -> int:
    store_path = args.research_dir / "band_research_proposals.json"
    report_path = args.research_dir / "band_research_report.md"
    store = load_proposal_store(store_path)
    updates: Dict[str, Any] = {}

    if args.name is not None:
        updates["name"] = args.name
    if args.country is not None:
        updates["country"] = args.country
    if args.country_code is not None:
        updates["countryCode"] = args.country_code
    if args.founded_year is not None:
        updates["foundedYear"] = None if args.founded_year == "null" else int(args.founded_year)
    if args.genre is not None:
        updates["genre"] = args.genre
    if args.subgenres is not None:
        updates["subgenres"] = [s.strip() for s in args.subgenres.split(",") if s.strip()]
    if args.description is not None:
        updates["description"] = args.description
    if args.trivia is not None:
        updates["trivia"] = args.trivia
    if args.official_website is not None:
        updates["officialWebsite"] = None if args.official_website == "null" else args.official_website
    if args.spotify_id is not None:
        updates["spotifyId"] = None if args.spotify_id == "null" else args.spotify_id
    if args.spotify_status is not None:
        updates["spotifyStatus"] = args.spotify_status
    if args.musicbrainz_id is not None:
        updates["musicBrainzId"] = None if args.musicbrainz_id == "null" else args.musicbrainz_id
    if args.wikidata_id is not None:
        updates["wikidataId"] = None if args.wikidata_id == "null" else args.wikidata_id
    if args.extra_source_json is not None:
        extra = json.loads(args.extra_source_json)
        prop = (store.get("proposals") or {}).get(args.band_id)
        if prop is None:
            print(f"FEHLER: Unbekannte bandId '{args.band_id}'.", file=sys.stderr)
            return 1
        existing_sources = list((prop.get("proposedProfile") or {}).get("sources") or [])
        if isinstance(extra, list):
            existing_sources.extend(extra)
        elif isinstance(extra, dict):
            existing_sources.append(extra)
        updates["sources"] = existing_sources

    try:
        prop = edit_proposal(
            store=store,
            band_id=args.band_id,
            updates=updates,
            editor=args.editor,
            note=args.note,
            now_iso=args.now,
            resolve_conflict_codes=args.resolve_conflict,
        )
    except ResearchError as exc:
        print(f"FEHLER: {exc}", file=sys.stderr)
        return 1

    save_proposal_store(store_path, store, now_iso=args.now)
    report_path.write_bytes(render_research_report_markdown(store).encode("utf-8"))
    print(
        f"Bearbeitet: {args.band_id} | Neuer Status: {prop['status']} | "
        f"Inhalts-Hash: {prop['proposalContentSha256']}"
    )
    return 0


def _cmd_approve(args: argparse.Namespace) -> int:
    store_path = args.research_dir / "band_research_proposals.json"
    report_path = args.research_dir / "band_research_report.md"
    store = load_proposal_store(store_path)
    try:
        prop = approve_proposal(
            store=store,
            band_id=args.band_id,
            reviewer=args.reviewer,
            note=args.note,
            now_iso=args.now,
            allow_with_open_conflicts=args.allow_open_conflicts,
        )
    except (ResearchError, ProposalApprovalError) as exc:
        print(f"FEHLER: {exc}", file=sys.stderr)
        return 1

    save_proposal_store(store_path, store, now_iso=args.now)
    report_path.write_bytes(render_research_report_markdown(store).encode("utf-8"))
    print(
        f"Freigegeben: {args.band_id} | Prüfer: {args.reviewer} | "
        f"approvedContentSha256: {prop['review']['approvedContentSha256']}"
    )
    return 0


def _cmd_reject(args: argparse.Namespace) -> int:
    store_path = args.research_dir / "band_research_proposals.json"
    report_path = args.research_dir / "band_research_report.md"
    store = load_proposal_store(store_path)
    try:
        reject_proposal(
            store=store,
            band_id=args.band_id,
            reviewer=args.reviewer,
            reason=args.reason,
            now_iso=args.now,
        )
    except (ResearchError, ProposalApprovalError) as exc:
        print(f"FEHLER: {exc}", file=sys.stderr)
        return 1

    save_proposal_store(store_path, store, now_iso=args.now)
    report_path.write_bytes(render_research_report_markdown(store).encode("utf-8"))
    print(f"Abgelehnt: {args.band_id} | Prüfer: {args.reviewer} | Grund: {args.reason}")
    return 0


def _cmd_apply(args: argparse.Namespace) -> int:
    store_path = args.research_dir / "band_research_proposals.json"
    report_path = args.research_dir / "band_research_report.md"
    target_ids = set(args.band_id) if args.band_id else None
    try:
        res = apply_approved_proposals(
            store_path=store_path,
            source_package_dir=args.source_package_dir,
            output_package_dir=args.output_package_dir,
            schema_dir=args.schema_dir,
            baseline_dir=args.baseline_dir,
            curated_research_dir=args.curated_research_dir,
            target_band_ids=target_ids,
            add_missing_bands=args.add_missing_bands,
            mark_applied_in_store=not args.keep_approved_status,
            now_iso=args.now,
        )
    except (ResearchError, ProposalApprovalError) as exc:
        print(f"FEHLER: {exc}", file=sys.stderr)
        return 1

    store = load_proposal_store(store_path)
    report_path.write_bytes(render_research_report_markdown(store).encode("utf-8"))
    print("=== Freigegebene Bandprofile übernommen ===")
    print(f"Übernommen:  {res.applied_band_ids}")
    print(f"Übersprungen:{res.skipped_band_ids}")
    print(f"Zielpaket:   {res.output_dir}")
    print(f"Validierung: {'OK' if res.validation_report.is_valid else 'FEHLER'}")
    return 0


def build_arg_parser() -> argparse.ArgumentParser:
    root = _repo_root()
    parser = argparse.ArgumentParser(
        description="RHZ Band Planer – Automatische Bandrecherche, Prüfung & Freigabe (Phase 09C)."
    )
    parser.add_argument(
        "--research-dir",
        type=Path,
        default=_default_research_dir(),
        help="Arbeitsverzeichnis für band_research_proposals.json, Prüfbericht und Cache.",
    )
    sub = parser.add_subparsers(dest="command", required=True)

    # research
    p_res = sub.add_parser("research", help="Neue/offene Bands automatisch recherchieren.")
    p_res.add_argument("--candidate-dir", type=Path, default=None, help="Kandidatenpaket-Ordner aus check_rockharz_data.py.")
    p_res.add_argument("--baseline-dir", type=Path, default=root / "app" / "src" / "main" / "assets", help="Referenz-Baseline.")
    p_res.add_argument("--curated-research-dir", type=Path, default=root / "docs" / "band_research", help="Kuratierte Phase-09B-Daten.")
    p_res.add_argument("--band-name", action="append", default=[], help="Expliziter Bandname (mehrfach angebbar).")
    p_res.add_argument("--band-id", type=str, default=None, help="Optionale explizite bandId (nur bei 1x --band-name).")
    p_res.add_argument("--force-band", action="append", default=[], help="BandId trotz vorhandenem Eintrag neu recherchieren.")
    p_res.add_argument("--refresh-pending", action="store_true", help="Offene Vorschläge neu abfragen (mit Cache).")
    p_res.add_argument("--skip-website-check", action="store_true", help="Offizielle Band-Website nicht abrufen.")
    p_res.add_argument("--now", type=str, default=None, help="Optionaler UTC-Zeitstempel (ISO-8601).")
    p_res.set_defaults(func=_cmd_research)

    # status
    p_st = sub.add_parser("status", help="Status aller Recherchevorschläge anzeigen.")
    p_st.set_defaults(func=_cmd_status)

    # edit
    p_ed = sub.add_parser("edit", help="Vorschlag bearbeiten (invalidiert vorherige Freigabe automatisch).")
    p_ed.add_argument("--band-id", required=True, help="Ziel-bandId.")
    p_ed.add_argument("--editor", default="redaktion", help="Name des Bearbeiters.")
    p_ed.add_argument("--note", default=None, help="Bearbeitungsnotiz.")
    p_ed.add_argument("--name", default=None)
    p_ed.add_argument("--country", default=None)
    p_ed.add_argument("--country-code", default=None)
    p_ed.add_argument("--founded-year", default=None, help="Jahr als Zahl oder 'null'.")
    p_ed.add_argument("--genre", default=None)
    p_ed.add_argument("--subgenres", default=None, help="Kommagetrennte Subgenres.")
    p_ed.add_argument("--description", default=None)
    p_ed.add_argument("--trivia", default=None)
    p_ed.add_argument("--official-website", default=None)
    p_ed.add_argument("--spotify-id", default=None, help="22-stellige Spotify-Artist-ID oder 'null'.")
    p_ed.add_argument(
        "--spotify-status",
        choices=["VERIFIED_CANDIDATE", "VERIFIED_MANUAL", "UNVERIFIED_FALLBACK", "MANUAL_REVIEW", "NONE"],
        default=None,
    )
    p_ed.add_argument("--musicbrainz-id", default=None)
    p_ed.add_argument("--wikidata-id", default=None)
    p_ed.add_argument("--extra-source-json", default=None, help="Zusätzliche Quelle(n) als JSON-Objekt oder Liste.")
    p_ed.add_argument("--resolve-conflict", action="append", default=[], help="Konfliktcode als geklärt markieren.")
    p_ed.add_argument("--now", type=str, default=None)
    p_ed.set_defaults(func=_cmd_edit)

    # approve
    p_ap = sub.add_parser("approve", help="Geprüften Vorschlag inhaltsgebunden freigeben.")
    p_ap.add_argument("--band-id", required=True)
    p_ap.add_argument("--reviewer", required=True, help="Name der freigebenden Person.")
    p_ap.add_argument("--note", default=None)
    p_ap.add_argument("--allow-open-conflicts", action="store_true", help="Nur nach dokumentierter Entscheidung setzen.")
    p_ap.add_argument("--now", type=str, default=None)
    p_ap.set_defaults(func=_cmd_approve)

    # reject
    p_rj = sub.add_parser("reject", help="Vorschlag ablehnen.")
    p_rj.add_argument("--band-id", required=True)
    p_rj.add_argument("--reviewer", required=True)
    p_rj.add_argument("--reason", required=True)
    p_rj.add_argument("--now", type=str, default=None)
    p_rj.set_defaults(func=_cmd_reject)

    # apply
    p_app = sub.add_parser("apply", help="Nur inhaltsgebunden freigegebene Vorschläge in Paket übernehmen.")
    p_app.add_argument("--source-package-dir", type=Path, required=True, help="Quell-Kandidatenpaket.")
    p_app.add_argument("--output-package-dir", type=Path, required=True, help="Validiertes Ziel-Kandidatenpaket.")
    p_app.add_argument("--schema-dir", type=Path, default=root / "app" / "src" / "main" / "resources" / "schema")
    p_app.add_argument("--baseline-dir", type=Path, default=root / "app" / "src" / "main" / "assets")
    p_app.add_argument("--curated-research-dir", type=Path, default=root / "docs" / "band_research")
    p_app.add_argument("--band-id", action="append", default=[], help="Optional auf bestimmte bandId(s) einschränken.")
    p_app.add_argument("--add-missing-bands", action="store_true", help="Auch noch nicht in bands.json vorhandene Bands anlegen.")
    p_app.add_argument("--keep-approved-status", action="store_true", help="Status im Store auf APPROVED belassen.")
    p_app.add_argument("--now", type=str, default=None)
    p_app.set_defaults(func=_cmd_apply)

    return parser


def main(argv: Optional[List[str]] = None) -> int:
    parser = build_arg_parser()
    args = parser.parse_args(argv)
    return int(args.func(args))


if __name__ == "__main__":
    raise SystemExit(main())

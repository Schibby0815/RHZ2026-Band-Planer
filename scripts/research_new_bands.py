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
    approve_image_candidate_in_registry,
    approve_proposal,
    compute_proposal_content_sha256,
    edit_proposal,
    load_proposal_store,
    reject_image_candidate_in_registry,
    reject_proposal,
    render_research_report_markdown,
    revoke_verified_image_in_registry,
    run_band_research_batch,
    run_image_research_for_backlog,
    save_proposal_store,
    verify_proposal_approval,
)


def _repo_root() -> Path:
    return _SCRIPTS_DIR.parent


def _default_research_dir() -> Path:
    return _repo_root() / "build" / "rockharz-checker" / "band_research"


def _default_image_registry_path() -> Path:
    return _repo_root() / "docs" / "band_research" / "band_image_registry.json"


def _archive_review_fixture(args: argparse.Namespace) -> int:
    """Create the immutable next archive-test fixture using a RAM-only test signing key."""
    import base64
    import hashlib
    import shutil
    import tempfile
    from rockharz_checker.signing import TrustedKeyEntry, generate_ed25519_keypair, sign_and_publish_package, verify_signed_package

    root = _repo_root()
    resources = root / "app/src/archiveTest/resources"
    feed = resources / "online_test_feed"
    previous = feed / "v11_media_scaling_dedup"
    sequence = args.sequence
    if sequence > 12:
        previous = feed / f"v{sequence - 1}_reviewed_media"
    target = feed / f"v{sequence}_reviewed_media"
    public = resources / f"archive_test_v{sequence}.pub"
    if target.exists() or public.exists():
        raise FileExistsError("Paket #12 oder Test-Vertrauensanker existiert bereits.")
    assets = root / "app/src/main/assets"
    registry = json.loads(_default_image_registry_path().read_text(encoding="utf-8"))
    by_id = {b["bandId"]: b for b in registry["bands"]}
    current = json.loads((assets / "bands.json").read_text(encoding="utf-8"))
    additions = {b["bandId"]: b["images"] for b in current
                 if any(i.get("reviewedBy") for i in by_id[b["bandId"]]["approvedImages"])}
    if not additions:
        raise ValueError("Keine importierten Bildfreigaben gefunden.")
    stamp = f"2027-05-{sequence + 3}T12:00:00Z"  # Simulated festival timeline, following fixture #11.
    key_id = f"rhz-archivetest-ed25519-v{sequence}"
    schema = root / "app/src/main/resources/schema"
    def dump(path, obj):
        path.write_bytes((json.dumps(obj, ensure_ascii=False, indent=2) + "\n").encode())
    with tempfile.TemporaryDirectory() as work:
        candidate = Path(work) / "candidate"
        shutil.copytree(previous, candidate, ignore=shutil.ignore_patterns("package_index.json", "package_index.json.sig"))
        bands_path = candidate / "bands.json"
        bands = json.loads(bands_path.read_bytes())
        for band in bands:
            if band["bandId"] in additions:
                band["images"] = additions[band["bandId"]]
                for img in band["images"]:
                    rel = img["localAssetPath"]
                    shutil.copyfile(assets / rel, candidate / rel)
        dump(bands_path, bands)
        year_path = candidate / "json/festival_2027.json"
        year = json.loads(year_path.read_bytes())
        year.update(dataVersion=sequence, publishedAt=stamp)
        dump(year_path, year)
        manifest_path = candidate / "manifest.json"
        manifest = json.loads(manifest_path.read_bytes())
        next(y for y in manifest["years"] if y["year"] == 2027).update(
            dataVersion=sequence, checksumSha256=hashlib.sha256(year_path.read_bytes()).hexdigest())
        dump(manifest_path, manifest)
        history_path = candidate / "changelog.json"
        history = json.loads(history_path.read_bytes())
        entry = dict(history[-1], changeId=f"chg_test_2027_v{sequence}_reviewed_media", timestamp=stamp, dataVersion=sequence,
                     oldValue=f"Medienbestand aus Paket #{sequence - 1}", newValue=f"{len(additions)} zusätzliche Fotos gegenüber dem Pilotbestand")
        entry["source"] = dict(entry["source"], sourceId=f"src_archive_v{sequence}", sourceName=f"Archiv-Testpaket #{sequence}",
                               fetchedAt=stamp, url=f"https://archive-test.rhz-band-planer.invalid/testfeed/v{sequence}")
        history.append(entry)
        dump(history_path, history)
        secret, raw_public = generate_ed25519_keypair()
        encoded = base64.b64encode(raw_public).decode("ascii")
        staged = Path(work) / "v12"
        sign_and_publish_package(candidate, staged, schema, secret, key_id, "archive_test", sequence,
                                 stamp, previous, 2027)
        verdict = verify_signed_package(package_dir=staged, schema_dir=schema,
            trusted_keys=[TrustedKeyEntry(key_id, encoded, "archive_test", "ACTIVE")],
            expected_channel="archive_test", min_package_sequence=sequence, previous_verified_dir=previous)
        if not verdict.is_valid:
            raise ValueError(verdict.errors)
        shutil.copytree(staged, target)
        public.write_bytes(encoded.encode("ascii"))
    print(f"Archiv-Testpaket #{sequence} signiert und gegen #{sequence - 1} verifiziert.")
    return 0


def _preview_geometry(data: bytes, mime: str) -> tuple[int, int]:
    """Read the encoded dimensions without re-encoding the sighted preview."""
    import struct
    if mime == "image/png" and data[12:16] == b"IHDR" and len(data) >= 33:
        return struct.unpack(">II", data[16:24])
    if mime == "image/jpeg" and data.startswith(b"\xff\xd8"):
        pos = 2
        while pos + 4 <= len(data) and data[pos] == 255:
            pos += 1
            while pos < len(data) and data[pos] == 255:
                pos += 1
            if pos + 3 > len(data):
                break
            marker = data[pos]
            length = int.from_bytes(data[pos + 1:pos + 3], "big")
            if length < 2 or pos + 1 + length > len(data) or marker in (0xDA, 0xD9):
                break
            if marker in (0xC0, 0xC1, 0xC2, 0xC3) and length >= 8:
                height, width = struct.unpack(">HH", data[pos + 4:pos + 8])
                return width, height
            pos += length + 1
    raise ValueError("Keine gültigen Bildabmessungen im JPEG/PNG-Header")


def _import_review(args: argparse.Namespace) -> int:
    """Apply the private sighting export against the saved Commons source audit."""
    import hashlib
    import re
    import os
    import tempfile
    from collections import Counter
    from urllib.parse import urlsplit
    from rockharz_checker.validator import compute_media_approval_sha256, is_valid_image_magic_bytes
    from rockharz_checker.band_research import load_band_image_registry, save_band_image_registry

    def load(path):
        return json.loads(path.read_text(encoding="utf-8"))

    def require(condition, message):
        if not condition:
            raise ValueError(message)

    raw = args.decisions.read_bytes()
    require(hashlib.sha256(raw).hexdigest() == args.expected_sha256, "Importdatei weicht von Freigabe ab")
    export = json.loads(raw)
    decisions = export["decisions"]
    ids = Counter(row["bandId"] for row in decisions)
    audits = {r["bandId"]: r for r in load(args.review_dir / "audited_candidates_167.json")["candidates"]}
    sources = {r["bandId"]: r for r in load(args.review_dir / "candidate_shortlist.json")["shortlist"]}
    cache = load(args.review_dir / "api_cache.json")
    metadata = {}
    for url, response in cache.items():
        if urlsplit(url).hostname != "commons.wikimedia.org" or not isinstance(response, dict):
            continue
        pages = response.get("query", {}).get("pages", {})
        for page in pages.values() if isinstance(pages, dict) else pages:
            info = page.get("imageinfo") or []
            if info and info[0].get("extmetadata"):
                metadata[page["title"]] = info[0]
    outcomes = Counter()
    for row in decisions:
        bid = row["bandId"]
        try:
            require(ids[bid] == 1, "Band-ID mehrfach vorhanden")
            bands = load(args.registry)["bands"]
            matches = [b for b in bands if b["bandId"] == bid]
            require(len(matches) == 1, "Registerzuordnung mehrdeutig")
            band = matches[0]
            audit, source = audits[bid], sources[bid]
            require(band["festivalYear"] == audit["year"] == source["year"] >= 2026, "Festivaljahr")
            require(band["bandName"] == audit["name"] and audit["title"] == row["title"]
                    and audit["sourceUrl"] == row["sourceUrl"], "Identität oder Quelle")
            decision = row["decision"]
            require(decision in ("approved", "rejected"), "Unbekannte Entscheidung")
            rel = Path(audit["previewRel"])
            require(rel.parent == Path("candidates") and rel.stem == bid, "Vorschaupfad")
            path = args.review_dir / rel
            if not path.exists():
                path = args.decisions.parent / rel
            data = path.read_bytes()
            digest = hashlib.sha256(data).hexdigest()
            require(digest == export["previewSha256"][bid] and len(data) == audit["previewBytes"], "Dateibindung")
            mime = {".png": "image/png", ".jpg": "image/jpeg"}[rel.suffix]
            require(is_valid_image_magic_bytes(data, mime), "Dateiformat")
            source = source["candidate"]
            require(source["title"] == row["title"] and source["descriptionUrl"] == row["sourceUrl"]
                    and source["mime"] == mime, "Originalquelle/Format")
            geometry = _preview_geometry(data, mime)
            declared = (source["thumbWidth"], source["thumbHeight"])
            unscaled = source["thumbUrl960"].split("?")[0] == source["originalUrl"].split("?")[0]
            if unscaled:
                declared = (source["width"], source["height"])
            require(geometry == declared, f"Bildabmessungen {geometry}, Commons {declared}")
            matches = [c for c in band["candidates"] if c["sourceUrl"] == row["sourceUrl"] and c["title"] == row["title"]]
            if decision == "rejected":
                if any(c.get("previewSha256") == digest and c.get("sourceUrl") == row["sourceUrl"]
                       and c.get("title") == row["title"] for c in band["rejectedCandidates"]):
                    outcomes["already rejected"] += 1
                    continue
                require(len(matches) == 1, "Abgelehnter Kandidat fehlt")
                reject_image_candidate_in_registry(args.registry, bid, row["sourceUrl"], "Nutzer",
                                                   "Vom Nutzer bei der Sichtprüfung abgelehnt", preview_sha256=digest)
                outcomes["rejected"] += 1
                continue

            existing = [i for i in band["approvedImages"] if i.get("checksum") == digest and
                        i.get("sourceUrl") == row["sourceUrl"] and i.get("title") == row["title"]]
            if existing:
                image = existing[0]
                require(image["mediaVerification"]["status"] == "VERIFIED", "Freigabe nicht mehr gültig")
            else:
                require(len(matches) == 1 and not band["approvedImages"], "Kandidat fehlt oder bestehendes Foto")
                c = matches[0]
                original = metadata[row["title"]]
                meta = original["extmetadata"]
                if source["restrictions"]:
                    reason = f"Commons-Nutzungshinweis: {source['restrictions']}"
                    review = {"status": "VISUALLY_CONFIRMED", "title": row["title"], "sourceUrl": row["sourceUrl"],
                              "previewSha256": digest, "openCheck": reason}
                    if band.get("visualReview") != review:
                        registry = load_band_image_registry(args.registry)
                        held = next(b for b in registry["bands"] if b["bandId"] == bid)
                        held.update(visualReview=review, openChecks=[reason], missingReason=reason)
                        save_band_image_registry(args.registry, registry)
                    raise ValueError(reason)
                require(not meta.get("Attribution", {}).get("value"), "Spezifischer Commons-Bildnachweis abzugleichen")
                license_label = meta["LicenseShortName"]["value"]
                require(original["descriptionurl"] == row["sourceUrl"] and
                        original["url"].split("?")[0] == c["originalUrl"] and
                        c["author"] == audit["cleanAuthor"] and c["author"] in c["attributionText"]
                        and c["licenseName"] == source["licenseName"]
                        and (source["licenseName"].casefold() == license_label.casefold() or
                             (c["spdxId"] == "CC0-1.0" and license_label in ("CC0", "CC0 1.0")))
                        and c["licenseUrl"].rstrip("/") == re.sub(r"/deed\.[a-z-]+$", "", meta["LicenseUrl"]["value"].replace("http://", "https://")).rstrip("/")
                        and c["spdxId"] == audit["spdxId"] and c["wikitextAuditPassed"]
                        and not audit["wikitextFlags"] and not source["restrictions"]
                        and not meta.get("Attribution", {}).get("value")
                        and source["isStandardFreeLicense"] and 0 <= c["suggestedFocalBiasY"] <= 1,
                        f"Quellabgleich offen: Lizenz {license_label!r} / {meta.get('LicenseUrl', {}).get('value')!r}, "
                        f"Register {c['licenseName']!r} / {c['licenseUrl']!r}. "
                        f"Autor im Nachweis: {c['author'] in c['attributionText']}, "
                        f"Original-URL identisch: {original['url'].split('?')[0] == c['originalUrl']}")
                asset_path = f"band_images/{c['proposedImageId']}{rel.suffix}"
                dest = args.assets / asset_path
                require(dest.parent.resolve() == (args.assets / "band_images").resolve(), "Assetpfad")
                require(not dest.exists() or dest.read_bytes() == data, "Asset-Konflikt")
                image = approve_image_candidate_in_registry(
                    args.registry, bid, row["sourceUrl"], data, asset_path, geometry[0],
                    geometry[1], mime, "Nutzersichtung / technischer Quellenabgleich Codex")
            # Keep metadata bound to the exact approved file, including unscaled originals.
            verification = image["mediaVerification"]
            require(verification["verifiedSha256"] == digest and verification["verifiedBandId"] == bid
                    and verification["approvalSha256"] == compute_media_approval_sha256(bid, image), "Freigabehash")
            notice = "Unskalierte Originaldatei unverändert übernommen." if unscaled else image["license"]["modificationNotice"]
            if (image["width"], image["height"]) != geometry or image["license"]["modificationNotice"] != notice:
                registry = load_band_image_registry(args.registry)
                record = next(i for b in registry["bands"] if b["bandId"] == bid
                              for i in b["approvedImages"] if i["checksum"] == digest)
                record.update(width=geometry[0], height=geometry[1])
                record["license"]["modificationNotice"] = notice
                record["mediaVerification"]["approvalSha256"] = compute_media_approval_sha256(bid, record)
                save_band_image_registry(args.registry, registry)
            dest = args.assets / image["localAssetPath"]
            require(dest.parent.resolve() == (args.assets / "band_images").resolve(), "Assetpfad")
            if dest.exists():
                require(dest.read_bytes() == data, "Asset-Konflikt")
            else:
                with tempfile.NamedTemporaryFile(dir=dest.parent, delete=False) as tmp:
                    tmp.write(data)
                os.replace(tmp.name, dest)
            outcomes["already approved" if existing else "approved"] += 1
        except (ValueError, KeyError, OSError, ResearchError, ProposalApprovalError) as exc:
            outcomes["open"] += 1
            print(f"{bid}: {exc}")
    print(dict(outcomes))
    return int(bool(outcomes["open"]))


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
        include_image_research=not args.skip_image_research,
        allow_commons_search_fallback=args.commons_search_fallback,
        image_registry_path=args.image_registry,
    )

    print("=== Automatische Band- und Bildrecherche (Phase 09C/09E) ===")
    print(f"Neu recherchiert:       {len(result.researched_band_ids)}")
    print(f"Bereits vorhanden:      {len(result.skipped_existing_band_ids)}")
    print(f"Bestandsprofile gesch.: {len(result.skipped_protected_band_ids)}")
    print(f"HTTP-Cache (Hit/Miss):  {result.cache_hits} / {result.cache_misses}")
    print(f"Vorschlagsdatei (JSON): {result.store_path}")
    print(f"Prüfbericht (MD):       {result.report_path}")
    return 0


def _cmd_research_images(args: argparse.Namespace) -> int:
    target_ids = set(args.band_id or [])
    explicit_bands: List[Tuple[str, Optional[str], Optional[str]]] = []
    for name in args.band_name or []:
        explicit_bands.append((name, None, args.wikidata_id))

    if not target_ids and not explicit_bands and not args.open_backlog:
        print(
            "FEHLER: Bitte mindestens --band-id, --band-name oder --open-backlog angeben.",
            file=sys.stderr,
        )
        return 2

    try:
        res = run_image_research_for_backlog(
            registry_path=args.registry,
            output_dir=args.research_dir,
            target_band_ids=target_ids or None,
            explicit_bands=explicit_bands or None,
            include_open_backlog=args.open_backlog,
            update_registry=args.update_registry,
            limit=args.limit,
            now_iso=args.now,
        )
    except ResearchError as exc:
        print(f"FEHLER: {exc}", file=sys.stderr)
        return 1

    print("=== Automatische Bandbild-Recherche (Phase 09E) ===")
    print(f"Geprüfte Bands:            {len(res.checked_band_ids)}")
    print(f"Neue Kandidaten:           {len(res.new_candidate_band_ids)}")
    print(f"Geänderte Kandidaten:      {len(res.changed_candidate_band_ids)}")
    print(f"Unverändert:               {len(res.unchanged_band_ids)}")
    print(f"VERIFIED geschützt:        {len(res.skipped_verified_band_ids)}")
    print(f"REVOKED geschützt:         {len(res.skipped_revoked_band_ids)}")
    print(f"HTTP-Cache (Hit/Miss):     {res.cache_hits} / {res.cache_misses}")
    print(f"Vorschlagsdatei (JSON):    {res.proposals_path}")
    print(f"Prüfbericht (MD):          {res.report_path}")
    return 0


def _cmd_approve_image(args: argparse.Namespace) -> int:
    img_file = Path(args.image_file)
    if not img_file.is_file():
        print(f"FEHLER: Bilddatei nicht gefunden: {img_file}", file=sys.stderr)
        return 1
    try:
        verified = approve_image_candidate_in_registry(
            registry_path=args.registry,
            band_id=args.band_id,
            candidate_source_url=args.source_url,
            image_bytes=img_file.read_bytes(),
            local_asset_path=args.local_asset_path,
            width=args.width,
            height=args.height,
            mime_type=args.mime_type,
            reviewer=args.reviewer,
            caption=args.caption,
            focal_bias_y=args.focal_bias_y,
            verified_at=args.now,
            scope=args.scope,
        )
    except (ResearchError, ProposalApprovalError) as exc:
        print(f"FEHLER: {exc}", file=sys.stderr)
        return 1
    mver = verified["mediaVerification"]
    print(
        f"Bild freigegeben: {args.band_id} / {verified['imageId']} | "
        f"approvalSha256={mver['approvalSha256']} | verifiedAt={mver['verifiedAt']}"
    )
    return 0


def _cmd_reject_image(args: argparse.Namespace) -> int:
    try:
        rec = reject_image_candidate_in_registry(
            registry_path=args.registry,
            band_id=args.band_id,
            candidate_source_url=args.source_url,
            reviewer=args.reviewer,
            reason=args.reason,
            now_iso=args.now,
        )
    except (ResearchError, ProposalApprovalError) as exc:
        print(f"FEHLER: {exc}", file=sys.stderr)
        return 1
    print(f"Bildkandidat dauerhaft abgelehnt: {args.band_id} | {rec['sourceUrl']} | Grund: {rec['reason']}")
    return 0


def _cmd_revoke_image(args: argparse.Namespace) -> int:
    try:
        rev = revoke_verified_image_in_registry(
            registry_path=args.registry,
            band_id=args.band_id,
            image_id=args.image_id,
            revocation_reason=args.reason,
            revoked_at=args.now,
        )
    except (ResearchError, ProposalApprovalError) as exc:
        print(f"FEHLER: {exc}", file=sys.stderr)
        return 1
    print(
        f"Bild verbindlich widerrufen: {args.band_id} / {args.image_id} | "
        f"revokedAt={rev['mediaVerification']['revokedAt']}"
    )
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
    p_res = sub.add_parser("research", help="Neue/offene Bands inkl. Bildkandidaten automatisch recherchieren.")
    p_res.add_argument("--candidate-dir", type=Path, default=None, help="Kandidatenpaket-Ordner aus check_rockharz_data.py.")
    p_res.add_argument("--baseline-dir", type=Path, default=root / "app" / "src" / "main" / "assets", help="Referenz-Baseline.")
    p_res.add_argument("--curated-research-dir", type=Path, default=root / "docs" / "band_research", help="Kuratierte Phase-09B-Daten.")
    p_res.add_argument("--image-registry", type=Path, default=_default_image_registry_path(), help="Dauerhaftes Bildregister für Sperrlisten.")
    p_res.add_argument("--band-name", action="append", default=[], help="Expliziter Bandname (mehrfach angebbar).")
    p_res.add_argument("--band-id", type=str, default=None, help="Optionale explizite bandId (nur bei 1x --band-name).")
    p_res.add_argument("--force-band", action="append", default=[], help="BandId trotz vorhandenem Eintrag neu recherchieren.")
    p_res.add_argument("--refresh-pending", action="store_true", help="Offene Vorschläge neu abfragen (mit Cache).")
    p_res.add_argument("--skip-website-check", action="store_true", help="Offizielle Band-Website nicht abrufen.")
    p_res.add_argument("--skip-image-research", action="store_true", help="Automatische Bildkandidaten-Suche überspringen.")
    p_res.add_argument("--commons-search-fallback", action="store_true", help="Zusätzlich freie Wikimedia-Commons-Suche nutzen.")
    p_res.add_argument("--now", type=str, default=None, help="Optionaler UTC-Zeitstempel (ISO-8601).")
    p_res.set_defaults(func=_cmd_research)

    # research-images (Phase 09E: Einzelband oder gesamter offener Bestand)
    p_ri = sub.add_parser(
        "research-images",
        help="Bildkandidaten für eine einzelne Band ohne Foto oder den gesamten offenen Bestand recherchieren (Phase 09E).",
    )
    p_ri.add_argument("--registry", type=Path, default=_default_image_registry_path(), help="Pfad zu band_image_registry.json.")
    p_ri.add_argument("--band-id", action="append", default=[], help="Vorhandene bandId ohne Foto (mehrfach angebbar).")
    p_ri.add_argument("--band-name", action="append", default=[], help="Bandname (mehrfach angebbar).")
    p_ri.add_argument("--wikidata-id", type=str, default=None, help="Optionale Wikidata-QID für expliziten Bandnamen.")
    p_ri.add_argument("--open-backlog", action="store_true", help="Gesamten noch offenen Bestand ohne VERIFIED/REVOKED prüfen.")
    p_ri.add_argument("--update-registry", action="store_true", help="Neue/geänderte ungeprüfte Kandidaten idempotent im Register ablegen.")
    p_ri.add_argument("--limit", type=int, default=None, help="Optionale Begrenzung der Bandanzahl pro Lauf.")
    p_ri.add_argument("--now", type=str, default=None, help="Optionaler UTC-Zeitstempel (ISO-8601).")
    p_ri.set_defaults(func=_cmd_research_images)

    fixture = sub.add_parser("build-review-fixture", help="Signiertes Archiv-Testpaket #12 einmalig erzeugen.")
    fixture.add_argument("--sequence", type=int, choices=(12, 13, 14), default=12)
    fixture.set_defaults(func=_archive_review_fixture)

    imp = sub.add_parser("import-review", help="Privaten Sichtungsexport gegen gespeicherte Originalquellen prüfen und übernehmen.")
    imp.add_argument("--decisions", type=Path, required=True)
    imp.add_argument("--expected-sha256", required=True)
    imp.add_argument("--review-dir", type=Path, default=root / "build/band_image_review")
    imp.add_argument("--assets", type=Path, default=root / "app/src/main/assets")
    imp.add_argument("--registry", type=Path, default=_default_image_registry_path())
    imp.set_defaults(func=_import_review)

    # approve-image (Phase 09E: manuelle Freigabe nach echter Sicht- und Rechteprüfung)
    p_ai = sub.add_parser("approve-image", help="Visuell und rechtlich geprüften Bildkandidaten im Register freigeben.")
    p_ai.add_argument("--registry", type=Path, default=_default_image_registry_path())
    p_ai.add_argument("--band-id", required=True)
    p_ai.add_argument("--source-url", required=True, help="Wikimedia-Commons-Quell-URL des geprüften Kandidaten.")
    p_ai.add_argument("--image-file", type=Path, required=True, help="Lokale geprüfte Bilddatei (JPEG/PNG/WebP, max. 960 px).")
    p_ai.add_argument("--local-asset-path", required=True, help="Zielpfad im Datenpaket (z. B. band_images/img_band_2025.jpg).")
    p_ai.add_argument("--width", type=int, required=True)
    p_ai.add_argument("--height", type=int, required=True)
    p_ai.add_argument("--mime-type", default="image/jpeg")
    p_ai.add_argument("--reviewer", required=True)
    p_ai.add_argument("--caption", default=None)
    p_ai.add_argument("--focal-bias-y", type=float, default=None)
    p_ai.add_argument("--scope", default="bundled_main_and_archive")
    p_ai.add_argument("--now", type=str, default=None)
    p_ai.set_defaults(func=_cmd_approve_image)

    # reject-image (Phase 09E: dauerhafte Ablehnung eines Bildkandidaten)
    p_rji = sub.add_parser("reject-image", help="Bildkandidaten dauerhaft ablehnen (verhindert erneute Vorschläge).")
    p_rji.add_argument("--registry", type=Path, default=_default_image_registry_path())
    p_rji.add_argument("--band-id", required=True)
    p_rji.add_argument("--source-url", required=True)
    p_rji.add_argument("--reviewer", required=True)
    p_rji.add_argument("--reason", required=True)
    p_rji.add_argument("--now", type=str, default=None)
    p_rji.set_defaults(func=_cmd_reject_image)

    # revoke-image (Phase 09E: verbindlicher Widerruf eines freigegebenen Bildes)
    p_rvi = sub.add_parser("revoke-image", help="Freigegebenes Bandbild verbindlich widerrufen (status = REVOKED).")
    p_rvi.add_argument("--registry", type=Path, default=_default_image_registry_path())
    p_rvi.add_argument("--band-id", required=True)
    p_rvi.add_argument("--image-id", required=True)
    p_rvi.add_argument("--reason", required=True)
    p_rvi.add_argument("--now", type=str, default=None)
    p_rvi.set_defaults(func=_cmd_revoke_image)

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

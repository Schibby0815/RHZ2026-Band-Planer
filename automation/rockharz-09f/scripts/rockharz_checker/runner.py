"""End-to-end orchestration of the ROCKHARZ data checker with strict path, symlink & baseline protection."""

from __future__ import annotations

import hashlib
from copy import deepcopy
import json
import os
import shutil
import signal
import tempfile
from dataclasses import dataclass
from datetime import datetime, timezone
from pathlib import Path
from typing import Any, Dict, Iterable, Optional

from .config import CheckerConfig
from .identity import BandIdentityResolver
from .news import review_key
from .editorial import load_decisions, record_observations, validate_article_register
from .diff_engine import DiffOutcome, ManualOverrides, PlausibilityError, run_diff_and_build_candidate
from .http_client import CheckedSources, FetchError, Fetcher, FixtureFetcher, SafeHttpFetcher
from .models import CheckerStatus, OfficialSnapshot
from .parsers import StructureParseError, fetch_official_snapshot
from .reporter import build_report_payload, write_reports
from .validator import ValidationReport, validate_candidate_against_baseline, validate_package_directory

_REPO_ROOT = Path(__file__).resolve().parent.parent.parent
_PROTECTED_ASSET_DIRS = (
    (_REPO_ROOT / "app" / "src" / "main" / "assets").resolve(),
    (_REPO_ROOT / "app" / "src" / "archiveTest" / "assets").resolve(),
)


class ResearchDeadline(BaseException):
    """Interrupt optional research even inside third-party lookup error handling."""


def research_deadline(signum, frame):
    raise ResearchDeadline("Zeitbudget für Recherche erreicht. Fortsetzung im nächsten Prüflauf.")


class PathSafetyError(Exception):
    """Raised when input/output paths overlap protected directories or involve symbolic links."""


@dataclass
class RunResult:
    exit_code: int
    status: CheckerStatus
    report_payload: Dict[str, Any]
    report_json_path: Optional[Path]
    report_md_path: Optional[Path]
    status_path: Optional[Path]
    candidate_dir: Optional[Path] = None
    research_report_path: Optional[Path] = None
    research_store_path: Optional[Path] = None
    research_warning: Optional[str] = None


def utc_now_iso(override: Optional[str] = None) -> str:
    if override:
        return override
    return datetime.now(timezone.utc).replace(microsecond=0).strftime("%Y-%m-%dT%H:%M:%SZ")


def _paths_overlap(path_a: Path, path_b: Path) -> bool:
    """Returns True if path_a == path_b, or either is a parent/ancestor of the other."""
    ra = path_a.resolve(strict=False)
    rb = path_b.resolve(strict=False)
    return ra == rb or ra in rb.parents or rb in ra.parents


def _assert_no_symlink_components(path: Path, label: str) -> None:
    """Rejects symbolic links at the target path or any existing parent component."""
    p = Path(os.path.abspath(str(path)))
    if p.is_symlink():
        raise PathSafetyError(f"Symlink-Schutz: {label} darf kein symbolischer Link sein: {path}")
    for parent in p.parents:
        if parent.is_symlink():
            raise PathSafetyError(
                f"Symlink-Schutz: Übergeordneter Pfad von {label} ist ein symbolischer Link: {parent}"
            )


def _assert_no_symlinks_inside(root: Path, label: str) -> None:
    if not root.exists():
        return
    if root.is_symlink():
        raise PathSafetyError(f"Symlink-Schutz: {label} ist ein symbolischer Link: {root}")
    if root.is_dir():
        for dirpath, dirnames, filenames in os.walk(root, followlinks=False):
            dp = Path(dirpath)
            for name in list(dirnames) + list(filenames):
                entry = dp / name
                if entry.is_symlink():
                    raise PathSafetyError(
                        f"Symlink-Schutz: Symbolischer Link innerhalb von {label} erkannt: {entry}"
                    )


def validate_execution_paths(
    baseline_dir: Path,
    schema_dir: Path,
    output_dir: Path,
    state_file: Optional[Path] = None,
    overrides_file: Optional[Path] = None,
    fixture_dir: Optional[Path] = None,
    published_baseline_dir: Optional[Path] = None,
) -> None:
    """
    Strictly verifies that output/state/candidate paths never overlap baseline, published baseline,
    schema, or protected app asset directories, and that no symbolic links are traversed or deleted.
    """
    _assert_no_symlink_components(baseline_dir, "Baseline-Verzeichnis")
    _assert_no_symlink_components(schema_dir, "Schema-Verzeichnis")
    _assert_no_symlink_components(output_dir, "Ausgabe-Verzeichnis")
    if published_baseline_dir is not None:
        _assert_no_symlink_components(published_baseline_dir, "Veröffentlichtes Baseline-Verzeichnis")
    if state_file is not None:
        _assert_no_symlink_components(state_file, "Statusdatei")
    if overrides_file is not None:
        _assert_no_symlink_components(overrides_file, "Overrides-Datei")
    if fixture_dir is not None:
        _assert_no_symlink_components(fixture_dir, "Fixture-Verzeichnis")

    protected_list = [
        ("Baseline-Verzeichnis", baseline_dir),
        ("Schema-Verzeichnis", schema_dir),
        ("Geschütztes Produktions-Asset-Verzeichnis", _PROTECTED_ASSET_DIRS[0]),
        ("Geschütztes Archiv-Test-Asset-Verzeichnis", _PROTECTED_ASSET_DIRS[1]),
    ]
    if published_baseline_dir is not None:
        protected_list.append(("Veröffentlichtes Datenverzeichnis", published_baseline_dir))

    # Reject output_dir overlapping baseline, published data, schema, or protected app assets
    for protected_label, protected_path in protected_list:
        if _paths_overlap(output_dir, protected_path):
            raise PathSafetyError(
                f"Pfadschutz: Ausgabe-Verzeichnis '{output_dir}' überschneidet sich mit "
                f"{protected_label} ('{protected_path}')."
            )

    candidate_target = output_dir / "candidate_package"
    _assert_no_symlink_components(candidate_target, "Kandidaten-Verzeichnis")
    _assert_no_symlinks_inside(candidate_target, "Kandidaten-Verzeichnis")

    # Verify report/status files in output_dir are not symlinks
    for fname in ("change_report.json", "change_report.md", "checker_status.json"):
        target_f = output_dir / fname
        if target_f.is_symlink():
            raise PathSafetyError(f"Symlink-Schutz: Zieldatei ist ein symbolischer Link: {target_f}")

    if state_file is not None:
        if state_file.exists() and state_file.is_dir():
            raise PathSafetyError(f"Pfadschutz: Statusdatei darf kein Verzeichnis sein: {state_file}")
        state_protected = list(protected_list) + [("Kandidaten-Verzeichnis", candidate_target)]
        for protected_label, protected_path in state_protected:
            if _paths_overlap(state_file, protected_path):
                raise PathSafetyError(
                    f"Pfadschutz: Statusdatei '{state_file}' darf nicht innerhalb von "
                    f"{protected_label} ('{protected_path}') liegen."
                )


def _safe_cleanup_stale_candidates(output_dir: Path) -> None:
    """
    Removes any previous candidate_package or leftover staging directories from output_dir
    BEFORE validation/fetching so a failed subsequent run can NEVER leave stale candidates behind.
    """
    if not output_dir.exists():
        return
    if not output_dir.is_dir() or output_dir.is_symlink():
        raise PathSafetyError(f"Ausgabe-Verzeichnis ungültig oder Symlink: {output_dir}")

    targets: list[Path] = []
    candidate_target = output_dir / "candidate_package"
    if candidate_target.exists() or candidate_target.is_symlink():
        targets.append(candidate_target)

    for child in output_dir.iterdir():
        if child.name.startswith("rhz_candidate_stage_"):
            targets.append(child)

    for target in targets:
        _assert_no_symlinks_inside(target, f"Altes Artefakt '{target.name}'")
        if target.is_dir():
            shutil.rmtree(target)
        elif target.exists():
            target.unlink()


def load_status(state_file: Optional[Path], baseline_dir: Path) -> CheckerStatus:
    if state_file and state_file.is_file():
        return CheckerStatus.from_dict(json.loads(state_file.read_text(encoding="utf-8")))

    status = CheckerStatus()
    try:
        manifest = json.loads((baseline_dir / "manifest.json").read_text(encoding="utf-8"))
        latest_year = manifest.get("latestYear")
        for yr in manifest.get("years") or []:
            if yr.get("year") == latest_year:
                ydata = json.loads((baseline_dir / yr["dataUrl"]).read_text(encoding="utf-8"))
                status.last_published_at = ydata.get("publishedAt")
                status.baseline_data_version = yr.get("dataVersion")
                status.target_year = latest_year
                break
    except Exception:
        pass
    return status


def _check_early_archived_year_protection(baseline_dir: Path, explicit_year: Optional[int]) -> None:
    """Prevents manual --year selection from ever targeting an ARCHIVED or past historical year."""
    if explicit_year is None:
        return
    manifest = json.loads((baseline_dir / "manifest.json").read_text(encoding="utf-8"))
    years_by_num = {int(y["year"]): y for y in manifest.get("years") or []}
    if explicit_year in years_by_num:
        ydata = json.loads((baseline_dir / years_by_num[explicit_year]["dataUrl"]).read_text(encoding="utf-8"))
        if ydata.get("programStatus") == "ARCHIVED":
            raise PlausibilityError(
                f"Archivschutz: Manuell gewähltes Jahr {explicit_year} hat Status ARCHIVED und ist schreibgeschützt."
            )
    elif explicit_year < int(manifest["latestYear"]):
        raise PlausibilityError(
            f"Archivschutz: Manuell gewähltes vergangenes Jahr {explicit_year} "
            f"(< latestYear {manifest['latestYear']}) wird nicht automatisch angelegt."
        )


def execute_check(
    baseline_dir: Path,
    schema_dir: Path,
    output_dir: Path,
    state_file: Optional[Path] = None,
    overrides_file: Optional[Path] = None,
    explicit_year: Optional[int] = None,
    dry_run: bool = True,
    fixture_dir: Optional[Path] = None,
    fetcher: Optional[Fetcher] = None,
    config: CheckerConfig = CheckerConfig(),
    now_iso: Optional[str] = None,
    published_baseline_dir: Optional[Path] = None,
    research_new_bands: bool = False,
    research_dir: Optional[Path] = None,
    curated_research_dir: Optional[Path] = None,
    research_fetcher: Optional[Any] = None,
    editorial_file: Optional[Path] = None,
    research_seconds: int = 0,
) -> RunResult:
    """
    Runs a complete ROCKHARZ data check.
    Guarantees:
    - Prefers `published_baseline_dir` (last valid published package) over bundled assets when available.
    - Rejects overlapping/symlinked paths BEFORE any read/write/delete.
    - Removes stale candidates in output_dir BEFORE processing so failed runs never leak old candidates.
    - Fully validates active baseline against all schemas & domain rules BEFORE processing.
    - Never modifies baseline_dir, published_baseline_dir, or protected app assets.
    - Never auto-publishes (candidate publishedAt remains null).
    """
    baseline_dir = Path(baseline_dir)
    schema_dir = Path(schema_dir)
    output_dir = Path(output_dir)
    if published_baseline_dir is not None:
        published_baseline_dir = Path(published_baseline_dir)
    if state_file is not None:
        state_file = Path(state_file)
    if overrides_file is not None:
        overrides_file = Path(overrides_file)
    if fixture_dir is not None:
        fixture_dir = Path(fixture_dir)

    check_time = utc_now_iso(now_iso)

    # 0. Strict path & symlink protection BEFORE touching the filesystem!
    try:
        validate_execution_paths(
            baseline_dir=baseline_dir,
            schema_dir=schema_dir,
            output_dir=output_dir,
            state_file=state_file,
            overrides_file=overrides_file,
            fixture_dir=fixture_dir,
            published_baseline_dir=published_baseline_dir,
        )
    except PathSafetyError as exc:
        status = CheckerStatus(
            last_check_at=check_time,
            last_result="ERROR_PATH_SAFETY",
            last_error=str(exc),
        )
        payload = build_report_payload(
            status=status,
            dry_run=dry_run,
            error_message=str(exc),
        )
        return RunResult(
            exit_code=1,
            status=status,
            report_payload=payload,
            report_json_path=None,
            report_md_path=None,
            status_path=None,
            candidate_dir=None,
        )

    # Prefer last valid published package over bundled assets when present
    using_published_baseline = (
        published_baseline_dir is not None and (published_baseline_dir / "manifest.json").is_file()
    )
    if using_published_baseline:
        baseline_dir = published_baseline_dir  # type: ignore[assignment]

    output_dir.mkdir(parents=True, exist_ok=True)

    # Remove any stale candidate_package immediately so a failed run can NEVER expose an old candidate!
    _safe_cleanup_stale_candidates(output_dir)

    try:
        # Validate package paths before opening any year path from its manifest.
        status = load_status(state_file, baseline_dir) if state_file and state_file.is_file() else CheckerStatus()
    except (ValueError, KeyError, TypeError, AttributeError) as exc:
        status = CheckerStatus(last_check_at=check_time, last_result="ERROR_STATE_PRESERVED",
                               last_error=f"Gespeicherter Prüfzustand kann nicht gelesen werden: {exc}")
        payload = build_report_payload(status, dry_run, error_message=status.last_error)
        json_p, md_p, _ = write_reports(output_dir, payload, status)
        return RunResult(1, status, payload, json_p, md_p, None)
    previous_status = deepcopy(status)
    requests = None
    status.last_check_at = check_time
    status.last_error = None

    snapshot: Optional[OfficialSnapshot] = None
    diff_outcome: Optional[DiffOutcome] = None
    val_report: Optional[ValidationReport] = None
    guard_report: Optional[ValidationReport] = None
    final_candidate_dir: Optional[Path] = None

    try:
        # 1. Fully validate baseline package BEFORE processing
        baseline_val = validate_package_directory(
            package_dir=baseline_dir,
            schema_dir=schema_dir,
            allow_signed_index_files=using_published_baseline,
        )
        if not baseline_val.is_valid:
            raise ValueError(
                "Baseline-Datenpaket ist ungültig (Abbruch vor Verarbeitung): "
                + "; ".join(baseline_val.errors)
            )

        baseline_manifest = json.loads((baseline_dir / "manifest.json").read_text(encoding="utf-8"))
        baseline_latest_year = int(baseline_manifest["latestYear"])

        # Seed last_published_at if still empty
        if status.last_published_at is None:
            for yr in baseline_manifest.get("years") or []:
                if yr.get("year") == (explicit_year or baseline_latest_year):
                    ydata = json.loads((baseline_dir / yr["dataUrl"]).read_text(encoding="utf-8"))
                    status.last_published_at = ydata.get("publishedAt")
                    break

        # Early archived-year guard before making network requests
        _check_early_archived_year_protection(baseline_dir, explicit_year)

        # Validate editorial input before network work or candidate creation.
        decisions = load_decisions(editorial_file or Path(__file__).with_name("editorial.json"), status.observations)
        articles = status.last_successful_snapshot.get("newsArticles", {})
        article_cursor = status.last_successful_snapshot.get("articleRecheckCursor", 0)
        validate_article_register(articles, article_cursor)
        news_resolver = BandIdentityResolver(
            json.loads((baseline_dir / "bands.json").read_bytes()),
            json.loads((baseline_dir / "id_registry.json").read_bytes())["bands"])
        # 2. Fetch official data
        active_fetcher: Fetcher
        if fetcher is not None:
            active_fetcher = fetcher
        elif fixture_dir is not None:
            active_fetcher = FixtureFetcher(fixture_dir=fixture_dir, config=config)
        else:
            active_fetcher = SafeHttpFetcher(config=config)

        requests = CheckedSources(active_fetcher)
        snapshot = fetch_official_snapshot(
            fetcher=requests,
            baseline_latest_year=baseline_latest_year,
            fetched_at=check_time,
            explicit_year=explicit_year,
            previous_news_id=status.newest_news_id,
            news_resolver=news_resolver,
            previous_articles=articles,
            previous_article_cursor=article_cursor,
        )

        if any("error" in req for req in requests.requests):
            raise FetchError("Mindestens eine offizielle Quelle konnte nicht geprüft werden.")
        if isinstance(active_fetcher, SafeHttpFetcher) and any(
            row.get("itemsParsed") == 0 and "/posts" in row["name"] for row in snapshot.sources_checked
        ):
            raise StructureParseError("Leere Nachrichtenseite verhindert die Prüfung offizieller Änderungen.")
        year_entry = next((y for y in baseline_manifest["years"] if y["year"] == snapshot.target_year), None)
        year_data = json.loads((baseline_dir / year_entry["dataUrl"]).read_bytes()) if year_entry else {}
        status.last_published_at = year_data.get("publishedAt")

        prior_revisions = status.last_successful_snapshot.get("attachmentRevisions", {})
        revisions = {}
        attachment_checks = {}
        for hint in snapshot.review_hints:
            if not hint.details.get("attachment"):
                continue
            url = hint.source_url
            key = hashlib.sha256(url.encode()).hexdigest()
            if key not in attachment_checks:
                revision = None
                outcome = "Keine aktuelle Versionskennung"
                if hasattr(active_fetcher, "attachment_revision") and len(attachment_checks) < 12:
                    try:
                        revision = active_fetcher.attachment_revision(url)
                        outcome = "HEAD mit Versionskennung" if revision else outcome
                    except FetchError:
                        outcome = "HEAD fehlgeschlagen"
                if revision or key in prior_revisions:
                    revisions[key] = revision or prior_revisions[key]
                attachment_checks[key] = {"url": url, "result": outcome}
            if key in revisions:
                hint.details["revision"] = revisions[key]

        # 3. Diff & build candidate in memory (preserving original detection timestamps of repeated unpublished changes)
        overrides = ManualOverrides.load(overrides_file)
        diff_outcome = run_diff_and_build_candidate(
            baseline_dir=baseline_dir,
            snapshot=snapshot,
            overrides=overrides,
            config=config,
            prior_detected_at={**{k: v["firstSeen"] for k, v in status.observations.items()},
                               **status.pending_change_detected_at},
        )

        status.target_year = diff_outcome.target_year
        status.baseline_data_version = diff_outcome.baseline_data_version
        status.candidate_data_version = diff_outcome.candidate_data_version

        # 4. If substantive changes detected, stage to temporary dir & run full validation before keeping candidate
        candidate_target = output_dir / "candidate_package"
        active_keys = set(diff_outcome.active_pending_detected_at)
        rejected = active_keys.intersection(k for k, v in decisions.items() if v == "REJECTED")
        if diff_outcome.has_changes and not rejected:
            staging_root = Path(tempfile.mkdtemp(prefix="rhz_candidate_stage_", dir=str(output_dir)))
            try:
                for rel_path, content_bytes in diff_outcome.candidate_files.items():
                    dest = staging_root / rel_path
                    dest.parent.mkdir(parents=True, exist_ok=True)
                    dest.write_bytes(content_bytes)

                val_report = validate_package_directory(
                    package_dir=staging_root,
                    schema_dir=schema_dir,
                    expected_checksums=diff_outcome.candidate_checksums,
                )
                guard_report = validate_candidate_against_baseline(
                    baseline_dir=baseline_dir,
                    candidate_dir=staging_root,
                    target_year=diff_outcome.target_year,
                    expect_data_change=True,
                )

                if not val_report.is_valid or not guard_report.is_valid:
                    all_errs = val_report.errors + guard_report.errors
                    raise ValueError(
                        "Kandidaten-Validierung fehlgeschlagen (Kandidat verworfen): "
                        + "; ".join(all_errs)
                    )

                shutil.move(str(staging_root), str(candidate_target))
                final_candidate_dir = candidate_target
            except Exception:
                if staging_root.exists():
                    shutil.rmtree(staging_root, ignore_errors=True)
                raise

            status.last_successful_check_at = check_time
            # Preserve original last_data_change_at if all detected changes were already known in prior run!
            if diff_outcome.new_change_detected or status.last_data_change_at is None:
                status.last_data_change_at = check_time
            status.pending_change_detected_at = dict(diff_outcome.active_pending_detected_at)
            status.last_result = "CHANGES_DETECTED_CANDIDATE_VALID"
        else:
            status.last_successful_check_at = check_time
            status.pending_change_detected_at = {}
            status.last_result = "EDITORIAL_REJECTION" if rejected else "NO_CHANGES"

        entries = [c.to_report_dict() for c in diff_outcome.changes]
        entries += [c.to_report_dict() for c in diff_outcome.metadata_changes]
        for hint in diff_outcome.review_hints:
            if hint.severity != "INFO":
                row = hint.to_dict()
                entries.append({**row, "changeKey": review_key(hint, snapshot.target_year)})
        current_keys = {row.get("changeId") or row["changeKey"] for row in entries}
        tracked_news_keys = {f"hint_{row['year']}_{row['revision']}"
                             for row in snapshot.news_articles.values() if row["year"] == snapshot.target_year}
        retained_keys = {key for key in tracked_news_keys - current_keys
                         if status.observations.get(key, {}).get("present") is True}
        seen, new_keys, migrations = record_observations(
            status, entries, decisions, snapshot.target_year, check_time, retained_keys)
        status.newest_news_id = snapshot.newest_news_id or status.newest_news_id
        if not rejected and any(h.code in ("RUNNING_ORDER_MANUAL", "SIGNING_MANUAL") for h in diff_outcome.review_hints) and not final_candidate_dir:
            status.last_result = "MANUAL_SOURCE_REVIEW"

        payload = build_report_payload(
            status=status,
            dry_run=dry_run,
            snapshot=snapshot,
            diff_outcome=diff_outcome,
            validation_report=val_report,
            baseline_guard_report=guard_report,
            candidate_dir=final_candidate_dir,
        )

        # Optional, strikt fehlerisolierte automatische Bandrecherche für neu erkannte Bands (Phase 09C).
        # Netzwerk- oder Recherchefehler dürfen den Festival-Datenchecker niemals abbrechen oder korrumpieren!
        research_report_path: Optional[Path] = None
        research_store_path: Optional[Path] = None
        research_warning: Optional[str] = None
        payload["sourceRequests"] = requests.requests
        payload["researchEnabled"] = research_new_bands
        payload["attachmentChecks"] = list(attachment_checks.values())
        payload["baselineManifestSha256"] = hashlib.sha256((baseline_dir / "manifest.json").read_bytes()).hexdigest()
        payload["editorialDecisions"] = dict(decisions)
        payload["knownBandCount"] = len(year_data.get("bandIds", []))
        payload["approvedYearChecksum"] = year_entry["checksumSha256"] if year_entry else None
        payload["observedBandCount"] = next(s["itemsParsed"] for s in snapshot.sources_checked if s["name"].startswith("Bandübersicht"))
        payload["openReviewIds"] = sorted(k for k in seen if decisions.get(k) is None)
        payload["newObservationIds"] = sorted(new_keys)
        payload["observationMigrations"] = migrations
        payload["retainedObservationIds"] = sorted(retained_keys)
        for hint, row in zip(diff_outcome.review_hints, payload["reviewHints"], strict=True):
            if hint.severity != "INFO":
                key = review_key(hint, snapshot.target_year)
                row["observationId"] = key
                row["reviewStatus"] = decisions.get(key, "PENDING")
        payload["candidateBlockedBy"] = sorted(rejected)
        checksums = payload["candidateChecksumsSha256"]
        package_digest = hashlib.sha256(json.dumps(checksums, sort_keys=True).encode()).hexdigest() if checksums else None
        payload["candidateUnchanged"] = bool(package_digest and package_digest == status.last_successful_snapshot.get("candidateDigest"))
        status.last_successful_snapshot = {
            "candidateDigest": package_digest,
            "attachmentRevisions": revisions,
            "newsArticles": snapshot.news_articles,
            "articleRecheckCursor": snapshot.article_recheck_cursor,
            "checkedAt": check_time, "targetYear": snapshot.target_year,
            "knownBandCount": payload["knownBandCount"], "observedBandCount": payload["observedBandCount"],
            "approvedYearChecksum": payload["approvedYearChecksum"], "publishedAt": status.last_published_at,
            "baselineManifestSha256": payload["baselineManifestSha256"], "sources": snapshot.sources_checked,
            "observedChangeIds": sorted(active_keys),
        }
        payload["status"] = status.to_dict()
        band_changes = [c for c in diff_outcome.changes if c.change_type in ("NEW_BAND", "REPLACEMENT_BAND")]
        refused_bands = {c.band_id for c in band_changes if c.change_id in rejected}
        research_targets = [(c.band_name, c.band_id) for c in band_changes if c.band_id not in refused_bands]
        if research_new_bands and research_targets:
            target_research_dir = Path(research_dir) if research_dir is not None else (output_dir / "band_research")
            previous_handler = None
            try:
                if research_seconds and hasattr(signal, "SIGALRM"):
                    previous_handler = signal.signal(signal.SIGALRM, research_deadline)
                    signal.alarm(research_seconds)
                _assert_no_symlink_components(target_research_dir, "Recherche")
                _assert_no_symlinks_inside(target_research_dir, "Recherche")
                if any(_paths_overlap(target_research_dir, p) for p in (baseline_dir, schema_dir, candidate_target, *_PROTECTED_ASSET_DIRS)):
                    raise PathSafetyError("Rechercheverzeichnis überschneidet sich mit geschützten Daten.")
                from .band_research import run_band_research_batch

                registry_path = _REPO_ROOT / "docs/band_research/band_image_registry.json"
                if not registry_path.is_file() or not json.loads(registry_path.read_bytes()).get("bands"):
                    raise ValueError("Bildregister fehlt. Recherche bis zur Wiederherstellung gesperrt.")
                batch_res = run_band_research_batch(
                    output_dir=target_research_dir,
                    explicit_bands=research_targets,
                    retry_incomplete=True,
                    baseline_dir=baseline_dir,
                    curated_research_dir=curated_research_dir or (_REPO_ROOT / "docs" / "band_research"),
                    image_registry_path=registry_path,
                    fetcher=research_fetcher,
                    now_iso=check_time,
                )
                research_report_path = batch_res.report_path
                research_store_path = batch_res.store_path
                payload["bandResearch"] = {
                    "enabled": True,
                    "researchedBandIds": batch_res.researched_band_ids,
                    "skippedExistingBandIds": batch_res.skipped_existing_band_ids,
                    "skippedProtectedBandIds": batch_res.skipped_protected_band_ids,
                    "proposalsPath": str(batch_res.store_path),
                    "reportPath": str(batch_res.report_path),
                }
            except (Exception, ResearchDeadline) as exc:
                research_warning = f"Automatische Bandrecherche fehlgeschlagen (Datenchecker bleibt unberührt): {exc}"
                payload["bandResearch"] = {
                    "enabled": True,
                    "warning": research_warning,
                }
            finally:
                if previous_handler is not None:
                    signal.alarm(0)
                    signal.signal(signal.SIGALRM, previous_handler)

        json_p, md_p, st_p = write_reports(output_dir, payload, status, state_file=state_file)
        return RunResult(
            exit_code=0,
            status=status,
            report_payload=payload,
            report_json_path=json_p,
            report_md_path=md_p,
            status_path=st_p,
            candidate_dir=final_candidate_dir,
            research_report_path=research_report_path,
            research_store_path=research_store_path,
            research_warning=research_warning,
        )

    except (FetchError, StructureParseError, PlausibilityError, PathSafetyError, ValueError, FileNotFoundError) as exc:
        # Ensure no stale candidate remains on any failure path
        try:
            _safe_cleanup_stale_candidates(output_dir)
        except Exception:
            pass
        status = previous_status
        status.last_check_at = check_time
        status.last_error = str(exc)
        status.last_failed_check = {"checkedAt": check_time, "reason": str(exc),
                                    "requests": requests.requests if requests else []}
        status.last_result = "ERROR_BASELINE_PRESERVED"
        payload = build_report_payload(
            status=status,
            dry_run=dry_run,
            snapshot=snapshot,
            diff_outcome=diff_outcome,
            validation_report=val_report,
            baseline_guard_report=guard_report,
            candidate_dir=None,
            error_message=str(exc),
        )
        payload["sourceRequests"] = requests.requests if requests else []
        json_p, md_p, st_p = write_reports(output_dir, payload, status, state_file=state_file)
        return RunResult(
            exit_code=1,
            status=status,
            report_payload=payload,
            report_json_path=json_p,
            report_md_path=md_p,
            status_path=st_p,
            candidate_dir=None,
        )

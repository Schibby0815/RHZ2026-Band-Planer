"""End-to-end orchestration of the ROCKHARZ data checker with strict path, symlink & baseline protection."""

from __future__ import annotations

import json
import os
import shutil
import tempfile
from dataclasses import dataclass
from datetime import datetime, timezone
from pathlib import Path
from typing import Any, Dict, Iterable, Optional

from .config import CheckerConfig
from .diff_engine import DiffOutcome, ManualOverrides, PlausibilityError, run_diff_and_build_candidate
from .http_client import FetchError, Fetcher, FixtureFetcher, SafeHttpFetcher
from .models import CheckerStatus, OfficialSnapshot
from .parsers import StructureParseError, fetch_official_snapshot
from .reporter import build_report_payload, write_reports
from .validator import ValidationReport, validate_candidate_against_baseline, validate_package_directory

_REPO_ROOT = Path(__file__).resolve().parent.parent.parent
_PROTECTED_ASSET_DIRS = (
    (_REPO_ROOT / "app" / "src" / "main" / "assets").resolve(),
    (_REPO_ROOT / "app" / "src" / "archiveTest" / "assets").resolve(),
)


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

    status = load_status(state_file, baseline_dir)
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

        # 2. Fetch official data
        active_fetcher: Fetcher
        if fetcher is not None:
            active_fetcher = fetcher
        elif fixture_dir is not None:
            active_fetcher = FixtureFetcher(fixture_dir=fixture_dir, config=config)
        else:
            active_fetcher = SafeHttpFetcher(config=config)

        snapshot = fetch_official_snapshot(
            fetcher=active_fetcher,
            baseline_latest_year=baseline_latest_year,
            fetched_at=check_time,
            explicit_year=explicit_year,
        )

        # 3. Diff & build candidate in memory (preserving original detection timestamps of repeated unpublished changes)
        overrides = ManualOverrides.load(overrides_file)
        diff_outcome = run_diff_and_build_candidate(
            baseline_dir=baseline_dir,
            snapshot=snapshot,
            overrides=overrides,
            config=config,
            prior_detected_at=status.pending_change_detected_at,
        )

        status.target_year = diff_outcome.target_year
        status.baseline_data_version = diff_outcome.baseline_data_version
        status.candidate_data_version = diff_outcome.candidate_data_version

        # 4. If substantive changes detected, stage to temporary dir & run full validation before keeping candidate
        candidate_target = output_dir / "candidate_package"
        if diff_outcome.has_changes:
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
            status.last_result = "NO_CHANGES"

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
        if research_new_bands and final_candidate_dir is not None:
            target_research_dir = Path(research_dir) if research_dir is not None else (output_dir / "band_research")
            try:
                from .band_research import run_band_research_batch

                batch_res = run_band_research_batch(
                    output_dir=target_research_dir,
                    candidate_dir=final_candidate_dir,
                    baseline_dir=baseline_dir,
                    curated_research_dir=curated_research_dir or (_REPO_ROOT / "docs" / "band_research"),
                    image_registry_path=_REPO_ROOT / "docs/band_research/band_image_registry.json",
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
            except Exception as exc:
                research_warning = f"Automatische Bandrecherche fehlgeschlagen (Datenchecker bleibt unberührt): {exc}"
                payload["bandResearch"] = {
                    "enabled": True,
                    "warning": research_warning,
                }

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
        status.last_error = str(exc)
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

"""Deterministic diffing, safe identity handling, metadata change detection, and candidate builder."""

from __future__ import annotations

import copy
import hashlib
import json
from dataclasses import dataclass, field
from datetime import date, datetime, timedelta
from pathlib import Path
from typing import Any, Dict, List, Optional, Set, Tuple

from .config import CheckerConfig, FESTIVAL_DAY_BOUNDARY_HOUR, FESTIVAL_TIMEZONE
from .identity import BandIdentityResolver, allocate_new_event_id, normalize_band_display_name
from .models import (
    DetectedChange,
    MetadataChange,
    OfficialSnapshot,
    ParsedBandMention,
    ParsedScheduleSlot,
    ReviewHint,
    SourceRef,
)
from .validator import compute_sha256, parse_local_dt


class PlausibilityError(Exception):
    """Raised when fetched official data appears empty, truncated, or structurally implausible."""


@dataclass
class ManualOverrides:
    manual_aliases: Dict[str, str] = field(default_factory=dict)
    locked_event_ids: Set[str] = field(default_factory=set)
    protected_band_ids: Set[str] = field(default_factory=set)
    event_overrides: Dict[str, Dict[str, Any]] = field(default_factory=dict)
    confirmed_distinct_names: Set[str] = field(default_factory=set)

    @classmethod
    def load(cls, path: Optional[Path]) -> "ManualOverrides":
        if path is None or not path.is_file():
            return cls()
        raw = json.loads(path.read_text(encoding="utf-8"))
        return cls(
            manual_aliases=dict(raw.get("manualAliases") or {}),
            locked_event_ids=set(raw.get("lockedEventIds") or []),
            protected_band_ids=set(raw.get("protectedBandIds") or []),
            event_overrides=dict(raw.get("eventOverrides") or {}),
            confirmed_distinct_names=set(raw.get("confirmedDistinctBands") or []),
        )


@dataclass
class DiffOutcome:
    target_year: int
    festival_id: str
    has_changes: bool
    baseline_data_version: int
    candidate_data_version: int
    changes: List[DetectedChange]
    metadata_changes: List[MetadataChange]
    review_hints: List[ReviewHint]
    candidate_files: Dict[str, bytes]  # relative path -> UTF-8 LF bytes (empty if no changes)
    candidate_checksums: Dict[str, str]
    active_pending_detected_at: Dict[str, str] = field(default_factory=dict)
    new_change_detected: bool = False


def _canonical_json_bytes(obj: Any) -> bytes:
    """Deterministic UTF-8 JSON with 2-space indentation and LF newlines."""
    text = json.dumps(obj, ensure_ascii=False, indent=2) + "\n"
    return text.encode("utf-8")


def _make_deterministic_change_id(
    festival_id: str,
    data_version: int,
    change_type: str,
    band_id: Optional[str],
    event_id: Optional[str],
    old_value: Optional[str],
    new_value: Optional[str],
) -> str:
    payload = "|".join([
        festival_id,
        str(data_version),
        change_type,
        band_id or "",
        event_id or "",
        old_value or "",
        new_value or "",
    ])
    digest = hashlib.sha256(payload.encode("utf-8")).hexdigest()[:12]
    return f"chg_{festival_id.replace('-', '_')}_v{data_version}_{change_type.lower()}_{digest}"


def _make_deterministic_metadata_key(
    festival_id: str,
    data_version: int,
    field_name: str,
    old_value: Optional[str],
    new_value: Optional[str],
) -> str:
    payload = "|".join([festival_id, str(data_version), "META", field_name, old_value or "", new_value or ""])
    digest = hashlib.sha256(payload.encode("utf-8")).hexdigest()[:12]
    return f"meta_{festival_id.replace('-', '_')}_v{data_version}_{field_name.lower()}_{digest}"


def _format_time_range(start_time: Optional[str], end_time: Optional[str]) -> Optional[str]:
    if not start_time and not end_time:
        return None
    if start_time and end_time:
        return f"{start_time} - {end_time}"
    return start_time or end_time


def _merge_source(sources: List[Dict[str, Any]], new_src: SourceRef) -> List[Dict[str, Any]]:
    new_dict = new_src.to_schema_dict()
    for existing in sources:
        if existing.get("sourceId") == new_dict["sourceId"] and existing.get("url") == new_dict.get("url"):
            return sources
    return list(sources) + [new_dict]


def _match_slots_safely(
    existing_active: List[Dict[str, Any]],
    incoming_slots: List[ParsedScheduleSlot],
    default_stage: Optional[str] = None,
) -> Tuple[List[Tuple[Dict[str, Any], ParsedScheduleSlot]], List[ParsedScheduleSlot], bool]:
    """
    Matches incoming schedule slots to existing active events WITHOUT relying solely on list position:
    1. Exact matches on (dayDate, startTime, endTime, stage) are always paired 1:1 regardless of HTML order.
    2. Single existing event + single incoming slot is an unambiguous 1:1 update.
    3. Zero existing events + single incoming slot is a single unambiguous new event.
    4. Any remaining unmatched multi-slot / multi-event case (len(existing) > 1 or len(incoming) > 1)
       is flagged as ambiguous (MANUAL_REVIEW) and NEVER matched by list index.
    """
    if len(existing_active) == 1 and len(incoming_slots) == 1:
        return [(existing_active[0], incoming_slots[0])], [], False
    if len(existing_active) == 0 and len(incoming_slots) == 1:
        return [], [incoming_slots[0]], False

    paired: List[Tuple[Dict[str, Any], ParsedScheduleSlot]] = []
    used_existing: Set[int] = set()
    used_incoming: Set[int] = set()

    for s_idx, slot in enumerate(incoming_slots):
        slot_stage = slot.stage or default_stage
        slot_sig = (slot.day_date, slot.start_time, slot.end_time, slot_stage)
        for e_idx, evt in enumerate(existing_active):
            if e_idx in used_existing:
                continue
            evt_sig = (evt.get("dayDate"), evt.get("startTime"), evt.get("endTime"), evt.get("stage"))
            if evt_sig == slot_sig:
                paired.append((evt, slot))
                used_existing.add(e_idx)
                used_incoming.add(s_idx)
                break

    unmatched_existing = [e for i, e in enumerate(existing_active) if i not in used_existing]
    unmatched_incoming = [s for i, s in enumerate(incoming_slots) if i not in used_incoming]

    if not unmatched_existing and not unmatched_incoming:
        return paired, [], False

    return paired, [], True


def _events_fit_date_range(events: List[Dict[str, Any]], start_str: Optional[str], end_str: Optional[str]) -> bool:
    if not start_str or not end_str:
        return True
    try:
        s_date = date.fromisoformat(start_str)
        e_date = date.fromisoformat(end_str)
    except ValueError:
        return False
    if e_date < s_date:
        return False
    fest_start = datetime(s_date.year, s_date.month, s_date.day, FESTIVAL_DAY_BOUNDARY_HOUR, 0)
    fest_end = datetime(e_date.year, e_date.month, e_date.day, FESTIVAL_DAY_BOUNDARY_HOUR, 0) + timedelta(days=1)

    for evt in events:
        if evt.get("dayDate"):
            dd = date.fromisoformat(evt["dayDate"])
            if dd < s_date or dd > e_date:
                return False
        st = parse_local_dt(evt["startTime"]) if evt.get("startTime") else None
        et = parse_local_dt(evt["endTime"]) if evt.get("endTime") else None
        if st and (st < fest_start or st >= fest_end):
            return False
        if et and et > fest_end:
            return False
    return True


def run_diff_and_build_candidate(
    baseline_dir: Path,
    snapshot: OfficialSnapshot,
    overrides: ManualOverrides = ManualOverrides(),
    config: CheckerConfig = CheckerConfig(),
    prior_detected_at: Optional[Dict[str, str]] = None,
) -> DiffOutcome:
    """
    Compares OfficialSnapshot against the last valid baseline package and generates a
    validated unpublished candidate package only if substantive changes exist.
    """
    baseline_dir = Path(baseline_dir)
    prior_map: Dict[str, str] = dict(prior_detected_at or {})

    manifest = json.loads((baseline_dir / "manifest.json").read_text(encoding="utf-8"))
    bands: List[Dict[str, Any]] = json.loads((baseline_dir / "bands.json").read_text(encoding="utf-8"))
    registry: Dict[str, Any] = json.loads((baseline_dir / "id_registry.json").read_text(encoding="utf-8"))
    changelog: List[Dict[str, Any]] = json.loads((baseline_dir / "changelog.json").read_text(encoding="utf-8"))

    target_year = snapshot.target_year
    festival_id = f"rhz-{target_year}"
    review_hints: List[ReviewHint] = list(snapshot.review_hints)

    # Locate baseline year file (if year already exists)
    years_by_num: Dict[int, Dict[str, Any]] = {y["year"]: y for y in manifest["years"]}
    baseline_year_entry = years_by_num.get(target_year)

    if baseline_year_entry is not None:
        baseline_year_path = baseline_dir / baseline_year_entry["dataUrl"]
        baseline_year_data = json.loads(baseline_year_path.read_text(encoding="utf-8"))
        if baseline_year_data.get("programStatus") == "ARCHIVED":
            raise PlausibilityError(
                f"Archivschutz: Festivaljahr {target_year} hat Status ARCHIVED und darf nicht automatisch überschrieben werden."
            )
        baseline_version = int(baseline_year_entry["dataVersion"])
    else:
        if target_year < int(manifest["latestYear"]):
            raise PlausibilityError(
                f"Archivschutz: Vergangenes Jahr {target_year} (< latestYear {manifest['latestYear']}) "
                "wird nicht automatisch angelegt."
            )
        baseline_version = 0
        baseline_year_data = {
            "festivalId": festival_id,
            "year": target_year,
            "name": f"ROCKHARZ {target_year}",
            "startDate": snapshot.start_date,
            "endDate": snapshot.end_date,
            "timeZone": FESTIVAL_TIMEZONE,
            "programStatus": "ANNOUNCED",
            "bandIds": [],
            "eventIds": [],
            "themePresetId": None,
            "dataVersion": 1,
            "publishedAt": None,
            "sources": [],
            "events": [],
        }

    # --- Plausibility checks against empty / broken / severely truncated scrapes ---
    observed_raw_mentions = (
        len(snapshot.bands_page_bands)
        + len(snapshot.daily_split_bands)
        + len(snapshot.running_order_slots)
    )
    if observed_raw_mentions == 0:
        raise PlausibilityError(
            f"Unvollständige Daten: Keine offiziellen Band- oder Programmdaten für {target_year} gefunden."
        )

    existing_active_band_ids = {
        e["bandId"]
        for e in baseline_year_data.get("events", [])
        if e.get("type") == "BAND" and e.get("status") != "CANCELLED"
    }
    primary_band_count = max(
        len({s.raw_name.casefold() for s in snapshot.bands_page_bands}),
        len({s.raw_name.casefold() for s in snapshot.daily_split_bands}),
        len({s.raw_name.lower() for s in snapshot.running_order_slots}),
    )
    if existing_active_band_ids and snapshot.bands_page_bands and (
        len({m.raw_name.casefold() for m in snapshot.bands_page_bands})
        < len(existing_active_band_ids) * (1 - config.max_unexplained_drop_ratio)
    ):
        raise PlausibilityError("Unvollständige Daten: unplausibler Datenschwund in der offiziellen Bandübersicht.")
    if existing_active_band_ids and primary_band_count < config.min_plausible_band_count:
        raise PlausibilityError(
            f"Unvollständige Daten: Nur {primary_band_count} Bands erkannt "
            f"(Baseline hat {len(existing_active_band_ids)} aktive Bands, Minimum {config.min_plausible_band_count})."
        )
    if existing_active_band_ids:
        drop_ratio = max(0.0, (len(existing_active_band_ids) - primary_band_count) / len(existing_active_band_ids))
        if drop_ratio > config.max_unexplained_drop_ratio and len(snapshot.cancellations) == 0:
            raise PlausibilityError(
                f"Unplausibler Datenschwund erkannt: {primary_band_count} statt {len(existing_active_band_ids)} "
                f"Bands ({drop_ratio:.0%} Rückgang ohne Absagemeldungen). Abbruch zum Schutz des Bestands."
            )

    # --- Prepare mutable deep copies for candidate construction ---
    cand_bands = copy.deepcopy(bands)
    cand_reg = copy.deepcopy(registry)
    cand_year = copy.deepcopy(baseline_year_data)
    cand_manifest = copy.deepcopy(manifest)
    cand_changelog = copy.deepcopy(changelog)

    resolver = BandIdentityResolver(
        bands=cand_bands,
        registry_bands=cand_reg["bands"],
        manual_aliases=overrides.manual_aliases,
        confirmed_distinct_names=overrides.confirmed_distinct_names,
    )

    cand_band_map: Dict[str, Dict[str, Any]] = {b["bandId"]: b for b in cand_bands}
    all_reg_event_ids: Set[str] = {e["eventId"] for e in cand_reg["events"]}
    cand_events: List[Dict[str, Any]] = cand_year["events"]

    next_version = baseline_version + 1 if baseline_year_entry is not None else 1
    changes: List[DetectedChange] = []
    metadata_changes: List[MetadataChange] = []
    active_pending_detected_at: Dict[str, str] = {}
    new_change_detected = False

    emitted_identity_hints: Set[Tuple[str, str]] = set()

    def effective_detected_at(change_key: str) -> str:
        nonlocal new_change_detected
        if change_key in prior_map:
            det = prior_map[change_key]
        else:
            det = snapshot.fetched_at
            new_change_detected = True
        active_pending_detected_at[change_key] = det
        return det

    def resolve_safely(
        raw_name: str,
        source: SourceRef,
        allow_create: bool = True,
        context_label: str = "Programm",
    ) -> Tuple[Optional[str], bool]:
        """
        Resolves a band name safely:
        - Deterministic unambiguous match -> returns (bandId, False)
        - Ambiguous alias OR fuzzy similarity -> NEVER auto-resolves and NEVER creates duplicate;
          emits MANUAL_REVIEW ReviewHint and returns (None, False)
        - Genuinely unknown distinct name -> creates new deterministic bandId iff allow_create=True.
        """
        clean = normalize_band_display_name(raw_name)
        if not clean:
            return None, False

        for hint in snapshot.review_hints:
            if hint.code == "BAND_NAME_CHANGE" and str(hint.raw_name).casefold() == clean.casefold():
                old = resolver.resolve_detailed(hint.details["oldName"]).match
                current_resolution = resolver.resolve_detailed(clean)
                current = current_resolution.match
                if current is not None:
                    # An announced rename cannot hijack a different existing artist.
                    return current.band_id, False
                if old and not current_resolution.requires_manual_review:
                    return old.band_id, False
                return None, False
        res = resolver.resolve_detailed(clean)
        if res.match is not None:
            if res.match.match_kind == "VERIFIED_ALIAS":
                hk = ("VERIFIED_ALIAS", clean.lower())
                if hk not in emitted_identity_hints:
                    emitted_identity_hints.add(hk)
                    review_hints.append(
                        ReviewHint(
                            code="VERIFIED_ALIAS_MATCHED",
                            severity="INFO",
                            message=res.match.note or f"Expliziter Alias '{clean}' -> '{res.match.canonical_name}'",
                            source_url=source.url,
                            band_id=res.match.band_id,
                            raw_name=clean,
                        )
                    )
            return res.match.band_id, False

        if res.ambiguous_band_ids:
            hk = ("AMBIGUOUS", clean.lower())
            if hk not in emitted_identity_hints:
                emitted_identity_hints.add(hk)
                review_hints.append(
                    ReviewHint(
                        code="AMBIGUOUS_BAND_ALIAS",
                        severity="MANUAL_REVIEW",
                        message=(
                            f"Mehrdeutiger Bandname/Alias '{clean}' ({context_label}) passt auf mehrere "
                            f"bestehende Bands ({', '.join(res.ambiguous_band_ids)}). "
                            "Keine automatische Zuordnung oder Änderung durchgeführt."
                        ),
                        source_url=source.url,
                        raw_name=clean,
                        details={"candidates": list(res.ambiguous_band_ids), "context": context_label},
                    )
                )
            return None, False

        if res.fuzzy_suggestions:
            hk = ("FUZZY", clean.lower())
            if hk not in emitted_identity_hints:
                emitted_identity_hints.add(hk)
                sugg_text = ", ".join(
                    f"'{s.canonical_name}' ({s.band_id}, {s.similarity:.0%})"
                    for s in res.fuzzy_suggestions
                )
                review_hints.append(
                    ReviewHint(
                        code="FUZZY_MATCH_SUGGESTION",
                        severity="MANUAL_REVIEW",
                        message=(
                            f"Ähnlicher Bandname '{clean}' ({context_label}) ohne eindeutige Zuordnung. "
                            f"Vorschlag zur manuellen Prüfung: {sugg_text}. "
                            "Wird nicht automatisch zugeordnet, verändert oder abgesagt."
                        ),
                        source_url=source.url,
                        raw_name=clean,
                        details={
                            "context": context_label,
                            "suggestions": [
                                {
                                    "bandId": s.band_id,
                                    "canonicalName": s.canonical_name,
                                    "similarity": s.similarity,
                                }
                                for s in res.fuzzy_suggestions
                            ],
                        },
                    )
                )
            return None, False

        if not allow_create:
            return None, False

        new_bid = resolver.allocate_new_band_id(clean, cand_band_map.keys())
        # Keep deterministic source timestamp aligned with NEW_BAND change if already detected
        probe_evt_id, _ = allocate_new_event_id(festival_id, new_bid, "BAND", all_reg_event_ids, 1)
        probe_cid = _make_deterministic_change_id(festival_id, next_version, "NEW_BAND", new_bid, probe_evt_id, None, clean)
        src_ts = prior_map.get(probe_cid, snapshot.fetched_at)
        src_for_band = source.with_fetched_at(src_ts)

        new_band_obj: Dict[str, Any] = {
            "bandId": new_bid,
            "name": clean,
            "alternativeNames": [clean],
            "subgenres": [],
            "images": [],
            "sources": [src_for_band.to_schema_dict()],
        }
        cand_bands.append(new_band_obj)
        cand_band_map[new_bid] = new_band_obj

        new_reg_band: Dict[str, Any] = {
            "bandId": new_bid,
            "canonicalName": clean,
            "knownAliases": [clean],
            "internalSourceKey": f"src_{festival_id.replace('-', '_')}_{new_bid}",
            "requiresManualReview": False,
        }
        cand_reg["bands"].append(new_reg_band)
        resolver.register_new_band(new_bid, clean)
        return new_bid, True

    def find_active_events(band_id: str, event_type: str) -> List[Dict[str, Any]]:
        return [
            e for e in cand_events
            if e["bandId"] == band_id and e["type"] == event_type and e["status"] != "CANCELLED"
        ]

    def has_cancelled_event(band_id: str, event_type: str) -> bool:
        return any(
            e["bandId"] == band_id and e["type"] == event_type and e["status"] == "CANCELLED"
            for e in cand_events
        )

    def find_active_event(band_id: str, event_type: str, slot_index: int = 1) -> Optional[Dict[str, Any]]:
        matches = find_active_events(band_id, event_type)
        if not matches or slot_index > len(matches):
            return None
        return matches[slot_index - 1]

    def register_event_in_year(
        band_id: str,
        event_type: str,
        day_date: Optional[str],
        start_time: Optional[str],
        end_time: Optional[str],
        stage: Optional[str],
        status: str,
        source: SourceRef,
        preferred_slot: int = 1,
    ) -> Dict[str, Any]:
        event_id, actual_slot = allocate_new_event_id(
            festival_id=festival_id,
            band_id=band_id,
            event_type=event_type,
            existing_event_ids=all_reg_event_ids,
            preferred_slot_index=preferred_slot,
        )
        all_reg_event_ids.add(event_id)
        if band_id not in cand_year["bandIds"]:
            cand_year["bandIds"].append(band_id)
        if event_id not in cand_year["eventIds"]:
            cand_year["eventIds"].append(event_id)

        evt_obj: Dict[str, Any] = {
            "eventId": event_id,
            "bandId": band_id,
            "festivalId": festival_id,
            "type": event_type,
            "dayDate": day_date,
            "startTime": start_time,
            "endTime": end_time,
            "stage": stage,
            "status": status,
            "sources": [source.to_schema_dict()],
        }
        cand_events.append(evt_obj)
        cand_reg["events"].append({
            "eventId": event_id,
            "festivalId": festival_id,
            "bandId": band_id,
            "type": event_type,
            "slotIndex": actual_slot,
        })
        return evt_obj

    def record_change(
        category_de: str,
        change_type: str,
        band_id: Optional[str],
        event_id: Optional[str],
        old_value: Optional[str],
        new_value: Optional[str],
        source: SourceRef,
    ) -> SourceRef:
        cid = _make_deterministic_change_id(
            festival_id=festival_id,
            data_version=next_version,
            change_type=change_type,
            band_id=band_id,
            event_id=event_id,
            old_value=old_value,
            new_value=new_value,
        )
        det_at = effective_detected_at(cid)
        stable_source = source.with_fetched_at(det_at)
        bname = resolver.canonical_name(band_id) if band_id else ""
        changes.append(
            DetectedChange(
                change_id=cid,
                category_de=category_de,
                change_type=change_type,
                festival_id=festival_id,
                data_version=next_version,
                detected_at=det_at,
                band_id=band_id,
                event_id=event_id,
                band_name=bname,
                old_value=old_value,
                new_value=new_value,
                source=stable_source,
            )
        )
        return stable_source

    def record_metadata_change(
        field_name: str,
        category_de: str,
        old_value: Optional[str],
        new_value: Optional[str],
        source: SourceRef,
    ) -> SourceRef:
        mkey = _make_deterministic_metadata_key(
            festival_id=festival_id,
            data_version=next_version,
            field_name=field_name,
            old_value=old_value,
            new_value=new_value,
        )
        det_at = effective_detected_at(mkey)
        stable_source = source.with_fetched_at(det_at)
        metadata_changes.append(
            MetadataChange(
                change_key=mkey,
                field_name=field_name,
                category_de=category_de,
                festival_id=festival_id,
                data_version=next_version,
                detected_at=det_at,
                old_value=old_value,
                new_value=new_value,
                source=stable_source,
            )
        )
        return stable_source

    # Pre-scan deterministically resolved lineup presence (without mutating catalog) for contradiction detection
    bands_page_known_ids: Set[str] = set()
    for m in snapshot.bands_page_bands:
        r = resolver.resolve_detailed(m.raw_name)
        if r.match:
            bands_page_known_ids.add(r.match.band_id)

    daily_or_ro_known_ids: Set[str] = set()
    for m in snapshot.daily_split_bands:
        r = resolver.resolve_detailed(m.raw_name)
        if r.match:
            daily_or_ro_known_ids.add(r.match.band_id)
    for s in snapshot.running_order_slots:
        r = resolver.resolve_detailed(s.raw_name)
        if r.match:
            daily_or_ro_known_ids.add(r.match.band_id)

    # --- Step 1: Validate & process explicit cancellations / confirmed replacements FIRST ---
    replacement_band_ids: Set[str] = set()
    confirmed_cancelled_band_ids: Set[str] = set()

    # Pre-check contradictions across cancellation proofs
    proof_replacements_by_target: Dict[Tuple[str, str], Set[Optional[str]]] = {}
    all_cancelled_targets: Set[str] = set()
    all_replacement_targets: Set[str] = set()

    for proof in snapshot.cancellations:
        c_res = resolver.resolve_detailed(proof.cancelled_raw_name)
        if c_res.match:
            c_bid = c_res.match.band_id
            all_cancelled_targets.add(c_bid)
            r_norm = normalize_band_display_name(proof.replacement_raw_name).lower() if proof.replacement_raw_name else None
            proof_replacements_by_target.setdefault((c_bid, proof.event_type), set()).add(r_norm)
        if proof.replacement_raw_name:
            r_res = resolver.resolve_detailed(proof.replacement_raw_name)
            if r_res.match:
                all_replacement_targets.add(r_res.match.band_id)

    conflicting_cancel_targets: Set[str] = set()
    for (c_bid, _etype), repls in proof_replacements_by_target.items():
        non_none = {r for r in repls if r is not None}
        if len(non_none) > 1:
            conflicting_cancel_targets.add(c_bid)
    conflicting_cancel_targets |= (all_cancelled_targets & all_replacement_targets)

    for proof in snapshot.cancellations:
        c_res = resolver.resolve_detailed(proof.cancelled_raw_name)
        if c_res.requires_manual_review:
            # Explicitly emit manual review hint via resolve_safely (NEVER auto-cancel fuzzy/ambiguous!)
            resolve_safely(proof.cancelled_raw_name, proof.source, allow_create=False, context_label="Absage-Meldung")
            continue

        if c_res.match is None:
            review_hints.append(
                ReviewHint(
                    code="CANCELLATION_TARGET_UNKNOWN",
                    severity="MANUAL_REVIEW",
                    message=(
                        f"Absagemeldung für '{proof.cancelled_raw_name}' gefunden, "
                        f"aber keine eindeutig passende Band im Bestand für {target_year}."
                    ),
                    source_url=proof.source.url,
                    raw_name=proof.cancelled_raw_name,
                )
            )
            continue

        c_bid = c_res.match.band_id

        if c_bid in conflicting_cancel_targets:
            review_hints.append(
                ReviewHint(
                    code="CONFLICTING_CANCELLATION_NOTICE",
                    severity="MANUAL_REVIEW",
                    message=(
                        f"Widersprüchliche Absage-/Ersatzband-Meldungen für '{resolver.canonical_name(c_bid)}' "
                        f"({c_bid}) erkannt. Wird nicht automatisch angewendet."
                    ),
                    source_url=proof.source.url,
                    band_id=c_bid,
                )
            )
            continue

        # Contradiction check: if claimed cancelled BAND is STILL present on BOTH /bands AND active Tagesaufteilung/Running Order!
        if proof.event_type == "BAND" and c_bid in bands_page_known_ids and c_bid in daily_or_ro_known_ids:
            review_hints.append(
                ReviewHint(
                    code="CONTRADICTORY_CANCELLATION_VS_LINEUP",
                    severity="MANUAL_REVIEW",
                    message=(
                        f"Widerspruch: News-Meldung nennt Absage für '{resolver.canonical_name(c_bid)}' ({c_bid}), "
                        "Band ist aber weiterhin sowohl auf /bands als auch im aktuellen Tages-/Zeitplan gelistet. "
                        "Absage wird nicht automatisch angewendet."
                    ),
                    source_url=proof.source.url,
                    band_id=c_bid,
                )
            )
            continue

        # Uncertain replacements do not invalidate a separately proven cancellation.
        # Preserve its target ID, but never create/merge an uncertain replacement.
        replacement_name = proof.replacement_raw_name
        if replacement_name:
            r_pre = resolver.resolve_detailed(replacement_name)
            if r_pre.requires_manual_review:
                resolve_safely(
                    proof.replacement_raw_name,
                    proof.source,
                    allow_create=False,
                    context_label="Ersatzband-Meldung",
                )
                replacement_name = None

        active_targets = find_active_events(c_bid, proof.event_type)
        if not active_targets:
            already_cancelled = any(
                e["bandId"] == c_bid and e["type"] == proof.event_type and e["status"] == "CANCELLED"
                for e in cand_events
            )
            if already_cancelled:
                confirmed_cancelled_band_ids.add(c_bid)
            continue

        if len(active_targets) > 1:
            review_hints.append(
                ReviewHint(
                    code="AMBIGUOUS_CANCELLATION_TARGET",
                    severity="MANUAL_REVIEW",
                    message=(
                        f"Mehrere aktive {proof.event_type}-Events für '{resolver.canonical_name(c_bid)}' ({c_bid}) "
                        "vorhanden; Absage wird nicht automatisch einem einzelnen Slot zugeordnet."
                    ),
                    source_url=proof.source.url,
                    band_id=c_bid,
                )
            )
            continue

        c_evt = active_targets[0]
        if c_evt["eventId"] in overrides.locked_event_ids:
            review_hints.append(
                ReviewHint(
                    code="MANUAL_OVERRIDE_PROTECTED",
                    severity="INFO",
                    message=(
                        f"Event '{c_evt['eventId']}' ist durch manuelle Korrektur gesperrt; "
                        "automatische Absage wurde nicht angewendet."
                    ),
                    source_url=proof.source.url,
                    band_id=c_bid,
                    event_id=c_evt["eventId"],
                )
            )
            continue

        old_status = c_evt["status"]
        cancel_type = "CANCELLED_SIGNING" if proof.event_type == "SIGNING" else "BAND_CANCELLED"
        cancel_cat = "Bestätigte Absage (Autogrammstunde)" if proof.event_type == "SIGNING" else "Bestätigte Absage"
        stable_cancel_src = record_change(
            category_de=cancel_cat,
            change_type=cancel_type,
            band_id=c_bid,
            event_id=c_evt["eventId"],
            old_value=old_status,
            new_value="CANCELLED",
            source=proof.source,
        )
        c_evt["status"] = "CANCELLED"
        c_evt["sources"] = _merge_source(c_evt.get("sources") or [], stable_cancel_src)
        confirmed_cancelled_band_ids.add(c_bid)

        # Confirmed replacement band?
        # IMPORTANT (Phase 08 hardening): A replacement band MUST NEVER automatically inherit
        # dayDate, startTime, endTime, or stage from the cancelled event unless explicitly confirmed!
        if replacement_name:
            r_bid, _ = resolve_safely(
                replacement_name,
                stable_cancel_src,
                allow_create=True,
                context_label="Ersatzband-Meldung",
            )
            if r_bid is None:
                continue
            replacement_band_ids.add(r_bid)
            r_existing_active = find_active_events(r_bid, proof.event_type)
            if len(r_existing_active) > 1:
                review_hints.append(
                    ReviewHint(
                        code="AMBIGUOUS_MULTI_EVENT_IDENTITY",
                        severity="MANUAL_REVIEW",
                        message=(
                            f"Mehrere aktive {proof.event_type}-Events für Ersatzband "
                            f"'{resolver.canonical_name(r_bid)}' ({r_bid}); Zuordnung erfordert manuelle Prüfung."
                        ),
                        source_url=proof.source.url,
                        band_id=r_bid,
                    )
                )
                continue

            r_evt = r_existing_active[0] if r_existing_active else None
            if r_evt is None:
                # Only populate day/time/stage from EXPLICIT confirmation (proof or replacement's own
                # unambiguous official daily split / running order entry) — NEVER copy c_evt's slot!
                r_day: Optional[str] = proof.confirmed_day_date
                r_start: Optional[str] = proof.confirmed_start_time
                r_end: Optional[str] = proof.confirmed_end_time
                r_stage: Optional[str] = proof.confirmed_stage

                if r_day is None and r_start is None and r_end is None and r_stage is None:
                    if proof.event_type == "BAND":
                        own_ro_slots = [
                            s for s in snapshot.running_order_slots
                            if (resolver.resolve_detailed(s.raw_name).match is not None
                                and resolver.resolve_detailed(s.raw_name).match.band_id == r_bid)
                        ]
                        if len(own_ro_slots) == 1:
                            r_day = own_ro_slots[0].day_date
                            r_start = own_ro_slots[0].start_time
                            r_end = own_ro_slots[0].end_time
                            r_stage = own_ro_slots[0].stage
                        elif len(own_ro_slots) == 0:
                            own_daily_days = [
                                m.day_date for m in snapshot.daily_split_bands
                                if m.day_date and (
                                    resolver.resolve_detailed(m.raw_name).match is not None
                                    and resolver.resolve_detailed(m.raw_name).match.band_id == r_bid
                                )
                            ]
                            unique_days = sorted(set(own_daily_days))
                            if len(unique_days) == 1:
                                r_day = unique_days[0]
                    elif proof.event_type == "SIGNING":
                        own_sig_slots = [
                            s for s in snapshot.signing_slots
                            if (resolver.resolve_detailed(s.raw_name).match is not None
                                and resolver.resolve_detailed(s.raw_name).match.band_id == r_bid)
                        ]
                        if len(own_sig_slots) == 1:
                            r_day = own_sig_slots[0].day_date
                            r_start = own_sig_slots[0].start_time
                            r_end = own_sig_slots[0].end_time
                            r_stage = own_sig_slots[0].stage or "Signing Area"

                r_status = "SCHEDULED" if (r_start and r_end) else "ANNOUNCED"
                r_evt = register_event_in_year(
                    band_id=r_bid,
                    event_type=proof.event_type,
                    day_date=r_day,
                    start_time=r_start,
                    end_time=r_end,
                    stage=r_stage,
                    status=r_status,
                    source=stable_cancel_src,
                )
                if r_day is None and r_start is None and r_stage is None:
                    review_hints.append(
                        ReviewHint(
                            code="REPLACEMENT_SLOT_UNCONFIRMED",
                            severity="INFO",
                            message=(
                                f"Ersatzband '{resolver.canonical_name(r_bid)}' ({r_bid}) wurde ohne "
                                "bestätigten Auftrittstag/Zeit/Bühne als ANNOUNCED angelegt "
                                "(keine automatische Übernahme des abgesagten Slots)."
                            ),
                            source_url=proof.source.url,
                            band_id=r_bid,
                            event_id=r_evt["eventId"],
                        )
                    )
            # Strict Kotlin FestivalDataValidator rule: replacedEventId on CANCELLED -> replacement event
            c_evt["replacedEventId"] = r_evt["eventId"]
            stable_repl_src = record_change(
                category_de="Bestätigte Ersatzband",
                change_type="REPLACEMENT_BAND",
                band_id=r_bid,
                event_id=r_evt["eventId"],
                old_value=c_evt["eventId"],
                new_value=r_evt["eventId"],
                source=proof.source,
            )
            r_evt["sources"] = _merge_source(r_evt.get("sources") or [], stable_repl_src)

    # --- Step 2: Consolidate official band mentions (bands page + daily split + running order) ---
    observed_live_band_ids: Set[str] = set()
    daily_day_by_band: Dict[str, Tuple[str, SourceRef]] = {}

    for mention in snapshot.daily_split_bands:
        bid, _ = resolve_safely(mention.raw_name, mention.source, allow_create=True, context_label="Tagesaufteilung")
        if bid is None:
            continue
        observed_live_band_ids.add(bid)
        if mention.day_date:
            if bid in daily_day_by_band and daily_day_by_band[bid][0] != mention.day_date:
                raise PlausibilityError(f"Mehrere Tageszuordnungen für {bid}. Auftrittsidentitäten manuell prüfen.")
            daily_day_by_band[bid] = (mention.day_date, mention.source)

    bands_page_by_id: Dict[str, ParsedBandMention] = {}
    for mention in snapshot.bands_page_bands:
        bid, _ = resolve_safely(mention.raw_name, mention.source, allow_create=True, context_label="Bandübersicht")
        if bid is None:
            continue
        observed_live_band_ids.add(bid)
        bands_page_by_id[bid] = mention

    ro_slots_by_band: Dict[str, List[ParsedScheduleSlot]] = {}
    for slot in snapshot.running_order_slots:
        bid, _ = resolve_safely(slot.raw_name, slot.source, allow_create=True, context_label="Running Order")
        if bid is None:
            continue
        observed_live_band_ids.add(bid)
        ro_slots_by_band.setdefault(bid, []).append(slot)

    # --- Step 3: Process new bands & day / time / stage updates for BAND events ---
    for bid in sorted(observed_live_band_ids):
        active_band_events = find_active_events(bid, "BAND")
        # Phase 08 hardening: NEVER recreate an already cancelled event from lingering old website entries!
        if bid in confirmed_cancelled_band_ids or (not active_band_events and has_cancelled_event(bid, "BAND")):
            is_fresh_cancel = bid in confirmed_cancelled_band_ids
            review_hints.append(
                ReviewHint(
                    code="CANCELLED_BAND_STILL_LISTED",
                    severity="INFO" if is_fresh_cancel else "MANUAL_REVIEW",
                    message=(
                        f"Bereits abgesagte Band '{resolver.canonical_name(bid)}' ({bid}) "
                        "ist noch auf einer Webseiten-Übersicht gelistet; es wird kein neuer Auftritt angelegt."
                    ),
                    band_id=bid,
                )
            )
            continue

        slots = ro_slots_by_band.get(bid, [])
        day_info = daily_day_by_band.get(bid)
        mention = bands_page_by_id.get(bid)
        primary_source = (
            slots[0].source if slots else (day_info[1] if day_info else mention.source)  # type: ignore[union-attr]
        )

        # Case A: Running order slots available for this band
        if slots:
            paired, new_slots, is_ambiguous = _match_slots_safely(active_band_events, slots)
            if is_ambiguous:
                review_hints.append(
                    ReviewHint(
                        code="AMBIGUOUS_MULTI_EVENT_IDENTITY",
                        severity="MANUAL_REVIEW",
                        message=(
                            f"Mehrere Auftritte für '{resolver.canonical_name(bid)}' ({bid}) "
                            f"(Bestand: {len(active_band_events)}, Quelle: {len(slots)}) können nicht "
                            "eindeutig ohne Positionszuordnung abgeglichen werden. Manuelle Prüfung erforderlich."
                        ),
                        source_url=slots[0].source.url,
                        band_id=bid,
                    )
                )

            for slot in new_slots:
                evt = register_event_in_year(
                    band_id=bid,
                    event_type="BAND",
                    day_date=slot.day_date,
                    start_time=slot.start_time,
                    end_time=slot.end_time,
                    stage=slot.stage,
                    status="SCHEDULED" if (slot.start_time and slot.end_time) else "ANNOUNCED",
                    source=slot.source,
                )
                if bid not in replacement_band_ids:
                    stable_src = record_change(
                        category_de="Neue Band",
                        change_type="NEW_BAND",
                        band_id=bid,
                        event_id=evt["eventId"],
                        old_value=None,
                        new_value=resolver.canonical_name(bid),
                        source=slot.source,
                    )
                    evt["sources"] = [stable_src.to_schema_dict()]

            for evt, slot in paired:
                if evt["eventId"] in overrides.locked_event_ids:
                    review_hints.append(
                        ReviewHint(
                            code="MANUAL_OVERRIDE_PROTECTED",
                            severity="INFO",
                            message=f"Event '{evt['eventId']}' durch manuelle Korrektur geschützt.",
                            band_id=bid,
                            event_id=evt["eventId"],
                        )
                    )
                    continue

                ev_override = overrides.event_overrides.get(evt["eventId"], {})
                target_day = ev_override.get("dayDate", slot.day_date)
                target_start = ev_override.get("startTime", slot.start_time)
                target_end = ev_override.get("endTime", slot.end_time)
                target_stage = ev_override.get("stage", slot.stage)

                day_changed = evt.get("dayDate") != target_day
                old_time_range = _format_time_range(evt.get("startTime"), evt.get("endTime"))
                new_time_range = _format_time_range(target_start, target_end)
                time_changed = (evt.get("startTime") != target_start) or (evt.get("endTime") != target_end)
                stage_changed = evt.get("stage") != target_stage

                was_scheduled = evt.get("startTime") is not None and evt.get("endTime") is not None
                last_stable_src = slot.source

                if day_changed:
                    last_stable_src = record_change(
                        category_de="Geänderter Auftrittstag" if evt.get("dayDate") else "Erstmals veröffentlichter Auftrittstag",
                        change_type="DAY_SHIFT",
                        band_id=bid,
                        event_id=evt["eventId"],
                        old_value=evt.get("dayDate"),
                        new_value=target_day,
                        source=slot.source,
                    )
                    evt["dayDate"] = target_day

                if time_changed:
                    last_stable_src = record_change(
                        category_de="Geänderte Auftrittszeit" if evt.get("startTime") else "Erstmals veröffentlichte Spielzeit",
                        change_type="TIME_SHIFT",
                        band_id=bid,
                        event_id=evt["eventId"],
                        old_value=old_time_range,
                        new_value=new_time_range,
                        source=slot.source,
                    )
                    evt["startTime"] = target_start
                    evt["endTime"] = target_end

                if stage_changed:
                    last_stable_src = record_change(
                        category_de="Geänderte Bühne" if evt.get("stage") else "Erstmals veröffentlichte Bühne",
                        change_type="STAGE_SHIFT",
                        band_id=bid,
                        event_id=evt["eventId"],
                        old_value=evt.get("stage"),
                        new_value=target_stage,
                        source=slot.source,
                    )
                    evt["stage"] = target_stage

                if day_changed or time_changed or stage_changed:
                    if target_start and target_end:
                        evt["status"] = "SHIFTED" if was_scheduled else "SCHEDULED"
                    evt["sources"] = _merge_source(evt.get("sources") or [], last_stable_src)
            continue

        # Case B: No running order slot yet (NEVER fabricate times/stages!)
        if len(active_band_events) > 1:
            review_hints.append(
                ReviewHint(
                    code="AMBIGUOUS_MULTI_EVENT_IDENTITY",
                    severity="MANUAL_REVIEW",
                    message=(
                        f"Mehrere aktive Auftritte für '{resolver.canonical_name(bid)}' ({bid}) vorhanden; "
                        "Tagesaufteilung wird nicht automatisch nach Listenposition zugeordnet."
                    ),
                    source_url=primary_source.url,
                    band_id=bid,
                )
            )
            continue

        evt = active_band_events[0] if active_band_events else None
        new_day = day_info[0] if day_info else None
        if evt is None:
            evt = register_event_in_year(
                band_id=bid,
                event_type="BAND",
                day_date=new_day,
                start_time=None,
                end_time=None,
                stage=None,
                status="ANNOUNCED",
                source=primary_source,
            )
            if bid not in replacement_band_ids:
                stable_src = record_change(
                    category_de="Neue Band",
                    change_type="NEW_BAND",
                    band_id=bid,
                    event_id=evt["eventId"],
                    old_value=None,
                    new_value=resolver.canonical_name(bid),
                    source=primary_source,
                )
                evt["sources"] = [stable_src.to_schema_dict()]
        else:
            if evt["eventId"] in overrides.locked_event_ids:
                continue
            if new_day is not None and evt.get("dayDate") != new_day:
                if evt.get("startTime") is None:
                    stable_src = record_change(
                        category_de="Geänderter Auftrittstag" if evt.get("dayDate") else "Erstmals veröffentlichter Auftrittstag",
                        change_type="DAY_SHIFT",
                        band_id=bid,
                        event_id=evt["eventId"],
                        old_value=evt.get("dayDate"),
                        new_value=new_day,
                        source=day_info[1],  # type: ignore[index]
                    )
                    evt["dayDate"] = new_day
                    evt["sources"] = _merge_source(evt.get("sources") or [], stable_src)
                else:
                    review_hints.append(
                        ReviewHint(
                            code="DAY_CONFLICT_WITH_SCHEDULED_TIME",
                            severity="MANUAL_REVIEW",
                            message=(
                                f"Tagesaufteilung nennt {new_day} für '{resolver.canonical_name(bid)}', "
                                f"Event '{evt['eventId']}' hat aber bereits feste Zeit {evt['startTime']}."
                            ),
                            source_url=day_info[1].url,  # type: ignore[index]
                            band_id=bid,
                            event_id=evt["eventId"],
                        )
                    )

    # --- Step 4: Detect missing bands WITHOUT cancellation proof (NEVER auto-cancel!) ---
    for evt in cand_events:
        if evt["type"] != "BAND" or evt["status"] == "CANCELLED":
            continue
        bid = evt["bandId"]
        if bid not in observed_live_band_ids and bid not in replacement_band_ids and bid not in conflicting_cancel_targets:
            review_hints.append(
                ReviewHint(
                    code="MISSING_WITHOUT_CANCELLATION_PROOF",
                    severity="MANUAL_REVIEW",
                    message=(
                        f"Band '{resolver.canonical_name(bid)}' ({bid}, Event '{evt['eventId']}') "
                        f"fehlt in den aktuell abgerufenen {target_year}-Quellen, aber es liegt kein "
                        "offizieller Absagenachweis vor. Eintrag bleibt unverändert erhalten."
                    ),
                    band_id=bid,
                    event_id=evt["eventId"],
                )
            )

    # --- Step 5: Process Autogrammstunden (SIGNING events) ---
    if snapshot.signings_available:
        signing_slots_by_band: Dict[str, List[ParsedScheduleSlot]] = {}
        for slot in snapshot.signing_slots:
            bid, _ = resolve_safely(slot.raw_name, slot.source, allow_create=True, context_label="Autogrammstunden")
            if bid is None:
                continue
            signing_slots_by_band.setdefault(bid, []).append(slot)

        for bid, slots in sorted(signing_slots_by_band.items()):
            active_sig_events = find_active_events(bid, "SIGNING")
            # Phase 08 hardening: NEVER recreate an already cancelled signing event from lingering website entries!
            if not active_sig_events and has_cancelled_event(bid, "SIGNING"):
                review_hints.append(
                    ReviewHint(
                        code="CANCELLED_SIGNING_STILL_LISTED",
                        severity="MANUAL_REVIEW",
                        message=(
                            f"Bereits abgesagte Autogrammstunde für '{resolver.canonical_name(bid)}' ({bid}) "
                            "ist noch auf der Autogrammstunden-Seite gelistet; kein neuer Termin angelegt."
                        ),
                        band_id=bid,
                    )
                )
                continue

            paired_sig, new_sig_slots, sig_ambiguous = _match_slots_safely(
                active_sig_events,
                slots,
                default_stage="Signing Area",
            )
            if sig_ambiguous:
                review_hints.append(
                    ReviewHint(
                        code="AMBIGUOUS_MULTI_EVENT_IDENTITY",
                        severity="MANUAL_REVIEW",
                        message=(
                            f"Mehrere Autogrammstunden für '{resolver.canonical_name(bid)}' ({bid}) "
                            f"(Bestand: {len(active_sig_events)}, Quelle: {len(slots)}) können nicht "
                            "eindeutig ohne Positionszuordnung abgeglichen werden. Manuelle Prüfung erforderlich."
                        ),
                        source_url=slots[0].source.url,
                        band_id=bid,
                    )
                )

            for slot in new_sig_slots:
                evt = register_event_in_year(
                    band_id=bid,
                    event_type="SIGNING",
                    day_date=slot.day_date,
                    start_time=slot.start_time,
                    end_time=slot.end_time,
                    stage=slot.stage or "Signing Area",
                    status="SCHEDULED" if (slot.start_time and slot.end_time) else "ANNOUNCED",
                    source=slot.source,
                )
                stable_src = record_change(
                    category_de="Neue oder geänderte Autogrammstunde",
                    change_type="NEW_SIGNING",
                    band_id=bid,
                    event_id=evt["eventId"],
                    old_value=None,
                    new_value=_format_time_range(slot.start_time, slot.end_time) or slot.day_date,
                    source=slot.source,
                )
                evt["sources"] = [stable_src.to_schema_dict()]

            for evt, slot in paired_sig:
                if evt["eventId"] in overrides.locked_event_ids:
                    continue

                day_changed = evt.get("dayDate") != slot.day_date
                end_time = slot.end_time
                if end_time is None and evt.get("startTime") == slot.start_time:
                    end_time = evt.get("endTime")
                old_tr = _format_time_range(evt.get("startTime"), evt.get("endTime"))
                new_tr = _format_time_range(slot.start_time, end_time)
                time_changed = old_tr != new_tr
                target_stage = slot.stage or "Signing Area"
                stage_changed = evt.get("stage") != target_stage
                last_sig_src = slot.source

                if day_changed:
                    last_sig_src = record_change(
                        category_de="Neue oder geänderte Autogrammstunde",
                        change_type="DAY_SHIFT",
                        band_id=bid,
                        event_id=evt["eventId"],
                        old_value=evt.get("dayDate"),
                        new_value=slot.day_date,
                        source=slot.source,
                    )
                    evt["dayDate"] = slot.day_date
                if time_changed:
                    last_sig_src = record_change(
                        category_de="Neue oder geänderte Autogrammstunde",
                        change_type="TIME_SHIFT",
                        band_id=bid,
                        event_id=evt["eventId"],
                        old_value=old_tr,
                        new_value=new_tr,
                        source=slot.source,
                    )
                    evt["startTime"] = slot.start_time
                    evt["endTime"] = end_time
                if stage_changed:
                    last_sig_src = record_change(
                        category_de="Neue oder geänderte Autogrammstunde",
                        change_type="STAGE_SHIFT",
                        band_id=bid,
                        event_id=evt["eventId"],
                        old_value=evt.get("stage"),
                        new_value=target_stage,
                        source=slot.source,
                    )
                    evt["stage"] = target_stage
                if day_changed or time_changed or stage_changed:
                    evt["status"] = "SHIFTED"
                    evt["sources"] = _merge_source(evt.get("sources") or [], last_sig_src)

        for evt in cand_events:
            if evt["type"] != "SIGNING" or evt["status"] == "CANCELLED":
                continue
            if evt["bandId"] not in signing_slots_by_band:
                review_hints.append(
                    ReviewHint(
                        code="MISSING_SIGNING_WITHOUT_PROOF",
                        severity="MANUAL_REVIEW",
                        message=(
                            f"Autogrammstunde '{evt['eventId']}' ({resolver.canonical_name(evt['bandId'])}) "
                            "fehlt auf der Autogrammstunden-Seite ohne Absagenachweis; Eintrag bleibt erhalten."
                        ),
                        band_id=evt["bandId"],
                        event_id=evt["eventId"],
                    )
                )

    # --- Step 6: Detect isolated festival metadata & programStatus changes ---
    abc_source = SourceRef(
        source_id=f"src_rhz_{target_year}_festival_abc",
        source_name=f"ROCKHARZ Festival - Infos ABC ({target_year})",
        url="https://www.rockharz-festival.com/infos/festival-abc",
        fetched_at=snapshot.fetched_at,
    )

    if baseline_year_entry is None:
        record_metadata_change(
            field_name="newFestivalYear",
            category_de="Neues Festivaljahr",
            old_value=None,
            new_value=str(target_year),
            source=abc_source,
        )
    else:
        proposed_start = snapshot.start_date or cand_year.get("startDate")
        proposed_end = snapshot.end_date or cand_year.get("endDate")
        dates_differ = (
            (snapshot.start_date is not None and snapshot.start_date != cand_year.get("startDate"))
            or (snapshot.end_date is not None and snapshot.end_date != cand_year.get("endDate"))
        )
        if dates_differ:
            if _events_fit_date_range(cand_events, proposed_start, proposed_end):
                if snapshot.start_date is not None and snapshot.start_date != cand_year.get("startDate"):
                    stable_meta_src = record_metadata_change(
                        field_name="startDate",
                        category_de="Geänderter Festival-Zeitraum (Beginn)",
                        old_value=cand_year.get("startDate"),
                        new_value=snapshot.start_date,
                        source=abc_source,
                    )
                    cand_year["startDate"] = snapshot.start_date
                    cand_year["sources"] = _merge_source(cand_year.get("sources") or [], stable_meta_src)
                if snapshot.end_date is not None and snapshot.end_date != cand_year.get("endDate"):
                    stable_meta_src = record_metadata_change(
                        field_name="endDate",
                        category_de="Geänderter Festival-Zeitraum (Ende)",
                        old_value=cand_year.get("endDate"),
                        new_value=snapshot.end_date,
                        source=abc_source,
                    )
                    cand_year["endDate"] = snapshot.end_date
                    cand_year["sources"] = _merge_source(cand_year.get("sources") or [], stable_meta_src)
            else:
                review_hints.append(
                    ReviewHint(
                        code="FESTIVAL_DATE_CONFLICT_WITH_EVENTS",
                        severity="MANUAL_REVIEW",
                        message=(
                            f"Offizieller Festival-Zeitraum ({proposed_start} bis {proposed_end}) steht im Konflikt "
                            "zu bestehenden Event-Tagen/Zeiten. Zeitraum wird nicht automatisch überschrieben."
                        ),
                        source_url=abc_source.url,
                    )
                )

    old_program_status = cand_year.get("programStatus")
    active_events = [e for e in cand_events if e["status"] != "CANCELLED"]
    if active_events:
        all_fully_scheduled = all(
            e.get("startTime") and e.get("endTime") and (e.get("stage") or "").strip()
            for e in active_events
        )
        any_day_or_time = any(e.get("dayDate") or e.get("startTime") for e in active_events)
        if all_fully_scheduled:
            new_program_status = "FULL_RUNNING_ORDER"
        elif any_day_or_time:
            new_program_status = "PARTIALLY_SCHEDULED"
        else:
            new_program_status = "ANNOUNCED"
    else:
        new_program_status = old_program_status or "ANNOUNCED"

    if baseline_year_entry is not None and new_program_status != old_program_status:
        status_source = SourceRef(
            source_id=f"src_rhz_{target_year}_program_status",
            source_name=f"ROCKHARZ Festival {target_year} - Programmstatus",
            url="https://www.rockharz-festival.com/bands",
            fetched_at=snapshot.fetched_at,
        )
        record_metadata_change(
            field_name="programStatus",
            category_de="Geänderter Programmstatus",
            old_value=old_program_status,
            new_value=new_program_status,
            source=status_source,
        )
    cand_year["programStatus"] = new_program_status

    # --- Step 7: Determine if ANY substantive change occurred (events OR festival metadata/programStatus) ---
    has_changes = len(changes) > 0 or len(metadata_changes) > 0 or baseline_year_entry is None

    if not has_changes:
        return DiffOutcome(
            target_year=target_year,
            festival_id=festival_id,
            has_changes=False,
            baseline_data_version=baseline_version,
            candidate_data_version=baseline_version,
            changes=[],
            metadata_changes=[],
            review_hints=review_hints,
            candidate_files={},
            candidate_checksums={},
            active_pending_detected_at={},
            new_change_detected=False,
        )

    # --- Step 8: Assemble unpublished candidate package (byte-preserving historical years!) ---
    cand_year["dataVersion"] = next_version
    # IMPORTANT: An unpublished candidate is NOT yet published -> NEVER set publishedAt = fetched_at!
    cand_year["publishedAt"] = None

    # Append new event-level AND festival-metadata changelog entries (deduplicated by changeId)
    existing_cids = {c["changeId"] for c in cand_changelog}
    for ch in changes:
        if ch.change_id not in existing_cids:
            cand_changelog.append(ch.to_changelog_entry())
            existing_cids.add(ch.change_id)
    for mc in metadata_changes:
        mc_entry = mc.to_changelog_entry()
        if mc_entry is not None and mc_entry["changeId"] not in existing_cids:
            cand_changelog.append(mc_entry)
            existing_cids.add(mc_entry["changeId"])

    candidate_files: Dict[str, bytes] = {}

    # Copy all untouched historical/archived festival files byte-for-byte!
    for y_entry in manifest["years"]:
        if y_entry["year"] != target_year:
            rel_path = y_entry["dataUrl"]
            candidate_files[rel_path] = (baseline_dir / rel_path).read_bytes()

    # Serialize target festival year
    target_rel_path = (
        baseline_year_entry["dataUrl"] if baseline_year_entry else f"json/festival_{target_year}.json"
    )
    target_year_bytes = _canonical_json_bytes(cand_year)
    target_year_sha = compute_sha256(target_year_bytes)
    candidate_files[target_rel_path] = target_year_bytes

    # Update manifest entry for target year
    updated_year_manifest_entry = {
        "dataUrl": target_rel_path,
        "festivalId": festival_id,
        "year": target_year,
        "dataVersion": next_version,
        "checksumSha256": target_year_sha,
    }
    if baseline_year_entry is not None:
        cand_manifest["years"] = [
            updated_year_manifest_entry if y["year"] == target_year else y
            for y in cand_manifest["years"]
        ]
    else:
        cand_manifest["years"].insert(0, updated_year_manifest_entry)
        cand_manifest["latestYear"] = max(int(cand_manifest["latestYear"]), target_year)

    # Preserve themes.json byte-for-byte unless modified
    candidate_files["themes.json"] = (baseline_dir / "themes.json").read_bytes()
    candidate_files["bands.json"] = _canonical_json_bytes(cand_bands)
    candidate_files["id_registry.json"] = _canonical_json_bytes(cand_reg)
    candidate_files["changelog.json"] = _canonical_json_bytes(cand_changelog)
    candidate_files["manifest.json"] = _canonical_json_bytes(cand_manifest)

    # Preserve referenced binary band image files byte-for-byte from baseline_dir (Phase 09D)
    for band in cand_bands:
        for img in band.get("images") or []:
            if not isinstance(img, dict):
                continue
            rel_media = img.get("localAssetPath")
            if isinstance(rel_media, str) and rel_media.startswith("band_images/") and rel_media not in candidate_files:
                src_media = baseline_dir / rel_media
                if src_media.is_file() and not src_media.is_symlink():
                    candidate_files[rel_media] = src_media.read_bytes()

    candidate_checksums = {rel: compute_sha256(raw) for rel, raw in sorted(candidate_files.items())}

    return DiffOutcome(
        target_year=target_year,
        festival_id=festival_id,
        has_changes=True,
        baseline_data_version=baseline_version,
        candidate_data_version=next_version,
        changes=changes,
        metadata_changes=metadata_changes,
        review_hints=review_hints,
        candidate_files=candidate_files,
        candidate_checksums=candidate_checksums,
        active_pending_detected_at=active_pending_detected_at,
        new_change_detected=new_change_detected,
    )

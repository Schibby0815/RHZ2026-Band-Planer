"""Data models for fetched official snapshots, diff items, review hints, and status."""

from __future__ import annotations

from dataclasses import dataclass, field
from typing import Any, Dict, List, Optional


@dataclass(frozen=True)
class SourceRef:
    source_id: str
    source_name: str
    url: Optional[str] = None
    fetched_at: Optional[str] = None

    def with_fetched_at(self, fetched_at: Optional[str]) -> "SourceRef":
        return SourceRef(
            source_id=self.source_id,
            source_name=self.source_name,
            url=self.url,
            fetched_at=fetched_at,
        )

    def to_schema_dict(self) -> Dict[str, Any]:
        obj: Dict[str, Any] = {
            "sourceId": self.source_id,
            "sourceName": self.source_name,
        }
        if self.url:
            obj["url"] = self.url
        if self.fetched_at:
            obj["fetchedAt"] = self.fetched_at
        return obj


@dataclass(frozen=True)
class ParsedBandMention:
    raw_name: str
    source: SourceRef
    day_date: Optional[str] = None


@dataclass(frozen=True)
class ParsedScheduleSlot:
    raw_name: str
    event_type: str  # "BAND" or "SIGNING"
    day_date: str  # YYYY-MM-DD (festival day, respecting 06:00 boundary)
    start_time: Optional[str]  # YYYY-MM-DDTHH:MM
    end_time: Optional[str]  # YYYY-MM-DDTHH:MM
    stage: Optional[str]
    source: SourceRef
    slot_index: int = 1


@dataclass(frozen=True)
class ParsedCancellationProof:
    cancelled_raw_name: str
    replacement_raw_name: Optional[str]
    evidence_excerpt: str
    source: SourceRef
    event_type: str = "BAND"
    post_modified_gmt: Optional[str] = None
    confirmed_day_date: Optional[str] = None
    confirmed_start_time: Optional[str] = None
    confirmed_end_time: Optional[str] = None
    confirmed_stage: Optional[str] = None


@dataclass(frozen=True)
class ReviewHint:
    code: str
    severity: str  # "INFO", "WARNING", "MANUAL_REVIEW"
    message: str
    source_url: Optional[str] = None
    band_id: Optional[str] = None
    event_id: Optional[str] = None
    raw_name: Optional[str] = None
    details: Dict[str, Any] = field(default_factory=dict)

    def to_dict(self) -> Dict[str, Any]:
        return {
            "code": self.code,
            "severity": self.severity,
            "message": self.message,
            "sourceUrl": self.source_url,
            "bandId": self.band_id,
            "eventId": self.event_id,
            "rawName": self.raw_name,
            "details": self.details,
        }


@dataclass(frozen=True)
class OfficialSnapshot:
    target_year: int
    year_source: str
    fetched_at: str
    start_date: Optional[str]
    end_date: Optional[str]
    bands_page_bands: List[ParsedBandMention]
    daily_split_bands: List[ParsedBandMention]
    running_order_available: bool
    running_order_slots: List[ParsedScheduleSlot]
    signings_available: bool
    signing_slots: List[ParsedScheduleSlot]
    cancellations: List[ParsedCancellationProof]
    sources_checked: List[Dict[str, Any]]
    review_hints: List[ReviewHint] = field(default_factory=list)
    newest_news_id: Optional[int] = None
    news_articles: Dict[str, Dict[str, Any]] = field(default_factory=dict)
    article_recheck_cursor: int = 0


@dataclass(frozen=True)
class DetectedChange:
    change_id: str
    category_de: str
    change_type: str  # enum from changelog.schema.json
    festival_id: str
    data_version: int
    detected_at: str
    band_id: Optional[str]
    event_id: Optional[str]
    band_name: str
    old_value: Optional[str]
    new_value: Optional[str]
    source: SourceRef

    def to_changelog_entry(self) -> Dict[str, Any]:
        entry: Dict[str, Any] = {
            "changeId": self.change_id,
            "festivalId": self.festival_id,
            "dataVersion": self.data_version,
            "timestamp": self.detected_at,
            "type": self.change_type,
            "bandId": self.band_id,
            "eventId": self.event_id,
            "oldValue": self.old_value,
            "newValue": self.new_value,
            "source": self.source.to_schema_dict(),
        }
        return entry

    def to_report_dict(self) -> Dict[str, Any]:
        return {
            "changeId": self.change_id,
            "category": self.category_de,
            "type": self.change_type,
            "festivalId": self.festival_id,
            "dataVersion": self.data_version,
            "detectedAt": self.detected_at,
            "bandId": self.band_id,
            "eventId": self.event_id,
            "bandName": self.band_name,
            "oldValue": self.old_value,
            "newValue": self.new_value,
            "source": self.source.to_schema_dict(),
        }


@dataclass(frozen=True)
class MetadataChange:
    """Represents isolated festival-level metadata changes (startDate, endDate, programStatus)."""

    change_key: str
    field_name: str  # "startDate", "endDate", "programStatus", "newFestivalYear"
    category_de: str
    festival_id: str
    data_version: int
    detected_at: str
    old_value: Optional[str]
    new_value: Optional[str]
    source: SourceRef

    def to_changelog_entry(self) -> Optional[Dict[str, Any]]:
        if self.field_name in ("startDate", "endDate"):
            change_type = "FESTIVAL_DATE_CHANGE"
            label = "Beginn" if self.field_name == "startDate" else "Ende"
            old_val = f"{label}: {self.old_value}" if self.old_value else None
            new_val = f"{label}: {self.new_value}" if self.new_value else None
        elif self.field_name == "programStatus":
            change_type = "PROGRAM_STATUS_CHANGE"
            old_val = self.old_value
            new_val = self.new_value
        else:
            return None
        return {
            "changeId": self.change_key,
            "festivalId": self.festival_id,
            "dataVersion": self.data_version,
            "timestamp": self.detected_at,
            "type": change_type,
            "bandId": None,
            "eventId": None,
            "oldValue": old_val,
            "newValue": new_val,
            "source": self.source.to_schema_dict(),
        }

    def to_report_dict(self) -> Dict[str, Any]:
        return {
            "changeKey": self.change_key,
            "field": self.field_name,
            "category": self.category_de,
            "festivalId": self.festival_id,
            "dataVersion": self.data_version,
            "detectedAt": self.detected_at,
            "oldValue": self.old_value,
            "newValue": self.new_value,
            "source": self.source.to_schema_dict(),
        }


@dataclass
class CheckerStatus:
    last_check_at: Optional[str] = None
    last_successful_check_at: Optional[str] = None
    last_data_change_at: Optional[str] = None
    last_published_at: Optional[str] = None
    newest_news_id: Optional[int] = None
    last_result: str = "UNKNOWN"
    target_year: Optional[int] = None
    baseline_data_version: Optional[int] = None
    candidate_data_version: Optional[int] = None
    last_error: Optional[str] = None
    # Maps deterministic unpublished changeId/changeKey -> original firstDetectedAt UTC timestamp
    pending_change_detected_at: Dict[str, str] = field(default_factory=dict)

    observations: Dict[str, Dict[str, Any]] = field(default_factory=dict)
    last_successful_snapshot: Dict[str, Any] = field(default_factory=dict)
    last_failed_check: Dict[str, Any] = field(default_factory=dict)

    def to_dict(self) -> Dict[str, Any]:
        return {
            "observations": self.observations,
            "newestNewsId": self.newest_news_id,
            "lastSuccessfulSnapshot": self.last_successful_snapshot,
            "lastFailedCheck": self.last_failed_check,
            "lastCheckAt": self.last_check_at,
            "lastSuccessfulCheckAt": self.last_successful_check_at,
            "lastDataChangeAt": self.last_data_change_at,
            "lastPublishedAt": self.last_published_at,
            "lastResult": self.last_result,
            "targetYear": self.target_year,
            "baselineDataVersion": self.baseline_data_version,
            "candidateDataVersion": self.candidate_data_version,
            "lastError": self.last_error,
            "pendingChangeDetectedAt": dict(sorted(self.pending_change_detected_at.items())),
        }

    @classmethod
    def from_dict(cls, data: Dict[str, Any]) -> "CheckerStatus":
        raw_pending = data.get("pendingChangeDetectedAt")
        pending = (
            {str(k): str(v) for k, v in raw_pending.items()}
            if isinstance(raw_pending, dict)
            else {}
        )
        return cls(
            observations=dict(data.get("observations", {})),
            newest_news_id=data.get("newestNewsId"),
            last_successful_snapshot=dict(data.get("lastSuccessfulSnapshot", {})),
            last_failed_check=dict(data.get("lastFailedCheck", {})),
            last_check_at=data.get("lastCheckAt"),
            last_successful_check_at=data.get("lastSuccessfulCheckAt"),
            last_data_change_at=data.get("lastDataChangeAt"),
            last_published_at=data.get("lastPublishedAt"),
            last_result=data.get("lastResult", "UNKNOWN"),
            target_year=data.get("targetYear"),
            baseline_data_version=data.get("baselineDataVersion"),
            candidate_data_version=data.get("candidateDataVersion"),
            last_error=data.get("lastError"),
            pending_change_detected_at=pending,
        )

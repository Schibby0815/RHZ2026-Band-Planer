"""Parsers for official ROCKHARZ WordPress REST API & HTML pages (no fabricated data)."""

from __future__ import annotations

import hashlib
import html
import json
from urllib.parse import unquote, urljoin, urlsplit
import re
from datetime import date, datetime, timedelta
from html.parser import HTMLParser
from typing import Any, Dict, List, Optional, Tuple

from .config import (
    FESTIVAL_DAY_BOUNDARY_HOUR,
    WP_BANDS_PAGE_URL,
    WP_FESTIVAL_ABC_PAGE_URL,
    WP_RECENT_POSTS_URL,
    WP_RUNNING_ORDER_PAGES_SEARCH_URL,
    WP_SIGNINGS_PAGE_URL,
)
from .http_client import FetchError, Fetcher, validate_official_url
from .identity import BandIdentityResolver
from .news import MAX_TRACKED_ARTICLES, RECHECK_BATCH, parse_announcement, article_revision, complete_artist_names
from .models import (
    OfficialSnapshot,
    ParsedBandMention,
    ParsedCancellationProof,
    ParsedScheduleSlot,
    ReviewHint,
    SourceRef,
)

GERMAN_MONTHS: Dict[str, int] = {
    "januar": 1,
    "februar": 2,
    "märz": 3,
    "maerz": 3,
    "april": 4,
    "mai": 5,
    "juni": 6,
    "juli": 7,
    "august": 8,
    "september": 9,
    "oktober": 10,
    "november": 11,
    "dezember": 12,
}

STAGE_NORMALIZATION: Dict[str, str] = {
    "dark stage": "Dark Stage",
    "darkstage": "Dark Stage",
    "d": "Dark Stage",
    "rock stage": "Rock Stage",
    "rockstage": "Rock Stage",
    "r": "Rock Stage",
    "signing area": "Signing Area",
    "autogrammstunden": "Signing Area",
    "metal.de stand": "Signing Area",
}

# Suffixes printed on official ROCKHARZ Autogrammstunden pages that are annotations, not band names
_SIGNING_ANNOTATION_RE = re.compile(
    r"(?:\s+(?:[„\"'].*?[“\"']|\+.*|KrachmuckerTV|Meet\s*&\s*Greet.*))$",
    re.IGNORECASE,
)


class StructureParseError(Exception):
    """Raised when an official source returns unexpected or broken HTML/JSON structure."""


def strip_html_to_lines(fragment: str) -> List[str]:
    """Converts HTML content into clean logical text lines preserving block/br boundaries."""
    if not fragment:
        return []
    text = re.sub(r"<(script|style)\b[^>]*>.*?</\1>", "", fragment, flags=re.IGNORECASE | re.DOTALL)
    text = re.sub(r"<br\s*/?>", "\n", text, flags=re.IGNORECASE)
    text = re.sub(
        r"</?(?:p|div|h[1-6]|li|tr|section|article|hr)\b[^>]*>",
        "\n",
        text,
        flags=re.IGNORECASE,
    )
    text = re.sub(r"</t[dh]\s*>", "\t", text, flags=re.IGNORECASE)
    text = re.sub(r"<[^>]+>", "", text)
    text = html.unescape(text)
    lines: List[str] = []
    for raw_line in text.splitlines():
        cleaned = raw_line.replace("\u00a0", " ").strip()
        if cleaned:
            lines.append(cleaned)
    return lines


_WEEKDAYS = ("montag", "dienstag", "mittwoch", "donnerstag", "freitag", "samstag", "sonntag")
_WEEKDAY = r"(?:montag|dienstag|mittwoch|donnerstag|freitag|samstag|sonntag|mo|di|mi|do|fr|sa|so)"
_DAY = re.compile(
    rf"^(?:(?P<weekday>{_WEEKDAY})\.?\s*[,:\-]?\s*)?(?P<day>\d{{1,2}})\.\s*"
    r"(?:(?P<number>\d{1,2})\.(?:\s*(?P<numyear>20\d{2}))?|"
    r"(?P<month>[A-Za-zÄÖÜäöüß]+)\.?(?:\s+(?P<wordyear>20\d{2}))?)\s*[:.]?$", re.I)
_DAY_START = re.compile(rf"^(?:{_WEEKDAY}\b|\d{{1,2}}\.\s*(?:\d{{1,2}}\.|[A-Za-zÄÖÜäöüß]))", re.I)


def parse_german_date(text: str, default_year: Optional[int] = None) -> Optional[str]:
    match = _DAY.fullmatch(text.strip())
    if not match:
        return None
    year = match["numyear"] or match["wordyear"] or default_year
    month = int(match["number"]) if match["number"] else GERMAN_MONTHS.get(match["month"].lower())
    if not year or not month:
        return None
    try:
        value = date(int(year), month, int(match["day"]))
    except ValueError:
        return None
    if match["weekday"] and not _WEEKDAYS[value.weekday()].startswith(match["weekday"].lower()):
        return None
    return value.isoformat()


def program_lines(lines, edition=None):
    """Emit context boundaries separately, including edition-only headings."""
    previous_day = None
    for line in lines:
        if _DAY_START.match(line) or re.match(r"^(?:Festivaltag|Tag)\s+\d+\b", line, re.I):
            day = parse_german_date(line, edition)
            if day is None:
                raise StructureParseError(f"Unklarer oder widersprüchlicher Festivaltag: {line[:120]}")
            if previous_day and previous_day[5:7] == "12" and day[5:7] == "01" and not re.search(r"20\d{2}", line):
                raise StructureParseError("Jahreswechsel ohne explizites Jahr.")
            previous_day = day
            edition = int(day[:4])
            yield line, True, day
        elif re.fullmatch(r"(?:autogrammstunden|spielplan|spielzeiten|running[ -]?order|tagesaufteilung|rockharz)"
                          r"\s+(?:rockharz\s+)?20\d{2}\s*:?", line, re.I):
            previous_day = None
            edition = int(re.search(r"20\d{2}", line)[0])
            yield line, True, None
        else:
            yield line, False, None


def normalize_stage(raw_stage: Optional[str]) -> Optional[str]:
    if not raw_stage:
        return None
    cleaned = re.sub(r"\s+", " ", raw_stage).strip()
    if not cleaned:
        return None
    return STAGE_NORMALIZATION.get(cleaned.lower(), cleaned)


def resolve_slot_datetimes(
    festival_day_iso: str,
    start_hhmm: str,
    end_hhmm: Optional[str],
    default_duration_minutes: Optional[int] = None,
) -> Tuple[str, str, Optional[str]]:
    """
    Computes (dayDate, startTimeISO, endTimeISO) respecting the 06:00 festival day boundary.
    - Slots starting before 06:00 (e.g. 00:05 - 01:05) belong to calendar day +1 while dayDate stays festival_day_iso.
    - Slots spanning midnight (e.g. 23:30 - 00:30) have endTime on calendar day +1 while dayDate stays festival_day_iso.
    """
    base_day = date.fromisoformat(festival_day_iso)
    sh, sm = (int(p) for p in start_hhmm.replace(".", ":").split(":"))
    start_calendar_day = base_day + timedelta(days=1) if sh < FESTIVAL_DAY_BOUNDARY_HOUR else base_day
    start_dt = datetime(start_calendar_day.year, start_calendar_day.month, start_calendar_day.day, sh, sm)

    end_dt: Optional[datetime] = None
    if end_hhmm:
        eh, em = (int(p) for p in end_hhmm.replace(".", ":").split(":"))
        end_calendar_day = start_calendar_day
        candidate_end = datetime(end_calendar_day.year, end_calendar_day.month, end_calendar_day.day, eh, em)
        if candidate_end <= start_dt:
            candidate_end += timedelta(days=1)
        if candidate_end - start_dt > timedelta(hours=8):
            raise StructureParseError("Unplausibles Zeitfenster über acht Stunden.")
        end_dt = candidate_end
    elif default_duration_minutes is not None:
        end_dt = start_dt + timedelta(minutes=default_duration_minutes)

    start_iso = start_dt.strftime("%Y-%m-%dT%H:%M")
    end_iso = end_dt.strftime("%Y-%m-%dT%H:%M") if end_dt is not None else None
    return festival_day_iso, start_iso, end_iso


class _BandsPageHtmlParser(HTMLParser):
    """Extracts band names from <div class='band_item'> blocks on rockharz-festival.com/bands."""

    def __init__(self) -> None:
        super().__init__(convert_charrefs=True)
        self._div_depth = 0
        self._band_item_depth: Optional[int] = None
        self._in_heading = False
        self.headings: List[str] = []
        self._current_heading: List[str] = []
        self.bands: List[str] = []

    def handle_starttag(self, tag: str, attrs: List[Tuple[str, Optional[str]]]) -> None:
        attr_map = {k.lower(): (v or "") for k, v in attrs}
        t = tag.lower()
        if t == "div":
            self._div_depth += 1
            classes = attr_map.get("class", "").split()
            if "band_item" in classes and self._band_item_depth is None:
                self._band_item_depth = self._div_depth
        elif t in ("h1", "h2", "h3", "h4"):
            self._in_heading = True
            self._current_heading = []
        elif t == "a" and self._band_item_depth is not None:
            title = attr_map.get("title", "").strip()
            rel = attr_map.get("rel", "").lower()
            if title and ("band" in rel or "ngg-simplelightbox" in attr_map.get("class", "")):
                self.bands.append(title)

    def handle_endtag(self, tag: str) -> None:
        t = tag.lower()
        if t == "div":
            if self._band_item_depth is not None and self._div_depth == self._band_item_depth:
                self._band_item_depth = None
            self._div_depth = max(0, self._div_depth - 1)
        elif t in ("h1", "h2", "h3", "h4") and self._in_heading:
            self._in_heading = False
            heading_text = re.sub(r"\s+", " ", "".join(self._current_heading)).strip()
            if heading_text:
                self.headings.append(heading_text)

    def handle_data(self, data: str) -> None:
        if self._in_heading:
            self._current_heading.append(data)


def parse_bands_page_html(
    content_html: str,
    source: SourceRef,
) -> Tuple[Optional[int], List[ParsedBandMention]]:
    """Parses the official /bands page content HTML."""
    parser = _BandsPageHtmlParser()
    parser.feed(content_html)
    parser.close()

    detected_year: Optional[int] = None
    for heading in parser.headings:
        m = re.search(r"(?<!\d)(20\d{2})(?!\d)", heading)
        if m:
            detected_year = int(m.group(1))
            break

    if not parser.bands:
        raise StructureParseError(
            "Bandübersicht (/bands) enthält keine erkennbaren 'band_item'-Einträge "
            "(mögliche Strukturänderung der Webseite)."
        )

    mentions: List[ParsedBandMention] = []
    seen_lower = set()
    for raw in parser.bands:
        cleaned = re.sub(r"\s+", " ", raw.replace("\u00a0", " ")).strip()
        if not cleaned or cleaned.lower() in seen_lower:
            continue
        seen_lower.add(cleaned.lower())
        mentions.append(ParsedBandMention(raw_name=cleaned, source=source))

    return detected_year, mentions


def parse_daily_split_html(
    content_html: str,
    target_year: int,
    source: SourceRef,
) -> Tuple[List[ParsedBandMention], Optional[str], Optional[str]]:
    """Parses a Tagesaufteilung post (e.g. 'Mittwoch, 7. Juli 2027' -> comma-separated bands)."""
    lines = strip_html_to_lines(content_html)
    mentions: List[ParsedBandMention] = []
    dates_found: List[str] = []
    current_day: Optional[str] = None
    in_section = False

    for line, boundary, day in program_lines(lines, target_year):
        if boundary:
            current_day = day if day and int(day[:4]) == target_year else None
            if current_day:
                in_section = True
                if current_day not in dates_found:
                    dates_found.append(current_day)
            continue
        if "tagesaufteilung" in line.lower() and len(line) < 60:
            in_section = True
            continue

        if in_section and current_day:
            # Stop if we hit ticket/footer prose after the daily split
            lower = line.lower()
            if any(
                stop in lower
                for stop in (
                    "tagestickets",
                    "holt euch",
                    "http://",
                    "https://",
                    "ticketpreis",
                    "myticket",
                    "campingplatz",
                )
            ):
                current_day = None
                continue

            parts = [p.strip(" •·-\t") for p in re.split(r"[,;|\n]+", line) if p.strip(" •·-\t")]
            if not parts:
                continue
            # Guard against prose sentences accidentally captured under a day heading
            if len(parts) == 1 and len(parts[0].split()) > 6:
                continue
            for part in parts:
                if len(part) >= 2 and not re.match(r"^\d{1,2}[:.]\d{2}", part):
                    mentions.append(
                        ParsedBandMention(raw_name=part, source=source, day_date=current_day)
                    )

    dates_sorted = sorted(dates_found)
    start_date = dates_sorted[0] if dates_sorted else None
    end_date = dates_sorted[-1] if dates_sorted else None
    return mentions, start_date, end_date


def parse_running_order_html(
    content_html: str,
    target_year: int,
    source: SourceRef,
    edition: Optional[int] = None,
) -> Tuple[Optional[int], List[ParsedScheduleSlot]]:
    """
    Parses an official ROCKHARZ Running Order page/post.
    Supports:
    - HTML tables with columns (time, stage, band) or (time, band, stage)
    - Day headings ('Mittwoch, 07.07.2027' / 'Donnerstag, 8. Juli 2027') + lines like:
      '15:30 - 16:15 Dark Stage: BANDNAME'
      '15:30 - 16:15 | Dark Stage | BANDNAME'
      '00:05 - 01:05 BANDNAME (Rock Stage)'
    """
    lines = strip_html_to_lines(content_html)
    detected_years = set()
    slots: List[ParsedScheduleSlot] = []
    current_day: Optional[str] = None
    current_stage: Optional[str] = None

    time_range_re = re.compile(
        r"^(?P<start>\d{1,2}[:.]\d{2})\s*[-–—]\s*(?P<end>\d{1,2}[:.]\d{2})\s*(?:Uhr)?\s*(?P<rest>.+)$",
        re.IGNORECASE,
    )
    stage_prefix_re = re.compile(
        r"^(?P<stage>Dark\s*Stage|Rock\s*Stage)\s*[:|\-–—\t]\s*(?P<band>.+)$",
        re.IGNORECASE,
    )
    stage_suffix_re = re.compile(
        r"^(?P<band>.+?)\s*(?:\((?P<stage>Dark\s*Stage|Rock\s*Stage)\)|\||\t\s*(?P<stage2>Dark\s*Stage|Rock\s*Stage))$",
        re.IGNORECASE,
    )

    for line, boundary, day in program_lines(lines, edition):
        if boundary:
            current_day = None
            current_stage = None
            if day:
                detected_years.add(int(day[:4]))
                if int(day[:4]) == target_year:
                    current_day = day
            continue

        # Standalone stage subheading
        if line.lower() in ("dark stage", "rock stage", "darkstage", "rockstage"):
            current_stage = normalize_stage(line)
            continue

        if current_day is None:
            continue

        m_time = time_range_re.match(line)
        if not m_time:
            if re.match(r"^\d{1,2}[:.]\d{2}", line):
                raise StructureParseError(f"Unvollständige Spielzeit: {line[:120]}")
            continue

        start_raw = m_time.group("start").replace(".", ":")
        end_raw = m_time.group("end").replace(".", ":")
        rest = m_time.group("rest").strip(" |\t:-–—")
        if not rest:
            continue

        stage: Optional[str] = None
        band_name: Optional[str] = None

        # Tab-separated table row?
        if "\t" in rest:
            cells = [c.strip() for c in rest.split("\t") if c.strip()]
            if len(cells) >= 2:
                if normalize_stage(cells[0]) in ("Dark Stage", "Rock Stage"):
                    stage = normalize_stage(cells[0])
                    band_name = cells[1]
                elif normalize_stage(cells[1]) in ("Dark Stage", "Rock Stage"):
                    band_name = cells[0]
                    stage = normalize_stage(cells[1])
                else:
                    band_name = cells[0]
                    stage = normalize_stage(cells[1])
            elif len(cells) == 1:
                band_name = cells[0]
                stage = current_stage
        else:
            m_pref = stage_prefix_re.match(rest)
            m_suff = stage_suffix_re.match(rest)
            if m_pref:
                stage = normalize_stage(m_pref.group("stage"))
                band_name = m_pref.group("band").strip()
            elif m_suff:
                stage = normalize_stage(m_suff.group("stage") or m_suff.group("stage2"))
                band_name = m_suff.group("band").strip()
            else:
                band_name = rest
                stage = current_stage

        if stage not in ("Rock Stage", "Dark Stage"):
            raise StructureParseError(f"Unbekannte oder fehlende Bühne in der Running Order: {line[:160]}")
        if not band_name or len(band_name) < 2:
            continue

        day_iso, start_iso, end_iso = resolve_slot_datetimes(
            festival_day_iso=current_day,
            start_hhmm=start_raw,
            end_hhmm=end_raw,
        )
        slots.append(
            ParsedScheduleSlot(
                raw_name=band_name,
                event_type="BAND",
                day_date=day_iso,
                start_time=start_iso,
                end_time=end_iso,
                stage=stage,
                source=source,
            )
        )

    inferred_year = target_year if slots else max(detected_years, default=None)
    return inferred_year, slots


def parse_signings_page_html(
    content_html: str,
    target_year: int,
    source: SourceRef,
    edition: Optional[int] = None,
) -> Tuple[Optional[int], List[ParsedScheduleSlot]]:
    """
    Parses official /infos/autogrammstunden page HTML.
    Format observed on rockharz-festival.com:
      <h3>Mittwoch, 01.07.2026</h3>
      <p>15:30 GRABENSCHLAMPEN<br />17:00 HEAVYSAURUS "Dino Foto Meet & Greet"<br />...</p>
    Only returns slots matching target_year so stale previous-year signing schedules are never imported!
    """
    lines = strip_html_to_lines(content_html)
    detected_years = set()
    slots: List[ParsedScheduleSlot] = []
    current_day: Optional[str] = None

    # Supports both "15:30 BAND" and "15:30 - 16:00 BAND"
    signing_line_re = re.compile(
        r"^(?P<start>\d{1,2}[:.]\d{2})(?:\s*[-–—]\s*(?P<end>\d{1,2}[:.]\d{2}))?\s*(?:Uhr)?\s+(?P<band>.+)$",
        re.IGNORECASE,
    )

    for line, boundary, day in program_lines(lines, edition):
        if boundary:
            current_day = None
            if day:
                detected_years.add(int(day[:4]))
                if int(day[:4]) == target_year:
                    current_day = day
            continue

        if current_day is None:
            continue

        m = signing_line_re.match(line)
        if not m:
            continue

        start_raw = m.group("start").replace(".", ":")
        end_raw = m.group("end").replace(".", ":") if m.group("end") else None
        band_raw = m.group("band").strip()
        band_clean = _SIGNING_ANNOTATION_RE.sub("", band_raw).strip()
        band_clean = re.sub(r"\s+", " ", band_clean).strip()
        if not band_clean or len(band_clean) < 2:
            continue

        day_iso, start_iso, end_iso = resolve_slot_datetimes(
            festival_day_iso=current_day,
            start_hhmm=start_raw,
            end_hhmm=end_raw,
        )
        slots.append(
            ParsedScheduleSlot(
                raw_name=band_clean,
                event_type="SIGNING",
                day_date=day_iso,
                start_time=start_iso,
                end_time=end_iso,
                stage="Signing Area",
                source=source,
            )
        )

    inferred_year = target_year if slots else max(detected_years, default=None)
    return inferred_year, slots


def parse_cancellation_and_replacement_posts(
    posts: List[Dict[str, Any]],
    target_year: int,
    fetched_at: str,
    resolver: Optional[BandIdentityResolver] = None,
) -> Tuple[List[ParsedCancellationProof], List[ReviewHint]]:
    """
    Extracts explicit cancellation & confirmed replacement notices from official news posts for target_year.
    Ambiguous cancellation/change posts produce ReviewHints instead of guessing.
    """
    proofs: List[ParsedCancellationProof] = []
    hints: List[ReviewHint] = []
    resolver = resolver or BandIdentityResolver([], [])

    cancel_keywords = ("absagen", "abgesagt", "absage", "fällt aus", "faellt aus", "muss passen", "nicht auftreten")
    replace_keywords = ("ersatz", "ersetzt", "springt ein", "springen ein", "nachfolger", "übernimmt", "uebernimmt", "lücke", "luecke", "stattdessen")
    change_keywords = ("änderungen in der running order", "aenderungen in der running order", "änderungen im line up", "billing-update", "zeitänderung", "spielzeit")

    # Structured German extraction patterns modeled on real ROCKHARZ 2026 news posts
    # Pattern B: "Absage: <BAND>" or "Bestätigte Absage: <BAND>"
    pat_cancel_label = re.compile(
        r"(?:^|\n)\s*(?:Bestätigte\s+)?Absage\s*:\s*(?P<band>[^\n]{2,200})",
        re.IGNORECASE,
    )
    # Pattern A1: "... mussten/müssen/muss <BAND> ihren Auftritt/ihr Gastspiel ... absagen"
    pat_cancel_modal = re.compile(
        r"\b(?:mussten|müssen|muss)\s+"
        r"(?P<band>[A-ZÄÖÜ0-9][A-Za-zÄÖÜäöüß0-9 '&.\-!/øåáý]+?)\s+"
        r"(?:ihren\s+Auftritt|ihr\s+Gastspiel|die\s+Show|das\s+Konzert|die\s+Autogrammstunde)\b"
        r"[^.\n]{0,90}?\b(?:absagen|abgesagt)\b",
        re.IGNORECASE,
    )
    # Pattern A2: "<BAND> haben/hat/mussten/müssen/muss ihr Gastspiel/ihren Auftritt ... abgesagt/absagen"
    pat_cancel_perf = re.compile(
        r"(?:^|[.!?\n]\s*)(?P<band>[A-ZÄÖÜ0-9][A-Za-zÄÖÜäöüß0-9 '&.\-!/øåáý]+?)\s+"
        r"(?:haben|hat|mussten|müssen|muss)\s+(?:ihren\s+Auftritt|ihr\s+Gastspiel|die\s+Show|das\s+Konzert|die\s+Autogrammstunde)\b"
        r"[^.\n]{0,90}?\b(?:absagen|abgesagt)\b",
        re.IGNORECASE | re.MULTILINE,
    )
    # Pattern A3: "<BAND> fällt aus / sagt ab"
    pat_cancel_short = re.compile(
        r"(?:^|[.!?\n]\s*)(?P<band>[A-ZÄÖÜ0-9][A-Za-zÄÖÜäöüß0-9 '&.\-!/øåáý]+?)\s+"
        r"(?:fällt\s+leider\s+aus|fällt\s+aus|sagt\s+leider\s+ab|sagt\s+ab)\b",
        re.IGNORECASE | re.MULTILINE,
    )
    # Pattern R1: "freuen (wir) uns (sehr), <BAND> für das ROCKHARZ ... ankündigen"
    pat_replace_announce = re.compile(
        r"freuen\s+(?:wir\s+)?uns(?:\s+sehr)?,\s*(?P<repl>[^\n]{2,200}?)\s+für\s+das\s+ROCKHARZ",
        re.IGNORECASE,
    )
    # Pattern R2: "Ersatz: <BAND>" / "Ersatzband: <BAND>" / "ersetzt durch <BAND>"
    pat_replace_explicit = re.compile(
        r"(?:(?:Ersatzband|Ersatz)\s*:\s*|ersetzt\s+durch\s+|nachgerückt\s+ist\s+|springt\s+ein\s*:\s*|übernimmt\s*:\s*)"
        r"(?P<repl>[^\n]{2,200})",
        re.IGNORECASE,
    )
    # Pattern R3: "Den Opener spielen ... jetzt <BAND>"
    pat_replace_opener = re.compile(
        r"(?:spielen|übernimmt|übernehmen)[^.\n]{0,60}?\bjetzt\s+(?P<repl>[A-ZÄÖÜ0-9][A-ZÄÖÜ0-9 '&.\-!/øåáý]{2,})\b",
    )

    year_str = str(target_year)

    for post in posts:
        title = html.unescape(post.get("title", {}).get("rendered", ""))
        slug = str(post.get("slug", ""))
        link = str(post.get("link", ""))
        post_modified_gmt = post.get("modified_gmt") or post.get("date_gmt")
        content_html = post.get("content", {}).get("rendered", "")
        plain_lines = strip_html_to_lines(content_html)
        full_text = f"{title}\n" + "\n".join(plain_lines)
        lower_text = full_text.lower()

        has_cancel = any(kw in lower_text for kw in cancel_keywords)
        has_change = any(kw in lower_text for kw in change_keywords)
        if not has_cancel and not has_change:
            continue

        # Strictly verify which festival year(s) this post concerns.
        # Historical, multi-year, or undated cancellation posts are NEVER applied automatically.
        post_years = {int(y) for y in re.findall(r"(?<!\d)(20\d{2})(?!\d)", f"{slug} {title} {full_text[:1200]}")}
        if not post_years:
            post_date = str(post.get("date_gmt", ""))
            if has_cancel and (post_date.startswith(f"{target_year}-") or post_date.startswith(f"{target_year - 1}-")):
                hints.append(
                    ReviewHint(
                        code="UNDATED_CANCELLATION_POST",
                        severity="MANUAL_REVIEW",
                        message=(
                            f"Absage-Meldung ohne eindeutige Festivaljahresangabe erkannt: '{title.strip()}'. "
                            "Wird nicht automatisch angewendet."
                        ),
                        source_url=link or None,
                        details={"postId": post.get("id"), "slug": slug},
                    )
                )
            continue

        if target_year not in post_years:
            continue

        if len(post_years) > 1:
            # Post references multiple festival years (e.g. historical recap mentioning 2026 + 2027) -> manual review only!
            if has_cancel:
                hints.append(
                    ReviewHint(
                        code="HISTORICAL_OR_MULTIYEAR_CANCELLATION_POST",
                        severity="MANUAL_REVIEW",
                        message=(
                            f"Meldung '{title.strip()}' nennt mehrere Festivaljahre ({sorted(post_years)}). "
                            "Absage-/Ersatzband-Angaben werden nicht automatisch angewendet."
                        ),
                        source_url=link or None,
                        details={"postId": post.get("id"), "slug": slug, "years": sorted(post_years)},
                    )
                )
            continue

        src = SourceRef(
            source_id=f"src_rhz_{target_year}_post_{post.get('id', slug)}",
            source_name=f"ROCKHARZ News: {title.strip()}",
            url=link or None,
            fetched_at=fetched_at,
        )

        if not has_cancel:
            # Schedule/lineup change prose post without explicit cancellation -> emit review hint
            hints.append(
                ReviewHint(
                    code="NEWS_SCHEDULE_CHANGE_NOTICE",
                    severity="MANUAL_REVIEW",
                    message=(
                        f"Offizielle News-Meldung zu Programmänderungen ({year_str}) erkannt: "
                        f"'{title.strip()}'. Bitte auf konkrete Zeit-/Bühnenänderungen prüfen."
                    ),
                    source_url=link or None,
                    details={"postId": post.get("id"), "slug": slug},
                )
            )
            continue

        is_signing_cancel = "autogrammstunde" in lower_text and "auftritt" not in lower_text and "gastspiel" not in lower_text
        evt_type = "SIGNING" if is_signing_cancel else "BAND"

        cancelled_names: List[str] = []
        unclear_cancellation = False
        for pat in (pat_cancel_label, pat_cancel_modal, pat_cancel_perf, pat_cancel_short):
            for m in pat.finditer(full_text):
                raw = re.sub(
                    r"^(?:leider|kurzfristig|krankheitsbedingt|aus\s+persönlichen\s+gründen|aufgrund\s+von\s+\S+)\s+",
                    "", m.group("band").strip(), flags=re.IGNORECASE)
                names, unclear = complete_artist_names(raw, resolver)
                unclear_cancellation |= unclear
                cancelled_names.extend(name for name in names if name not in cancelled_names)
            if cancelled_names or unclear_cancellation:
                break

        replacement_names: List[str] = []
        unclear_replacement = False
        if any(kw in lower_text for kw in replace_keywords) or "ankündigen" in lower_text or "jetzt " in lower_text:
            for pat in (pat_replace_announce, pat_replace_explicit, pat_replace_opener):
                matches = list(pat.finditer(full_text))
                for m in matches:
                    names, unclear = complete_artist_names(m.group("repl"), resolver)
                    unclear_replacement |= unclear
                    replacement_names.extend(name for name in names if name not in replacement_names)
                if matches:
                    break

        if not cancelled_names or unclear_cancellation:
            hints.append(
                ReviewHint(
                    code="AMBIGUOUS_CANCELLATION_POST",
                    severity="MANUAL_REVIEW",
                    message=(
                        f"Meldung enthält Absage-Stichwörter, aber Bandname konnte nicht eindeutig "
                        f"extrahiert werden: '{title.strip()}'"
                    ),
                    source_url=link or None,
                    details={"postId": post.get("id"), "slug": slug},
                )
            )
            continue

        # A pair is proven only when there is exactly one target and one complete replacement.
        # Equal-sized lists alone do not prove which artist replaces which.
        ambiguous = unclear_replacement or (replacement_names and (
            len(cancelled_names) != 1 or len(replacement_names) != 1))
        if ambiguous:
            hints.append(ReviewHint(
                code="AMBIGUOUS_REPLACEMENT_PAIRING", severity="MANUAL_REVIEW",
                message=f"Ersatzbeziehung in '{title.strip()}' ist nicht eindeutig; nur unabhängig belegte Absagen bewerten.",
                source_url=link or None,
                details={"cancelled": cancelled_names, "replacements": replacement_names}))
        for c_name in cancelled_names:
            proofs.append(ParsedCancellationProof(
                cancelled_raw_name=c_name,
                replacement_raw_name=replacement_names[0] if replacement_names and not ambiguous else None,
                evidence_excerpt=title.strip(), source=src, event_type=evt_type,
                post_modified_gmt=str(post_modified_gmt) if post_modified_gmt else None))

    return proofs, hints




def extract_festival_dates_from_abc(content_html: str, target_year: int) -> Tuple[Optional[str], Optional[str]]:
    """Extracts startDate and endDate from Festival-ABC text like '07. bis 10. Juli 2027'."""
    text = " ".join(strip_html_to_lines(content_html))
    m = re.search(
        rf"\b(\d{{1,2}})\.\s*(?:bis|–|-)\s*(\d{{1,2}})\.\s*([A-Za-zÄÖÜäöüß]+)\s+{target_year}\b",
        text,
        re.IGNORECASE,
    )
    if m:
        d1, d2 = int(m.group(1)), int(m.group(2))
        mo = GERMAN_MONTHS.get(m.group(3).lower())
        if mo:
            try:
                return date(target_year, mo, d1).isoformat(), date(target_year, mo, d2).isoformat()
            except ValueError:
                return None, None
    return None, None


def determine_target_year(
    explicit_year: Optional[int],
    bands_page_year: Optional[int],
    posts: List[Dict[str, Any]],
    baseline_latest_year: int,
) -> Tuple[int, str]:
    """Determines the active festival year dynamically unless explicitly passed."""
    if explicit_year is not None:
        return explicit_year, "CLI-Parameter (--year)"

    if bands_page_year is not None and 2020 <= bands_page_year <= 2100:
        return bands_page_year, "Offizielle Bandübersicht (/bands)"

    # Fallback: latest year mentioned in recent bandwave / Tagesaufteilung posts
    candidate_years: List[int] = []
    for post in posts:
        slug = str(post.get("slug", "")).lower()
        title = html.unescape(post.get("title", {}).get("rendered", "")).lower()
        if any(k in slug or k in title for k in ("bandwelle", "tagesaufteilung", "running-order", "neue-bands")):
            for y_str in re.findall(r"(?<!\d)(20\d{2})(?!\d)", f"{slug} {title}"):
                candidate_years.append(int(y_str))

    if candidate_years:
        return max(candidate_years), "Aktuelle offizielle Band-/Tagesaufteilungs-News"

    return baseline_latest_year, "Fallback auf manifest.json latestYear"


class ScheduleAttachments(HTMLParser):
    """Keep the original file, visible label and nearest section heading together."""

    def __init__(self, base: str):
        super().__init__()
        self.base = base
        self.media = []
        self.anchor = None
        self.heading = ""
        self.in_heading = False
        self.blocks = []
        self.in_json = False

    def media_entry(self, raw, label):
        link = urljoin(self.base, raw or "").partition("#")[0]
        if not raw or not urlsplit(link).path.lower().endswith((".pdf", ".jpg", ".jpeg", ".png", ".webp", ".svg", ".avif", ".gif")):
            return None
        try:
            validate_official_url(link)
        except FetchError:
            return None
        entry = [link, label, self.heading]
        self.media.append(entry)
        return entry

    def handle_starttag(self, tag, attrs):
        values = dict(attrs)
        label = " ".join(values.get(k) or "" for k in ("alt", "title", "class", "aria-label"))
        if re.fullmatch(r"h[1-6]", tag):
            self.heading = ""
            self.in_heading = True
        if tag == "script":
            self.in_json = values.get("type") == "application/ld+json"
        if tag == "a":
            self.anchor = self.media_entry(values.get("href"), label)
        if tag == "img":
            if self.anchor is not None:
                self.anchor[1] += " " + label
            else:
                self.media_entry(values.get("src"), label)

    def handle_endtag(self, tag):
        if re.fullmatch(r"h[1-6]", tag):
            self.in_heading = False
        if tag == "script":
            self.in_json = False
        if tag == "a":
            self.anchor = None

    def handle_data(self, data):
        if self.in_json:
            self.blocks.append(json.loads(data))
        elif self.in_heading:
            self.heading += data
        elif self.anchor is not None:
            self.anchor[1] += " " + data

    def program_files(self, year, page_label):
        urls = {entry[0] for entry in self.media}
        found = set()
        for url, label, heading in self.media:
            filename = unquote(urlsplit(url).path.rsplit("/", 1)[-1])
            text = f"{filename} {label}".lower()
            if re.search(r"logo|sponsor|social[-_ ]?media|favicon|banner|ticket|portrait|werbung|plakat|anfahrt|lageplan|parkplan|impressum|datenschutz|pressefoto", text):
                continue
            if not re.search(r"autogramm|signing|running[-_ ]?order|spiel(plan|zeiten)|schedule|timetable|programm|zeitplan|vollst.ndig|(?:^|[\W_])plan(?:[\W_]|$)", text):
                schedule_context = re.search(r"autogramm|running[ -]?order|spiel(plan|zeiten)", heading + " " + page_label, re.I)
                if not (filename.lower().endswith(".pdf") and schedule_context
                        and re.search(r"download|programm|plan|pdf", label, re.I)):
                    continue
            years = set(re.findall(r"(?<!\d)20\d{2}(?!\d)", text))
            if not years:
                years = set(re.findall(r"(?<!\d)20\d{2}(?!\d)", heading or "")) or set(
                    re.findall(r"(?<!\d)20\d{2}(?!\d)", page_label))
            if years and str(year) not in years:
                continue
            full = re.sub(r"-\d{2,4}x\d{2,4}(?=\.[a-z]+(?:\?|$))", "", url, flags=re.I)
            if url == full or full not in urls:
                found.add(url)
        return sorted(found)

    def schedule_slots(self, year, source):
        slots = []
        for block in self.blocks:
            nodes = block if isinstance(block, list) else block.get("@graph", [block]) if isinstance(block, dict) else []
            for node in nodes:
                if not isinstance(node, dict) or node.get("@type") != "MusicEvent":
                    continue
                performer = node.get("performer")
                location = node.get("location")
                if not isinstance(performer, dict) or not isinstance(location, dict):
                    continue
                stage = normalize_stage(location.get("name"))
                name = performer.get("name")
                if not isinstance(name, str) or not name.strip() or stage not in ("Rock Stage", "Dark Stage"):
                    raise StructureParseError("JSON-LD-Konzert ohne eindeutige Band oder Bühne.")
                start, end = [datetime.fromisoformat(node.get(k) or "") for k in ("startDate", "endDate")]
                # Only accept local festival summer time with explicit offset; never infer a running time.
                if start.year != year:
                    continue
                if any(t.utcoffset() != timedelta(hours=2) or t.month not in (6, 7, 8)
                       or t.second or t.microsecond for t in (start, end)):
                    raise StructureParseError("JSON-LD-Zeitzone oder Zeitpräzision redaktionell prüfen.")
                if not timedelta(0) < end - start <= timedelta(hours=8):
                    raise StructureParseError("Unplausibles JSON-LD-Zeitfenster.")
                day = start.date() - timedelta(days=int(start.hour < FESTIVAL_DAY_BOUNDARY_HOUR))
                slots.append(ParsedScheduleSlot(name, "BAND", day.isoformat(),
                    start.replace(tzinfo=None).isoformat(timespec="minutes"),
                    end.replace(tzinfo=None).isoformat(timespec="minutes"), stage, source))
        return slots


def fetch_official_snapshot(
    fetcher: Fetcher,
    baseline_latest_year: int,
    fetched_at: str,
    explicit_year: Optional[int] = None,
    previous_news_id: Optional[int] = None,
    news_resolver: Optional[BandIdentityResolver] = None,
    previous_articles: Optional[Dict[str, Any]] = None,
    previous_article_cursor: int = 0,
) -> OfficialSnapshot:
    """Fetches and normalizes all official ROCKHARZ sources via structured WP REST API."""
    sources_checked: List[Dict[str, Any]] = []
    review_hints: List[ReviewHint] = []

    # 1. Fetch official /bands page via WP REST API
    bands_resp, bands_pages = fetcher.fetch_json(WP_BANDS_PAGE_URL)
    if not isinstance(bands_pages, list) or not bands_pages:
        raise StructureParseError("WP-API '/pages?slug=bands' lieferte keine Seitenliste zurück.")
    bands_page = bands_pages[0]
    bands_link = str(bands_page.get("link") or "https://www.rockharz-festival.com/bands")
    bands_source = SourceRef(
        source_id="src_rhz_official_bands_api",
        source_name="ROCKHARZ Festival - Offizielle Bandübersicht",
        url=bands_link,
        fetched_at=fetched_at,
    )
    bands_html = str(bands_page.get("content", {}).get("rendered", ""))
    bands_page_year, bands_page_mentions = parse_bands_page_html(bands_html, bands_source)
    sources_checked.append({
        "name": "Bandübersicht (/wp-json/wp/v2/pages?slug=bands)",
        "url": bands_resp.final_url,
        "status": bands_resp.status_code,
        "modifiedGmt": bands_page.get("modified_gmt"),
        "detectedYear": bands_page_year,
        "itemsParsed": len(bands_page_mentions),
    })

    # 2. Fetch recent official news posts via WP REST API
    posts_resp, posts_data = fetcher.fetch_json(WP_RECENT_POSTS_URL)
    if not isinstance(posts_data, list):
        raise StructureParseError("WP-API '/posts' lieferte keine Beitragsliste zurück.")
    sources_checked.append({
        "name": "Offizielle News & Ankündigungen (/wp-json/wp/v2/posts)",
        "url": posts_resp.final_url,
        "status": posts_resp.status_code,
        "itemsParsed": len(posts_data),
    })

    newest_id = posts_data[0].get("id") if posts_data else None
    if previous_news_id and not any(p.get("id") == previous_news_id for p in posts_data):
        for page_number in range(2, 6):
            if len(posts_data) < 40 * (page_number - 1):
                break
            paged_url = f"{WP_RECENT_POSTS_URL}&page={page_number}"
            response, more = fetcher.fetch_json(paged_url)
            sources_checked.append({"name": f"Nachrichtenarchiv Seite {page_number}",
                                    "url": response.final_url, "status": response.status_code,
                                    "itemsParsed": len(more)})
            posts_data.extend(more)
            if any(p.get("id") == previous_news_id for p in more):
                break
        if not any(p.get("id") == previous_news_id for p in posts_data):
            raise StructureParseError("Lücke im Nachrichtenverlauf. Letzten Prüfstand und offizielle Meldungen abgleichen.")
    # Review-only articles rotate. Articles carrying program facts must be refreshed on EVERY
    # run before building a candidate. Legacy records without usage are conservatively factual.
    active_article_year = explicit_year or bands_page_year or baseline_latest_year
    missing = {int(pid): row for pid, row in (previous_articles or {}).items()
               if row.get("year") == active_article_year and not any(p.get("id") == int(pid) for p in posts_data)}
    required = sorted(pid for pid, row in missing.items() if row.get("usage") != "REVIEW")
    pending = sorted(pid for pid, row in missing.items() if row.get("usage") == "REVIEW")
    cursor = previous_article_cursor % len(pending) if pending else 0
    rotating = (pending[cursor:] + pending[:cursor])[:RECHECK_BATCH]
    selected = required + rotating
    if len(selected) > MAX_TRACKED_ARTICLES:
        raise StructureParseError("Artikel-Nachladegrenze überschritten; letzter Stand bleibt erhalten.")
    for offset in range(0, len(selected), RECHECK_BATCH):
        batch = selected[offset:offset + RECHECK_BATCH]
        url = WP_RECENT_POSTS_URL + "&include=" + ",".join(map(str, batch))
        response, articles = fetcher.fetch_json(url)
        if len(articles) != len(batch) or {p.get("id") for p in articles} != set(batch):
            raise StructureParseError("Gespeicherte Meldungen nicht vollständig und eindeutig wiedergefunden.")
        posts_data.extend(articles)
        sources_checked.append({"name": "Erneute Artikelprüfung: " + ",".join(map(str, batch)),
                                "url": response.final_url, "status": response.status_code,
                                "itemsParsed": len(articles), "requiredFactArticles": sum(pid in required for pid in batch)})
    next_cursor = (cursor + len(rotating)) % len(pending) if pending else 0
    program_article_ids = set()

    # 3. Determine active target year dynamically (or honor manual override)
    target_year, year_source = determine_target_year(
        explicit_year=explicit_year,
        bands_page_year=bands_page_year,
        posts=posts_data,
        baseline_latest_year=baseline_latest_year,
    )

    if bands_page_year is not None and bands_page_year != target_year:
        review_hints.append(
            ReviewHint(
                code="BANDS_PAGE_YEAR_MISMATCH",
                severity="INFO",
                message=(
                    f"Offizielle /bands-Seite zeigt das Jahr {bands_page_year}, "
                    f"geprüftes Zieljahr ist {target_year}. Bandübersicht wird für {target_year} ignoriert."
                ),
                source_url=bands_link,
            )
        )
        bands_page_mentions = []

    # 4. Find Tagesaufteilung post for target_year
    daily_split_mentions: List[ParsedBandMention] = []
    start_date: Optional[str] = None
    end_date: Optional[str] = None
    for post in posts_data:
        slug = str(post.get("slug", "")).lower()
        title = html.unescape(post.get("title", {}).get("rendered", ""))
        if "tagesaufteilung" in slug or "tagesaufteilung" in title.lower():
            if str(target_year) in slug or str(target_year) in title:
                if set(re.findall(r"(?<!\d)20\d{2}(?!\d)", slug + " " + title)) != {str(target_year)}:
                    raise StructureParseError("Tagesaufteilung mit mehrdeutigem Jahreskontext.")
                post_link = str(post.get("link") or "")
                ds_source = SourceRef(
                    source_id=f"src_rhz_{target_year}_daily_split",
                    source_name=f"ROCKHARZ Festival - Tagesaufteilung {target_year}",
                    url=post_link or None,
                    fetched_at=fetched_at,
                )
                daily_split_mentions, start_date, end_date = parse_daily_split_html(
                    str(post.get("content", {}).get("rendered", "")),
                    target_year=target_year,
                    source=ds_source,
                )
                program_article_ids.add(post.get("id"))
                if not daily_split_mentions:
                    raise StructureParseError(f"Tagesaufteilung konnte nicht gelesen werden: {post_link}")
                sources_checked.append({
                    "name": f"Tagesaufteilung {target_year} (Post #{post.get('id')})",
                    "url": post_link,
                    "status": 200,
                    "modifiedGmt": post.get("modified_gmt"),
                    "itemsParsed": len(daily_split_mentions),
                })
                break

    abc_pages, sig_pages = [], []
    # 5. Fetch Festival-ABC for festival dates if still missing
    try:
        abc_resp, abc_pages = fetcher.fetch_json(WP_FESTIVAL_ABC_PAGE_URL)
        if isinstance(abc_pages, list) and abc_pages:
            abc_page = abc_pages[0]
            date_sources = [(abc_page.get("link", WP_FESTIVAL_ABC_PAGE_URL), abc_page["content"]["rendered"])]
            date_sources.extend((p.get("link"), p["content"]["rendered"]) for p in posts_data
                                if "rockharz" in p["title"]["rendered"].lower())
            for date_url, fragment in date_sources:
                if "rockharz" not in fragment.lower():
                    continue
                for year_text in sorted(set(re.findall(r"(?<!\d)20\d{2}(?!\d)", fragment))):
                    future = int(year_text)
                    if future <= target_year:
                        continue
                    first, last = extract_festival_dates_from_abc(fragment, future)
                    if first and last and first <= last:
                        review_hints.append(ReviewHint("FUTURE_FESTIVAL_DATES", "MANUAL_REVIEW",
                            f"Offiziellen Zeitraum für ROCKHARZ {future} redaktionell zuordnen.", date_url,
                            details={"year": future, "startDate": first, "endDate": last}))
            abc_start, abc_end = extract_festival_dates_from_abc(
                str(abc_page.get("content", {}).get("rendered", "")),
                target_year=target_year,
            )
            if (start_date and abc_start and start_date < abc_start) or (end_date and abc_end and end_date > abc_end):
                raise StructureParseError("Tagesaufteilung liegt außerhalb des offiziellen Festivalzeitraums.")
            start_date = abc_start or start_date
            end_date = abc_end or end_date
            sources_checked.append({
                "name": "Festival-ABC (/wp-json/wp/v2/pages?slug=festival-abc)",
                "url": abc_resp.final_url,
                "status": abc_resp.status_code,
                "modifiedGmt": abc_page.get("modified_gmt"),
                "datesExtracted": [abc_start, abc_end],
            })
    except FetchError as exc:
        review_hints.append(
            ReviewHint(
                code="OPTIONAL_SOURCE_UNAVAILABLE",
                severity="INFO",
                message=f"Optionale Quelle Festival-ABC nicht abrufbar: {exc}",
                source_url=WP_FESTIVAL_ABC_PAGE_URL,
            )
        )

    # 6. Check Running Order page/posts for target_year
    running_order_available = False
    running_order_slots: List[ParsedScheduleSlot] = []
    ro_resp, ro_pages = fetcher.fetch_json(WP_RUNNING_ORDER_PAGES_SEARCH_URL)
    sources_checked.append({"name": "Running-Order-Seitensuche", "url": ro_resp.final_url,
                            "status": ro_resp.status_code, "itemsParsed": len(ro_pages)})
    schedules = []
    for page in [*ro_pages, *posts_data]:
        label = f"{page.get('slug', '')} {page['title']['rendered']}".lower()
        if not re.search(r"running[ -]?order|spielplan|spielzeiten", label):
            continue
        years = set(re.findall(r"(?<!\d)20\d{2}(?!\d)", label))
        link = page.get("link") or ro_resp.final_url
        src = SourceRef(f"src_rhz_{target_year}_running_order", "ROCKHARZ Festival - Running Order", link, fetched_at)
        fragment = page["content"]["rendered"]
        page_edition = int(next(iter(years))) if len(years) == 1 else None
        ro_year, slots = parse_running_order_html(fragment, target_year, src, page_edition)
        attachments = ScheduleAttachments(link)
        attachments.feed(fragment)
        structured = attachments.schedule_slots(target_year, src)
        if structured:
            schedules.append(structured)
        if ro_year == target_year and slots:
            schedules.append(slots)
        files = attachments.program_files(target_year, label)
        if any(page is post for post in posts_data) and (structured or (ro_year == target_year and slots) or files):
            program_article_ids.add(page.get("id"))
        for url in files:
            review_hints.append(ReviewHint("RUNNING_ORDER_MANUAL", "MANUAL_REVIEW",
                "Offiziellen Spielplan-Anhang redaktionell prüfen.", url, details={"attachment": True}))
        if not attachments.media and not slots and not structured and (str(target_year) in years or ro_year == target_year):
            review_hints.append(ReviewHint("RUNNING_ORDER_MANUAL", "MANUAL_REVIEW",
                "Spielplan ohne auswertbare Termine redaktionell prüfen.", link))
    if schedules:
        def signature(schedule):
            return sorted((s.raw_name.casefold(), s.day_date, s.start_time, s.end_time, s.stage) for s in schedule)
        if any(signature(schedule) != signature(schedules[0]) for schedule in schedules[1:]):
            raise StructureParseError("Widersprüchliche offizielle Running Orders. Quellen manuell vergleichen.")
        running_order_slots = schedules[0]
        running_order_available = True
    elif not any(h.code == "RUNNING_ORDER_MANUAL" for h in review_hints):
        review_hints.append(ReviewHint("RUNNING_ORDER_NOT_PUBLISHED", "INFO",
            f"Keine auswertbare offizielle Running Order für {target_year} gefunden."))

    # 7. Fetch Autogrammstunden page
    signings_available = False
    signing_slots: List[ParsedScheduleSlot] = []
    try:
        sig_resp, sig_pages = fetcher.fetch_json(WP_SIGNINGS_PAGE_URL)
        if isinstance(sig_pages, list) and sig_pages:
            sig_page = sig_pages[0]
            sig_link = str(sig_page.get("link") or "https://www.rockharz-festival.com/infos/autogrammstunden")
            sig_src = SourceRef(
                source_id=f"src_rhz_{target_year}_signings",
                source_name=f"ROCKHARZ Festival - Autogrammstunden {target_year}",
                url=sig_link,
                fetched_at=fetched_at,
            )
            fragment = sig_page["content"]["rendered"]
            title = sig_page["title"]["rendered"]
            editions = set(re.findall(r"(?<!\d)20\d{2}(?!\d)", title))
            attachments = ScheduleAttachments(sig_link)
            attachments.feed(fragment)
            files = attachments.program_files(target_year, title)
            for url in files:
                review_hints.append(ReviewHint("SIGNING_MANUAL", "MANUAL_REVIEW",
                    "Offiziellen Autogramm-Anhang redaktionell prüfen.", url, details={"attachment": True}))
            sig_year, sig_slots = parse_signings_page_html(
                fragment,
                edition=int(next(iter(editions))) if len(editions) == 1 else None,
                target_year=target_year,
                source=sig_src,
            )
            sources_checked.append({
                "name": "Autogrammstunden (/wp-json/wp/v2/pages?slug=autogrammstunden)",
                "url": sig_resp.final_url,
                "status": sig_resp.status_code,
                "modifiedGmt": sig_page.get("modified_gmt"),
                "detectedYear": sig_year,
                "itemsParsed": len(sig_slots),
            })
            if sig_year == target_year and not sig_slots and not files:
                review_hints.append(ReviewHint("SIGNING_MANUAL", "MANUAL_REVIEW",
                    "Autogrammseite für das Zieljahr ohne auswertbare Uhrzeiten.", sig_link))
            if sig_year == target_year and sig_slots:
                signings_available = True
                signing_slots = sig_slots
            elif sig_year != target_year and not files:
                review_hints.append(
                    ReviewHint(
                        code="SIGNINGS_NOT_PUBLISHED_FOR_YEAR",
                        severity="INFO",
                        message=(
                            f"Autogrammstunden-Seite enthält aktuell Daten für {sig_year or 'unbekanntes Jahr'} "
                            f"(noch nicht für {target_year} veröffentlicht)."
                        ),
                        source_url=sig_link,
                    )
                )
    except FetchError as exc:
        review_hints.append(
            ReviewHint(
                code="SIGNINGS_SOURCE_UNAVAILABLE",
                severity="INFO",
                message=f"Autogrammstunden-Seite nicht erreichbar: {exc}",
                source_url=WP_SIGNINGS_PAGE_URL,
            )
        )

    if not any(h.code.endswith("UNAVAILABLE") for h in review_hints) and (not abc_pages or not sig_pages):
        raise StructureParseError("Erwartete Festival-ABC- oder Autogrammseite fehlt.")
    if bands_page_year is None and bands_page_mentions:
        raise StructureParseError("Bandübersicht ohne eindeutiges Festivaljahr.")
    if not 2026 <= target_year <= 2099:
        raise StructureParseError("Zieljahr außerhalb des aktiven Festivalbestands.")
    # Deterministic order keeps candidates independent of the order of include-batch responses.
    ordered_posts = sorted(posts_data, key=lambda p: p.get("id", 0))
    cancellations, post_hints = parse_cancellation_and_replacement_posts(
        posts=ordered_posts, target_year=target_year, fetched_at=fetched_at, resolver=news_resolver)
    review_hints.extend(post_hints)
    cancellation_urls = {p.source.url for p in cancellations} | {h.source_url for h in post_hints}
    news_records = dict(previous_articles or {})
    for post in ordered_posts:
        post_id = post.get("id")
        prior = news_records.get(str(post_id), {})
        if post_id in program_article_ids:
            record = {"year": target_year, "revision": article_revision(post, target_year),
                      "sourceFingerprint": hashlib.sha256(str(post.get("link", "")).encode()).hexdigest(),
                      "usage": "PROGRAM"}
        else:
            result = parse_announcement(post, target_year, fetched_at, news_resolver or BandIdentityResolver([], []),
                                        tracked=prior.get("year") == target_year or post.get("link") in cancellation_urls)
            bands_page_mentions.extend(result.mentions)
            review_hints.extend(result.hints)
            record = result.record
            if record and post.get("link") in cancellation_urls:
                record["usage"] = "FACTS"
        if record is not None:
            if type(post_id) is not int or not 0 < post_id < 2**53:
                raise StructureParseError("Ungültige ID einer relevanten Veranstaltermeldung.")
            news_records[str(post_id)] = record
    if len(news_records) > MAX_TRACKED_ARTICLES:
        raise StructureParseError("Nachrichtenregister voll. Redaktionelle Archivierung erforderlich.")

    return OfficialSnapshot(
        target_year=target_year,
        year_source=year_source,
        newest_news_id=newest_id,
        news_articles=news_records,
        article_recheck_cursor=next_cursor,
        fetched_at=fetched_at,
        start_date=start_date,
        end_date=end_date,
        bands_page_bands=bands_page_mentions,
        daily_split_bands=daily_split_mentions,
        running_order_available=running_order_available,
        running_order_slots=running_order_slots,
        signings_available=signings_available,
        signing_slots=signing_slots,
        cancellations=cancellations,
        sources_checked=sources_checked,
        review_hints=review_hints,
    )

"""Conservative announcement extraction and versioned, content-bound news review identities.

No website text is executable. Unknown free prose and ambiguous name separators remain reviews.
"""
from __future__ import annotations

import hashlib
import html
import json
import re
import unicodedata
from dataclasses import dataclass
from html.parser import HTMLParser
from urllib.parse import urlsplit

from .identity import BandIdentityResolver
from .models import ParsedBandMention, ReviewHint, SourceRef

MAX_TRACKED_ARTICLES = 200
RECHECK_BATCH = 20
NEWS_WORDS = re.compile(r"bandwelle|bandbestätigung|neue[ -]bands|line[ -]?up|headliner|ankündig|bestätig|namensänderung|umbenannt|absag|ersatzband|billing[ -]update", re.I)
LABEL = re.compile(r"^(?:neu(?:e bands)? bestätigt|bestätigte bands?|weitere bestätigte bands?|neu dabei|mit dabei|ebenfalls bestätigt|außerdem bestätigt|confirmed bands?)\s*:\s*(.*)$", re.I)
SEPARATOR = re.compile(r"\s*[,;/&+|]\s*|\s+(?:und|and|sowie)\s+", re.I)
NAME = re.compile(r"[^:;!?<>\n]{2,85}$")


def normalize_text(text):
    return re.sub(r"\s+", " ", unicodedata.normalize("NFC", html.unescape(text))).strip()


class ArticleHTML(HTMLParser):
    def __init__(self):
        super().__init__(convert_charrefs=True)
        self.lines = []
        self.buffer = []
        self.kind = "block"
        self.links = []
        self.ignored = 0

    def flush(self):
        value = normalize_text("".join(self.buffer))
        if value:
            self.lines.append((self.kind, value))
        self.buffer = []

    def handle_starttag(self, tag, attrs):
        if tag in ("script", "style", "iframe"):
            self.ignored += 1
        if self.ignored:
            return
        if tag in ("p", "div", "li", "h1", "h2", "h3", "h4", "br", "ul", "ol"):
            self.flush()
            self.kind = "li" if tag == "li" else "block"
        attributes = dict(attrs)
        if tag in ("a", "img"):
            address = attributes.get("href" if tag == "a" else "src")
            if address:
                self.links.append(address)

    def handle_endtag(self, tag):
        if tag in ("script", "style", "iframe") and self.ignored:
            self.ignored -= 1
            return
        if self.ignored:
            return
        if tag in ("p", "div", "li", "h1", "h2", "h3", "h4", "ul", "ol"):
            self.flush()
            self.kind = "block"

    def handle_data(self, data):
        if not self.ignored:
            self.buffer.append(data)


def article_parts(post):
    title_html = post.get("title", {}).get("rendered", "")
    body_html = post.get("content", {}).get("rendered", "")
    if not isinstance(title_html, str) or not isinstance(body_html, str) or len(title_html) + len(body_html) > 500000:
        raise ValueError("Unzulässige oder zu große Veranstaltermeldung.")
    title = ArticleHTML()
    title.feed(title_html)
    title.flush()
    body = ArticleHTML()
    body.feed(body_html)
    body.flush()
    return normalize_text(" ".join(v for _, v in title.lines)), body


def article_revision(post, year):
    title, body = article_parts(post)
    semantic = {"version": 2, "year": year, "source": post.get("link", ""),
                "title": title, "text": normalize_text(" ".join(v for _, v in body.lines)),
                "links": sorted(set(body.links))}
    return hashlib.sha256(json.dumps(semantic, ensure_ascii=False, sort_keys=True).encode()).hexdigest()


def review_key(hint, year):
    revision = hint.details.get("articleRevision")
    if revision and hint.code in ("BAND_NEWS_REVIEW", "NEWS_YEAR_REVIEW"):
        return f"hint_{year}_{revision}"
    return "hint_" + str(year) + "_" + hashlib.sha256(json.dumps(hint.to_dict(), sort_keys=True).encode()).hexdigest()


def legacy_news_key(post, year):
    hint = ReviewHint("BAND_NEWS_REVIEW", "MANUAL_REVIEW",
        "Ankündigung mit der offiziellen Bandliste und bestehenden Identitäten abgleichen.", post.get("link"),
        details={"postContentSha256": hashlib.sha256(post["content"]["rendered"].encode()).hexdigest()})
    return review_key(hint, year)


def festival_years(post, title, body):
    # A post's publication date and /uploads/YYYY media paths do not identify an edition.
    path = urlsplit(str(post.get("link", ""))).path
    labelled = title + " " + str(post.get("slug", "")) + " " + path
    years = set(re.findall(r"(?<!\d)20\d{2}(?!\d)", labelled))
    text = " ".join(line for _, line in body.lines)
    # Explicit completed-edition framing is not a competing announcement year.
    # This covers the actual July wave ("ROCKHARZ 2026 liegt hinter uns").
    text = re.sub(r"ROCKHARZ(?:[ -]Festival)?\s+20\d{2}\s+(?:liegt hinter uns|ist (?:bereits )?(?:vorbei|beendet))\b",
                  "", text, flags=re.I)
    years.update(re.findall(r"(?:ROCKHARZ(?:[ -]Festival)?|Festival(?:jahr)?|Ausgabe)\s*(?:im|für|in)?\s*(20\d{2})(?!\d)", text, re.I))
    return {int(y) for y in years}


def split_names(value, resolver):
    """Preserve complete known names first; split only fully known, unambiguous combinations."""
    value = normalize_text(value).strip("•*- ")
    # Sentence punctuation is not stripped from a known complete name (e.g. Igel vs. Shark).
    known = resolver.resolve_detailed(value)
    if known.match:
        return [value], False
    if value.endswith("."):
        value = value[:-1].rstrip()
        known = resolver.resolve_detailed(value)
        if known.match:
            return [value], False
    if known.requires_manual_review:
        return [value], False  # The identity layer must review the complete ambiguous name.
    if SEPARATOR.search(value):
        # Greedy longest complete names protect 'X, Y', 'X und Y' and 'AC/DC'.
        # Ambiguous unknown combinations never become a synthetic combined band.
        segments = []
        rest = value
        while rest:
            if resolver.resolve_detailed(rest).match:
                segments.append(rest)
                rest = ""
                break
            choices = []
            for match in SEPARATOR.finditer(rest):
                prefix = rest[:match.start()].strip()
                if prefix and resolver.resolve_detailed(prefix).match:
                    choices.append((match.end(), prefix))
            if not choices:
                return segments, True
            end, prefix = max(choices)
            segments.append(prefix)
            rest = rest[end:].strip()
        return segments, False
    if NAME.fullmatch(value) and not re.search(r"\b(?:ist|sind|spielt|spielen|wird|werden|folgt|folgen)\b", value, re.I):
        return [value], False
    return [], True


def complete_artist_names(value, resolver):
    """Preserve complete names; only remove a fully recognized festival/day suffix."""
    value = normalize_text(value).strip()
    for trial in (value, value.rstrip(".!?").strip()):
        if resolver.resolve_detailed(trial).match:
            return [trial], False
    # A complete known artist wins even if its own name contains a preposition.
    suffix = re.compile(
        r"(?:am\s+(?:Montag|Dienstag|Mittwoch|Donnerstag|Freitag|Samstag|Sonntag)"
        r"|(?:auf\s+dem|für\s+das|in\s+dem)\s+ROCKHARZ(?:[ -]Festival)?(?:\s+20\d{2})?)[.!]?",
        re.I)
    for match in re.finditer(r"\s+(?:für|am|auf|in)\b", value, re.I):
        prefix = value[:match.start()].strip()
        if resolver.resolve_detailed(prefix).match and suffix.fullmatch(value[match.start():].strip()):
            return [prefix], False
    # Do not silently drop a second artist in "Accept. Jinjer" or an unexplained clause.
    if re.search(r"\s+(?:für|am|auf|in)\b|[.!?]\s+|\s*\(", value, re.I):
        return [], True
    return split_names(value, resolver)


# Headline framing is consumed only at the edges, after complete artist names have
# had priority. It is not a list of example headlines and never creates mentions.
HEADLINE_FRAME = re.compile(
    r"(?:(?:für|beim|bei|auf|zum|zur|im|in)\s+(?:(?:das|dem|den|die|der)\s+)?)?"
    r"(?:ROCKHARZ(?:[ -]Festival)?|Festival)(?:\s+20\d{2})?"
    r"|(?:(?:für|im|in)\s+)?20\d{2}"
    r"|(?:(?:erste|zweite|dritte|letzte|nächste|neue|weitere|unsere|die|alle|\d+)\s+)*"
    r"(?:Bandwellen?|Bandbestätigung(?:en)?|Bands?|Acts?|Künstler(?:innen)?|Line[ -]?up|"
    r"Bestätigung(?:en)?|Ankündigung(?:en)?|News|Neuigkeiten|Updates?|Headliner(?:[ -]Alarm)?|Informationen)"
    r"|(?:(?:neu|offiziell|jetzt|bereits|auch|ebenfalls|zusätzlich)\s+)*"
    r"(?:bestätigt|angekündigt|dabei)",
    re.I,
)


def headline_needs_review(title, body_names, resolver):
    """Check that the entire headline is framing plus artists already evidenced in the body.

    Complete catalog identities (including aliases) and complete explicit body names
    take precedence over separators and framing words. Unknown residual text is a
    review, not a source for new artists. Processing is bounded for untrusted input.
    """
    title = normalize_text(title)
    if len(title) > 1024 or len(title.split()) > 80:
        return True
    resolved_body = [resolver.resolve_detailed(name) for name in body_names]
    body_ids = {row.match.band_id for row in resolved_body if row.match}
    body_literals = {normalize_text(name).casefold() for name, row in zip(body_names, resolved_body)
                     if not row.requires_manual_review}
    resolutions, covered = {}, {}

    def resolution(value):
        if value not in resolutions:
            resolutions[value] = resolver.resolve_detailed(value) if len(value) <= 85 else None
        return resolutions[value]

    def body_list(value):
        value = value.strip()
        if value in covered:
            return covered[value]
        found = resolution(value)
        if found and found.match:
            result = found.match.band_id in body_ids
        elif found and found.requires_manual_review:
            result = False
        elif value.casefold() in body_literals:
            result = True
        else:
            result = False
            # Only fully body-evidenced segments can cover a list. A known composite
            # artist above cannot be reinterpreted as several different identities.
            for separator in reversed(list(SEPARATOR.finditer(value))):
                left, right = value[:separator.start()].strip(), value[separator.end():].strip()
                if left and right and body_list(left) and body_list(right):
                    result = True
                    break
        covered[value] = result
        return result

    def frame_is_other_artist(frame):
        artist = resolution(frame.group())
        return artist and (artist.requires_manual_review or
                           (artist.match and artist.match.band_id not in body_ids))

    value = title
    for _ in range(80):
        if not value:
            return False
        if body_list(value):
            return False
        # A complete different/ambiguous artist must not be stripped as boilerplate.
        found = resolution(value)
        if found and (found.match or found.requires_manual_review):
            return True
        cleaned = value.strip(" \t:;,.!?–—−‐‑-")
        if cleaned != value:
            value = cleaned
            continue
        prefix = HEADLINE_FRAME.match(value)
        if prefix and (prefix.end() == len(value) or not value[prefix.end()].isalnum()):
            if frame_is_other_artist(prefix):
                return True
            value = value[prefix.end():].strip()
            continue
        suffixes = [m for m in HEADLINE_FRAME.finditer(value)
                    if m.end() == len(value) and (m.start() == 0 or not value[m.start()-1].isalnum())]
        if suffixes:
            if frame_is_other_artist(suffixes[0]):
                return True
            value = value[:suffixes[0].start()].strip()
            continue
        # "mit" introduces the artist clause; it is not removed inside an artist.
        lead = re.match(r"mit\b\s*", value, re.I)
        if lead:
            value = value[lead.end():].strip()
            continue
        return True
    return True


@dataclass
class Announcement:
    mentions: list
    hints: list
    record: dict | None


def parse_announcement(post, year, fetched_at, resolver, tracked=False):
    title, body = article_parts(post)
    label = title + " " + str(post.get("slug", ""))
    lines = body.lines
    relevant = tracked or NEWS_WORDS.search(label) or any(LABEL.match(v) for _, v in lines)
    if not relevant:
        return Announcement([], [], None)
    years = festival_years(post, title, body)
    if len(years) == 1 and year not in years and not tracked:
        return Announcement([], [], None)
    revision = article_revision(post, year)
    record = {"year": year, "revision": revision,
              "sourceFingerprint": hashlib.sha256(str(post.get("link", "")).encode()).hexdigest()}
    details = {"articleRevision": revision, "revisionVersion": 2, "postId": post.get("id"),
               "title": title, "postContentSha256": hashlib.sha256(post["content"]["rendered"].encode()).hexdigest(),
               "legacyKey": legacy_news_key(post, year)}
    if years != {year}:
        hint = ReviewHint("NEWS_YEAR_REVIEW", "MANUAL_REVIEW",
            "Festivaljahr der Meldung fehlt oder ist widersprüchlich; keine automatische Übernahme.",
            post.get("link"), details={**details, "years": sorted(years)})
        record["usage"] = "REVIEW"
        return Announcement([], [hint], record)

    source = SourceRef(f"src_rhz_{year}_news_{post.get('id', 0)}",
                       "ROCKHARZ Festival - Bandankündigung", post.get("link"), fetched_at)
    names, hints = [], []
    unresolved = False
    structured_context = False
    explicit = 0
    leftovers = []
    for kind, line in lines:
        rename = re.fullmatch(r"(.{2,85}?) (?:heißt|heisst|heißen) (?:jetzt|ab sofort) (.{2,85}?)\.?$", line, re.I)
        if rename:
            hints.append(ReviewHint("BAND_NAME_CHANGE", "MANUAL_REVIEW",
                "Offiziell gemeldete Namensänderung. Bestehende Band-ID redaktionell zuordnen.",
                post.get("link"), raw_name=rename[2].rstrip("."),
                details={**details, "oldName": rename[1], "newName": rename[2].rstrip(".")}))
            continue
        match = LABEL.fullmatch(line)
        headliner = re.fullmatch(r"(.{2,85}?) (?:ist|sind) (?:als )?Headliner (?:beim|für das|auf dem) ROCKHARZ\s+20\d{2}[!.]?", line, re.I)
        if match or headliner:
            explicit += 1
            structured_context = True
            value = match[1] if match else headliner[1]
            if value:
                parsed, unclear = split_names(value, resolver)
                names.extend(parsed)
                unresolved |= unclear
            continue
        # A list directly introduced by an explicit confirmation is clear; arbitrary prose is not.
        if structured_context and kind == "li":
            parsed, unclear = split_names(line, resolver)
            names.extend(parsed)
            unresolved |= unclear
        else:
            structured_context = False
            leftovers.append(line)
    # Detect missed artists even after an explicit match. No residual prose is silently discarded.
    # A headliner article's boilerplate about a forthcoming wave does not assert additional names.
    if explicit and leftovers:
        harmless_headliner = (re.search(r"headliner", title, re.I) and all(
            re.search(r"eigentlich wollten|komplette bandwelle|bandannounce|https?://|youtube", v, re.I)
            for v in leftovers))
        unresolved |= not harmless_headliner
    # A non-explicit wave remains one editorial task, including its whole text and title.
    if not explicit or unresolved or hints:
        hints.append(ReviewHint("BAND_NEWS_REVIEW", "MANUAL_REVIEW",
            "Gesamte Bandankündigung einschließlich nicht eindeutig erfasster Künstler redaktionell abgleichen.",
            post.get("link"), details=details))
    if explicit and headline_needs_review(title, names, resolver) and not any(
            h.code == "BAND_NEWS_REVIEW" for h in hints):
        hints.append(ReviewHint("BAND_NEWS_REVIEW", "MANUAL_REVIEW",
            "Überschrift enthält zusätzliche oder nicht vollständig durch den Beitragstext belegte Künstler; gesamten Beitrag prüfen.",
            post.get("link"), details=details))
    unique = list(dict.fromkeys(names))
    record["usage"] = "FACTS" if unique or any(h.code == "BAND_NAME_CHANGE" for h in hints) else "REVIEW"
    return Announcement([ParsedBandMention(n, source) for n in unique], hints, record)

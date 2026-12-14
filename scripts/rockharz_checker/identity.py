"""Deterministic, collision-free Band & Event ID management matching StableIdGenerator & CentralIdRegistry."""

from __future__ import annotations

import difflib
import re
import unicodedata
from dataclasses import dataclass, field
from typing import Any, Dict, Iterable, List, Optional, Set, Tuple

# Matches FestivalDataPackageGenerator.OVERRIDDEN_BAND_IDS (historical archive identity protection)
OVERRIDDEN_BAND_IDS: Dict[str, str] = {
    "týr": "band_tyr",
    "tyr": "band_tyr",
}

# Explicitly verified official website spelling variants documented on rockharz-festival.com
# (e.g. /bands vs. official Tagesaufteilung post #85254, verified 2026-12-10).
# Keyed by compact alphanumeric lookup form.
VERIFIED_OFFICIAL_ALIASES: Dict[str, str] = {
    "igelsvsshark": "band_igel_vs_shark",
}

# Known spelling-variant punctuation/character replacements for deterministic matching (NOT for new ID slugs)
_CHAR_FOLD_MAP = str.maketrans({
    "ä": "a",
    "ö": "o",
    "ü": "u",
    "ß": "ss",
    "å": "a",
    "ø": "o",
    "æ": "ae",
    "œ": "oe",
    "ð": "d",
    "þ": "th",
    "ł": "l",
    "ý": "y",
    "ÿ": "y",
    "‚": "'",
    "‘": "'",
    "’": "'",
    "`": "'",
    "´": "'",
    "„": '"',
    "“": '"',
    "”": '"',
    "–": "-",
    "—": "-",
    "×": "x",
})


def generate_band_id(name: str, disambiguation: Optional[str] = None) -> str:
    """Exact Python port of StableIdGenerator.generateBandId + OVERRIDDEN_BAND_IDS."""
    clean = name.strip()
    override = OVERRIDDEN_BAND_IDS.get(clean.lower())
    if override and not disambiguation:
        return override

    slug = clean.lower()
    slug = (
        slug.replace("ä", "ae")
        .replace("ö", "oe")
        .replace("ü", "ue")
        .replace("ß", "ss")
    )
    slug = re.sub(r"[^a-z0-9]", "_", slug)
    slug = re.sub(r"_+", "_", slug).strip("_")

    if not slug:
        raise ValueError(f"Bandname '{name}' ergibt keinen gültigen Slug.")

    if disambiguation and disambiguation.strip():
        dis_slug = re.sub(r"[^a-z0-9]", "_", disambiguation.strip().lower()).strip("_")
        return f"band_{slug}_{dis_slug}"
    return f"band_{slug}"


def generate_event_id(
    festival_id: str,
    band_id: str,
    event_type: str,
    slot_index: int = 1,
) -> str:
    """Exact Python port of StableIdGenerator.generateEventId."""
    if slot_index < 1:
        raise ValueError(f"slot_index muss >= 1 sein, erhalten: {slot_index}")
    type_slug = "sig" if event_type == "SIGNING" else "live"
    fest_slug = re.sub(r"[^a-z0-9]", "_", festival_id.strip().lower())
    return f"evt_{fest_slug}_{band_id}_{type_slug}_{slot_index}"


def normalize_band_display_name(raw_name: str) -> str:
    """Normalizes whitespace while keeping display text readable."""
    text = unicodedata.normalize("NFC", raw_name or "")
    text = text.replace("\u00a0", " ")
    text = re.sub(r"\s+", " ", text).strip()
    return text


def normalize_lookup_key(raw_name: str) -> str:
    """Case-, diacritic-, punctuation- and German-umlaut-tolerant lookup key."""
    s = normalize_band_display_name(raw_name).lower()
    s = s.translate(_CHAR_FOLD_MAP)
    s = unicodedata.normalize("NFKD", s)
    s = "".join(ch for ch in s if unicodedata.category(ch) != "Mn")
    s = re.sub(r"[^a-z0-9]+", " ", s).strip()
    return s


def normalize_compact_key(raw_name: str) -> str:
    """Alphanumeric-only folded key ('STORMSEEKER' == 'Storm Seeker', 'P.O.D.' == 'POD')."""
    return normalize_lookup_key(raw_name).replace(" ", "")


def _fold_german_digraphs(compact: str) -> str:
    return (
        compact.replace("ae", "a")
        .replace("oe", "o")
        .replace("ue", "u")
    )


@dataclass(frozen=True)
class BandMatchResult:
    band_id: str
    canonical_name: str
    match_kind: str  # "EXACT", "ALIAS", "VERIFIED_ALIAS", "NORMALIZED_VARIANT", "OVERRIDE"
    confidence: float
    note: Optional[str] = None


@dataclass(frozen=True)
class FuzzySuggestion:
    band_id: str
    canonical_name: str
    similarity: float


@dataclass(frozen=True)
class BandResolutionResult:
    """
    Outcome of resolving an official band name against the known catalog.

    Safety invariants:
    - `match` is ONLY populated for deterministic, unambiguous matches.
    - `ambiguous_band_ids` is populated when an exact/alias/normalized key hits >= 2 bands
      (never guesses!).
    - `fuzzy_suggestions` is populated by SequenceMatcher ONLY as manual review proposals
      and NEVER auto-applies identity merges, cancellations, or schedule changes.
    """

    match: Optional[BandMatchResult] = None
    ambiguous_band_ids: Tuple[str, ...] = ()
    ambiguous_reason: Optional[str] = None
    fuzzy_suggestions: Tuple[FuzzySuggestion, ...] = ()

    @property
    def requires_manual_review(self) -> bool:
        return self.match is None and (len(self.ambiguous_band_ids) > 0 or len(self.fuzzy_suggestions) > 0)


class BandIdentityResolver:
    """Resolves official band names to existing stable bandIds without unsafe fuzzy auto-matching."""

    def __init__(
        self,
        bands: List[Dict[str, Any]],
        registry_bands: List[Dict[str, Any]],
        manual_aliases: Optional[Dict[str, str]] = None,
        confirmed_distinct_names: Optional[Iterable[str]] = None,
    ) -> None:
        self._bands_by_id: Dict[str, Dict[str, Any]] = {b["bandId"]: b for b in bands}
        self._reg_by_id: Dict[str, Dict[str, Any]] = {b["bandId"]: b for b in registry_bands}
        self._manual_aliases: Dict[str, Set[str]] = {}
        if manual_aliases:
            for alias_name, target_band_id in manual_aliases.items():
                ck = normalize_compact_key(alias_name)
                if ck:
                    self._manual_aliases.setdefault(ck, set()).add(target_band_id)
        self._confirmed_distinct: Set[str] = {
            normalize_compact_key(n) for n in (confirmed_distinct_names or []) if normalize_compact_key(n)
        }

        self._exact_index: Dict[str, Set[str]] = {}
        self._normalized_index: Dict[str, Set[str]] = {}
        self._compact_index: Dict[str, Set[str]] = {}
        self._digraph_index: Dict[str, Set[str]] = {}
        self._canonical_names: Dict[str, str] = {}

        self._build_indices()

    def _register_name_mapping(self, band_id: str, name: str) -> None:
        clean = normalize_band_display_name(name)
        if not clean:
            return
        lower = clean.lower()
        self._exact_index.setdefault(lower, set()).add(band_id)

        nk = normalize_lookup_key(clean)
        if nk:
            self._normalized_index.setdefault(nk, set()).add(band_id)

        ck = normalize_compact_key(clean)
        if ck:
            self._compact_index.setdefault(ck, set()).add(band_id)
            dk = _fold_german_digraphs(ck)
            self._digraph_index.setdefault(dk, set()).add(band_id)

    def _build_indices(self) -> None:
        all_ids = list(dict.fromkeys(list(self._reg_by_id.keys()) + list(self._bands_by_id.keys())))
        for band_id in all_ids:
            b = self._bands_by_id.get(band_id)
            r = self._reg_by_id.get(band_id)
            canonical = (
                (b.get("name") if b else None)
                or (r.get("canonicalName") if r else None)
                or band_id
            )
            self._canonical_names[band_id] = canonical
            self._register_name_mapping(band_id, canonical)

            if b:
                for alt in b.get("alternativeNames") or []:
                    self._register_name_mapping(band_id, alt)
            if r:
                if r.get("canonicalName"):
                    self._register_name_mapping(band_id, r["canonicalName"])
                for alias in r.get("knownAliases") or []:
                    self._register_name_mapping(band_id, alias)

    def register_new_band(self, band_id: str, canonical_name: str) -> None:
        """Registers a newly created band in the in-memory resolver indices."""
        clean = normalize_band_display_name(canonical_name)
        self._canonical_names[band_id] = clean
        self._register_name_mapping(band_id, clean)

    def all_band_ids(self) -> Set[str]:
        return set(self._canonical_names.keys())

    def canonical_name(self, band_id: str) -> str:
        return self._canonical_names.get(band_id, band_id)

    def resolve(self, raw_name: str) -> Optional[BandMatchResult]:
        """Returns ONLY deterministic, unambiguous matches (never fuzzy guesses)."""
        return self.resolve_detailed(raw_name).match

    def resolve_detailed(self, raw_name: str) -> BandResolutionResult:
        clean = normalize_band_display_name(raw_name)
        if not clean:
            return BandResolutionResult()

        ck = normalize_compact_key(clean)

        # Explicit aliases must never override an exact name belonging to another artist.
        exact_ids = self._exact_index.get(clean.lower(), set())
        manual_ids = self._manual_aliases.get(ck, set())
        verified_id = VERIFIED_OFFICIAL_ALIASES.get(ck)
        alias_ids = manual_ids | ({verified_id} if verified_id in self._canonical_names else set())
        conflicting = exact_ids | alias_ids
        if len(conflicting) > 1 or any(bid not in self._canonical_names for bid in alias_ids):
            return BandResolutionResult(
                ambiguous_band_ids=tuple(sorted(conflicting)),
                ambiguous_reason=f"Konflikt zwischen exaktem Namen und Alias für '{clean}'.",
            )
        if alias_ids:
            bid = next(iter(alias_ids))
            return BandResolutionResult(match=BandMatchResult(
                band_id=bid, canonical_name=self._canonical_names[bid],
                match_kind="OVERRIDE" if manual_ids else "VERIFIED_ALIAS", confidence=1.0,
                note=f"Belegtes Alias-Mapping: '{clean}' -> '{bid}'",
            ))

        # 1. Exact case-insensitive match on canonical name or registered alias
        lower = clean.lower()
        exact_matches = sorted(self._exact_index.get(lower, set()))
        if len(exact_matches) == 1:
            bid = exact_matches[0]
            kind = "EXACT" if self._canonical_names[bid].lower() == lower else "ALIAS"
            return BandResolutionResult(
                match=BandMatchResult(
                    band_id=bid,
                    canonical_name=self._canonical_names[bid],
                    match_kind=kind,
                    confidence=1.0,
                )
            )
        if len(exact_matches) > 1:
            return BandResolutionResult(
                ambiguous_band_ids=tuple(exact_matches),
                ambiguous_reason=f"Mehrdeutiger Bandname/Alias '{clean}' passt auf mehrere Bands: {exact_matches}",
            )

        # A short folded name provides insufficient evidence for merging identities (Ørn/Orn).
        # Explicit registered aliases and canonical exact names were already handled above.
        if len(ck) < 5 and ck in self._compact_index and clean.lower() not in OVERRIDDEN_BAND_IDS:
            return BandResolutionResult(
                ambiguous_band_ids=tuple(sorted(self._compact_index[ck])),
                ambiguous_reason=f"Kurze normalisierte Schreibweise '{clean}' benötigt einen Identitätsbeleg.",
            )

        # 2. Normalized key match (diacritics / punctuation / quotes)
        nk = normalize_lookup_key(clean)
        nk_matches = sorted(self._normalized_index.get(nk, set()))
        if len(nk_matches) == 1:
            bid = nk_matches[0]
            return BandResolutionResult(
                match=BandMatchResult(
                    band_id=bid,
                    canonical_name=self._canonical_names[bid],
                    match_kind="NORMALIZED_VARIANT",
                    confidence=0.98,
                    note=f"Schreibvariante erkannt: '{clean}' -> '{self._canonical_names[bid]}' ({bid})",
                )
            )
        if len(nk_matches) > 1:
            return BandResolutionResult(
                ambiguous_band_ids=tuple(nk_matches),
                ambiguous_reason=f"Normalisierte Schreibweise von '{clean}' passt auf mehrere Bands: {nk_matches}",
            )

        # 3. Compact alphanumeric match ('STORMSEEKER' == 'Storm Seeker')
        ck_matches = sorted(self._compact_index.get(ck, set()))
        if len(ck_matches) == 1:
            bid = ck_matches[0]
            return BandResolutionResult(
                match=BandMatchResult(
                    band_id=bid,
                    canonical_name=self._canonical_names[bid],
                    match_kind="NORMALIZED_VARIANT",
                    confidence=0.96,
                    note=f"Schreib-/Leerzeichenvariante erkannt: '{clean}' -> '{self._canonical_names[bid]}' ({bid})",
                )
            )
        if len(ck_matches) > 1:
            return BandResolutionResult(
                ambiguous_band_ids=tuple(ck_matches),
                ambiguous_reason=f"Kompakte Schreibweise von '{clean}' passt auf mehrere Bands: {ck_matches}",
            )

        # 4. German digraph variant match ('Haematom' == 'Hämatom', 'Motoerizer' == 'Motörizer')
        dk = _fold_german_digraphs(ck)
        dk_matches = sorted(self._digraph_index.get(dk, set()))
        if len(dk_matches) == 1:
            bid = dk_matches[0]
            return BandResolutionResult(
                match=BandMatchResult(
                    band_id=bid,
                    canonical_name=self._canonical_names[bid],
                    match_kind="NORMALIZED_VARIANT",
                    confidence=0.95,
                    note=f"Umlautvariante erkannt: '{clean}' -> '{self._canonical_names[bid]}' ({bid})",
                )
            )
        if len(dk_matches) > 1:
            return BandResolutionResult(
                ambiguous_band_ids=tuple(dk_matches),
                ambiguous_reason=f"Umlautvariante von '{clean}' passt auf mehrere Bands: {dk_matches}",
            )

        # 5. Fuzzy similarity proposals ONLY (NEVER auto-resolved!)
        # Skipped if operator explicitly confirmed this name as a distinct new artist.
        if ck not in self._confirmed_distinct and len(ck) >= 2:
            suggestions: List[FuzzySuggestion] = []
            seen_bids: Set[str] = set()
            for existing_ck, bids in sorted(self._compact_index.items()):
                if len(existing_ck) < 2:
                    continue
                if abs(len(existing_ck) - len(ck)) > 3:
                    continue
                ratio = difflib.SequenceMatcher(None, ck, existing_ck).ratio()
                short = min(len(ck), len(existing_ck)) < 5
                # One edit or a swapped pair in a short name is a review, never a new artist.
                one_edit = (len(ck) == len(existing_ck) and sum(a != b for a, b in zip(ck, existing_ck)) <= 1)
                one_edit |= any(ck[:i] + ck[i + 1:] == existing_ck for i in range(len(ck)))
                one_edit |= any(existing_ck[:i] + existing_ck[i + 1:] == ck for i in range(len(existing_ck)))
                swapped = any(ck[:i] + ck[i + 1] + ck[i] + ck[i + 2:] == existing_ck for i in range(len(ck) - 1))
                if (short and (one_edit or swapped)) or (not short and ratio >= 0.85):
                    for bid in sorted(bids):
                        if bid not in seen_bids:
                            seen_bids.add(bid)
                            suggestions.append(
                                FuzzySuggestion(
                                    band_id=bid,
                                    canonical_name=self._canonical_names[bid],
                                    similarity=round(ratio, 3),
                                )
                            )
            if suggestions:
                suggestions.sort(key=lambda s: (-s.similarity, s.band_id))
                return BandResolutionResult(fuzzy_suggestions=tuple(suggestions[:3]))

        return BandResolutionResult()

    def allocate_new_band_id(self, raw_name: str, existing_ids: Iterable[str]) -> str:
        """Deterministically allocates a collision-free bandId for a genuinely new band."""
        existing = set(existing_ids) | self.all_band_ids()
        base_id = generate_band_id(raw_name)
        if base_id not in existing:
            return base_id
        idx = 2
        while f"{base_id}_{idx}" in existing:
            idx += 1
        return f"{base_id}_{idx}"


def allocate_new_event_id(
    festival_id: str,
    band_id: str,
    event_type: str,
    existing_event_ids: Iterable[str],
    preferred_slot_index: int = 1,
) -> Tuple[str, int]:
    """Deterministically allocates a collision-free eventId and its slotIndex."""
    existing = set(existing_event_ids)
    slot = max(1, preferred_slot_index)
    while True:
        cand = generate_event_id(festival_id, band_id, event_type, slot)
        if cand not in existing:
            return cand, slot
        slot += 1

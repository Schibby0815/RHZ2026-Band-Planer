"""Automated unit & integration tests for Phase 09C automatic band research, approval, and Spotify trust chain."""

from __future__ import annotations

import json
import os
import shutil
import subprocess
import sys
import tempfile
import unittest
from pathlib import Path
from typing import Any, Dict, List, Optional, Tuple
from unittest import mock

_TESTS_DIR = Path(__file__).resolve().parent
_SCRIPTS_DIR = _TESTS_DIR.parent
_REPO_ROOT = _SCRIPTS_DIR.parent
if str(_SCRIPTS_DIR) not in sys.path:
    sys.path.insert(0, str(_SCRIPTS_DIR))

from rockharz_checker.band_research import (
    CuratedProfileGuard,
    ProposalApprovalError,
    ResearchCache,
    ResearchError,
    ResearchFetchError,
    ResearchHttpResponse,
    UnsafeResearchUrlError,
    apply_approved_proposals,
    approve_proposal,
    compute_proposal_content_sha256,
    edit_proposal,
    load_proposal_store,
    reject_proposal,
    research_single_band,
    run_band_research_batch,
    save_proposal_store,
    validate_research_url,
    verify_proposal_approval,
)
from rockharz_checker.config import CheckerConfig
from fixture_builder import execute_fixture_check as execute_check
from rockharz_checker.signing import TrustedKeyEntry, verify_signed_package
from rockharz_checker.validator import validate_package_directory

from fixture_builder import build_bands_page_html, write_fixture_set


class FakeResearchFetcher:
    """Deterministic offline ResearchFetcher recording call counts for cache/idempotency tests."""

    def __init__(
        self,
        responses: Dict[str, Any],
        cache: Optional[ResearchCache] = None,
        fetched_at: str = "2027-05-07T10:00:00Z",
    ) -> None:
        self._responses = dict(responses)
        self._cache = cache
        self._fetched_at = fetched_at
        self.calls: List[str] = []

    def fetch_text(self, url: str, expect_json: bool = False) -> ResearchHttpResponse:
        validate_research_url(url)
        if self._cache is not None:
            cached = self._cache.get(url, now_iso=self._fetched_at)
            if cached is not None:
                return cached
        self.calls.append(url)
        if url not in self._responses:
            raise ResearchFetchError(f"Mock-Fehler 404 für {url}")
        payload = self._responses[url]
        if isinstance(payload, Exception):
            raise payload
        if isinstance(payload, (dict, list)):
            body = json.dumps(payload, ensure_ascii=False)
            ct = "application/json"
        else:
            body = str(payload)
            ct = "text/html"
        resp = ResearchHttpResponse(
            url=url,
            final_url=url,
            status_code=200,
            content_type=ct,
            body_text=body,
            fetched_at=self._fetched_at,
            from_cache=False,
        )
        if self._cache is not None:
            self._cache.put(resp)
        return resp

    def fetch_json(self, url: str) -> Tuple[ResearchHttpResponse, Any]:
        resp = self.fetch_text(url, expect_json=True)
        return resp, json.loads(resp.body_text)


def _mock_sabaton_responses() -> Dict[str, Any]:
    mbid = "39a31de6-763d-48b6-a45c-f7cfad58ffd8"
    sp_id = "3o2dn2O0FCVsWDFSh8qxgG"
    return {
        'https://musicbrainz.org/ws/2/artist/?query=artist%3A%22Sabaton%22&fmt=json&limit=8': {
            "artists": [
                {
                    "id": mbid,
                    "name": "Sabaton",
                    "type": "Group",
                    "country": "SE",
                    "score": 100,
                    "disambiguation": "Swedish power metal band",
                    "tags": [{"name": "power metal", "count": 12}, {"name": "heavy metal", "count": 5}],
                }
            ]
        },
        f"https://musicbrainz.org/ws/2/artist/{mbid}?inc=url-rels+tags+aliases&fmt=json": {
            "id": mbid,
            "name": "Sabaton",
            "type": "Group",
            "country": "SE",
            "life-span": {"begin": "1999"},
            "disambiguation": "Swedish power metal band",
            "tags": [{"name": "power metal", "count": 12}, {"name": "heavy metal", "count": 5}],
            "aliases": [{"name": "Sabaton"}],
            "relations": [
                {"type": "wikidata", "url": {"resource": "https://www.wikidata.org/wiki/Q740159"}},
                {"type": "official homepage", "url": {"resource": "https://www.sabaton.net/"}},
                {"type": "streaming", "url": {"resource": f"https://open.spotify.com/artist/{sp_id}"}},
            ],
        },
        "https://www.wikidata.org/wiki/Special:EntityData/Q740159.json": {
            "entities": {
                "Q740159": {
                    "labels": {"de": {"value": "Sabaton"}, "en": {"value": "Sabaton"}},
                    "aliases": {},
                    "claims": {
                        "P31": [{"mainsnak": {"datavalue": {"value": {"id": "Q5741069"}}}}],
                        "P495": [{"mainsnak": {"datavalue": {"value": {"id": "Q34"}}}}],
                        "P571": [{"mainsnak": {"datavalue": {"value": {"time": "+1999-00-00T00:00:00Z"}}}}],
                        "P136": [{"mainsnak": {"datavalue": {"value": {"id": "Q57143"}}}}],
                        "P856": [{"mainsnak": {"datavalue": {"value": "https://www.sabaton.net/"}}}],
                        "P1902": [{"mainsnak": {"datavalue": {"value": sp_id}}}],
                        "P434": [{"mainsnak": {"datavalue": {"value": mbid}}}],
                    },
                    "sitelinks": {"dewiki": {"title": "Sabaton"}},
                }
            }
        },
        "https://www.sabaton.net/": "<html><title>Sabaton Official</title></html>",
        f"https://open.spotify.com/oembed?url=https%3A%2F%2Fopen.spotify.com%2Fartist%2F{sp_id}": {
            "title": "Sabaton",
            "type": "rich",
        },
    }


class BandResearchPhase09CTests(unittest.TestCase):
    def setUp(self) -> None:
        self.tmp = Path(tempfile.mkdtemp(prefix="rhz_phase09c_test_"))
        self.baseline_dir = _REPO_ROOT / "app" / "src" / "main" / "assets"
        self.schema_dir = _REPO_ROOT / "app" / "src" / "main" / "resources" / "schema"
        self.curated_dir = _REPO_ROOT / "docs" / "band_research"

    def tearDown(self) -> None:
        shutil.rmtree(self.tmp, ignore_errors=True)

    # 1. Eindeutige neue Band -> vollständiger Vorschlag, Freigabe, Anwendung & spotifyVerification
    def test_01_unique_new_band_research_approve_apply_with_spotify_verification(self) -> None:
        fetcher = FakeResearchFetcher(_mock_sabaton_responses())
        research_dir = self.tmp / "research"
        batch = run_band_research_batch(
            output_dir=research_dir,
            baseline_dir=self.baseline_dir,
            curated_research_dir=self.curated_dir,
            explicit_bands=[("Sabaton", None)],
            fetcher=fetcher,
            now_iso="2027-05-07T10:00:00Z",
        )
        self.assertEqual(batch.researched_band_ids, ["band_sabaton"])
        self.assertTrue(batch.report_path.is_file())

        store = load_proposal_store(batch.store_path)
        prop = store["proposals"]["band_sabaton"]
        self.assertEqual(prop["status"], "PENDING_REVIEW")
        self.assertEqual(prop["identityStatus"], "UNIQUE")
        self.assertEqual(prop["spotifyStatus"], "VERIFIED_CANDIDATE")
        prof = prop["proposedProfile"]
        self.assertEqual(prof["country"], "Schweden")
        self.assertEqual(prof["countryCode"], "SE")
        self.assertEqual(prof["foundedYear"], 1999)
        self.assertEqual(prof["genre"], "Power Metal")
        self.assertEqual(prof["spotifyId"], "3o2dn2O0FCVsWDFSh8qxgG")
        self.assertEqual(prof["spotifyUrl"], "https://open.spotify.com/artist/3o2dn2O0FCVsWDFSh8qxgG")
        self.assertIsNone(prof["trivia"])  # Trivia wird niemals erfunden!
        self.assertIn("Power-Metal-Band aus Schweden (gegründet 1999).", prof["description"])

        # Freigabe & Anwendung auf Kopie der Baseline
        approve_proposal(
            store,
            band_id="band_sabaton",
            reviewer="Tester",
            note="Geprüft",
            now_iso="2027-05-07T11:00:00Z",
        )
        save_proposal_store(batch.store_path, store, now_iso="2027-05-07T11:00:00Z")

        out_pkg = self.tmp / "out_pkg"
        apply_res = apply_approved_proposals(
            store_path=batch.store_path,
            source_package_dir=self.baseline_dir,
            output_package_dir=out_pkg,
            schema_dir=self.schema_dir,
            baseline_dir=self.baseline_dir,
            curated_research_dir=self.curated_dir,
            add_missing_bands=True,
            now_iso="2027-05-07T11:05:00Z",
        )
        self.assertEqual(apply_res.applied_band_ids, ["band_sabaton"])
        self.assertTrue(apply_res.validation_report.is_valid)

        bands = {b["bandId"]: b for b in json.loads((out_pkg / "bands.json").read_text(encoding="utf-8"))}
        sab = bands["band_sabaton"]
        self.assertEqual(sab["spotifyId"], "3o2dn2O0FCVsWDFSh8qxgG")
        self.assertEqual(sab["spotifyVerification"]["status"], "VERIFIED")
        self.assertEqual(sab["spotifyVerification"]["verifiedBandId"], "band_sabaton")
        self.assertEqual(sab["spotifyVerification"]["verifiedSpotifyId"], "3o2dn2O0FCVsWDFSh8qxgG")
        self.assertEqual(sab["spotifyVerification"]["approvalSha256"], prop["review"]["approvedContentSha256"])

        reg = {b["bandId"]: b for b in json.loads((out_pkg / "id_registry.json").read_text(encoding="utf-8"))["bands"]}
        self.assertEqual(reg["band_sabaton"]["spotifyId"], "3o2dn2O0FCVsWDFSh8qxgG")

    # 2. Namensgleiche / mehrdeutige Band -> MANUAL_REVIEW, kein Spotify-Link
    def test_02_homonym_and_ambiguous_artist_marked_for_manual_review_without_spotify(self) -> None:
        fetcher = FakeResearchFetcher({
            'https://musicbrainz.org/ws/2/artist/?query=artist%3A%22Eclipse%22&fmt=json&limit=8': {
                "artists": [
                    {
                        "id": "11111111-1111-1111-1111-111111111111",
                        "name": "Eclipse",
                        "type": "Group",
                        "country": "SE",
                        "score": 100,
                        "disambiguation": "Swedish melodic hard rock band",
                        "tags": [{"name": "hard rock", "count": 5}],
                    },
                    {
                        "id": "22222222-2222-2222-2222-222222222222",
                        "name": "Eclipse",
                        "type": "Group",
                        "country": "US",
                        "score": 98,
                        "disambiguation": "American metal band",
                        "tags": [{"name": "heavy metal", "count": 4}],
                    },
                ]
            }
        })
        prop = research_single_band("Eclipse", None, fetcher, now_iso="2027-05-07T10:00:00Z")
        self.assertEqual(prop["identityStatus"], "AMBIGUOUS")
        self.assertEqual(prop["status"], "MANUAL_REVIEW_REQUIRED")
        self.assertIsNone(prop["proposedProfile"]["spotifyId"])
        self.assertEqual(prop["spotifyStatus"], "MANUAL_REVIEW")
        self.assertTrue(any(c["code"] == "HOMONYM_OR_AMBIGUOUS_ARTIST" for c in prop["conflicts"]))
        self.assertGreaterEqual(len(prop["candidateMatches"]), 2)

    # 3. Fehlende Angaben, widersprüchliche Gründungsjahre & Solokünstler-Geburtsjahr-Schutz
    def test_03_missing_data_year_conflict_and_solo_artist_birth_year_protection(self) -> None:
        # 3a. Solokünstler (Person + Wikidata Q5 mit Geburtsjahr P569) -> Geburtsjahr darf NIEMALS foundedYear werden!
        solo_mbid = "aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa"
        solo_fetcher = FakeResearchFetcher({
            'https://musicbrainz.org/ws/2/artist/?query=artist%3A%22Solo%20Rocker%22&fmt=json&limit=8': {
                "artists": [
                    {
                        "id": solo_mbid,
                        "name": "Solo Rocker",
                        "type": "Person",
                        "country": "NO",
                        "score": 100,
                        "tags": [{"name": "heavy metal", "count": 3}],
                    }
                ]
            },
            f"https://musicbrainz.org/ws/2/artist/{solo_mbid}?inc=url-rels+tags+aliases&fmt=json": {
                "id": solo_mbid,
                "name": "Solo Rocker",
                "type": "Person",
                "country": "NO",
                "life-span": {"begin": "1978-04-12"},
                "tags": [{"name": "heavy metal", "count": 3}],
                "relations": [
                    {"type": "wikidata", "url": {"resource": "https://www.wikidata.org/wiki/Q999001"}},
                ],
            },
            "https://www.wikidata.org/wiki/Special:EntityData/Q999001.json": {
                "entities": {
                    "Q999001": {
                        "labels": {"de": {"value": "Solo Rocker"}},
                        "claims": {
                            "P31": [{"mainsnak": {"datavalue": {"value": {"id": "Q5"}}}}],
                            "P569": [{"mainsnak": {"datavalue": {"value": {"time": "+1978-04-12T00:00:00Z"}}}}],
                            "P27": [{"mainsnak": {"datavalue": {"value": {"id": "Q20"}}}}],
                        },
                    }
                }
            },
        })
        solo_prop = research_single_band("Solo Rocker", None, solo_fetcher, now_iso="2027-05-07T10:00:00Z")
        self.assertTrue(solo_prop["isSoloArtist"])
        self.assertIsNone(solo_prop["proposedProfile"]["foundedYear"])
        self.assertTrue(any(c["code"] == "SOLO_ARTIST_NO_BIRTH_YEAR" for c in solo_prop["conflicts"]))
        self.assertEqual(solo_prop["status"], "MANUAL_REVIEW_REQUIRED")

        # 3b. Widersprüchliche Gründungsjahre (Vorgänger vs. Bandgründung: MB=2019 vs Wikidata=2021) -> YEAR_CONFLICT!
        conf_mbid = "bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbb"
        conf_fetcher = FakeResearchFetcher({
            'https://musicbrainz.org/ws/2/artist/?query=artist%3A%22Conflict%20Metal%22&fmt=json&limit=8': {
                "artists": [
                    {
                        "id": conf_mbid,
                        "name": "Conflict Metal",
                        "type": "Group",
                        "country": "DE",
                        "score": 100,
                        "tags": [{"name": "folk metal", "count": 4}],
                    }
                ]
            },
            f"https://musicbrainz.org/ws/2/artist/{conf_mbid}?inc=url-rels+tags+aliases&fmt=json": {
                "id": conf_mbid,
                "name": "Conflict Metal",
                "type": "Group",
                "country": "DE",
                "life-span": {"begin": "2019"},
                "tags": [{"name": "folk metal", "count": 4}],
                "relations": [
                    {"type": "wikidata", "url": {"resource": "https://www.wikidata.org/wiki/Q999002"}},
                ],
            },
            "https://www.wikidata.org/wiki/Special:EntityData/Q999002.json": {
                "entities": {
                    "Q999002": {
                        "labels": {"de": {"value": "Conflict Metal"}},
                        "claims": {
                            "P31": [{"mainsnak": {"datavalue": {"value": {"id": "Q5741069"}}}}],
                            "P495": [{"mainsnak": {"datavalue": {"value": {"id": "Q183"}}}}],
                            "P571": [{"mainsnak": {"datavalue": {"value": {"time": "+2021-00-00T00:00:00Z"}}}}],
                        },
                    }
                }
            },
        })
        conf_prop = research_single_band("Conflict Metal", None, conf_fetcher, now_iso="2027-05-07T10:00:00Z")
        self.assertIsNone(conf_prop["proposedProfile"]["foundedYear"])
        self.assertTrue(any(c["code"] == "YEAR_CONFLICT" for c in conf_prop["conflicts"]))
        self.assertEqual(conf_prop["status"], "MANUAL_REVIEW_REQUIRED")

    # 4. Netzwerkfehler & unsichere URLs beschädigen weder Datenchecker noch Bestandsdaten
    def test_04_network_failure_and_unsafe_url_rejection_never_corrupt_checker(self) -> None:
        # Unsichere URLs strikt abgelehnt
        for bad_url in (
            "http://musicbrainz.org/ws/2/artist",
            "https://localhost/api",
            "https://127.0.0.1/api",
            "https://192.168.1.10/api",
            "https://user:pass@example.com/",
        ):
            with self.assertRaises(UnsafeResearchUrlError):
                validate_research_url(bad_url)

        # Datenchecker mit --research-new-bands bleibt trotz komplett kaputtem Research-Netzwerk stabil & valide!
        fix_dir = self.tmp / "fixtures"
        out_dir = self.tmp / "checker_out"
        f2027 = json.loads((self.baseline_dir / "json" / "festival_2027.json").read_text(encoding="utf-8"))
        bmap = {b["bandId"]: b["name"] for b in json.loads((self.baseline_dir / "bands.json").read_text(encoding="utf-8"))}
        names_2027 = [bmap[bid] for bid in f2027["bandIds"]] + ["Sabaton"]
        write_fixture_set(
            target_dir=fix_dir,
            bands_html=build_bands_page_html(names_2027, year=2027),
            posts=[],
        )

        class AlwaysFailingResearchFetcher:
            def fetch_text(self, url: str, expect_json: bool = False) -> ResearchHttpResponse:
                raise ResearchFetchError("Simulierter Totalausfall im Recherche-Netzwerk")

            def fetch_json(self, url: str) -> Tuple[ResearchHttpResponse, Any]:
                raise ResearchFetchError("Simulierter Totalausfall im Recherche-Netzwerk")

        res = execute_check(
            baseline_dir=self.baseline_dir,
            schema_dir=self.schema_dir,
            output_dir=out_dir,
            fixture_dir=fix_dir,
            explicit_year=2027,
            config=CheckerConfig(polite_delay_seconds=0.0, respect_robots_txt=False),
            now_iso="2027-05-07T10:00:00Z",
            research_new_bands=True,
            curated_research_dir=self.curated_dir,
            research_fetcher=AlwaysFailingResearchFetcher(),
        )
        self.assertEqual(res.exit_code, 0)
        self.assertEqual(res.status.last_result, "CHANGES_DETECTED_CANDIDATE_VALID")
        self.assertIsNotNone(res.candidate_dir)
        self.assertIsNotNone(res.research_store_path)
        store = load_proposal_store(res.research_store_path)  # type: ignore[arg-type]
        self.assertIn("band_sabaton", store["proposals"])
        self.assertEqual(store["proposals"]["band_sabaton"]["identityStatus"], "NETWORK_ERROR")
        self.assertGreaterEqual(len(store["proposals"]["band_sabaton"]["researchWarnings"]), 1)

    # 5. Bestandsschutz für bereits kuratierte Phase-09B-Profile & stabile Band-IDs
    def test_05_curated_phase09b_profiles_and_stable_ids_strictly_protected(self) -> None:
        baseline_bands = json.loads((self.baseline_dir / "bands.json").read_text(encoding="utf-8"))
        guard = CuratedProfileGuard(baseline_bands=baseline_bands, curated_research_dir=self.curated_dir)
        self.assertTrue(guard.is_protected("band_coppelius"))
        self.assertTrue(guard.is_protected("band_rauhbein"))
        self.assertTrue(guard.has_conflict_resolution("band_rauhbein"))
        self.assertFalse(guard.is_protected("band_sabaton"))

        # Automatische Recherche überspringt kuratierte Bestandsbands vollständig (0 HTTP-Abrufe!)
        fetcher = FakeResearchFetcher({})
        research_dir = self.tmp / "protected_research"
        batch = run_band_research_batch(
            output_dir=research_dir,
            baseline_dir=self.baseline_dir,
            curated_research_dir=self.curated_dir,
            explicit_bands=[("Coppelius", "band_coppelius"), ("Rauhbein", "band_rauhbein")],
            fetcher=fetcher,
        )
        self.assertEqual(batch.researched_band_ids, [])
        self.assertEqual(sorted(batch.skipped_protected_band_ids), ["band_coppelius", "band_rauhbein"])
        self.assertEqual(fetcher.calls, [])

    # 6. Wiederholte Läufe ohne doppelte Einträge, unnötige Diffs oder redundante Netzwerkabrufe
    def test_06_idempotent_repeated_runs_and_http_cache_prevent_redundant_fetches(self) -> None:
        research_dir = self.tmp / "idempotent"
        cache = ResearchCache(cache_path=research_dir / "research_cache.json")
        fetcher = FakeResearchFetcher(_mock_sabaton_responses(), cache=cache)

        b1 = run_band_research_batch(
            output_dir=research_dir,
            baseline_dir=self.baseline_dir,
            curated_research_dir=self.curated_dir,
            explicit_bands=[("Sabaton", None)],
            fetcher=fetcher,
            now_iso="2027-05-07T10:00:00Z",
        )
        cache.save()
        first_calls = len(fetcher.calls)
        self.assertGreaterEqual(first_calls, 4)
        store_bytes_1 = b1.store_path.read_bytes()

        # Zweiter Lauf ohne refresh -> 0 neue Netzwerkabrufe, identische Vorschlagsdatei!
        b2 = run_band_research_batch(
            output_dir=research_dir,
            baseline_dir=self.baseline_dir,
            curated_research_dir=self.curated_dir,
            explicit_bands=[("Sabaton", None)],
            fetcher=fetcher,
            now_iso="2027-05-07T10:00:00Z",
        )
        self.assertEqual(b2.researched_band_ids, [])
        self.assertEqual(b2.skipped_existing_band_ids, ["band_sabaton"])
        self.assertEqual(len(fetcher.calls), first_calls)
        self.assertEqual(b2.store_path.read_bytes(), store_bytes_1)

        # Dritter Lauf MIT --refresh-pending -> bedient sich vollständig aus dem Cache (0 neue Netzwerkabrufe!)
        cache2 = ResearchCache(cache_path=research_dir / "research_cache.json")
        fetcher2 = FakeResearchFetcher(_mock_sabaton_responses(), cache=cache2)
        b3 = run_band_research_batch(
            output_dir=research_dir,
            baseline_dir=self.baseline_dir,
            curated_research_dir=self.curated_dir,
            explicit_bands=[("Sabaton", None)],
            fetcher=fetcher2,
            refresh_pending=True,
            now_iso="2027-05-07T10:05:00Z",
        )
        self.assertEqual(b3.researched_band_ids, ["band_sabaton"])
        self.assertEqual(fetcher2.calls, [])
        self.assertGreaterEqual(cache2.hits, 4)

    # 7. Freigabe, Ablehnung & Invalidierung nach nachträglicher Änderung (edit + Disk-Manipulation)
    def test_07_approval_rejection_and_post_approval_edit_invalidates_approval(self) -> None:
        research_dir = self.tmp / "approval_flow"
        fetcher = FakeResearchFetcher(_mock_sabaton_responses())
        batch = run_band_research_batch(
            output_dir=research_dir,
            baseline_dir=self.baseline_dir,
            curated_research_dir=self.curated_dir,
            explicit_bands=[("Sabaton", None)],
            fetcher=fetcher,
            now_iso="2027-05-07T10:00:00Z",
        )
        store = load_proposal_store(batch.store_path)

        # Freigeben
        approve_proposal(store, "band_sabaton", reviewer="Redaktion", now_iso="2027-05-07T10:10:00Z")
        ok, err = verify_proposal_approval(store["proposals"]["band_sabaton"])
        self.assertTrue(ok, err)

        # Nachträgliche Bearbeitung über edit_proposal invalidiert vorherige Freigabe SOFORT!
        edit_proposal(
            store,
            band_id="band_sabaton",
            updates={"description": "Geänderte Beschreibung nach Freigabe."},
            editor="Redaktion",
            now_iso="2027-05-07T10:20:00Z",
        )
        self.assertEqual(store["proposals"]["band_sabaton"]["status"], "APPROVAL_INVALIDATED")
        ok2, err2 = verify_proposal_approval(store["proposals"]["band_sabaton"])
        self.assertFalse(ok2)
        self.assertIn("APPROVAL_INVALIDATED", err2 or "")

        save_proposal_store(batch.store_path, store, now_iso="2027-05-07T10:20:00Z")
        with self.assertRaises(ProposalApprovalError):
            apply_approved_proposals(
                store_path=batch.store_path,
                source_package_dir=self.baseline_dir,
                output_package_dir=self.tmp / "should_not_apply",
                schema_dir=self.schema_dir,
                baseline_dir=self.baseline_dir,
                curated_research_dir=self.curated_dir,
                target_band_ids={"band_sabaton"},
                add_missing_bands=True,
            )

        # Erneute Freigabe, gefolgt von heimlicher JSON-Manipulation auf Platte -> ebenfalls abgewiesen!
        approve_proposal(store, "band_sabaton", reviewer="Redaktion", now_iso="2027-05-07T10:25:00Z")
        store["proposals"]["band_sabaton"]["proposedProfile"]["spotifyId"] = "0000000000000000000000"
        ok3, err3 = verify_proposal_approval(store["proposals"]["band_sabaton"])
        self.assertFalse(ok3)
        self.assertIn("APPROVAL_INVALIDATED", err3 or "")

        # Ablehnung wird sauber persistiert und bei apply übersprungen
        reject_proposal(store, "band_sabaton", reviewer="Redaktion", reason="Duplikat verworfen", now_iso="2027-05-07T10:30:00Z")
        self.assertEqual(store["proposals"]["band_sabaton"]["status"], "REJECTED")

    # 8. Python-Validator lehnt gefälschte/widersprüchliche spotifyVerification strikt ab
    def test_08_validator_rejects_inconsistent_spotify_verification(self) -> None:
        pkg = self.tmp / "tampered_sp_ver"
        shutil.copytree(self.baseline_dir, pkg)
        bands = json.loads((pkg / "bands.json").read_text(encoding="utf-8"))
        bands[0]["spotifyVerification"] = {
            "status": "VERIFIED",
            "verifiedBandId": "band_anderer_name",
            "verifiedSpotifyId": bands[0]["spotifyId"],
            "verifiedAt": "2027-05-07T11:45:00Z",
            "approvalSha256": "a" * 64,
            "sourceUrl": bands[0]["spotifyUrl"],
        }
        (pkg / "bands.json").write_text(json.dumps(bands, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
        rep = validate_package_directory(pkg, self.schema_dir)
        self.assertFalse(rep.is_valid)
        self.assertTrue(any("verifiedBandId" in e for e in rep.errors))

    # 9. Signiertes Testpaket #8 (v8_new_band_spotify) verifiziert monoton über #7
    def test_09_signed_v8_archive_test_package_verifies_monotonically_after_v7(self) -> None:
        feed = _REPO_ROOT / "app" / "src" / "archiveTest" / "resources" / "online_test_feed"
        v7_dir = feed / "v7_band_profiles_rauhbein"
        v8_dir = feed / "v8_new_band_spotify"
        self.assertTrue(v8_dir.is_dir())
        res = verify_signed_package(
            package_dir=v8_dir,
            schema_dir=self.schema_dir,
            trusted_keys=[
                TrustedKeyEntry(
                    key_id="rhz-archivetest-ed25519-v7",
                    public_key_base64="xGH+DCcmWsSyLKCrB2wpG+u+3kovREgGuKBQL7V2VGM=",
                    channel="archive_test",
                    status="ACTIVE",
                )
            ],
            expected_channel="archive_test",
            min_package_sequence=8,
            previous_verified_dir=v7_dir,
        )
        self.assertTrue(res.is_valid, f"v8 Verifikation fehlgeschlagen: {res.errors}")
        self.assertEqual(res.index_data["packageSequence"], 8)  # type: ignore[index]

    # 10. Regression (Punkt 1): Zweimaliges Anwenden derselben Freigabe auf dieselbe Ausgabe erhält das Ergebnis
    def test_10_repeated_apply_preserves_previously_applied_band_and_registry(self) -> None:
        research_dir = self.tmp / "repeat_research"
        source_pkg = self.tmp / "source_pkg"
        out_pkg = self.tmp / "out_pkg"
        shutil.copytree(self.baseline_dir, source_pkg)

        fetcher = FakeResearchFetcher(_mock_sabaton_responses())
        batch = run_band_research_batch(
            output_dir=research_dir,
            baseline_dir=self.baseline_dir,
            curated_research_dir=self.curated_dir,
            explicit_bands=[("Sabaton", None)],
            fetcher=fetcher,
            now_iso="2027-05-07T10:00:00Z",
        )
        store = load_proposal_store(batch.store_path)
        approve_proposal(
            store,
            band_id="band_sabaton",
            reviewer="Tester",
            note="Erstfreigabe",
            now_iso="2027-05-07T11:00:00Z",
        )
        save_proposal_store(batch.store_path, store, now_iso="2027-05-07T11:00:00Z")

        # 1. Anwendung: Sabaton wird ergänzt und im Store auf APPLIED gesetzt
        res1 = apply_approved_proposals(
            store_path=batch.store_path,
            source_package_dir=source_pkg,
            output_package_dir=out_pkg,
            schema_dir=self.schema_dir,
            baseline_dir=self.baseline_dir,
            curated_research_dir=self.curated_dir,
            add_missing_bands=True,
            now_iso="2027-05-07T11:05:00Z",
        )
        self.assertEqual(res1.applied_band_ids, ["band_sabaton"])
        self.assertTrue(res1.validation_report.is_valid)
        bands_bytes_1 = (out_pkg / "bands.json").read_bytes()
        reg_bytes_1 = (out_pkg / "id_registry.json").read_bytes()

        # 2. Anwendung mit denselben Argumenten auf dieselbe Ausgabe -> Sabaton muss exakt erhalten bleiben!
        res2 = apply_approved_proposals(
            store_path=batch.store_path,
            source_package_dir=source_pkg,
            output_package_dir=out_pkg,
            schema_dir=self.schema_dir,
            baseline_dir=self.baseline_dir,
            curated_research_dir=self.curated_dir,
            add_missing_bands=True,
            now_iso="2027-05-07T11:10:00Z",
        )
        self.assertEqual(res2.applied_band_ids, [])
        self.assertIn("band_sabaton", res2.skipped_band_ids)
        self.assertTrue(res2.validation_report.is_valid)

        bands_2 = {b["bandId"]: b for b in json.loads((out_pkg / "bands.json").read_text(encoding="utf-8"))}
        self.assertIn("band_sabaton", bands_2, "Wiederholtes apply darf zuvor ergänzte Band nicht verlieren")
        self.assertEqual(bands_2["band_sabaton"]["spotifyId"], "3o2dn2O0FCVsWDFSh8qxgG")
        self.assertEqual(bands_2["band_sabaton"]["spotifyVerification"]["verifiedBandId"], "band_sabaton")
        self.assertEqual((out_pkg / "bands.json").read_bytes(), bands_bytes_1)
        self.assertEqual((out_pkg / "id_registry.json").read_bytes(), reg_bytes_1)

    # 11. Regression (Punkt 2): Manipulation von Store-Schlüssel + äußerer bandId wird vor jeder Ausgabeänderung abgelehnt
    def test_11_approval_rejects_rebound_store_key_and_outer_band_id(self) -> None:
        research_dir = self.tmp / "rebind_research"
        source_pkg = self.tmp / "rebind_source"
        out_pkg = self.tmp / "rebind_output"
        shutil.copytree(self.baseline_dir, source_pkg)

        fetcher = FakeResearchFetcher(_mock_sabaton_responses())
        batch = run_band_research_batch(
            output_dir=research_dir,
            baseline_dir=self.baseline_dir,
            curated_research_dir=self.curated_dir,
            explicit_bands=[("Sabaton", None)],
            fetcher=fetcher,
            now_iso="2027-05-07T10:00:00Z",
        )
        store = load_proposal_store(batch.store_path)
        approve_proposal(
            store,
            band_id="band_sabaton",
            reviewer="Tester",
            now_iso="2027-05-07T11:00:00Z",
        )

        # Konkreter Manipulationsfall: Store-Schlüssel UND äußere bandId gemeinsam auf andere Band umbiegen,
        # während proposedProfile und approvedContentSha256 unverändert bleiben!
        tampered_prop = store["proposals"].pop("band_sabaton")
        tampered_prop["bandId"] = "band_victim_other"
        store["proposals"]["band_victim_other"] = tampered_prop
        save_proposal_store(batch.store_path, store, now_iso="2027-05-07T11:01:00Z")

        ok, err = verify_proposal_approval(tampered_prop, expected_band_id="band_victim_other")
        self.assertFalse(ok)
        self.assertIn("IDENTITY_MISMATCH", err or "")

        with self.assertRaises(ProposalApprovalError) as ctx:
            apply_approved_proposals(
                store_path=batch.store_path,
                source_package_dir=source_pkg,
                output_package_dir=out_pkg,
                schema_dir=self.schema_dir,
                baseline_dir=self.baseline_dir,
                curated_research_dir=self.curated_dir,
                add_missing_bands=True,
                now_iso="2027-05-07T11:02:00Z",
            )
        self.assertIn("IDENTITY_MISMATCH", str(ctx.exception))
        self.assertFalse(out_pkg.exists(), "Bei Identitätsabweichung darf kein Ausgabepaket erzeugt werden")

        # Auch isolierte Abweichung des Store-Schlüssels oder von bandName wird abgewiesen
        store2 = load_proposal_store(batch.store_path)
        p2 = store2["proposals"].pop("band_victim_other")
        p2["bandId"] = "band_sabaton"
        store2["proposals"]["band_wrong_key_only"] = p2
        ok2, err2 = verify_proposal_approval(p2, expected_band_id="band_wrong_key_only")
        self.assertFalse(ok2)
        self.assertIn("IDENTITY_MISMATCH", err2 or "")

    # 12. Regression (Punkt 3): Ausgabepfad-Schutz gegen Überlappung, Verknüpfungen, Bestandsschutz & Rollback
    def test_12_output_path_protections_and_transactional_rollback(self) -> None:
        workspace = self.tmp / "path_guard_ws"
        workspace.mkdir()
        source_pkg = workspace / "source_pkg"
        research_dir = workspace / "research"
        sibling_file = workspace / "important_sibling.txt"
        sibling_file.write_text("KEEP_ME", encoding="utf-8")
        shutil.copytree(self.baseline_dir, source_pkg)

        fetcher = FakeResearchFetcher(_mock_sabaton_responses())
        batch = run_band_research_batch(
            output_dir=research_dir,
            baseline_dir=self.baseline_dir,
            curated_research_dir=self.curated_dir,
            explicit_bands=[("Sabaton", None)],
            fetcher=fetcher,
            now_iso="2027-05-07T10:00:00Z",
        )
        store = load_proposal_store(batch.store_path)
        approve_proposal(store, "band_sabaton", reviewer="Tester", now_iso="2027-05-07T11:00:00Z")
        save_proposal_store(batch.store_path, store, now_iso="2027-05-07T11:00:00Z")

        # 12a. Ausgabeordner enthält Eingabeordner (workspace -> enthält source_pkg & sibling_file) -> MUSS abgelehnt werden!
        with self.assertRaises(ResearchError):
            apply_approved_proposals(
                store_path=batch.store_path,
                source_package_dir=source_pkg,
                output_package_dir=workspace,
                schema_dir=self.schema_dir,
                baseline_dir=self.baseline_dir,
                curated_research_dir=self.curated_dir,
                add_missing_bands=True,
            )
        self.assertTrue((source_pkg / "bands.json").is_file(), "Quellpaket muss unverändert erhalten bleiben")
        self.assertEqual(sibling_file.read_text(encoding="utf-8"), "KEEP_ME")
        self.assertTrue(batch.store_path.is_file(), "Forschungsdaten müssen erhalten bleiben")

        # 12b. Identischer Pfad (output == source), Kindpfad (source/child), Forschungsordner & Projektbestände -> alle abgelehnt!
        forbidden_outputs = [
            source_pkg,
            source_pkg / "nested_out",
            research_dir,
            research_dir / "sub_out",
            self.baseline_dir,
            self.schema_dir,
            self.curated_dir,
            _REPO_ROOT,
            _REPO_ROOT / "docs",
        ]
        for bad_out in forbidden_outputs:
            with self.assertRaises(ResearchError, msg=f"Unsicherer Ausgabepfad hätte abgelehnt werden müssen: {bad_out}"):
                apply_approved_proposals(
                    store_path=batch.store_path,
                    source_package_dir=source_pkg,
                    output_package_dir=bad_out,
                    schema_dir=self.schema_dir,
                    baseline_dir=self.baseline_dir,
                    curated_research_dir=self.curated_dir,
                    add_missing_bands=True,
                )

        # 12c. Verknüpfung (NTFS-Junction unter Windows / Symlink unter POSIX) als Ausgabepfad -> abgelehnt!
        link_target = self.tmp / "link_target_dir"
        link_target.mkdir()
        (link_target / "sentinel.txt").write_text("DO_NOT_DELETE", encoding="utf-8")
        link_out = self.tmp / "linked_output"
        link_created = False
        if os.name == "nt":
            proc = subprocess.run(
                ["cmd", "/c", "mklink", "/J", str(link_out), str(link_target)],
                stdout=subprocess.DEVNULL,
                stderr=subprocess.DEVNULL,
            )
            link_created = proc.returncode == 0
        else:
            os.symlink(link_target, link_out)
            link_created = True
        self.assertTrue(link_created, "Verknüpfung (Junction/Symlink) für Isolationstest muss angelegt werden können")
        with self.assertRaises(ResearchError):
            apply_approved_proposals(
                store_path=batch.store_path,
                source_package_dir=source_pkg,
                output_package_dir=link_out,
                schema_dir=self.schema_dir,
                baseline_dir=self.baseline_dir,
                curated_research_dir=self.curated_dir,
                add_missing_bands=True,
            )
        self.assertEqual((link_target / "sentinel.txt").read_text(encoding="utf-8"), "DO_NOT_DELETE")

        # 12d. Nicht-leeres fremdes Verzeichnis ohne Paketdateien -> abgelehnt!
        unrelated_dir = self.tmp / "unrelated_files"
        unrelated_dir.mkdir()
        (unrelated_dir / "notes.txt").write_text("USER_NOTES", encoding="utf-8")
        with self.assertRaises(ResearchError):
            apply_approved_proposals(
                store_path=batch.store_path,
                source_package_dir=source_pkg,
                output_package_dir=unrelated_dir,
                schema_dir=self.schema_dir,
                baseline_dir=self.baseline_dir,
                curated_research_dir=self.curated_dir,
                add_missing_bands=True,
            )
        self.assertEqual((unrelated_dir / "notes.txt").read_text(encoding="utf-8"), "USER_NOTES")

        # 12e. Transaktionaler Rollback: Fehler beim Ersetzen stellt bisherigen gültigen Stand wieder her!
        valid_prev_out = self.tmp / "rollback_out"
        shutil.copytree(source_pkg, valid_prev_out)
        prev_bands_bytes = (valid_prev_out / "bands.json").read_bytes()

        real_move = shutil.move
        move_calls = {"count": 0}

        def failing_second_move(src: str, dst: str, *args: Any, **kwargs: Any) -> Any:
            move_calls["count"] += 1
            if move_calls["count"] == 2:
                raise OSError("Simulierter Dateisystemfehler beim Ersetzen")
            return real_move(src, dst, *args, **kwargs)

        with mock.patch("rockharz_checker.band_research.shutil.move", side_effect=failing_second_move):
            with self.assertRaises(OSError):
                apply_approved_proposals(
                    store_path=batch.store_path,
                    source_package_dir=source_pkg,
                    output_package_dir=valid_prev_out,
                    schema_dir=self.schema_dir,
                    baseline_dir=self.baseline_dir,
                    curated_research_dir=self.curated_dir,
                    add_missing_bands=True,
                )

        self.assertTrue((valid_prev_out / "bands.json").is_file(), "Bisheriges Ausgabepaket muss wiederhergestellt sein")
        self.assertEqual((valid_prev_out / "bands.json").read_bytes(), prev_bands_bytes)
        self.assertEqual(
            load_proposal_store(batch.store_path)["proposals"]["band_sabaton"]["status"],
            "APPROVED",
            "Bei Rollback darf der Vorschlag im Store noch nicht als APPLIED markiert werden",
        )


if __name__ == "__main__":
    unittest.main()

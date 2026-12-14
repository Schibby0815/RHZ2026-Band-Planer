"""Editorial correction regressions. All changed programs are explicitly local synthetic fixtures.

The 51-case sequence ports the independent master reproduction to the imported working-tree code.
The 23 investigation cases assert the corrected behavior, not the former defects.
"""
import hashlib
import json
import sys
import tempfile
import time
import unittest
from copy import deepcopy
from pathlib import Path
from unittest.mock import Mock

HERE = Path(__file__).resolve().parent
ROOT = HERE.parents[1]
sys.path[:0] = [str(HERE), str(HERE.parent)]
from fixture_builder import baseline_2027_daily_split_from_assets, build_bands_page_html, build_daily_split_html, write_fixture_set
from rockharz_checker.band_research import ResearchFetchError
from rockharz_checker.config import WP_RECENT_POSTS_URL
from rockharz_checker.editorial import load_decisions, validate_article_register
from rockharz_checker.http_client import FixtureFetcher
from rockharz_checker.identity import BandIdentityResolver
from rockharz_checker.models import CheckerStatus
from rockharz_checker.news import article_revision, legacy_news_key, parse_announcement, review_key, split_names
from fixture_builder import execute_fixture_check as execute_check
from rockharz_checker.workflow_state import public_state, IssueCheckpoint, TITLE, EMPTY

BASE = ROOT / "app/src/main/assets"
SCHEMA = ROOT / "app/src/main/resources/schema"
REAL = json.loads((HERE / "fixtures/editorial_news_2027.json").read_bytes())["sources"]
CASE_RESULTS = []
ALPHA = "Morgenfalter Testkapelle"
BETA = "Zinnklang Testgruppe"


def news(body, title="Bandwelle ROCKHARZ 2027", i=501):
    return dict(id=i, slug="meldung-2027", link="https://www.rockharz-festival.com/meldung-" + str(i),
                title={"rendered": title}, content={"rendered": body})


def hashes(folder):
    return {p.relative_to(folder).as_posix(): hashlib.sha256(p.read_bytes()).hexdigest()
            for p in folder.rglob("*") if p.is_file()}


class EditorialTests(unittest.TestCase):
    def setUp(self):
        tmp = tempfile.TemporaryDirectory()
        self.addCleanup(tmp.cleanup)
        self.root = Path(tmp.name)
        self.names, self.days = baseline_2027_daily_split_from_assets(BASE)
        self.bands = json.loads((BASE / "bands.json").read_bytes())
        self.registry = json.loads((BASE / "id_registry.json").read_bytes())["bands"]
        self.resolver = BandIdentityResolver(self.bands, self.registry)
        self.serial = 0

    def run_case(self, case, posts=(), lineup=None, st=None, dec=None, pages=(), research=False,
                 proposal=False, raw_bands=None, url_overrides=None):
        self.serial += 1
        dr = self.root / str(self.serial)
        fixture = write_fixture_set(dr / "f", raw_bands or build_bands_page_html(self.names if lineup is None else lineup),
                                    list(posts), running_order_pages=list(pages), url_overrides=url_overrides)
        ef = dr / "editorial.json"
        ef.write_text(json.dumps(dict(schemaVersion=1, decisions=dec or {},
                                     **({"proposalOnly": True} if proposal else {}))), encoding="utf-8")
        mock = Mock()
        mock.fetch_json.side_effect = ResearchFetchError("Synthetic offline fixture")
        mock.fetch_text.side_effect = ResearchFetchError("Synthetic offline fixture")
        start = time.perf_counter()
        r = execute_check(BASE, SCHEMA, dr / "out", fixture_dir=fixture,
            state_file=self.root / (st + ".json") if st else None, editorial_file=ef,
            now_iso=f"2026-12-13T14:{self.serial % 60:02}:00Z",
            research_new_bands=research, research_fetcher=mock, research_dir=self.root / "research")
        p = r.report_payload
        CASE_RESULTS.append({"test": self.id(), "case": case, "seconds": time.perf_counter() - start,
            "result": r.status.last_result, "exit": r.exit_code, "candidate": bool(r.candidate_dir),
            "changes": [(c["type"], c["bandName"], c["bandId"]) for c in p.get("changes", [])],
            "hints": [h["code"] for h in p.get("reviewHints", []) if h["severity"] != "INFO"],
            "new": p.get("newObservationIds", []), "open": p.get("openReviewIds", []),
            "blocked": p.get("candidateBlockedBy", []), "error": r.status.last_error})
        return r

    def review(self, body="<p>Line-up mit Accept und Grave Digger.</p>", **kw):
        return self.run_case("review", [news(body)], **kw)

    def generic_key(self):
        r = self.review()
        self.assertEqual(len(r.report_payload["openReviewIds"]), 1)
        return r.report_payload["openReviewIds"][0]

    def assert_no_changes(self, r):
        self.assertEqual(r.exit_code, 0, r.status.last_error)
        self.assertFalse(r.report_payload["changes"])
        self.assertIsNone(r.candidate_dir)

    def test_investigation_01_real_50_and_three_reviews(self):
        before = hashes(BASE)
        r = self.run_case("real-50", REAL[0]["data"], raw_bands=REAL[1]["data"][0]["content"]["rendered"], st="real")
        self.assert_no_changes(r)
        self.assertEqual(r.report_payload["knownBandCount"], 50)
        self.assertEqual(r.report_payload["observedBandCount"], 50)
        reviews = [h for h in r.report_payload["reviewHints"] if h["severity"] != "INFO"]
        self.assertEqual([h["code"] for h in reviews], ["BAND_NEWS_REVIEW"] * 3)
        again = self.run_case("real-repeat", REAL[0]["data"], raw_bands=REAL[1]["data"][0]["content"]["rendered"], st="real")
        self.assertEqual(again.report_payload["newObservationIds"], [])
        self.assertEqual(before, hashes(BASE))
        for name in self.names:
            self.assertIsNotNone(self.resolver.resolve(name), name)

    def test_investigation_02_approval_and_repeat(self):
        first = self.review(st="approve")
        keys = first.report_payload["openReviewIds"]
        for _ in range(2):
            r = self.review(st="approve", dec={k: "APPROVED" for k in keys})
            self.assertEqual(r.report_payload["openReviewIds"], [])
            self.assertEqual(r.report_payload["newObservationIds"], [])
            self.assertEqual(r.report_payload["reviewHints"][-1]["reviewStatus"], "APPROVED")
            self.assertEqual(r.status.observations[keys[0]]["firstSeen"], first.status.observations[keys[0]]["firstSeen"])

    def test_investigation_03_missing_decisions_fail_preserve_history(self):
        key = self.generic_key()
        good = self.review(st="preserve", dec={key: "APPROVED"})
        bad = self.review(st="preserve")
        self.assertEqual(bad.exit_code, 1)
        self.assertIn("unvollständig", bad.status.last_error)
        self.assertEqual(bad.status.observations, good.status.observations)
        self.assertEqual(bad.status.last_successful_check_at, good.status.last_successful_check_at)
        self.assertIsNone(bad.candidate_dir)

    def test_investigation_04_rejected_hint_allows_independent_change(self):
        r = self.review(dec={self.generic_key(): "REJECTED"}, lineup=self.names + [ALPHA], research=True)
        self.assertIsNotNone(r.candidate_dir)
        self.assertEqual(r.report_payload["candidateBlockedBy"], [])
        self.assertEqual(r.report_payload["bandResearch"]["researchedBandIds"], ["band_morgenfalter_testkapelle"])

    def test_investigation_05_concrete_rejection_blocks_package_not_other_research(self):
        initial = self.run_case("new-two", lineup=self.names + [ALPHA, BETA], st="block")
        key = next(c["changeId"] for c in initial.report_payload["changes"] if c["bandName"] == ALPHA)
        r = self.run_case("reject-one", lineup=self.names + [ALPHA, BETA], st="block", dec={key: "REJECTED"}, research=True)
        self.assertIsNone(r.candidate_dir)
        self.assertEqual(r.status.last_result, "EDITORIAL_REJECTION")
        self.assertEqual(len(r.report_payload["changes"]), 2)
        self.assertEqual(r.report_payload["bandResearch"]["researchedBandIds"], ["band_zinnklang_testgruppe"])

    def test_investigation_06_grave_typo_is_only_a_suggestion(self):
        r = self.run_case("typo", lineup=self.names + ["GRAVE DIIGGER"])
        self.assert_no_changes(r)
        self.assertTrue(any(h["code"] == "FUZZY_MATCH_SUGGESTION" for h in r.report_payload["reviewHints"]))

    def test_investigation_07_verified_variants_keep_ids(self):
        for name, bid in (("HANDGEMENG", "band_h_ndgemeng"), ("SKĀLD", "band_sk_ld"),
                          ("SKÀLD", "band_sk_ld"), ("IGELS VS. SHARK", "band_igel_vs_shark")):
            with self.subTest(name=name):
                self.assertEqual(self.resolver.resolve(name).band_id, bid)

    def test_investigation_08_repeated_known_announcement(self):
        for _ in range(2):
            r = self.run_case("known", [news("<p>Neu bestätigt: Arch Enemy</p>")], st="known")
            self.assert_no_changes(r)
            self.assertEqual(r.report_payload["newObservationIds"], [])

    def test_investigation_09_body_revision_reopens(self):
        key = self.generic_key()
        self.review(st="body", dec={key: "APPROVED"})
        r = self.review("<p>Line-up mit Accept, Grave Digger und Jinjer.</p>", st="body", dec={key: "APPROVED"})
        self.assertEqual(len(r.report_payload["openReviewIds"]), 1)
        self.assertNotIn(key, r.report_payload["openReviewIds"])
        self.assertEqual(r.status.observations[key]["decision"], "APPROVED")

    def test_investigation_10_exact_homonyms_are_ambiguous(self):
        r = BandIdentityResolver([{"bandId": "a", "name": "Fixture Homonym"},
                                  {"bandId": "b", "name": "Fixture Homonym"}], []).resolve_detailed("Fixture Homonym")
        self.assertIsNone(r.match)
        self.assertEqual(set(r.ambiguous_band_ids), {"a", "b"})

    def test_investigation_11_similar_unknown_remains_review(self):
        self.assertTrue(self.resolver.resolve_detailed("Grave Diggr").requires_manual_review)

    def test_investigation_12_short_typo_is_not_new(self):
        r = self.run_case("gwarx", [news("<p>Neu bestätigt: Gwarx</p>")])
        self.assert_no_changes(r)
        self.assertTrue(any(h["code"] == "FUZZY_MATCH_SUGGESTION" for h in r.report_payload["reviewHints"]))

    def test_investigation_13_short_fold_does_not_merge(self):
        resolver = BandIdentityResolver([{"bandId": "fixture_orn", "name": "Ørn"}], [])
        self.assertTrue(resolver.resolve_detailed("Orn").requires_manual_review)
        self.assertIsNone(resolver.resolve("Orn"))

    def test_investigation_14_rename_keeps_identity(self):
        lineup = [n if n != "Arch Enemy" else "Fixture Umbra" for n in self.names]
        r = self.run_case("rename", [news("<p>Arch Enemy heißt jetzt Fixture Umbra.</p>")], lineup=lineup)
        self.assert_no_changes(r)
        self.assertTrue(any(h["code"] == "BAND_NAME_CHANGE" for h in r.report_payload["reviewHints"]))

    def test_investigation_15_baseline_profiles_history_and_images_preserved(self):
        before = hashes(BASE)
        r = self.run_case("protection", lineup=self.names + [ALPHA])
        self.assertIsNotNone(r.candidate_dir)
        self.assertEqual((BASE / "json/festival_2026.json").read_bytes(), (r.candidate_dir / "json/festival_2026.json").read_bytes())
        after_bands = {b["bandId"]: b for b in json.loads((r.candidate_dir / "bands.json").read_bytes())}
        self.assertTrue(all(b == after_bands[b["bandId"]] for b in self.bands))
        old_events = json.loads((BASE / "json/festival_2027.json").read_bytes())["events"]
        new_events = json.loads((r.candidate_dir / "json/festival_2027.json").read_bytes())["events"]
        self.assertTrue(all(e in new_events for e in old_events))
        for image in (BASE / "band_images").iterdir():
            self.assertEqual(image.read_bytes(), (r.candidate_dir / "band_images" / image.name).read_bytes())
        self.assertEqual(before, hashes(BASE))

    def test_investigation_16_separate_announcements(self):
        r = self.run_case("two", [news(f"<p>Neu bestätigt: {ALPHA}</p><p>Bestätigte Band: {BETA}</p>")])
        self.assertEqual({c["bandName"] for c in r.report_payload["changes"]}, {ALPHA, BETA})

    def test_investigation_17_unknown_comma_list_is_not_composite_artist(self):
        r = self.run_case("comma", [news(f"<p>Neu bestätigt: {ALPHA}, {BETA}</p>")])
        self.assert_no_changes(r)
        self.assertEqual(len(r.report_payload["openReviewIds"]), 1)

    def test_investigation_18_mixed_news_has_residual_review(self):
        r = self.run_case("mixed", [news(f"<p>Neu bestätigt: Accept</p><p>Außerdem ist {BETA} dabei.</p>")])
        self.assert_no_changes(r)
        self.assertEqual(len(r.report_payload["openReviewIds"]), 1)

    def test_investigation_19_disappearance_is_not_cancellation(self):
        r = self.run_case("missing", lineup=[n for n in self.names if n != "Grave Digger"])
        self.assert_no_changes(r)
        self.assertTrue(any(h["code"] == "MISSING_WITHOUT_CANCELLATION_PROOF" for h in r.report_payload["reviewHints"]))

    def test_investigation_20_replacement_without_spurious_missing_hint(self):
        p = news("<p>Arch Enemy müssen ihren Auftritt auf dem ROCKHARZ 2027 absagen.</p>"
                 "<p>Als Ersatz freuen wir uns, Fixture Polarlicht für das ROCKHARZ 2027 ankündigen zu dürfen!</p>")
        r = self.run_case("replacement", [p], lineup=[n for n in self.names if n != "Arch Enemy"])
        self.assertEqual({c["type"] for c in r.report_payload["changes"]}, {"BAND_CANCELLED", "REPLACEMENT_BAND"})
        self.assertFalse(any(h["code"] == "MISSING_WITHOUT_CANCELLATION_PROOF" for h in r.report_payload["reviewHints"]))
        old = json.loads((BASE / "json/festival_2027.json").read_bytes())["events"]
        current = json.loads((r.candidate_dir / "json/festival_2027.json").read_bytes())["events"]
        old_id = next(e["eventId"] for e in old if e["bandId"] == "band_arch_enemy")
        self.assertEqual(next(e["eventId"] for e in current if e["bandId"] == "band_arch_enemy"), old_id)
        self.assertNotEqual(next(e["eventId"] for e in current if e["bandId"] == "band_fixture_polarlicht"), old_id)

    def test_investigation_21_conflicting_cancellation_stays_review(self):
        daily = news(build_daily_split_html(self.days), "Tagesaufteilung 2027", 502) | {"slug": "tagesaufteilung-2027"}
        r = self.run_case("conflict", [news("<p>Arch Enemy müssen ihren Auftritt auf dem ROCKHARZ 2027 absagen.</p>"), daily])
        self.assert_no_changes(r)
        self.assertTrue(any(h["code"] == "CONTRADICTORY_CANCELLATION_VS_LINEUP" for h in r.report_payload["reviewHints"]))

    def test_investigation_22_real_headliner_body_year_recognized(self):
        p = next(p for p in REAL[0]["data"] if p["slug"] == "headliner-alarm")
        r = self.run_case("real-amon", [p], lineup=[n for n in self.names if n != "Amon Amarth"])
        self.assert_no_changes(r)
        self.assertFalse(any(h.get("bandId") == "band_amon_amarth" for h in r.report_payload["reviewHints"]))
        parsed = parse_announcement(p, 2027, "2026-12-13T00:00:00Z", self.resolver)
        self.assertEqual([m.raw_name for m in parsed.mentions], ["AMON AMARTH"])
        self.assertEqual(parsed.hints, [])

    def test_investigation_23_rejected_hint_is_not_a_blanket_artist_ban(self):
        r = self.run_case("hint-not-band", [news(f"<p>Neu bestätigt: {ALPHA}</p>")], dec={self.generic_key(): "REJECTED"})
        self.assertIsNotNone(r.candidate_dir)
        self.assertEqual(r.report_payload["candidateBlockedBy"], [])


    def test_title_revision_reopens_after_each_decision(self):
        for decision in ("APPROVED", "REJECTED"):
            with self.subTest(decision=decision):
                key = self.generic_key()
                state = decision.lower()
                original = self.review(st=state, dec={key: decision})
                changed = news("<p>Line-up mit Accept und Grave Digger.</p>", "Neue Bands 2027: Weitere Acts bestätigt")
                r = self.run_case("title-changed", [changed], st=state, dec={key: decision})
                self.assertEqual(len(r.report_payload["openReviewIds"]), 1)
                self.assertNotIn(key, r.report_payload["openReviewIds"])
                self.assertFalse(r.status.observations[key]["present"])
                self.assertEqual(r.status.observations[key]["decision"], decision)
                self.assertEqual(r.status.observations[key]["firstSeen"], original.status.observations[key]["firstSeen"])

    def test_formal_html_keeps_revision_and_decision(self):
        p = news("<p>Line-up mit Accept und Grave Digger.</p>")
        q = deepcopy(p)
        q["title"]["rendered"] = "<strong>Bandwelle ROCKHARZ 2027</strong>"
        q["content"]["rendered"] = "<div class='changed'>Line-up mit <b>Accept</b> und   Grave Digger.</div><!-- formal -->"
        self.assertEqual(article_revision(p, 2027), article_revision(q, 2027))
        for decision in ("APPROVED", "REJECTED"):
            initial = self.run_case("html-before", [p])
            key = initial.report_payload["openReviewIds"][0]
            self.run_case("html-decide", [p], st=decision, dec={key: decision})
            r = self.run_case("html-after", [q], st=decision, dec={key: decision})
            self.assertEqual(r.report_payload["openReviewIds"], [])
            self.assertEqual(r.report_payload["newObservationIds"], [])

    def test_revision_binds_source_year_title_body_and_links(self):
        p = news("<p>Line-up Accept.</p><a href='/one'>Link</a>")
        initial = article_revision(p, 2027)
        for q in (p | {"link": "https://www.rockharz-festival.com/other"},
                  p | {"title": {"rendered": "Bandwelle 2027: Korrektur"}},
                  p | {"content": {"rendered": "<p>Line-up Jinjer.</p><a href='/one'>Link</a>"}},
                  p | {"content": {"rendered": "<p>Line-up Accept.</p><a href='/two'>Link</a>"}}):
            self.assertNotEqual(initial, article_revision(q, 2027))
        self.assertNotEqual(initial, article_revision(p, 2028))

    def test_legacy_history_is_linked_without_transferring_approval(self):
        p = news("<p>Line-up mit Accept und Grave Digger.</p>")
        old_key = legacy_news_key(p, 2027)
        original = {"firstSeen": "2026-12-01T10:00:00Z", "year": 2027, "present": True, "decision": "APPROVED"}
        st = self.root / "legacy.json"
        st.write_text(json.dumps({"observations": {old_key: original}}))
        r = self.run_case("legacy", [p], st="legacy", dec={old_key: "APPROVED"})
        new_key = r.report_payload["openReviewIds"][0]
        self.assertNotEqual(new_key, old_key)
        self.assertEqual(r.status.observations[old_key]["decision"], "APPROVED")
        self.assertEqual(r.status.observations[new_key]["decision"], "PENDING")
        self.assertEqual(r.status.observations[new_key]["firstSeen"], original["firstSeen"])
        self.assertEqual(r.status.observations[new_key]["supersedes"], old_key)
        self.assertFalse(r.report_payload["observationMigrations"][0]["decisionTransferred"])
        projection = public_state("checker", r.status.to_dict())
        self.assertEqual(projection["observations"][new_key]["supersedes"], old_key)
        repeat = self.run_case("legacy-repeat", [p], st="legacy", dec={old_key: "APPROVED"})
        self.assertEqual(repeat.report_payload["newObservationIds"], [])

    def test_actual_three_legacy_keys_preserve_first_seen(self):
        posts = REAL[0]["data"]
        waves = [p for p in posts if "bandwelle" in p["slug"] or p["slug"].startswith("10-neue-bands")]
        records = {legacy_news_key(p, 2027): {"firstSeen": "2026-12-13T12:22:08Z", "year": 2027,
                    "decision": "PENDING", "present": True} for p in waves}
        self.assertEqual(len(records), 3)
        (self.root / "old-real.json").write_text(json.dumps({"observations": records}))
        r = self.run_case("real-migration", posts, raw_bands=REAL[1]["data"][0]["content"]["rendered"], st="old-real")
        self.assert_no_changes(r)
        self.assertEqual(len(r.report_payload["openReviewIds"]), 3)
        self.assertEqual(len(r.status.observations), 6)
        for key in r.report_payload["openReviewIds"]:
            self.assertEqual(r.status.observations[key]["firstSeen"], "2026-12-13T12:22:08Z")
            self.assertEqual(r.status.observations[key]["decision"], "PENDING")

    def test_proposal_and_invalid_decision_documents_are_rejected(self):
        key = self.generic_key()
        good = {"schemaVersion": 1, "decisions": {key: "APPROVED"}}
        bad_documents = [good | {"proposalOnly": True}, good | {"proposalOnly": False},
            good | {"draft": True}, good | {"schemaVersion": True}, good | {"schemaVersion": 2},
            {"decisions": {}}, [], None, good | {"decisions": []},
            good | {"decisions": {key: "PENDING"}}, good | {"decisions": {key: True}},
            good | {"decisions": {"invalid-key": "APPROVED"}}]
        path = self.root / "bad.json"
        for value in bad_documents:
            with self.subTest(value=value):
                path.write_text(json.dumps(value))
                with self.assertRaises(ValueError):
                    load_decisions(path, {})
        for raw in ('{"schemaVersion":1,"schemaVersion":1,"decisions":{}}', "{broken",
                    '{"schemaVersion":1,"decisions":{"' + key + '":"APPROVED","' + key + '":"REJECTED"}}'):
            path.write_text(raw)
            with self.assertRaises(ValueError):
                load_decisions(path, {})
        path.unlink()
        with self.assertRaises(ValueError):
            load_decisions(path, {})

    def test_decision_revision_history_survives_public_checkpoint(self):
        key = self.generic_key()
        first = self.review(st="history", dec={key: "APPROVED"})
        second = self.review(st="history", dec={key: "REJECTED"})
        history = second.status.observations[key]["decisionHistory"]
        self.assertEqual([(h["from"], h["to"]) for h in history], [("PENDING", "APPROVED"), ("APPROVED", "REJECTED")])
        projected = public_state("checker", second.status.to_dict())
        self.assertEqual(projected["observations"][key]["decisionHistory"], history)
        self.assertEqual(projected, public_state("checker", projected))
        self.assertEqual(projected["lastSuccessfulSnapshot"]["newsArticles"], second.status.last_successful_snapshot["newsArticles"])

    def test_old_relevant_article_is_rechecked_after_newest_feed_id_is_found(self):
        p = news("<p>Line-up mit Accept.</p>")
        irrelevant = news("<p>Nur technische lokale Testdaten.</p>", "Fixture unrelated", 700)
        key = self.run_case("older-first", [irrelevant, p], st="older").report_payload["openReviewIds"][0]
        self.run_case("older-approved", [irrelevant, p], st="older", dec={key: "APPROVED"})
        changed = p | {"title": {"rendered": "Bandwelle 2027 – Korrektur"}}
        current = [irrelevant]
        override = {WP_RECENT_POSTS_URL + "&include=501": {"file": "older.json"}}
        fixture = write_fixture_set(self.root / "older-fixture", build_bands_page_html(self.names), current, url_overrides=override)
        (fixture / "older.json").write_text(json.dumps([changed]))
        decisions = self.root / "older-decisions.json"
        decisions.write_text(json.dumps({"schemaVersion": 1, "decisions": {key: "APPROVED"}}))
        r = execute_check(BASE, SCHEMA, self.root / "older-out", fixture_dir=fixture,
                          state_file=self.root / "older.json", editorial_file=decisions)
        self.assertEqual(r.exit_code, 0, r.status.last_error)
        self.assertEqual(len(r.report_payload["openReviewIds"]), 1)
        self.assertNotIn(key, r.report_payload["openReviewIds"])
        self.assertTrue(any(req["url"].endswith("&include=501") for req in r.report_payload["sourceRequests"]))

    def test_failed_old_article_keeps_previous_snapshot_and_decisions(self):
        p = news("<p>Line-up mit Accept.</p>")
        irrelevant = news("<p>Fixture</p>", "Unrelated", 700)
        first = self.run_case("old-first", [irrelevant, p], st="failed-old")
        override = {WP_RECENT_POSTS_URL + "&include=501": {"error": "HTTP 404 fixture"}}
        failed = self.run_case("old-unavailable", [irrelevant], st="failed-old", url_overrides=override)
        self.assertEqual(failed.exit_code, 1)
        self.assertEqual(failed.status.last_successful_snapshot, first.status.last_successful_snapshot)
        self.assertEqual(failed.status.observations, first.status.observations)
        self.assertIsNone(failed.candidate_dir)
        restored = self.run_case("old-restored", [irrelevant, p], st="failed-old")
        self.assertEqual(restored.exit_code, 0)
        self.assertEqual(restored.report_payload["newObservationIds"], [])

    def test_article_register_rejects_paths_unknown_fields_and_overflow(self):
        record = {"year": 2027, "revision": "a" * 64, "sourceFingerprint": "b" * 64}
        for records in ({"../keys": record}, {"1": record | {"url": "private"}},
                        {"1": record | {"year": 2025}}, {str(i + 1): record for i in range(201)}):
            with self.assertRaises(ValueError):
                validate_article_register(records, 0)

    def test_known_name_punctuation_is_not_split(self):
        originals = ["Fixture, Ensemble", "Fixture und Freunde", "Fixture & Friends", "AC/DC"]
        resolver = BandIdentityResolver([{"bandId": f"fixture_{i}", "name": n} for i, n in enumerate(originals)], [])
        for name in originals:
            with self.subTest(name=name):
                self.assertEqual(split_names(name, resolver), ([name], False))
        self.assertEqual(split_names("Fixture, Ensemble und AC/DC", resolver), (["Fixture, Ensemble", "AC/DC"], False))
        self.assertTrue(split_names("Unbekannt & Ungeklärt", resolver)[1])
        for separator in (", ", " & ", "&", "/", " + ", " und ", " and ", " sowie "):
            with self.subTest(separator=separator):
                self.assertEqual(split_names("Accept" + separator + "Jinjer", self.resolver),
                                 (["Accept", "Jinjer"], False))
                self.assertTrue(split_names(ALPHA + separator + BETA, self.resolver)[1])

    def test_alias_exact_conflicts_are_never_overridden(self):
        catalog = self.bands + [{"bandId": "fixture_conflict", "name": "IGELS VS. SHARK"}]
        for aliases in (None, {"IGELS VS. SHARK": "band_igel_vs_shark"}):
            result = BandIdentityResolver(catalog, self.registry, manual_aliases=aliases).resolve_detailed("IGELS VS. SHARK")
            self.assertIsNone(result.match)
            self.assertEqual(set(result.ambiguous_band_ids), {"fixture_conflict", "band_igel_vs_shark"})
        result = BandIdentityResolver(self.bands, self.registry, manual_aliases={"Accept": "band_jinjer"}).resolve_detailed("Accept")
        self.assertIsNone(result.match)
        self.assertEqual(set(result.ambiguous_band_ids), {"band_accept", "band_jinjer"})

    def test_folded_collision_unknown_variant_is_ambiguous(self):
        resolver = BandIdentityResolver([{"bandId": "a", "name": "Fixture Ørn"},
                                        {"bandId": "b", "name": "Fixture Orn"}], [])
        self.assertEqual(resolver.resolve("Fixture Ørn").band_id, "a")
        self.assertEqual(resolver.resolve("Fixture Orn").band_id, "b")
        result = resolver.resolve_detailed("Fixture Örn")
        self.assertIsNone(result.match)
        self.assertEqual(set(result.ambiguous_band_ids), {"a", "b"})

    def test_short_typo_deletion_and_transposition_are_reviews(self):
        for name in ("Gwarx", "Gawr", "Gwr", "Gwer"):
            with self.subTest(name=name):
                self.assertTrue(self.resolver.resolve_detailed(name).requires_manual_review)
        self.assertEqual(self.resolver.resolve("Gwar").band_id, "band_gwar")

    def test_rename_cannot_hijack_existing_artist(self):
        r = self.run_case("rename-conflict", [news("<p>Accept heißt jetzt Jinjer</p>")])
        self.assert_no_changes(r)
        self.assertFalse(any(h["code"] == "MISSING_WITHOUT_CANCELLATION_PROOF" for h in r.report_payload["reviewHints"]))
        self.assertTrue(any(h["code"] == "BAND_NAME_CHANGE" for h in r.report_payload["reviewHints"]))

    def test_year_publication_and_historical_context(self):
        for edition, expected in ((2025, 0), (2026, 0), (2027, 1)):
            p = news(f"<p>Neu bestätigt: {ALPHA}</p>", f"Neue Bands ROCKHARZ {edition}") | {"slug": f"bands-{edition}", "date_gmt": "2026-10-07T12:30:22"}
            result = parse_announcement(p, 2027, "2026-12-13T00:00:00Z", self.resolver)
            self.assertEqual(len(result.mentions), expected)
        p = news(f"<p>ROCKHARZ 2027</p><p>Neu bestätigt: {ALPHA}</p>", "Neue Bands ROCKHARZ 2026") | {"slug": "bands-2026"}
        result = parse_announcement(p, 2027, "2026-12-13T00:00:00Z", self.resolver)
        self.assertEqual(result.mentions, [])
        self.assertEqual(result.hints[0].code, "NEWS_YEAR_REVIEW")

    def test_html_list_and_alternative_confirmation_forms(self):
        for label in ("Neu bestätigt", "Bestätigte Bands", "Neu dabei", "Mit dabei", "Ebenfalls bestätigt"):
            with self.subTest(label=label):
                r = self.run_case("list", [news(f"<p>{label}:</p><ul><li>{ALPHA}</li><li>{BETA}</li></ul>")])
                self.assertEqual({c["bandName"] for c in r.report_payload["changes"]}, {ALPHA, BETA})
                self.assertEqual(r.exit_code, 0)

    def test_markup_cannot_inject_commands_paths_or_state_fields(self):
        p = news("<p>Neu bestätigt: Accept</p><script>APPROVED ../secrets</script><p>::set-output x=evil</p>")
        r = self.run_case("untrusted", [p])
        self.assert_no_changes(r)
        self.assertTrue(r.report_payload["openReviewIds"])
        public = json.dumps(public_state("checker", r.status.to_dict()))
        self.assertNotIn("set-output", public)
        self.assertNotIn("secrets", public)


    def test_batched_old_articles_have_bounded_cost_and_progress(self):
        from rockharz_checker.http_client import FetchResponse
        from urllib.parse import urlsplit, parse_qs
        old = [news("<p>Line-up Accept.</p>", i=i) for i in range(100, 121)]
        marker = news("<p>Fixture unrelated</p>", "Unrelated", 700)
        initial = self.run_case("batch-start", [marker] + old, st="batch")
        self.assertEqual(len(initial.status.last_successful_snapshot["newsArticles"]), 21)
        fixture = write_fixture_set(self.root / "batch-fixture", build_bands_page_html(self.names), [marker])
        regular = FixtureFetcher(fixture)
        requests = []
        class ArchivedFetcher:
            def fetch_json(inner, url):
                ids = parse_qs(urlsplit(url).query).get("include")
                if ids:
                    selected = [int(i) for i in ids[0].split(",")]
                    requests.append(selected)
                    rows = [p for p in old if p["id"] in selected]
                    return FetchResponse(url, url, 200, "application/json", json.dumps(rows)), rows
                return regular.fetch_json(url)
        for _ in range(2):
            r = execute_check(BASE, SCHEMA, self.root / "batch-out", fetcher=ArchivedFetcher(),
                              state_file=self.root / "batch.json")
            self.assertEqual(r.exit_code, 0, r.status.last_error)
            self.assertEqual(r.report_payload["newObservationIds"], [])
            self.assertEqual(set(r.report_payload["openReviewIds"]), set(initial.report_payload["openReviewIds"]))
            self.assertEqual(len(r.report_payload["retainedObservationIds"]), 1)
            for key in initial.report_payload["openReviewIds"]:
                self.assertTrue(r.status.observations[key]["present"])
                self.assertEqual(r.status.observations[key]["firstSeen"], initial.status.observations[key]["firstSeen"])
        self.assertEqual([len(ids) for ids in requests], [20, 20])
        self.assertEqual(set(requests[0] + requests[1]), set(range(100, 121)))

    def test_public_issue_roundtrip_retains_new_article_and_decision_history(self):
        key = self.generic_key()
        local = self.review(st="checkpoint", dec={key: "APPROVED"})
        body = {"title": TITLE, "locked": True, "body": EMPTY, "comments": 0}
        def request(method, route, payload=None):
            if method == "PATCH":
                body.update(payload)
            self.assertNotEqual(method, "POST", "Small unchanged history must not need comments")
            return body.copy()
        remote = IssueCheckpoint("fixture/repository", "1", request)
        first = self.root / "checkpoint-first"
        remote.restore(first)
        (first / "checker_status.json").write_text(json.dumps(local.status.to_dict()))
        remote.save(first)
        saved = body["body"]
        fresh = self.root / "checkpoint-fresh"
        remote.restore(fresh)
        value = json.loads((fresh / "checker_status.json").read_bytes())
        self.assertEqual(value, public_state("checker", local.status.to_dict()))
        remote.save(fresh)
        self.assertEqual(body["body"], saved)

    def test_later_title_revision_after_legacy_migration_gets_new_first_seen(self):
        p = news("<p>Line-up mit Accept.</p>")
        old = legacy_news_key(p, 2027)
        (self.root / "migration.json").write_text(json.dumps({"observations": {old: {
            "firstSeen": "2026-12-01T10:00:00Z", "year": 2027, "present": True, "decision": "PENDING"}}}))
        first = self.run_case("migration-first", [p], st="migration")
        revised = self.run_case("migration-title", [p | {"title": {"rendered": "Bandwelle 2027 – korrigiert"}}], st="migration")
        key = revised.report_payload["openReviewIds"][0]
        self.assertEqual(revised.status.observations[key]["firstSeen"], revised.status.last_check_at)
        self.assertNotEqual(revised.status.observations[key]["firstSeen"], first.status.observations[old]["firstSeen"])

    def test_corrupt_prior_decision_is_an_error_not_an_implicit_reset(self):
        key = self.generic_key()
        good = self.review(st="corrupt", dec={key: "APPROVED"})
        for value in ("UNKNOWN", None, [], {}):
            state = good.status.to_dict()
            state["observations"] = deepcopy(state["observations"])
            state["observations"][key]["decision"] = value
            (self.root / "corrupt.json").write_text(json.dumps(state))
            r = self.review(st="corrupt", dec={key: "APPROVED"})
            self.assertEqual(r.exit_code, 1)
            self.assertEqual(r.status.last_successful_check_at, good.status.last_successful_check_at)
            self.assertEqual(r.status.observations[key]["decision"], value)

    def test_replacement_similar_name_cannot_merge_but_preserves_proven_cancellation(self):
        p = news("<p>Arch Enemy müssen ihren Auftritt auf dem ROCKHARZ 2027 absagen.</p>"
                 "<p>Als Ersatz freuen wir uns, Gwarx für das ROCKHARZ 2027 ankündigen zu dürfen!</p>")
        r = self.run_case("replacement-typo", [p], lineup=[n for n in self.names if n != "Arch Enemy"])
        self.assertEqual(r.exit_code, 0)
        self.assertEqual([(c["type"], c["bandId"]) for c in r.report_payload["changes"]],
                         [("BAND_CANCELLED", "band_arch_enemy")])
        candidate_bands = json.loads((r.candidate_dir / "bands.json").read_bytes())
        self.assertFalse(any(b["bandId"] == "band_gwarx" for b in candidate_bands))
        self.assertTrue(any(h["code"] == "FUZZY_MATCH_SUGGESTION" for h in r.report_payload["reviewHints"]))


    def test_partial_article_batch_fails_without_losing_checkpoint(self):
        old = news("<p>Line-up Accept.</p>")
        marker = news("<p>Fixture unrelated</p>", "Unrelated", 700)
        initial = self.run_case("partial-first", [marker, old], st="partial")
        url = WP_RECENT_POSTS_URL + "&include=501"
        fixture = write_fixture_set(self.root / "partial-f", build_bands_page_html(self.names), [marker],
                                    url_overrides={url: {"file": "missing.json"}})
        (fixture / "missing.json").write_text("[]")
        r = execute_check(BASE, SCHEMA, self.root / "partial-out", state_file=self.root / "partial.json", fixture_dir=fixture)
        self.assertEqual(r.exit_code, 1)
        self.assertIn("nicht vollständig", r.status.last_error)
        self.assertEqual(r.status.last_successful_snapshot, initial.status.last_successful_snapshot)
        self.assertEqual(r.status.observations, initial.status.observations)

    def test_future_year_does_not_reinterpret_historical_tracked_article(self):
        old = news("<p>Line-up mit Accept und Grave Digger.</p>")
        key = self.generic_key()
        first = self.run_case("prior-edition", [old], st="future", dec={key: "APPROVED"})
        fixture = write_fixture_set(self.root / "future-f", build_bands_page_html(["Fixture Zukunftsvogel"], 2028), [old])
        editorial = self.root / "future-decisions.json"
        editorial.write_text(json.dumps({"schemaVersion": 1, "decisions": {key: "APPROVED"}}))
        r = execute_check(BASE, SCHEMA, self.root / "future-out", state_file=self.root / "future.json",
                          editorial_file=editorial, fixture_dir=fixture)
        self.assertEqual(r.exit_code, 0, r.status.last_error)
        self.assertEqual(r.status.target_year, 2028)
        self.assertFalse(any(h["code"] == "NEWS_YEAR_REVIEW" for h in r.report_payload["reviewHints"]))
        self.assertEqual(r.status.observations[key]["decision"], "APPROVED")
        self.assertEqual(r.status.observations[key]["firstSeen"], first.status.observations[key]["firstSeen"])


    def test_review_status_is_bound_to_each_complete_observation(self):
        names = [n for n in self.names if n not in ("Arch Enemy", "Grave Digger")]
        first = self.run_case("two-missing", lineup=names, st="two-missing")
        hints = [h for h in first.report_payload["reviewHints"] if h["code"] == "MISSING_WITHOUT_CANCELLATION_PROOF"]
        self.assertEqual(len(hints), 2)
        key = hints[0]["observationId"]
        second = self.run_case("one-reviewed", lineup=names, st="two-missing", dec={key: "APPROVED"})
        hints = [h for h in second.report_payload["reviewHints"] if h["code"] == "MISSING_WITHOUT_CANCELLATION_PROOF"]
        self.assertEqual({h["reviewStatus"] for h in hints}, {"APPROVED", "PENDING"})
        self.assertEqual([h["observationId"] for h in hints if h["reviewStatus"] == "APPROVED"], [key])

    def test_codex_51_scenarios_on_current_working_tree(self):
        names = self.names
        expected = {
            "article": (0, 0, 1), "same": (0, 0, 1), "approval": (0, 0, 0),
            "corrected-body": (0, 0, 1), "corrected-title": (0, 0, 1),
            "news-reject-independent": (0, 1, 1), "typo": (0, 0, 1), "variants": (0, 0, 0),
            "two-labels": (0, 2, 2), "comma": (0, 0, 1), "ampersand": (0, 0, 1),
            "dot": (0, 1, 1), "mixed": (0, 0, 1), "title-year": (0, 0, 1),
            "duplicate": (0, 1, 1), "rename-existing": (0, 0, 2), "two-changes": (0, 2, 2),
            "change-reject-independent": (0, 2, 1), "only-valid-left": (0, 1, 1),
            "typo-with-approval": (0, 0, 1), "known-pair": (0, 0, 0),
            "known-pair-und": (0, 0, 0), "known-pair-complex": (0, 0, 0),
            "known-pair-linebreak": (0, 0, 1), "unknown-linebreak": (0, 1, 2),
            "article-title-approval": (0, 0, 1), "news-only-repeat": (0, 1, 1),
            "feed-gap": (1, 0, 0), "lineup-and-original-news": (0, 1, 1),
            "two-labels-plus-unparsed": (0, 3, 3), "known-variant-multiple": (0, 0, 0),
            "year-other": (0, 0, 0), "known-pair-split": (0, 0, 0),
            "news-different-url": (0, 0, 1), "news-restore-original": (0, 0, 0),
            "two-unknown-and": (0, 0, 1), "common-separator-known": (0, 0, 0),
            "typo-real-list": (0, 0, 2), "punctuation-remains-known": (0, 0, 0),
            "combined-title-and-body": (0, 1, 2), "gwarx": (0, 0, 1),
            "headliner-text-year": (0, 0, 0), "headliner-text-year-ambiguous": (0, 0, 1),
            "no-year": (0, 0, 1), "mixed-existing-new": (0, 0, 1),
            "punctuation-known": (0, 0, 0), "missing": (0, 0, 1),
            "rejected-but-corrected": (0, 1, 1), "proposal-only": (1, 0, 0),
            "same-after-rejection": (0, 0, 0), "title-after-rejection": (0, 0, 1),
        }
        seen = set()
        def run(case, *args, **kwargs):
            result = self.run_case(case, *args, **kwargs)
            p = result.report_payload
            with self.subTest(case=case):
                self.assertEqual((result.exit_code, len(p.get("changes", [])), len(p.get("openReviewIds", []))),
                                 expected[case], result.status.last_error)
                if case == "change-reject-independent":
                    self.assertIsNone(result.candidate_dir)
                    self.assertEqual(p["bandResearch"]["researchedBandIds"], ["band_zinnklang_testgruppe"])
                if case in ("same", "approval", "news-restore-original", "lineup-and-original-news"):
                    self.assertEqual(p["newObservationIds"], [])
                if case in ("corrected-body", "corrected-title", "title-after-rejection"):
                    self.assertTrue(p["newObservationIds"])
                if case in ("known-pair", "known-pair-und", "known-pair-complex", "common-separator-known", "gwarx"):
                    self.assertIsNone(result.candidate_dir)
            seen.add(case)
            return p
        alpha='Morgenfalter Testkapelle'
        beta='Zinnklang Testgruppe'
        generic=news('<p>Line-up mit Accept und Grave Digger.</p>')
        first=run('article',[generic],st='news')
        key=first['openReviewIds'][0]
        run('same',[generic],st='news')
        run('approval',[generic],st='news',dec={key:'APPROVED'})
        run('corrected-body',[news('<p>Line-up mit Accept, Grave Digger und Jinjer.</p>')],st='news',dec={key:'APPROVED'})
        run('corrected-title',[news(generic['content']['rendered'],'Änderung der Bandwelle 2027 – Jinjer')],st='news',dec={key:'APPROVED'})
        run('news-reject-independent',[generic],lineup=names+[beta],dec={key:'REJECTED'})
        run('typo',lineup=names+['GRAVE DIIGGER'])
        run('variants',lineup=names+['HANDGEMENG','SKĀLD','IGELS VS. SHARK'])
        run('two-labels',[news(f'<p>Neu bestätigt: {alpha}</p><p>Neu bestätigt: {beta}</p>')])
        run('comma',[news(f'<p>Neu bestätigt: {alpha}, {beta}</p>')])
        run('ampersand',[news(f'<p>Neu bestätigt: {alpha} &amp; {beta}</p>')])
        run('dot',[news(f'<p>Neu bestätigt: {alpha}.</p>')])
        run('mixed',[news(f'<p>Neu bestätigt: Accept</p><p>Außerdem ist {beta} dabei.</p>')])
        run('title-year',[news(f'<p>Neu bestätigt: {alpha}</p>',title='Update für 2026')])
        run('duplicate',[news(f'<p>Neu bestätigt: {alpha}</p>'),news(f'<p>Neu bestätigt: {alpha}</p>',i=502)])
        run('rename-existing',[news('<p>Accept heißt jetzt Jinjer</p>')],lineup=names)
        multi=run('two-changes',lineup=names+[alpha,beta],st='multi')
        change=next(e['changeId'] for e in multi['changes'] if e['bandName']==alpha)
        run('change-reject-independent',lineup=names+[alpha,beta],st='multi',dec={change:'REJECTED'},research=True)
        run('only-valid-left',lineup=names+[beta],st='multi',dec={change:'REJECTED'})
        run('typo-with-approval',lineup=names+['GRAVE DIIGGER'],dec={key:'APPROVED'})
        run('known-pair',[news('<p>Neu bestätigt: Accept, Jinjer</p>')])
        run('known-pair-und',[news('<p>Neu bestätigt: Accept und Jinjer</p>')])
        run('known-pair-complex',[news('<p>Neu bestätigt: Accept, Jinjer und Korpiklaani</p>')])
        run('known-pair-linebreak',[news('<p>Neu bestätigt: Accept<br>Jinjer</p>')])
        run('unknown-linebreak',[news(f'<p>Neu bestätigt: {alpha}<br>{beta}</p>')])
        run('article-title-approval',[news(generic['content']['rendered'],title='Neue Bands 2027: Weitere Acts bestätigt')],st='news',dec={key:'APPROVED'})
        run('news-only-repeat',[news(f'<p>Neu bestätigt: {alpha}</p>')],st='solo')
        run('feed-gap',lineup=names+[alpha],st='solo')
        run('lineup-and-original-news',[news(f'<p>Neu bestätigt: {alpha}</p>')],lineup=names+[alpha],st='solo')
        run('two-labels-plus-unparsed',[news(f'<p>Neu bestätigt: {alpha}</p><p>Bestätigte Band: {beta}</p><li>Ein weiterer Testname</li>')])
        run('known-variant-multiple',[news('<p>Neu bestätigt: IGELS VS. SHARK</p><p>Neu bestätigt: HÅNDGEMENG</p>')])
        run('year-other',[news(f'<p>Neu bestätigt: {alpha}</p>',title='Neue Bands 2026',i=503) | {'slug':'neue-bands-2026'}])
        run('known-pair-split',[news('<p>Neu bestätigt: Accept</p><p>Neu bestätigt: Jinjer</p>')])
        run('news-different-url',[generic|{'link':'https://www.rockharz-festival.com/neuer-pfad'}],st='news',dec={key:'APPROVED'})
        run('news-restore-original',[generic],st='news',dec={key:'APPROVED'})
        run('two-unknown-and',[news(f'<p>Neu bestätigt: {alpha} und {beta}</p>')])
        run('common-separator-known',[news('<p>Neu bestätigt: Accept / Jinjer</p>')])
        run('typo-real-list',lineup=[n if n.lower()!='grave digger' else 'GRAVE DIIGGER' for n in names])
        run('punctuation-remains-known',[news('<p>Neu bestätigt: Igel vs. Shark</p>')])
        run('combined-title-and-body',[news(f'<p>Neu bestätigt: {alpha}</p>',title=f'Neue Bands 2027: {alpha} und {beta}')])
        run('gwarx',[news('<p>Neu bestätigt: Gwarx</p>')])
        run('headliner-text-year',[news('<p>AMON AMARTH sind Headliner beim ROCKHARZ 2027!</p>',title='HEADLINER-ALARM!')|{'slug':'headliner-alarm'}])
        run('headliner-text-year-ambiguous',[news('<p>Rückblick ROCKHARZ 2026. Headliner beim ROCKHARZ 2027?</p>',title='HEADLINER-ALARM!')|{'slug':'headliner-alarm'}])
        run('no-year',[news('<p>Neu bestätigt: Ein Synthetischer Name</p>',title='Neue Bands')|{'slug':'neue-bands'}])
        run('mixed-existing-new',[news(f'<p>Neu bestätigt: Accept und {alpha}</p>')])
        run('punctuation-known',[news('<p>Neu bestätigt: Accept.</p>')])
        run('missing',[ ],lineup=[n for n in names if n!='Arch Enemy'])
        run('rejected-but-corrected',[news(f'<p>Neu bestätigt: {alpha}</p>')],dec={key:'REJECTED'})
        run('proposal-only',[generic],dec={key:'APPROVED'},proposal=True)
        run('same-after-rejection',[generic],st='rejection',dec={key:'REJECTED'})
        run('title-after-rejection',[news(generic['content']['rendered'],'Bandwelle 2027 – Jinjer')],st='rejection',dec={key:'REJECTED'})

        self.assertEqual(seen, set(expected))

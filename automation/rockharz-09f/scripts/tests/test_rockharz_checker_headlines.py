"""Headline coverage regressions: synthetic examples never modify the approved festival data."""
import json
import sys
import tempfile
import time
import unittest
from copy import deepcopy
from pathlib import Path

HERE = Path(__file__).resolve().parent
ROOT = HERE.parents[1]
sys.path[:0] = [str(HERE), str(HERE.parent)]
import test_rockharz_checker_editorial as editorial
from rockharz_checker.identity import BandIdentityResolver
from rockharz_checker.news import article_revision, headline_needs_review, parse_announcement, review_key
from rockharz_checker.workflow_state import public_state

ALPHA = "Morgenfalter Testkapelle"  # Synthetic only.
BODY = "<p>Neu bestätigt: Accept</p>"
CASE_RESULTS = []
TITLES = [
    ("Neue Bands 2027", False),
    ("Accept für das ROCKHARZ 2027 bestätigt", False),
    ("Neue Bands 2027 – Accept", False),
    ("Neue Bands 2027 – Accept und " + ALPHA, True),
    ("Neue Bands 2027 mit Accept und " + ALPHA, True),
    ("Accept und " + ALPHA + " für das ROCKHARZ 2027 bestätigt", True),
    ("Accept und Jinjer beim ROCKHARZ 2027 bestätigt", True),
    ("Accept und Jinjer – neue Bands 2027", True),
    ("Accept | Jinjer – ROCKHARZ 2027", True),
    ("Neue Bands 2027 – Accept und Jinjer", True),
]


class HeadlineTests(unittest.TestCase):
    # Reuse fixtures and the measured full runner, not the existing test methods.
    setUp = editorial.EditorialTests.setUp
    run_case = editorial.EditorialTests.run_case

    def title_case(self, title, expected, body=BODY, names=("Accept",), resolver=None):
        started = time.perf_counter()
        post = editorial.news(body, title)
        parsed = parse_announcement(post, 2027, "2026-12-13T00:00:00Z", resolver or self.resolver)
        hints = [h for h in parsed.hints if h.severity != "INFO"]
        actual = [b.raw_name for b in parsed.mentions]
        CASE_RESULTS.append(dict(test=self.id(), title=title, expectedReview=expected,
            hints=[h.code for h in hints], recognized=actual, seconds=time.perf_counter() - started))
        self.assertEqual(actual, list(names), "A headline must not create artist mentions")
        self.assertEqual([h.code for h in hints], ["BAND_NEWS_REVIEW"] if expected else [])
        if expected:
            self.assertEqual(review_key(hints[0], 2027), "hint_2027_" + article_revision(post, 2027))
        return parsed

    def test_additional_natural_variants(self):
        titles = [
            "Für das ROCKHARZ 2027 bestätigt: Accept und Jinjer",
            "Beim ROCKHARZ 2027 dabei: Accept sowie Jinjer",
            "Accept / Jinjer — offiziell bestätigt für 2027",
            "Accept &amp; Jinjer – neue Acts für das ROCKHARZ 2027",
            "Accept + Jinjer: neue Bands beim ROCKHARZ 2027",
            "Mit Accept und Jinjer: Neue Bands 2027",
            "ROCKHARZ 2027 mit Accept und Jinjer",
            "Neue Bands mit Accept und Jinjer für das ROCKHARZ 2027",
            "Accept und Jinjer für 2027 – jetzt bestätigt",
            "Accept, Jinjer und Korpiklaani beim ROCKHARZ 2027",
            "Accept und " + ALPHA + " beim Festival 2027",
            "Neue Bands 2027 mit " + ALPHA,
        ]
        for title in titles:
            with self.subTest(title=title):
                self.title_case(title, True)

    def test_aligned_and_generic_variants(self):
        for title in (
            "Neue Bands für das ROCKHARZ 2027", "Bandwelle ROCKHARZ 2027",
            "Weitere Acts 2027", "Line-up 2027", "Neuigkeiten zum ROCKHARZ 2027",
            "Accept – neue Bestätigung für das ROCKHARZ 2027",
            "Für das ROCKHARZ 2027 bestätigt: Accept", "Neue Bands 2027 mit Accept",
            "Mit Accept: Neue Bands 2027", "Accept beim ROCKHARZ 2027 bestätigt",
            "ROCKHARZ 2027: Accept", "Neu bestätigt für 2027: Accept",
        ):
            with self.subTest(title=title):
                self.title_case(title, False)

    def test_aligned_multiple_artists_all_separators(self):
        body = "<p>Neu bestätigt: Accept</p><p>Neu bestätigt: Jinjer</p>"
        for separator in (", ", " / ", " + ", " &amp; ", " und ", " and ", " sowie ", " | "):
            for framing in ("{} für das ROCKHARZ 2027 bestätigt", "Neue Bands 2027 mit {}"):
                title = framing.format("Accept" + separator + "Jinjer")
                with self.subTest(title=title):
                    self.title_case(title, False, body, ("Accept", "Jinjer"))

    def test_punctuation_and_markup(self):
        for dash in ("-", "–", "—", "−", "‐", "‑"):
            for extra in ("", " und Jinjer"):
                title = "<strong>Accept" + extra + "</strong> " + dash + " neue Bands 2027!"
                with self.subTest(title=title):
                    self.title_case(title, bool(extra))

    def test_complete_composite_names_and_framing_words(self):
        for name in ("AC/DC", "Sonne, Mond und Sterne", "Templar & Tonic", "Brot und Rosen",
                     "Eyes + Ears", "Nord | Süd", "Mit Wind", "Für Immer", "Neue Bands",
                     "Bestätigt", "Festival", "Accept und Jinjer"):
            resolver = BandIdentityResolver(self.bands + [{"bandId": "fixture_composite", "name": name}], self.registry)
            body = "<p>Neu bestätigt: " + name + "</p>"
            title = name + " beim ROCKHARZ 2027 bestätigt"
            with self.subTest(name=name):
                self.title_case(title, False, body, (name,), resolver)
                self.title_case(title, True, resolver=resolver)
        # Exact complete body evidence protects unknown compound names too.
        self.assertFalse(headline_needs_review("Mit Wind & Wetter für das ROCKHARZ 2027",
                                               ["Mit Wind & Wetter"], self.resolver))

    def test_alias_diacritics_and_ambiguous_names(self):
        for raw, title in (("Igel vs. Shark", "IGELS VS. SHARK"),
                           ("Håndgemeng", "HANDGEMENG"), ("Skáld", "SKĀLD")):
            with self.subTest(name=raw):
                self.title_case(title + " beim ROCKHARZ 2027 bestätigt", False,
                                "<p>Neu bestätigt: " + raw + "</p>", (raw,))
        for extra in ("Gwarx", "Orn", "IGELS VS. SHARK"):
            self.title_case("Accept und " + extra + " beim ROCKHARZ 2027 bestätigt", True)
        resolver = BandIdentityResolver(self.bands + [{"bandId": "fixture_alias_conflict", "name": "IGELS VS. SHARK"}], self.registry)
        self.assertTrue(headline_needs_review("IGELS VS. SHARK beim ROCKHARZ 2027",
                                             ["Igel vs. Shark"], resolver))

    def test_one_review_for_multiple_unknown_fragments_and_bounded_input(self):
        for title in ("Accept und " + ALPHA + " sowie Abendrot – neue Bands 2027",
                      "Neue Bands 2027 mit Accept und unerklärter Prosa",
                      "Accept " + "Zusatz " * 150 + "ROCKHARZ 2027"):
            self.title_case(title, True)

    def test_title_update_end_to_end_and_repeat(self):
        first = self.run_case("title-aligned", [editorial.news(BODY, TITLES[1][0])], st="title")
        self.assertEqual(first.report_payload["openReviewIds"], [])
        revised = self.run_case("title-extra", [editorial.news(BODY, TITLES[5][0])], st="title")
        key, = revised.report_payload["openReviewIds"]
        self.assertEqual(revised.report_payload["newObservationIds"], [key])
        self.assertEqual(revised.report_payload["changes"], [])
        self.assertIsNone(revised.candidate_dir)
        repeat = self.run_case("title-repeat", [editorial.news(BODY, TITLES[5][0])], st="title")
        self.assertEqual(repeat.report_payload["newObservationIds"], [])
        self.assertEqual(repeat.status.observations[key]["firstSeen"], revised.status.observations[key]["firstSeen"])

    def test_revision_after_approval_or_rejection_preserves_history(self):
        for decision in ("APPROVED", "REJECTED"):
            with self.subTest(decision=decision):
                st = decision.lower()
                original = editorial.news(BODY, TITLES[5][0])
                first = self.run_case(st + "-first", [original], st=st)
                old, = first.report_payload["openReviewIds"]
                accepted = self.run_case(st + "-decision", [original], st=st, dec={old: decision})
                self.assertEqual(accepted.report_payload["openReviewIds"], [])
                changed = editorial.news(BODY, TITLES[6][0])
                next_run = self.run_case(st + "-revised", [changed], st=st, dec={old: decision})
                new, = next_run.report_payload["openReviewIds"]
                self.assertNotEqual(new, old)
                self.assertEqual(next_run.report_payload["newObservationIds"], [new])
                self.assertEqual(next_run.report_payload["changes"], [])
                self.assertIsNone(next_run.candidate_dir)
                self.assertEqual(next_run.status.observations[old]["decision"], decision)
                self.assertEqual(next_run.status.observations[old]["decisionHistory"],
                                 accepted.status.observations[old]["decisionHistory"])
                self.assertFalse(next_run.status.observations[old]["present"])
                self.assertEqual(next_run.status.observations[new]["decision"], "PENDING")
                # Fresh-runner public state retains both identities and decision history.
                state = public_state("checker", next_run.status.to_dict())
                (self.root / (st + ".json")).write_text(json.dumps(state), encoding="utf-8")
                repeat = self.run_case(st + "-again", [changed], st=st, dec={old: decision})
                self.assertEqual(repeat.report_payload["newObservationIds"], [])
                self.assertEqual(repeat.report_payload["openReviewIds"], [new])

    def test_formal_markup_does_not_reopen_approved_title(self):
        original = editorial.news(BODY, TITLES[5][0])
        first = self.run_case("markup-first", [original], st="markup")
        key, = first.report_payload["openReviewIds"]
        formatted = deepcopy(original)
        formatted["title"]["rendered"] = "<b>" + original["title"]["rendered"] + "</b>"
        formatted["content"]["rendered"] = "<div>Neu bestätigt: <strong>Accept</strong></div>"
        result = self.run_case("markup-second", [formatted], st="markup", dec={key: "APPROVED"})
        self.assertEqual(result.report_payload["openReviewIds"], [])
        self.assertEqual(result.report_payload["newObservationIds"], [])
        self.assertEqual(result.status.observations[key]["decision"], "APPROVED")

    def test_all_real_artists_stable_in_aligned_headlines(self):
        before = editorial.hashes(editorial.BASE)
        expected = {name: self.resolver.resolve(name).band_id for name in self.names}
        self.assertEqual(len(expected), 50)
        for name in self.names:
            with self.subTest(name=name):
                self.title_case(name + " für das ROCKHARZ 2027 bestätigt", False,
                                "<p>Neu bestätigt: " + name + "</p>", (name,))
                self.assertEqual(self.resolver.resolve(name).band_id, expected[name])
        self.assertEqual(before, editorial.hashes(editorial.BASE))

    def test_real_three_wave_approvals_in_temporary_register_only(self):
        before = editorial.hashes(editorial.BASE)
        productive = (ROOT / "scripts/rockharz_checker/editorial.json").read_bytes()
        posts = deepcopy(editorial.REAL[0]["data"])
        html = editorial.REAL[1]["data"][0]["content"]["rendered"]
        first = self.run_case("waves-first", posts, raw_bands=html, st="waves")
        keys = first.report_payload["openReviewIds"]
        self.assertEqual(len(keys), 3)
        decisions = {key: "APPROVED" for key in keys}
        for step in range(2):
            result = self.run_case("waves-approved-" + str(step), posts, raw_bands=html, st="waves", dec=decisions)
            self.assertEqual(result.exit_code, 0)
            self.assertEqual(result.report_payload["openReviewIds"], [])
            self.assertEqual(result.report_payload["newObservationIds"], [])
            self.assertEqual(result.report_payload["changes"], [])
            self.assertIsNone(result.candidate_dir)
            self.assertEqual(result.report_payload["knownBandCount"], 50)
            self.assertEqual(result.report_payload["observedBandCount"], 50)
        wave = next(p for p in posts if p["id"] == 81963)
        wave["title"]["rendered"] += " – zusätzlich " + ALPHA
        changed = self.run_case("waves-synthetic-title-change", posts, raw_bands=html, st="waves", dec=decisions)
        self.assertEqual(len(changed.report_payload["openReviewIds"]), 1)
        self.assertEqual(len(changed.report_payload["newObservationIds"]), 1)
        self.assertEqual(changed.report_payload["changes"], [])
        self.assertTrue(all(changed.status.observations[key]["decision"] == "APPROVED" for key in keys))
        self.assertEqual(before, editorial.hashes(editorial.BASE))
        self.assertEqual(productive, (ROOT / "scripts/rockharz_checker/editorial.json").read_bytes())


# Each independent example remains separately visible in unittest and timing reports.
def title_test(index):
    def test(self):
        self.title_case(*TITLES[index])
    return test

for index in range(len(TITLES)):
    setattr(HeadlineTests, "test_independent_title_%02d" % (index + 1), title_test(index))

"""Permanent offline observations, using independently supplied synthetic official responses."""
from copy import deepcopy
from datetime import datetime
import tempfile
import unittest
from pathlib import Path

from time_observer_fixture import Trial, NOW, YEAR_FILE, write, year_file
from rockharz_checker import release_gate as gate, time_observer as rule
from rockharz_checker.berlin_time import instant
from rockharz_checker.monitor_freshness import freshness


class TimeObserverTest(unittest.TestCase):
    def make(self, moves=(15,), *, start="2027-07-07T18:00", parallel=False, unknown=False, **options):
        temp = tempfile.TemporaryDirectory()
        self.addCleanup(temp.cleanup)
        return Trial(Path(temp.name), start, parallel, unknown).monitor(moves, **options)

    def verify(self, t, result, code=None):
        report = t.observe()
        self.assertFalse(report["releaseAuthorized"])
        self.assertTrue(report["simulationOnly"])
        self.assertEqual(result, report["packageResult"], report)
        if code:
            self.assertIn(code, {r["code"] for k in ("changes","events","findings") for r in report[k]}, report)
        return report

    def test_equal_duration_positive_and_negative_offsets(self):
        for minutes in (5,-5,15,-15,30,-30,60,-60,180):
            with self.subTest(minutes=minutes):
                t = self.make((minutes,))
                row = self.verify(t,"AUTO_ELIGIBLE","SHIFT")["events"][0]
                self.assertEqual((minutes,30,30), (row["shiftMinutes"],row["oldDurationMinutes"],row["newDurationMinutes"]))

    def test_after_midnight_stays_on_festival_day(self):
        self.verify(self.make((15,),start="2027-07-08T00:15"),"AUTO_ELIGIBLE")

    def test_east_berlin_clock_change(self):
        self.assertEqual(60, rule.minutes(instant("2027-03-28T01:30"), instant("2027-03-28T03:30")))
        for value in ("2027-03-28T02:05","2027-10-31T02:15","2027-02-31T16:30"):
            with self.assertRaises(ValueError):
                instant(value)

    def test_festival_day_boundary(self):
        t = self.make((30,),start="2027-07-08T05:40",day=True)
        self.verify(t,"MANUAL_REVIEW","DAY")

    def test_duration_changes(self):
        self.verify(self.make(duration=10),"MANUAL_REVIEW","DURATION")

    def test_stage_only_and_combined(self):
        for delta in (0,15):
            self.verify(self.make((delta,),stage="Dark Stage"),"MANUAL_REVIEW","STAGE")

    def test_first_time_is_not_a_shift(self):
        t = self.make(unknown=True)
        self.assertIn("TIME_SHIFT",{c["type"] for c in t.report["changes"]})
        self.verify(t,"MANUAL_REVIEW","FIRST_TIME")

    def test_parallel_stage_permitted_same_stage_blocked(self):
        self.verify(self.make((10,),parallel=True),"AUTO_ELIGIBLE")
        self.verify(self.make((-285,)),"BLOCKED","OVERLAP")

    def test_unchanged_comparison(self):
        self.verify(self.make((0,)),"NO_CHANGE","UNCHANGED")

    def test_multiple_independent_shifts(self):
        t = self.make((15,-20))
        r = self.verify(t,"AUTO_ELIGIBLE")
        self.assertEqual(2,len(r["events"]))
        self.assertEqual(r,t.observe())

    def test_new_band_mixed_with_shifts(self):
        t = self.make((15,-20),extra_artist="Probeband Mischpaket")
        t.witness["declaredOther"] = ["bands.json","id_registry.json","festival/bandIds","festival/eventIds"]
        r = self.verify(t,"MANUAL_REVIEW")
        self.assertEqual(2,sum(e["result"] == "AUTO_ELIGIBLE" for e in r["events"]))
        self.assertIn("NEW_BAND",{c["type"] for c in r["changes"]})

    def test_first_running_order_despite_previous_known_times(self):
        t = self.make()
        t.witness["hadRunningOrder"] = False
        self.verify(t,"MANUAL_REVIEW","FIRST_ORDER")

    def test_unchanged_files_contradict_corrected_source(self):
        t = self.make((0,))
        t.witness["orderHtml"] = t.html.replace("18:00","18:10")
        self.verify(t,"BLOCKED","ORDER")

    def test_mixed_replacement_and_two_shifts(self):
        t = self.make((15,-20),replacement=True)
        t.witness["declaredOther"] = ["bands.json","id_registry.json","festival/bandIds","festival/eventIds"]
        result = self.verify(t,"MANUAL_REVIEW","REPLACEMENT")
        self.assertIn("CANCEL",{c["code"] for c in result["changes"]})
        self.assertEqual(2,sum(e["result"] == "AUTO_ELIGIBLE" for e in result["events"]))

    def test_new_signing_in_real_monitor_candidate(self):
        t = self.make((15,),signing=True)
        t.witness["declaredOther"] = ["id_registry.json","festival/eventIds"]
        self.verify(t,"MANUAL_REVIEW","SIGNING")

    def test_unverified_media_and_hidden_change(self):
        t = self.make()
        bands = gate.read_json(t.candidate/"bands.json")
        image = next(img for b in bands for img in b.get("images") or [] if img.get("localAssetPath"))
        del image["mediaVerification"]
        write(t.candidate/"bands.json",bands)
        t.refresh_candidate_inventory()
        t.witness["declaredOther"] = ["bands.json"]
        t.bind()
        self.verify(t,"BLOCKED","PACKAGE")

    def test_unknown_artist_or_conflicting_hint(self):
        t = self.make()
        t.report["reviewHints"].append({"code":"CONFLICTING_CANCELLATION_NOTICE","severity":"MANUAL_REVIEW"})
        t.bind()
        self.verify(t,"BLOCKED","SOURCE")
        t.report["reviewHints"].pop()
        t.bind()
        t.witness["orderHtml"] = t.html.replace(t.names[t.events[0]["bandId"]],"Unbekannte synthetische Band")
        self.verify(t,"BLOCKED","IDENTITY")

    def test_false_unchanged_after_missing_or_unreadable_running_order(self):
        for html in ("","<p>Geänderte Struktur</p>"):
            t = self.make((0,))
            t.witness["orderHtml"] = html
            self.verify(t,"BLOCKED","ORDER")

    def test_contradictory_validation_or_generation(self):
        t = self.make()
        t.report["validation"]["baselineGuardValid"] = False
        t.bind()
        self.verify(t,"BLOCKED","PACKAGE")
        t.report["validation"]["baselineGuardValid"] = True
        t.report["targetYear"] = 2025
        t.bind()
        self.verify(t,"BLOCKED","IDENTITY")

    def test_unrelated_event_edit_and_different_reported_time(self):
        t = self.make()
        year = gate.read_json(t.candidate/YEAR_FILE)
        year["events"][1]["stage"] = "Dark Stage"
        year_file(t.candidate,year)
        t.refresh_candidate_inventory()
        t.bind()
        self.verify(t,"BLOCKED","UNDECLARED")
        t.report["changes"][0]["oldValue"] = "falscher Bestand"
        t.bind()
        self.verify(t,"BLOCKED","LOG")

    def test_independent_run_selection_and_changed_checkout(self):
        t = self.make()
        for field,value in (("commit","a"*40),("runId",2),("attempt",True),("executedSourceSha256","f"*64)):
            key = t.witness["origin"][field]
            t.witness["origin"][field] = value
            self.verify(t,"BLOCKED","EVIDENCE")
            t.witness["origin"][field] = key
        t.witness["checkoutAfter"] = "0"*64
        self.verify(t,"BLOCKED","EVIDENCE")

    def test_failed_required_request_despite_ok_summary(self):
        t = self.make()
        t.report["sourceRequests"].append({"url":rule.SOURCE_URLS["bands"], "status":503})
        t.bind()
        self.verify(t,"BLOCKED","SOURCE")

    def test_catalog_alias_collision_cannot_be_resolved_by_stage(self):
        t = self.make()
        bands = gate.read_json(t.candidate/"bands.json")
        artist = t.names[t.events[0]["bandId"]]
        other = next(b for b in bands if b["name"] != artist)
        other.setdefault("alternativeNames",[]).append(artist)
        write(t.candidate/"bands.json",bands)
        t.refresh_candidate_inventory()
        t.witness["declaredOther"] = ["bands.json"]
        t.bind()
        self.verify(t,"BLOCKED","IDENTITY")

    def test_collection_sources_require_complete_authenticated_evidence(self):
        for role in ("news", "orderSearch"):
            for problem in ("failed", "conflict", "missing"):
                with self.subTest(role=role, problem=problem):
                    trial = self.make()
                    source = trial.witness["sources"][role]
                    if problem == "failed":
                        # Keep the summary successful but the last actual request failed.
                        trial.report["sourceRequests"].append({"url": source["url"], "status": 503})
                    elif problem == "conflict":
                        trial.witness["conflicts"].append({"role": role, "url": source["url"]})
                    else:
                        del trial.witness["sources"][role]
                    trial.bind()
                    result = self.verify(trial, "BLOCKED", "SOURCE")
                    self.assertNotIn("EVIDENCE", [row["code"] for row in result["findings"]])

    def test_rebound_report_year_and_http_status_require_integers(self):
        t = self.make()
        original = deepcopy(t.report)
        for section, field, invalid, code in (
                (None, "targetYear", 2027.0, "IDENTITY"), (None, "targetYear", True, "IDENTITY"),
                ("sourcesChecked", "status", 200.0, "SOURCE"), ("sourceRequests", "status", 200.0, "SOURCE"),
                ("sourcesChecked", "status", True, "SOURCE"), ("sourceRequests", "status", True, "SOURCE"),
                ("sourcesChecked", "detectedYear", 2027.0, "SOURCE")):
            with self.subTest(section=section, field=field, value=invalid):
                t.report = deepcopy(original)
                row = t.report if section is None else next(
                    item for item in reversed(t.report[section]) if item["url"] == rule.SOURCE_URLS["bands"])
                row[field] = invalid
                t.bind()
                self.verify(t, "BLOCKED", code)

    def test_incomplete_failed_conflicting_sources_and_wrong_slot(self):
        t = self.make()
        original = deepcopy(t.witness)
        for modify, code in ((lambda w:w["sources"].pop("days"),"SOURCE"),
                             (lambda w:w["sources"]["order"].update(complete=False),"SOURCE"),
                             (lambda w:w["sources"]["abc"].update(status=503),"SOURCE"),
                             (lambda w:w.update(conflicts=["Widerspruch"]),"SOURCE"),
                             (lambda w:w.update(orderHtml=""),"ORDER"),
                             (lambda w:w.update(orderHtml=w["orderHtml"]*2),"ORDER"),
                             (lambda w:w.update(orderHtml=w["orderHtml"].replace("18:15","18:16")),"ORDER")):
            t.witness = deepcopy(original)
            modify(t.witness)
            self.verify(t,"BLOCKED",code)

    def test_invalid_source_proof_and_predecessor(self):
        t = self.make()
        for key,val,code in (("reportSha256","0"*64,"EVIDENCE"),("candidateSha256","f"*64,"INVENTORY"),
                             ("sequence",1,"HEAD"),("sequence",True,"HEAD"),("festivalId","rhz-2026","IDENTITY")):
            original = t.witness[key]
            t.witness[key] = val
            self.verify(t,"BLOCKED",code)
            t.witness[key] = original
        t.head = dict(t.head,channel="archive_test")
        self.verify(t,"BLOCKED","HEAD")

    def test_changed_after_observation(self):
        t = self.make()
        (t.candidate/"unexpected.txt").write_bytes(b"fixture")
        self.verify(t,"BLOCKED","INVENTORY")

    def test_tampered_signature_and_no_witness(self):
        t = self.make()
        for envelope in ({},{"body":t.witness,"signature":"AA=="}):
            self.assertEqual("BLOCKED",rule.observe(t.base,t.candidate,t.report,envelope,
                             observer_key=t.public,head=t.head,editorial=t.editorial)["packageResult"])

    def test_rejected_concrete_change(self):
        t = self.make((15,-20))
        key = t.report["changes"][0]["changeId"]
        t.report["editorialDecisions"] = {key:"REJECTED"}
        write(t.editorial,{"schemaVersion":1,"decisions":{key:"REJECTED"}})
        t.bind()
        r = self.verify(t,"BLOCKED","REJECTED")
        self.assertEqual(2,len(r["changes"]))

    def test_declared_profile_and_undeclared_content(self):
        t = self.make()
        bands = gate.read_json(t.candidate/"bands.json")
        bands[0]["logoUrl"] = "https://example.org/synthetic-logo.png"
        write(t.candidate/"bands.json",bands)
        t.refresh_candidate_inventory()
        t.bind()
        self.verify(t,"BLOCKED","UNDECLARED")
        t.witness["declaredOther"] = ["bands.json"]
        self.verify(t,"MANUAL_REVIEW","CONTENT")

    def test_invalid_times_and_ids_even_with_matching_hashes(self):
        t = self.make()
        initial = gate.read_json(t.candidate/YEAR_FILE)
        for field,value in (("startTime","ungültig"),("endTime","2027-07-07T10:00"),
                            ("bandId","band_unbekannt"),("festivalId","rhz-2010"),("dayDate","2027-07-99")):
            year = deepcopy(initial)
            year["events"][0][field] = value
            year_file(t.candidate,year)
            t.refresh_candidate_inventory()
            t.bind()
            self.verify(t,"BLOCKED")

    def test_source_history_cannot_be_substituted(self):
        t = self.make()
        year = gate.read_json(t.candidate/YEAR_FILE)
        year["events"][0]["sources"] = year["events"][0]["sources"][-1:]
        year_file(t.candidate,year)
        t.refresh_candidate_inventory()
        t.bind()
        self.verify(t,"BLOCKED","UNDECLARED")

    def test_cancel_replacement_and_autograph_categories(self):
        t = self.make()
        e = t.events[0]
        for old,new in ((e,dict(e,status="CANCELLED")), (None,dict(e,type="SIGNING")),
                        (dict(e,type="SIGNING"),dict(e,type="SIGNING",endTime="2027-07-07T18:40")),
                        (None,e),(e,dict(e,status="CANCELLED",replacedEventId="synthetic-replacement"))):
            row = rule.event_result(old,new,[],[],"",{}, {},NOW)
            self.assertEqual("MANUAL_REVIEW",row["result"])


    def test_band_source_year(self):
        t = self.make()
        r = t.report
        r["sourcesChecked"][0]["detectedYear"] -= 1
        t.bind()
        self.verify(t, "BLOCKED")

    def test_change_count(self):
        t = self.make()
        r = t.report
        r["changesCount"] += 1
        t.bind()
        self.verify(t, "BLOCKED")

    def test_status_year(self):
        t = self.make()
        r = t.report
        r["status"]["targetYear"] -= 1
        t.bind()
        self.verify(t, "BLOCKED")

    def test_status_candidate_version(self):
        t = self.make()
        r = t.report
        r["status"]["candidateDataVersion"] += 1
        t.bind()
        self.verify(t, "BLOCKED")

    def test_status_success_time(self):
        t = self.make()
        r = t.report
        r["status"]["lastSuccessfulCheckAt"] = "2026-01-01T00:00:00Z"
        t.bind()
        self.verify(t, "BLOCKED")

    def test_absent_observation(self):
        t = self.make()
        r = t.report
        cid = r["changes"][0]["changeId"]
        obs = r["status"]["observations"][cid]
        obs["present"] = False
        t.bind()
        self.verify(t, "BLOCKED")

    def test_missing_observation(self):
        t = self.make()
        r = t.report
        cid = r["changes"][0]["changeId"]
        del r["status"]["observations"][cid]
        t.bind()
        self.verify(t, "BLOCKED")

    def test_different_observation(self):
        t = self.make()
        r = t.report
        cid = r["changes"][0]["changeId"]
        obs = r["status"]["observations"][cid]
        obs["item"]["oldValue"] = None
        t.bind()
        self.verify(t, "BLOCKED")

    def test_rejection_status(self):
        t = self.make()
        r = t.report
        r["status"]["lastResult"] = "EDITORIAL_REJECTION"
        t.bind()
        self.verify(t, "BLOCKED")

    def test_hint_count(self):
        t = self.make()
        r = t.report
        r["reviewHintsCount"] += 1
        t.bind()
        self.verify(t, "BLOCKED")

    def test_different_artist(self):
        t = self.make()
        r = t.report
        cid = r["changes"][0]["changeId"]
        obs = r["status"]["observations"][cid]
        r["changes"][0]["bandName"] = t.names[t.events[1]["bandId"]]
        obs["item"]["bandName"] = r["changes"][0]["bandName"]
        t.bind()
        self.verify(t, "BLOCKED")

    def test_boolean_count(self):
        t = self.make()
        r = t.report
        r["changesCount"] = True
        t.bind()
        self.verify(t, "BLOCKED")

    def test_metadata_count(self):
        t = self.make()
        r = t.report
        r["metadataChangesCount"] = -1
        t.bind()
        self.verify(t, "BLOCKED")

    def test_missing_count(self):
        t = self.make()
        r = t.report
        del r["reviewHintsCount"]
        t.bind()
        self.verify(t, "BLOCKED")

    def test_status_baseline_version(self):
        t = self.make()
        r = t.report
        r["status"]["baselineDataVersion"] = True
        t.bind()
        self.verify(t, "BLOCKED")

    def test_unsigned_report_edit(self):
        t = self.make()
        r = t.report
        r["changesCount"] += 1
        self.verify(t, "BLOCKED", "EVIDENCE")

    def test_artist_spelling(self):
        t = self.make()
        r = t.report
        r["changes"][0]["bandName"] = r["changes"][0]["bandName"].upper()
        t.bind()
        self.verify(t, "AUTO_ELIGIBLE")


    def test_snapshot_digest(self):
        t = self.make()
        t.report["status"]["lastSuccessfulSnapshot"]["candidateDigest"] = "0" * 64
        t.bind()
        self.verify(t, "BLOCKED", "INVENTORY")

    def test_empty_prior_signings(self):
        t = self.make()
        for sources in (t.report["sourcesChecked"], t.report["status"]["lastSuccessfulSnapshot"]["sources"]):
            row = next(s for s in sources if s["url"] == rule.SOURCE_URLS["signings"])
            row.update(detectedYear=t.report["targetYear"] - 1, itemsParsed=0)
        t.bind()
        self.verify(t, "AUTO_ELIGIBLE", "SHIFT")

    def test_unknown_witness_schema(self):
        t = self.make()
        t.witness["schema"] = "unknown"
        t.bind()
        self.verify(t, "BLOCKED", "EVIDENCE")

    def test_legacy_signature_bound_run(self):
        t = self.make()
        t.witness["schema"] = rule.LEGACY_WITNESS_SCHEMA
        t.witness["origin"]["attempt"] += 1
        t.bind()
        self.verify(t, "BLOCKED", "EVIDENCE")


    def change_abc(self, trial, dates):
        for sources in (trial.report["sourcesChecked"], trial.report["status"]["lastSuccessfulSnapshot"]["sources"]):
            next(row for row in sources if row["url"] == rule.SOURCE_URLS["abc"])["datesExtracted"] = dates
        trial.bind()

    def test_abc_interval_conflicts_with_candidate(self):
        t = self.make()
        self.change_abc(t, ["2027-07-08", "2027-07-10"])
        self.verify(t, "BLOCKED", "FESTIVAL_PERIOD")

    def test_abc_invalid_calendar_days(self):
        t = self.make()
        for dates in (["2027-07-32", "2027-07-35"], ["2027-13-01", "2027-13-02"],
                      ["2027-02-29", "2027-03-01"], ["2026-07-07", "2026-07-10"],
                      ["2027-07-10", "2027-07-07"], ["20270707", "2027-07-10"]):
            with self.subTest(dates=dates):
                self.change_abc(t, dates)
                self.verify(t, "BLOCKED", "FESTIVAL_PERIOD")

    def test_abc_incomplete_and_wrong_types(self):
        t = self.make()
        for dates in ([], None, {}, ["2027-07-07"], [True, False], ["", ""], ["2027-07-07", None]):
            with self.subTest(dates=dates):
                self.change_abc(t, dates)
                self.verify(t, "BLOCKED", "FESTIVAL_PERIOD")

    def test_abc_no_published_range(self):
        t = self.make()
        self.change_abc(t, [None, None])
        self.verify(t, "AUTO_ELIGIBLE")

    def test_leap_day_is_a_valid_calendar_date(self):
        edition = {"year": 2028, "startDate": "2028-02-28", "endDate": "2028-02-29"}
        rule.verify_festival_period(["2028-02-28", "2028-02-29"], edition)

    def test_declared_festival_range_change_and_pending_metadata(self):
        with tempfile.TemporaryDirectory() as work:
            t = Trial(Path(work))
            previous = gate.read_json(t.base / YEAR_FILE)
            previous["startDate"] = "2027-07-06"
            year_file(t.base, previous)
            t.head["sha256"] = rule.fingerprint(gate.files(t.base))
            t.monitor()
            candidate = gate.read_json(t.candidate / YEAR_FILE)
            if previous["sources"] != candidate["sources"]:
                t.witness["declaredOther"] = ["festival/sources"]
            self.verify(t, "MANUAL_REVIEW", "CONTENT")
            meta = next(m for m in t.report["metadataChanges"] if m["field"] == "startDate")
            t.report["openReviewIds"].remove(meta["changeKey"])
            t.bind()
            self.verify(t, "BLOCKED", "OPEN_REVIEWS")

    def test_pending_time_missing_from_open_reviews(self):
        t = self.make()
        t.report["openReviewIds"].clear()
        t.bind()
        self.verify(t, "BLOCKED", "OPEN_REVIEWS")

    def test_duplicate_open_review_ids(self):
        t = self.make()
        t.report["openReviewIds"] *= 2
        t.bind()
        self.verify(t, "BLOCKED", "OPEN_REVIEWS")

    def test_approved_change_is_closed(self):
        t = self.make()
        key = t.report["changes"][0]["changeId"]
        t.report["editorialDecisions"] = {key: "APPROVED"}
        write(t.editorial, {"schemaVersion": 1, "decisions": {key: "APPROVED"}})
        t.report["status"]["observations"][key]["decision"] = "APPROVED"
        t.bind()
        self.verify(t, "BLOCKED", "OPEN_REVIEWS")
        t.report["openReviewIds"].clear()
        t.bind()
        self.verify(t, "AUTO_ELIGIBLE")

    def test_current_and_retained_pending_article_hint(self):
        t = self.make(replacement=True)
        t.witness["declaredOther"] = ["bands.json", "id_registry.json", "festival/bandIds", "festival/eventIds"]
        hint = next(h for h in t.report["reviewHints"] if h["code"] == "BAND_NEWS_REVIEW")
        key = hint["observationId"]
        t.report["openReviewIds"].remove(key)
        t.bind()
        self.verify(t, "BLOCKED", "OPEN_REVIEWS")
        t.report["reviewHints"].remove(hint)
        t.report["reviewHintsCount"] -= 1
        t.report["retainedObservationIds"] = [key]
        t.bind()
        self.verify(t, "BLOCKED", "OPEN_REVIEWS")
        t.report["openReviewIds"].append(key)
        t.bind()
        self.verify(t, "MANUAL_REVIEW")
        del t.report["status"]["lastSuccessfulSnapshot"]["newsArticles"][str(hint["details"]["postId"])]
        t.bind()
        self.verify(t, "BLOCKED", "OPEN_REVIEWS")


    def test_unknown_extra_hint_requires_review(self):
        t = self.make()
        t.report["openReviewIds"].append("hint_external_notice")
        t.bind()
        self.verify(t, "MANUAL_REVIEW", "PENDING")

    def test_unknown_concrete_review_is_blocked(self):
        t = self.make()
        t.report["openReviewIds"].append("chg_rhz_2027_v2_time_shift_deadbeef1234")
        t.bind()
        self.verify(t, "BLOCKED", "OPEN_REVIEWS")

    def test_stale_review_cannot_substitute_for_current_review(self):
        t = self.make()
        old_key = "hint_2027_" + "a" * 64
        t.report["status"]["observations"][old_key] = dict(year=2027, present=False, decision="PENDING")
        t.report["openReviewIds"].append(old_key)
        t.bind()
        self.verify(t, "BLOCKED", "OPEN_REVIEWS")


    def test_retained_ids_require_a_list(self):
        t = self.make()
        for value in ("", {}, [False]):
            with self.subTest(value=value):
                t.report["retainedObservationIds"] = value
                t.bind()
                self.verify(t, "BLOCKED", "OPEN_REVIEWS")


class FreshnessTest(unittest.TestCase):
    def test_manual_recovery_does_not_hide_automatic_outage(self):
        rows = [dict(event="schedule",result="success",completeSources=True,completedAt="2026-12-13T21:59:00Z"),
                dict(event="schedule",result="failure",completeSources=False,completedAt="2026-12-14T11:40:00Z"),
                dict(event="workflow_dispatch",result="success",completeSources=True,completedAt="2026-12-14T11:59:00Z")]
        for season in ("offseason","preparation","festival"):
            r = freshness(NOW,season,rows,last_change="2026-12-12T10:00:00Z")
            self.assertEqual(("RECENT","STALE"),(r["sourceFreshness"],r["automaticFreshness"]))
            self.assertEqual(rows[1]["completedAt"],r["lastFailedAttempt"])
            self.assertIsNone(r["lastUserAdoption"])

    def test_season_cutoffs_and_unknown(self):
        for season,when in (("offseason","00:00"),("preparation","10:00"),("festival","11:30")):
            row = dict(event="schedule",result="success",completeSources=True,completedAt=f"2026-12-14T{when}:00Z")
            self.assertEqual("STALE",freshness(NOW,season,[row])["sourceFreshness"])
            row["completeSources"] = False
            self.assertEqual("UNKNOWN",freshness(NOW,season,[row])["sourceFreshness"])
        self.assertEqual("UNKNOWN",freshness(NOW,"festival",[])["automaticFreshness"])

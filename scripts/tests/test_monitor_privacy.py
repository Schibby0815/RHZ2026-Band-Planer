"""Synthetic disclosures and a separate minimal public view. No GitHub or external sources."""
import base64
from contextlib import contextmanager, redirect_stderr, redirect_stdout
import io
import json
from pathlib import Path
import subprocess
import sys
import tempfile
import warnings
import zlib
import unittest
from unittest.mock import Mock, patch
from urllib.parse import quote
from zipfile import ZipFile

import time_observer_fixture as fixtures
import monitor_privacy_fixture as lab
from rockharz_checker import band_research, release_site, reporter, workflow_state as state
from rockharz_checker.models import CheckerStatus


STAMP = "2027-07-07T08:15:00Z"
SUMMER = "Festival 2027 · Geprüft am 7. Juli um 10:15 Uhr (MESZ)"
WINTER = "Festival 2027 · Geprüft am 14. Dezember 2026 um 13:00 Uhr (MEZ)"
UNAVAILABLE_TEXT = "Das aktuelle Prüfergebnis ist nicht verfügbar. Ob der Spielplan noch stimmt, ist unklar."
KEY = "hint_2027_" + "a" * 64
MARK = {k: "PROBE_" + k.upper() + "_Ü" for k in (
    "band", "description", "source", "research", "spotify", "rights", "error", "nested", "filename",
    "path", "url", "candidate", "editorial", "signature", "restore", "stderr", "stdout")}
URL = "https://example.invalid/festival?probe=" + quote(MARK["url"])
GOOD = {"unchanged": "NO_CHANGE", "shift": "AUTO_ELIGIBLE", "band": "MANUAL_REVIEW",
        "spotify": "MANUAL_REVIEW", "image": "MANUAL_REVIEW", "partial": "MANUAL_REVIEW",
        "conflict": "BLOCKED", "fetch": "BLOCKED"}


def sample(kind):
    result = {"unchanged": "NO_CHANGES", "partial": "MANUAL_SOURCE_REVIEW",
              "fetch": "ERROR_BASELINE_PRESERVED"}.get(kind, "CHANGES_DETECTED_CANDIDATE_VALID")
    status = CheckerStatus(last_check_at=STAMP, last_successful_check_at=STAMP, target_year=2027,
                           last_result=result, last_successful_snapshot={"checkedAt": STAMP})
    report = reporter.build_report_payload(status, dry_run=True)
    report["openReviewIds"] = []
    report["sourcesChecked"] = [{"name": MARK["source"], "url": URL}]
    report["private"] = {"unknown": [{"text": MARK["nested"], "path": "lab/" + MARK["path"]}],
                         "signature": MARK["signature"], "restore": MARK["restore"]}
    report["editorialDecisions"] = {KEY: {"note": MARK["editorial"]}}
    if kind not in ("unchanged", "partial", "fetch"):
        typ = {"shift": "TIME_CHANGE", "band": "NEW_BAND", "spotify": "PROFILE",
               "image": "MEDIA", "conflict": "TIME_CHANGE"}[kind]
        report.update(changesCount=1, openReviewIds=[KEY], changes=[{
            "category": "Test", "type": typ, "bandName": MARK["band"], "eventId": "event_lab",
            "oldValue": "18:00", "newValue": "18:15", "detectedAt": STAMP,
            "source": {"sourceName": MARK["source"], "url": URL}}])
    if kind == "partial":
        report.update(openReviewIds=[KEY], reviewHintsCount=1, reviewHints=[
            {"code": "RUNNING_ORDER_MANUAL", "message": MARK["error"], "severity": "WARNING"}])
    if kind == "fetch":
        report["error"] = MARK["error"]
        report["status"]["lastSuccessfulCheckAt"] = "2027-07-07T07:15:00Z"
    if kind == "conflict":
        report["sourcesChecked"].append({"name": "Zweite Testquelle", "start": "18:30"})
    return report


def decision(report, code):
    return dict(ruleVersion=lab.VERSION, simulationOnly=True, releaseAuthorized=False,
                reportSha256=lab.fingerprint(report), packageResult=code)


def proposals():
    return {"updatedAt": STAMP, "proposals": {"band_lab": {
        "bandId": "band_lab", "bandName": MARK["band"], "status": "PENDING_REVIEW",
        "researchedAt": STAMP, "proposedProfile": {"name": MARK["research"],
        "description": MARK["description"], "spotifyUrl": URL, "spotifyId": MARK["spotify"]},
        "imageResearch": {"status": "PENDING_RIGHTS_CLEARANCE", "note": MARK["rights"]}}}}


def private_worker(kind):
    def work(directory):
        report = sample(kind)
        (directory / "change_report.json").write_text(json.dumps(report), encoding="utf-8")
        (directory / "change_report.md").write_text(reporter.render_markdown_report(report), encoding="utf-8")
        (directory / "change_report.tmp").write_text(MARK["restore"], encoding="utf-8")
        store = proposals()
        (directory / "band_research_proposals.json").write_text(json.dumps(store), encoding="utf-8")
        (directory / "band_research_report.md").write_text(band_research.render_research_report_markdown(store),
                                                            encoding="utf-8")
        candidate = directory / "candidate_package"
        candidate.mkdir()
        (candidate / (MARK["filename"] + ".json")).write_text(MARK["candidate"], encoding="utf-8")
        print(MARK["stdout"])
        import sys
        print(MARK["stderr"], file=sys.stderr)
        return report, decision(report, GOOD[kind])
    return work


class DiagnosticProbe(Exception):
    """Test double for a library exception whose text conversion is observable."""
    def __str__(self):
        return self.args[0]()


def format_worker(mode, calls):
    def formatter():
        calls.append(mode)
        if mode in ("warning", "warning_as_error"):
            warnings.warn(MARK["error"], RuntimeWarning)
        elif mode == "raises":
            raise ValueError(MARK["error"])
        else:
            stream = sys.stdout if mode == "stdout" else sys.stderr
            print(MARK["error"], file=stream)
        return "Testdiagnose"

    def worker(_):
        error = DiagnosticProbe(formatter)
        if mode == "nested_exit":
            raise SystemExit(error)
        raise error
    return worker


@contextmanager
def faulty_log(filename, operation):
    open_file = Path.open

    @contextmanager
    def open_log(path, *args, **kwargs):
        if operation == "open":
            print(MARK["path"], file=sys.stderr)
            raise PermissionError("Testlog nicht verfügbar")
        with open_file(path, *args, **kwargs) as stream:
            log = Mock(wraps=stream)
            if operation == "write":
                log.write.side_effect = OSError("Fehler beim Testschreiben")
            try:
                yield log
            finally:
                if operation == "close":
                    print(MARK["path"], file=sys.stderr)
                    raise RuntimeError("Fehler beim Testabschluss")

    def choose(path, *args, **kwargs):
        if path.name == filename:
            return open_log(path, *args, **kwargs)
        return open_file(path, *args, **kwargs)

    with patch.object(Path, "open", choose):
        yield


class PrivacyTests(unittest.TestCase):
    def setUp(self):
        temp = tempfile.TemporaryDirectory()
        self.addCleanup(temp.cleanup)
        self.root = Path(temp.name)

    def simulate(self, worker, trigger="schedule"):
        run = Path(tempfile.mkdtemp(dir=self.root))
        out, err = io.StringIO(), io.StringIO()
        with redirect_stdout(out), redirect_stderr(err):
            delivery = lab.simulate(run, worker, trigger)
        self.assertEqual((out.getvalue(), err.getvalue()), ("", ""))
        return run, delivery

    def assert_public(self, run, delivery, code, changes=0, reviews=0, trigger="schedule", stamp=STAMP, local_time=SUMMER):
        self.assertEqual(delivery.workflow_output, "status=" + code)
        self.assertEqual(delivery.stderr, "")
        self.assertEqual(delivery.comments, ())
        self.assertEqual(delivery.stdout, delivery.summary)
        self.assertEqual(delivery.issue, delivery.summary)
        visible = delivery.stdout + delivery.workflow_output
        if code == "unavailable":
            self.assertIsNone(delivery.artifact)
            self.assertEqual(delivery.summary, UNAVAILABLE_TEXT)
        else:
            self.assertEqual(list((run / "public").iterdir()), [delivery.artifact])
            self.assertEqual(delivery.artifact.name, "monitor-status.zip")
            with ZipFile(delivery.artifact) as archive:
                self.assertEqual(archive.namelist(), ["status.json"])
                self.assertEqual(archive.comment, b"")
                self.assertEqual(archive.getinfo("status.json").extra, b"")
                raw = archive.read("status.json").decode("ascii")
            expected = {"outcome": code, "festivalYear": 2027, "checkedAt": stamp,
                        "changes": changes, "openReviews": reviews, "trigger": trigger}
            self.assertEqual(json.loads(raw), expected)
            wording = {
                "unchanged": "Beim Abgleich des Spielplans wurden keine Änderungen festgestellt.",
                "changed": ("Eine Änderung wurde erkannt. Ob sie schon veröffentlicht ist, geht aus dieser Prüfung nicht hervor."
                            if changes == 1 else
                            "Es wurden Änderungen erkannt. Ob sie schon veröffentlicht sind, geht aus dieser Prüfung nicht hervor."),
                "review": "Die Redaktion muss die Angaben prüfen.",
            }
            manual = " · Manuell gestartet" if trigger == "workflow_dispatch" else ""
            self.assertEqual(delivery.summary, f"{wording[code]} {local_time}{manual}")
            visible += raw + delivery.artifact.name
        for marker in MARK.values():
            for representation in (marker, quote(marker), json.dumps(marker)[1:-1],
                                   base64.b64encode(marker.encode()).decode()):
                self.assertNotIn(representation, visible)

    def case(self, kind, expected, changes=0, reviews=0):
        run, delivery = self.simulate(private_worker(kind))
        self.assert_public(run, delivery, expected, changes, reviews)
        return run

    def test_complete_comparison_without_changes(self):
        self.case("unchanged", "unchanged")

    def test_eligible_shift_count_with_open_decision(self):
        self.case("shift", "changed", 1, 1)

    def test_unknown_band_remains_private(self):
        self.case("band", "review", 1, 1)

    def test_unverified_spotify_mapping(self):
        self.case("spotify", "review", 1, 1)

    def test_image_without_rights(self):
        self.case("image", "review", 1, 1)

    def test_conflicting_sources(self):
        self.case("conflict", "unavailable")

    def test_partial_running_order_requires_review(self):
        self.case("partial", "review", 0, 1)

    def test_required_source_failure(self):
        self.case("fetch", "unavailable")

    def test_invalid_inputs_never_become_no_change(self):
        for field, value in (("targetYear", True), ("targetYear", 2027.0), ("changesCount", "0"),
                             ("changesCount", False), ("changes", {}), ("reviewHints", ["raw"]),
                             ("openReviewIds", [None]), ("openReviewIds", [KEY, KEY]),
                             ("openReviewIds", ["a" * 161]), ("metadataChangesCount", 10001)):
            with self.subTest(field=field, value=value):
                r = sample("unchanged")
                r[field] = value
                run, d = self.simulate(lambda _: (r, decision(r, "NO_CHANGE")))
                self.assert_public(run, d, "unavailable")
        for value in (MARK["error"], "2027-02-29T08:15:00Z", "2027-07-07T08:15:00Z\nprivate"):
            r = sample("unchanged")
            r["status"]["lastCheckAt"] = value
            run, d = self.simulate(lambda _: (r, decision(r, "NO_CHANGE")))
            self.assert_public(run, d, "unavailable")

    def test_unknown_fields_encoded_content_and_nested_lists(self):
        r = sample("unchanged")
        raw = json.dumps(proposals(), ensure_ascii=True).encode()
        r.update(public={"outcome": MARK["nested"]}, issueBody=base64.b64encode(raw).decode(),
                 compressedExtra=base64.b64encode(zlib.compress(raw)).decode(),
                 jobSummary=f"[{MARK['source']}]({URL})", comments=[{"labels": [MARK["signature"]]}])
        run, d = self.simulate(lambda _: (r, decision(r, "NO_CHANGE")))
        self.assert_public(run, d, "unchanged")

    def test_report_writer_failure_is_private(self):
        with patch.object(reporter, "render_markdown_report", side_effect=ValueError(MARK["error"])):
            run, d = self.simulate(private_worker("band"))
        self.assert_public(run, d, "unavailable")
        self.assertIn(MARK["error"], (run / "private/failure.txt").read_text(encoding="utf-8"))
        self.assertTrue((run / "private/change_report.json").is_file())
        self.assertFalse((run / "public").exists())

    def test_projection_or_archive_write_failure(self):
        def partial(stage, _):
            (stage / "monitor-status.zip").write_bytes(MARK["candidate"].encode())
            raise OSError(MARK["path"])
        with patch.object(lab, "pack", side_effect=partial):
            run, d = self.simulate(private_worker("shift"))
        self.assert_public(run, d, "unavailable")
        self.assertFalse((run / "public").exists())

    def test_cancelled_run_and_stale_directory_are_not_uploaded(self):
        def cancel(folder):
            (folder / "change_report.bak").write_text(MARK["path"], encoding="utf-8")
            raise KeyboardInterrupt(MARK["error"])
        run = self.root / "aborted"
        run.mkdir()
        self.assert_public(run, lab.simulate(run, cancel), "unavailable")
        self.assertFalse((run / "public").exists())
        stale = run / "public"
        stale.mkdir()
        (stale / "monitor-status.zip").write_bytes(b"old")
        self.assert_public(run, lab.simulate(run, private_worker("shift")), "unavailable")

    def test_checkpoint_error_is_a_fixed_public_failure(self):
        for failure in ("save", "restore"):
            def fail(_):
                raise OSError(failure + MARK["restore"])
            run, d = self.simulate(fail)
            self.assert_public(run, d, "unavailable")

    def test_manual_recovery_does_not_claim_scheduler_recovery(self):
        self.case("fetch", "unavailable")
        run, d = self.simulate(private_worker("unchanged"), "workflow_dispatch")
        self.assert_public(run, d, "unchanged", trigger="workflow_dispatch")
        self.assertTrue(d.summary.endswith(" · Manuell gestartet"))

    def test_raw_candidate_and_legacy_upload_paths_positive_control(self):
        run = self.case("shift", "changed", 1, 1)
        p = run / "private"
        files = sorted(x.name for x in p.glob("change_report.*"))
        self.assertEqual(files, ["change_report.json", "change_report.md", "change_report.tmp"])
        self.assertEqual(json.loads((p / files[0]).read_bytes())["changes"][0]["bandName"], MARK["band"])
        self.assertIn(MARK["band"], (p / files[1]).read_text(encoding="utf-8"))
        self.assertIn(MARK["research"], (p / "band_research_report.md").read_text(encoding="utf-8"))
        store = json.loads((p / "band_research_proposals.json").read_bytes())
        self.assertEqual(store["proposals"]["band_lab"]["imageResearch"]["note"], MARK["rights"])
        [member] = (p / "candidate_package").iterdir()
        self.assertIn(MARK["filename"], member.name)
        self.assertEqual(member.read_text(encoding="utf-8"), MARK["candidate"])
        log = (p / "diagnostics.txt").read_text(encoding="utf-8")
        self.assertIn(MARK["stdout"], log)
        self.assertIn(MARK["stderr"], log)

    def test_unresolved_selection_conflict_stays_private(self):
        from comparison_selection_fixture import Hold
        def worker(_):
            raise Hold("IDENTITY_CONFLICT " + MARK["editorial"])
        run, d = self.simulate(worker)
        self.assert_public(run, d, "unavailable")
        self.assertIn("IDENTITY_CONFLICT", (run / "private/failure.txt").read_text(encoding="utf-8"))

    def test_previous_public_festival_information_remains_separate(self):
        served = self.root / "previously-served"
        served.mkdir()
        approved = b'{"band":"Festivalprobe", "start":"18:00"}'
        (served / "festival.json").write_bytes(approved)
        self.case("shift", "changed", 1, 1)
        self.assertEqual((served / "festival.json").read_bytes(), approved)
        # Existing release channel builds its file inventory from checkpointed generations.
        files = release_site.inventory([{"sequence": 2, "files": {"festival.json": "demo-hash"}}])
        self.assertEqual(set(files), {"data/festival.json", "packages/2/data/festival.json"})

    def test_decision_is_bound_to_report_and_simulation(self):
        r = sample("shift")
        for overrides in ({"reportSha256": "0"*64}, {"releaseAuthorized": True},
                          {"simulationOnly": 1}, {"ruleVersion": MARK["signature"]}):
            run, d = self.simulate(lambda _: (r, dict(decision(r, "AUTO_ELIGIBLE"), **overrides)))
            self.assert_public(run, d, "unavailable")

    def test_actual_monitor_and_v3_feed_the_projection(self):
        for move, outcome in ((0, "unchanged"), (15, "changed")):
            with self.subTest(move=move):
                def real(private):
                    trial = fixtures.Trial(private).monitor((move,))
                    return trial.report, trial.observe()
                run, d = self.simulate(real)
                self.assert_public(run, d, outcome, int(bool(move)), int(bool(move)),
                                   stamp=fixtures.NOW, local_time=WINTER)

    def test_multiple_independent_changes_use_plural(self):
        def worker(private):
            trial = fixtures.Trial(private).monitor((15, -20))
            return trial.report, trial.observe()

        run, d = self.simulate(worker)
        self.assert_public(run, d, "changed", 2, 2, stamp=fixtures.NOW, local_time=WINTER)

    def test_first_running_order_without_open_decision(self):
        def worker(private):
            trial = fixtures.Trial(private).monitor((0,))
            trial.witness["hadRunningOrder"] = False
            return trial.report, trial.observe()

        run, d = self.simulate(worker)
        self.assert_public(run, d, "review", 0, 0, stamp=fixtures.NOW, local_time=WINTER)

    def test_metadata_only_uses_combined_count_and_supplied_classification(self):
        # Isolierte Projektion. Die Einstufung liefert der private Prüfer.
        report = sample("shift")
        report.update(changes=[], changesCount=0, metadataChangesCount=1,
                      metadataChanges=[{"field": "startDate", "oldValue": MARK["nested"]}])
        for classification, outcome in (("MANUAL_REVIEW", "review"), ("AUTO_ELIGIBLE", "changed")):
            with self.subTest(classification=classification):
                run, d = self.simulate(lambda _: (report, decision(report, classification)))
                self.assert_public(run, d, outcome, 1, 1)

    def test_manual_success_does_not_clear_stale_schedule(self):
        from rockharz_checker.monitor_freshness import freshness
        runs = [
            dict(event="schedule", result="success", completeSources=True, completedAt="2027-07-07T07:45:00Z"),
            dict(event="schedule", result="failure", completeSources=False, completedAt="2027-07-07T08:00:00Z"),
            dict(event="workflow_dispatch", result="success", completeSources=True, completedAt=STAMP),
        ]
        state = freshness(STAMP, "festival", runs)
        self.assertEqual((state["sourceFreshness"], state["automaticFreshness"]), ("RECENT", "STALE"))
        for kind, code in (("shift", "changed"), ("band", "review")):
            with self.subTest(code=code):
                run, d = self.simulate(private_worker(kind), "workflow_dispatch")
                self.assert_public(run, d, code, 1, 1, "workflow_dispatch")

    def test_berlin_clock_transitions_and_calendar_boundaries(self):
        for stamp, expected in (
            ("2027-03-28T00:59:59Z", "28. März um 01:59 Uhr (MEZ)"),
            ("2027-03-28T01:00:00Z", "28. März um 03:00 Uhr (MESZ)"),
            ("2027-10-31T00:59:59Z", "31. Oktober um 02:59 Uhr (MESZ)"),
            ("2027-10-31T01:00:00Z", "31. Oktober um 02:00 Uhr (MEZ)"),
            ("2027-10-31T00:15:00Z", "31. Oktober um 02:15 Uhr (MESZ)"),
            ("2027-10-31T01:15:00Z", "31. Oktober um 02:15 Uhr (MEZ)"),
            ("2027-07-07T22:00:00Z", "8. Juli um 00:00 Uhr (MESZ)"),
            ("2026-12-31T23:15:00Z", "1. Januar um 00:15 Uhr (MEZ)"),
            ("2027-12-31T23:15:00Z", "1. Januar 2028 um 00:15 Uhr (MEZ)"),
        ):
            with self.subTest(stamp=stamp):
                report = sample("unchanged")
                report["status"].update(lastCheckAt=stamp, lastSuccessfulCheckAt=stamp)
                report["status"]["lastSuccessfulSnapshot"]["checkedAt"] = stamp
                report["timestamps"].update(lastCheck=stamp, lastSuccessfulCheck=stamp)
                run, d = self.simulate(lambda _: (report, decision(report, "NO_CHANGE")))
                self.assert_public(run, d, "unchanged", stamp=stamp,
                                   local_time="Festival 2027 · Geprüft am " + expected)

    def test_berlin_conversion_failure_is_private(self):
        with patch.object(lab, "ZoneInfo", side_effect=ValueError(MARK["path"])):
            run, d = self.simulate(private_worker("shift"), "workflow_dispatch")
        self.assert_public(run, d, "unavailable")
        self.assertFalse((run / "public").exists())

    def test_inconsistent_success_timestamp_never_appears(self):
        report = sample("unchanged")
        report["timestamps"]["lastCheck"] = "2027-07-07T08:14:59Z"
        run, d = self.simulate(lambda _: (report, decision(report, "NO_CHANGE")))
        self.assert_public(run, d, "unavailable")
        self.assertFalse((run / "public").exists())

    def test_existing_checkpoint_inline_and_comment_blocks_can_restore_privately(self):
        issue = {"title": state.TITLE, "locked": True, "body": state.EMPTY, "comments": 0}
        comments = {}

        def local_api(method, route, payload=None):
            if method == "PATCH":
                issue.update(payload)
            if method == "POST":
                cid = len(comments) + 1
                issue["comments"] = cid
                comments[cid] = dict(payload, id=cid, user={"login": "github-actions[bot]"},
                                     issue_url="https://example.invalid/repos/test/lab/issues/1")
                return {"id": cid}
            if "/comments?" in route:
                return list(comments.values())
            if "/comments/" in route:
                return comments[int(route.rsplit("/", 1)[1])]
            return issue.copy()

        checkpoint = state.IssueCheckpoint("test/lab", "1", request=local_api)
        old = self.root / "private-checkpoint"
        checkpoint.restore(old)
        observations = {"hint_2027_" + format(i, "064x"): dict(firstSeen=STAMP, year=2027, present=True,
                        decision="REJECTED", decisionHistory=[{"from":"PENDING", "to":"REJECTED", "at":STAMP}])
                        for i in range(220)}
        checker = dict(sample("unchanged")["status"], observations=observations, newestNewsId=55)
        research = proposals()
        research["proposals"]["band_lab"]["review"] = {"status": "UNREVIEWED", "note": MARK["editorial"]}
        for filename, value in (("checker_status.json", checker), ("band_research_proposals.json", research)):
            (old / filename).write_bytes(state.encode(value))
        checkpoint.save(old)
        _, _, index = issue["body"].split("\n", 2)
        entries = json.loads(index)
        self.assertIn("inline", entries["research"]["blocks"][0])
        self.assertGreater(len(comments), 0)
        raw = b"".join(base64.b64decode(comments[c["comment"]]["body"], validate=True)
                       for c in entries["history"]["blocks"])
        self.assertEqual(json.loads(raw), observations)
        reduced = json.loads(base64.b64decode(entries["research"]["blocks"][0]["inline"], validate=True))
        self.assertTrue(reduced["proposals"]["band_lab"]["retryProtected"])
        self.assertNotIn(MARK["editorial"], str(reduced))
        restored = self.root / "fresh-private-state"
        checkpoint.restore(restored)
        self.assertEqual(json.loads((restored / "checker_status.json").read_bytes()),
                         state.public_state("checker", checker))
        self.assertEqual(json.loads((restored / "band_research_proposals.json").read_bytes()), reduced)
        # Re-observing a restored decision must not turn it into a new notification.
        from rockharz_checker.editorial import record_observations
        saved = CheckerStatus.from_dict(json.loads((restored / "checker_status.json").read_bytes()))
        keep = next(iter(observations))
        decisions = {key: item["decision"] for key, item in observations.items()}
        _, new_keys, _ = record_observations(saved, [{"changeKey": keep}], decisions, 2027, STAMP)
        self.assertFalse(new_keys)
        self.assertEqual(saved.observations[keep]["decision"], "REJECTED")
        original = issue["body"]
        checkpoint.save(restored)
        self.assertEqual(issue["body"], original)
        comments[1]["body"] = "broken"
        with self.assertRaises(ValueError):
            checkpoint.restore(self.root / "damaged")
        self.assertFalse((self.root / "damaged").exists())
        self.case("unchanged", "unchanged")

    def test_real_cli_error_stream_and_optional_research_warning(self):
        from types import SimpleNamespace
        import check_rockharz_data as cli
        status = CheckerStatus(last_result="ERROR_BASELINE_PRESERVED", last_error=MARK["error"])
        result = SimpleNamespace(status=status, report_payload={}, report_md_path=MARK["path"], report_json_path=None,
                                 candidate_dir=None, research_report_path=None, research_warning=MARK["research"],
                                 status_path=None, exit_code=1)
        def worker(_):
            with patch.object(cli, "execute_check", return_value=result):
                if cli.main(["--dry-run"]):
                    raise ValueError("Abruf fehlgeschlagen")
        run, d = self.simulate(worker)
        self.assert_public(run, d, "unavailable")
        log = (run / "private/diagnostics.txt").read_text(encoding="utf-8")
        for key in ("error", "research", "path"):
            self.assertIn(MARK[key], log)

    def test_completed_writer_with_extra_file_or_corrupt_archive_fails_closed(self):
        real_pack = lab.pack
        for defect in ("extra", "modified"):
            def bad_pack(stage, content):
                real_pack(stage, content)
                name = "change_report.bak" if defect == "extra" else "monitor-status.zip"
                with (stage / name).open("ab") as stream:
                    stream.write(MARK["signature"].encode())
            with self.subTest(defect=defect), patch.object(lab, "pack", side_effect=bad_pack):
                run, d = self.simulate(private_worker("band"))
                self.assert_public(run, d, "unavailable")
                self.assertFalse((run / "public").exists())

    def test_public_summary_failure_after_private_assembly(self):
        original = lab.message
        def fail_success(status, artifact=None):
            if artifact is not None:
                raise ValueError(MARK["path"])
            return original(status, artifact)
        with patch.object(lab, "message", side_effect=fail_success):
            run, d = self.simulate(private_worker("unchanged"))
            self.assert_public(run, d, "unavailable")
            self.assertFalse((run / "public").exists())

    def test_controlled_process_exit_does_not_expose_exception_text(self):
        def stop(_):
            raise SystemExit(MARK["signature"])
        run, d = self.simulate(stop)
        self.assert_public(run, d, "unavailable")
        self.assertIn(MARK["signature"], (run / "private/failure.txt").read_text(encoding="utf-8"))

    def verify_formatter(self, mode):
        calls = []
        with warnings.catch_warnings(record=True) as caught:
            warnings.simplefilter("error" if mode == "warning_as_error" else "always")
            run, delivery = self.simulate(format_worker(mode, calls))
        self.assert_public(run, delivery, "unavailable")
        self.assertEqual(calls, [])
        self.assertEqual(caught, [])
        self.assertEqual((run / "private/failure.txt").read_text(encoding="utf-8"), lab.NO_DIAGNOSTIC)
        self.assertFalse((run / "public").exists())

    def test_diagnostic_stderr_formatter(self):
        self.verify_formatter("stderr")

    def test_diagnostic_stdout_formatter(self):
        self.verify_formatter("stdout")

    def test_diagnostic_warning_formatter(self):
        self.verify_formatter("warning")

    def test_diagnostic_warning_as_exception(self):
        self.verify_formatter("warning_as_error")

    def test_diagnostic_secondary_formatting_error(self):
        self.verify_formatter("raises")

    def test_diagnostic_nested_controlled_exit(self):
        self.verify_formatter("nested_exit")

    def test_private_simple_literal_diagnostic_and_fresh_success(self):
        def worker(_):
            raise ValueError(MARK["error"])
        run, d = self.simulate(worker)
        self.assert_public(run, d, "unavailable")
        self.assertEqual((run / "private/failure.txt").read_text(encoding="utf-8"), MARK["error"])
        self.assertFalse((run / "public").exists())
        self.case("shift", "changed", 1, 1)

    def test_original_failure_plus_diagnostic_io_failure(self):
        def worker(_):
            raise ValueError(MARK["error"])
        for operation in ("open", "write", "close"):
            with self.subTest(operation=operation), faulty_log("failure.txt", operation):
                run, d = self.simulate(worker)
            self.assert_public(run, d, "unavailable")
            self.assertEqual((run / "private/diagnosis-unavailable.txt").read_text(encoding="utf-8"), lab.NO_DIAGNOSTIC)
            self.assertFalse((run / "public").exists())

    def test_operational_log_open_write_and_close_fail_closed(self):
        for operation in ("open", "write", "close"):
            with self.subTest(operation=operation), faulty_log("diagnostics.txt", operation):
                run, d = self.simulate(private_worker("unchanged"))
            self.assert_public(run, d, "unavailable")
            self.assertFalse((run / "public").exists())

    def test_private_storage_unavailable_for_both_failure_files(self):
        def worker(private):
            (private / "failure.txt").mkdir()
            (private / "diagnosis-unavailable.txt").mkdir()
            raise ValueError(MARK["error"])
        run, d = self.simulate(worker)
        self.assert_public(run, d, "unavailable")
        self.assertFalse((run / "public").exists())

    def test_diagnostic_failures_in_isolated_processes(self):
        code = """
import json, sys, warnings
from pathlib import Path
sys.path.insert(0, sys.argv[1])
from test_monitor_privacy import format_worker
from monitor_privacy_fixture import simulate
mode = sys.argv[2]
warnings.simplefilter('error' if mode == 'warning_as_error' else 'always')
calls = []
d = simulate(Path.cwd(), format_worker(mode, calls))
print(json.dumps([d.stdout, d.stderr, d.summary, d.issue, d.workflow_output, d.comments, d.artifact is None, calls]))
"""
        expected = UNAVAILABLE_TEXT
        for mode in ("stderr", "stdout", "warning", "warning_as_error", "raises", "nested_exit"):
            with self.subTest(mode=mode):
                run = self.root / mode
                run.mkdir()
                child = subprocess.run([sys.executable, "-X", "utf8", "-I", "-B", "-c", code,
                                        str(Path(__file__).resolve().parent), mode],
                                       cwd=run, capture_output=True, timeout=30)
                self.assertEqual(child.returncode, 0)
                self.assertEqual(child.stderr, b"")
                self.assertEqual(json.loads(child.stdout), [expected, "", expected, expected,
                                                            "status=unavailable", [], True, []])
                self.assertFalse((run / "public").exists())

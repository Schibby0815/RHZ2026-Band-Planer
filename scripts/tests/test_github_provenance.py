"""Offline observations of the reference run; archive mutations use explicitly synthetic ZIPs."""
from base64 import b64encode
from copy import deepcopy
from dataclasses import replace
from io import BytesIO
import json
import runpy
import subprocess
import sys
import tempfile
from pathlib import Path
import unittest
from unittest.mock import Mock, patch
from urllib.error import URLError
from urllib.request import Request
from zipfile import ZipFile

from rockharz_checker import github_provenance as g
from rockharz_checker.github_reader import EvidenceError, Reader, StorageRedirect

FIXTURE = Path(__file__).with_name("fixtures") / "github_run_49355191308.json"


def archive(extra=False):
    buf = BytesIO()
    with ZipFile(buf, "w") as z:
        z.writestr(g.REPORT + "json", json.dumps({"changesCount": 0, "hasChanges": False, "metadataChangesCount": 0,
                   "mode": "DRY_RUN", "error": None, "autoPublishEnabled": False, "candidateChecksumsSha256": {},
                   "candidatePackageDir": None}))
        z.writestr(g.REPORT + "md", "# Synthetischer Prüfbericht")
        if extra:
            z.writestr("extra", "unerwartet")
    return buf.getvalue()


class GithubEvidenceTests(unittest.TestCase):
    def setUp(self):
        self.data = json.loads(FIXTURE.read_text(encoding="utf-8-sig"))
        self.data["observedAt"] = "2026-12-14T20:52:00Z"
        # Reconstruct the public pinned workflow blob from a text checkout for this fixture only.
        raw = (FIXTURE.parents[3] / g.Selection.path).read_bytes().replace(b"\r\n", b"\n")
        self.data["file"]["content"] = b64encode(raw).decode()
        self.select(archive())

    def select(self, raw):
        self.raw = raw
        self.p = replace(g.Selection(), size=len(raw), digest=g.sha(raw))
        self.data["artifacts"][0].update(size_in_bytes=len(raw), digest="sha256:" + self.p.digest)

    def verify(self):
        return g.verify(self.data, self.raw, self.p)

    def test_fields_use_json_types_and_valid_ranges(self):
        missing = object()
        paths = [
            ("repository", "id"), ("workflow", "id"), ("run", "id"), ("attempt", "id"),
            ("run", "workflow_id"), ("attempt", "run_number"), ("run", "run_number"),
            ("attempt", "run_attempt"), ("jobs", 0, "id"), ("jobs", 0, "run_id"),
            ("jobs", 0, "run_attempt"), ("jobs", 0, "steps", 0, "number"), ("artifacts", 0, "id"),
            ("artifacts", 0, "size_in_bytes"), ("artifacts", 0, "workflow_run", "repository_id"),
        ]
        for path in paths:
            for invalid in (missing, None, False, True, 0, -1, "1", 0.5, 2**80, "equal-float"):
                data = deepcopy(self.data)
                obj = data
                for k in path[:-1]:
                    obj = obj[k]
                k = path[-1]
                with self.subTest(path=path, invalid=invalid):
                    if invalid is missing:
                        del obj[k]
                    elif invalid == "equal-float":
                        obj[k] = float(obj[k])
                    else:
                        obj[k] = invalid
                    # Step numbers may have gaps, but must increase.
                    with self.assertRaises(EvidenceError):
                        g.verify(data, self.raw, self.p)

    def test_time_fields_require_aware_valid_timestamps(self):
        paths = [(view, key) for view in ("attempt", "run") for key in ("created_at", "updated_at", "run_started_at")]
        paths.extend([("jobs", 0, "started_at"), ("jobs", 0, "completed_at"),
                      ("jobs", 0, "steps", 1, "started_at"), ("artifacts", 0, "created_at"),
                      ("artifacts", 0, "expires_at"), ("observedAt",)])
        for path in paths:
            for invalid in (None, True, 1, 1.0, {}, "", "2026-02-31T12:30:00Z",
                            "2026-12-14T18:02:27", "2026-12-14T18:02:27+00:60"):
                data = deepcopy(self.data)
                obj = data
                for key in path[:-1]:
                    obj = obj[key]
                obj[path[-1]] = invalid
                with self.subTest(path=path, invalid=invalid), self.assertRaises(EvidenceError):
                    g.verify(data, self.raw, self.p)

    def test_artifact_update_when_supplied(self):
        artifact = self.data["artifacts"][0]
        artifact["updated_at"] = artifact["created_at"]
        self.verify()
        for invalid in (None, True, "2025-01-01T00:00:00Z", artifact["expires_at"]):
            artifact["updated_at"] = invalid
            with self.subTest(invalid=invalid), self.assertRaises(EvidenceError):
                self.verify()

    def test_second_attempt_may_have_distinct_timestamps_and_previous_artifacts(self):
        self.p = replace(self.p, attempt=2)
        for row in (self.data["run"], self.data["attempt"], self.data["jobs"][0]):
            row["run_attempt"] = 2
        self.data["run"]["run_started_at"] = "2026-12-14T17:02:27Z"
        self.data["run"]["created_at"] = "2026-12-14T17:00:00Z"
        self.data["run"]["updated_at"] = "2026-12-14T18:03:30Z"
        previous = deepcopy(self.data["artifacts"][0])
        previous.update(id=self.p.artifact-1, created_at="2026-12-14T17:03:12Z", expired=True)
        self.data["artifacts"].append(previous)
        self.data["artifacts"][0]["name"] = f"rockharz-checker-report-{self.p.run}-2"
        self.assertEqual(self.verify()["status"], "REPORT_VERIFIED")
        previous["created_at"] = self.data["artifacts"][0]["created_at"]
        with self.assertRaises(EvidenceError):
            self.verify()

    def test_malformed_metadata_objects_and_boolean_counts(self):
        for key in self.data:
            data = dict(self.data, **{key: None})
            with self.subTest(key=key), self.assertRaises(EvidenceError):
                g.verify(data, self.raw, self.p)
        for key in ("changesCount", "metadataChangesCount"):
            report = g.reports(self.raw)
            for value in (False, 0.0, "0"):
                with self.subTest(key=key, value=value), patch.object(g, "reports", return_value=dict(report, **{key:value})):
                    with self.assertRaises(EvidenceError):
                        self.verify()

    def test_page_counts_and_ids_reject_json_booleans(self):
        reader = Reader()
        for data in ({"total_count": True, "jobs":[{"id": 2}]}, {"total_count": 1, "jobs":[{"id": True}]}):
            with patch.object(reader, "json", return_value=data), self.assertRaises(EvidenceError):
                reader.pages("repos/test/repo", "jobs")

    def reject_cli(self, metadata, diagnosis):
        root = FIXTURE.parents[3]
        build = root / "build"
        build.mkdir(exist_ok=True)
        with tempfile.TemporaryDirectory(dir=build) as temp:
            directory = Path(temp)
            target = directory / "output"
            (directory / "metadata.json").write_text(metadata, encoding="utf-8")
            (directory / "report.zip").write_bytes(self.raw)
            run = subprocess.run([sys.executable, "-X", "utf8", str(root / "scripts/check_github_provenance.py"),
                                  "--replay", str(directory), "--out", str(target)],
                                 capture_output=True, encoding="utf-8", timeout=15)
            self.assertNotEqual(run.returncode, 0)
            self.assertRegex(run.stderr, diagnosis)
            self.assertNotIn("Traceback", run.stderr)
            self.assertNotIn("private-sentinel", run.stderr + run.stdout)
            self.assertNotIn("REPORT_VERIFIED", run.stderr + run.stdout)
            self.assertFalse((target / "result.json").exists())

    def test_replay_malformed_json_and_duplicates(self):
        for raw, message in (("{private-sentinel", "JSON"), ('{"private-sentinel": 1,"private-sentinel": 1}', "Doppelter")):
            with self.subTest(message=message):
                self.reject_cli(raw, message)

    def test_unexpected_verifier_bug_is_visible(self):
        root = FIXTURE.parents[3]
        (root / "build").mkdir(exist_ok=True)
        with tempfile.TemporaryDirectory(dir=root / "build") as temp:
            inp = Path(temp)
            (inp / "metadata.json").write_text("{}", encoding="utf-8")
            (inp / "report.zip").write_bytes(self.raw)
            script = str(root / "scripts/check_github_provenance.py")
            with patch.object(sys, "argv", [script, "--replay", temp, "--out", str(inp / "output")]), \
                    patch.object(g, "verify", side_effect=TypeError("synthetic programming error")), \
                    self.assertRaisesRegex(TypeError, "synthetic programming error"):
                runpy.run_path(script, run_name="__main__")

    def test_boolean_fields_reject_numeric_equivalents(self):
        self.data["artifacts"][0]["expired"] = 0
        with self.assertRaisesRegex(EvidenceError, "expired"):
            self.verify()

    def test_same_run_number_wrong_in_both_views_is_rejected(self):
        self.data["run"]["run_number"] = self.data["attempt"]["run_number"] = 5
        with self.assertRaisesRegex(EvidenceError, "run_number"):
            self.verify()

    def test_invalid_selection_cannot_redefine_an_integer_field(self):
        for key in ("repository_id", "workflow", "run", "run_number", "attempt", "job", "artifact", "size"):
            for value in (True, False, None, "1", 1.0, -1, 0):
                with self.subTest(key=key, value=value), self.assertRaisesRegex(EvidenceError, key):
                    replace(self.p, **{key: value})

    def test_reference_metadata(self):
        a = self.data["artifacts"][0]
        a.update(size_in_bytes=g.Selection.size, digest="sha256:" + g.Selection.digest)
        self.assertEqual(g.verify_metadata(self.data, g.Selection()), "4321f9d055e0d12d54ce515d5a3a9808611d3d44")

    def test_report_only_never_grants_candidate_or_executed_source(self):
        result = self.verify()
        self.assertEqual(result["status"], "REPORT_VERIFIED")
        for key in ("candidate", "executedSourceVerified", "releaseAuthorized"):
            self.assertIs(result[key], False)

    def test_missing_step(self):
        self.data["jobs"][0]["steps"].pop(4)
        with self.assertRaises(EvidenceError):
            self.verify()

    def test_expired_or_missing_artifact(self):
        self.data["artifacts"][0]["expired"] = True
        with self.assertRaises(EvidenceError):
            self.verify()
        self.data["artifacts"].clear()
        with self.assertRaises(EvidenceError):
            self.verify()

    def test_download_differs(self):
        self.raw = self.raw[:-1] + bytes([self.raw[-1] ^ 1])
        with self.assertRaises(EvidenceError):
            self.verify()

    def test_unexpected_member_even_with_matching_hash(self):
        self.select(archive(extra=True))
        with self.assertRaisesRegex(EvidenceError, "Archivinventar"):
            self.verify()

    def test_no_service(self):
        client, pause = Mock(), Mock()
        client.open.side_effect = URLError("unavailable")
        with self.assertRaises(EvidenceError):
            Reader(opener=client, pause=pause).json("repos/test/repo")
        self.assertEqual(client.open.call_count, 3)
        self.assertEqual(pause.call_count, 2)

    def test_timeout_retry_and_recovery(self):
        client, pause = Mock(), Mock()
        client.open.side_effect = [TimeoutError(), BytesIO(b"{}")]
        self.assertEqual(Reader(opener=client, pause=pause).json("repos/test/repo"), {})
        self.assertEqual(client.open.call_count, 2)
        pause.assert_called_once_with(1)

    def test_signed_download_redirect_drops_credentials(self):
        req = Request("https://api.github.com/repos/a/b")
        req.add_unredirected_header("Authorization", "Bearer synthetic")
        handler = StorageRedirect()
        redirect = handler.redirect_request(req, None, 302, "", {}, "https://example.blob.core.windows.net/test")
        self.assertNotIn("Authorization", dict(redirect.header_items()))
        with self.assertRaises(EvidenceError):
            handler.redirect_request(req, None, 302, "", {}, "https://example.invalid/test")


def mutation(path, value):
    def test(self):
        cursor = self.data
        for key in path[:-1]:
            cursor = cursor[key]
        cursor[path[-1]] = value
        with self.assertRaises(EvidenceError):
            self.verify()
    return test


for label, path, value in [
    ("repository", ("repository", "id"), 1), ("fork", ("attempt", "head_repository", "id"), 2),
    ("workflow", ("run", "workflow_id"), 3), ("workflow_bytes", ("file", "content"), "YQ=="),
    ("workflow_blob", ("file", "sha"), "0"*40), ("branch", ("attempt", "head_branch"), "other"),
    ("commit", ("jobs", 0, "head_sha"), "0"*40), ("run", ("attempt", "id"), 4),
    ("attempt", ("run", "run_attempt"), 2), ("job_attempt", ("jobs", 0, "run_attempt"), 3),
    ("failure", ("run", "conclusion"), "failure"), ("cancelled", ("jobs", 0, "conclusion"), "cancelled"),
    ("skipped", ("jobs", 0, "steps", 3, "conclusion"), "skipped"),
    ("artifact_id", ("artifacts", 0, "id"), 5), ("artifact_run", ("artifacts", 0, "workflow_run", "id"), 6),
    ("artifact_attempt", ("artifacts", 0, "name"), "old-attempt"), ("digest", ("artifacts", 0, "digest"), "sha256:"+"0"*64),
    ("stale_retention", ("artifacts", 0, "expires_at"), "2026-12-14T18:03:25Z"),
    ("future_response", ("observedAt",), "2026-12-13T20:00:00Z"),
    ("timestamp", ("artifacts", 0, "created_at"), "2026-01-01T00:00:00Z"),
]:
    setattr(GithubEvidenceTests, "test_reject_" + label, mutation(path, value))

# Each reproduced contradiction runs through both the verifier and the CLI entry point.
MISSING = object()


def rejection_case(section, key, value, diagnosis):
    def test(self):
        if value is MISSING:
            del self.data[section][key]
        else:
            self.data[section][key] = value
        with self.assertRaisesRegex(EvidenceError, diagnosis):
            self.verify()
        # The CLI has the real pinned artifact policy. Supply its metadata so only
        # the selected contradictory field can trigger the expected diagnostic.
        self.data["artifacts"][0].update(size_in_bytes=g.Selection.size, digest="sha256:" + g.Selection.digest)
        self.reject_cli(json.dumps(self.data), diagnosis)
    return test


for label, section, key, value, diagnosis in [
    ("inconsistent_number", "attempt", "run_number", 5, "run_number"),
    ("late_run_start", "run", "run_started_at", "2026-12-14T19:02:27Z", "run_started_at"),
    ("early_run_update", "run", "updated_at", "2026-12-14T17:02:27Z", "updated_at"),
    ("missing_run_start", "run", "run_started_at", MISSING, "run_started_at"),
    ("boolean_attempt", "attempt", "run_attempt", True, "run_attempt"),
    ("invalid_timestamp_without_echo", "attempt", "created_at", "private-sentinel", "created_at"),
]:
    setattr(GithubEvidenceTests, "test_function_and_replay_" + label, rejection_case(section, key, value, diagnosis))

"""Local-only migration lab. No GitHub transport, package generation or publication."""
from contextlib import closing
from copy import deepcopy
from dataclasses import dataclass
from datetime import datetime
from pathlib import Path
import sqlite3
from tempfile import TemporaryDirectory
from threading import RLock
import uuid

from rockharz_checker import workflow_state as legacy
from rockharz_checker.band_research import compute_proposal_content_sha256, verify_proposal_approval
from rockharz_checker.editorial import load_decisions
from rockharz_checker.release_checkpoint import transaction
from rockharz_checker.release_gate import _assert_no_symlink_components
from rockharz_checker.release_provenance import authenticated, signed
from rockharz_checker.validator import strict_json_loads


FORMAT = "rhz-private-monitor-lab-v1"
FILES = {"checker.json", "research.json", "source.json", "private.json"}
encode = legacy.encode
digest = legacy.digest


class Stop(ValueError):
    """Fixed diagnostic codes for the isolated migration tests."""


def require(condition, reason):
    if not condition:
        raise Stop(reason)


def parse(raw):
    obj = strict_json_loads(raw.decode("utf-8"))
    require(encode(obj) == raw, "NON_CANONICAL")
    return obj


def timestamp(value):
    require(legacy.matches(value, legacy.STAMP), "TIMESTAMP")
    return datetime.fromisoformat(value)


# 09F marks an applied proposal, but retains the original APPROVED review.
REVIEW_FOR = {"PENDING_REVIEW": "UNREVIEWED", "MANUAL_REVIEW_REQUIRED": "UNREVIEWED",
              "REJECTED": "REJECTED", "APPROVED": "APPROVED", "APPLIED": "APPROVED"}


def validate_proposal(item, saved_at):
    review = item["review"].get("status")
    require(review == REVIEW_FOR[item["status"]], "REVIEW_MISMATCH")
    for field in ("researchedAt", "lastAttemptAt", "lastUpdatedAt"):
        if field in item:
            when = timestamp(item[field])
            require(saved_at is None or when <= saved_at, "RESEARCH_CLOCK")
    if review != "UNREVIEWED":
        require("lastUpdatedAt" in item and timestamp(item["lastUpdatedAt"]) >= timestamp(item["researchedAt"]),
                "REVIEW_CLOCK")
    if review == "APPROVED":
        require("proposalContentSha256" in item, "MISSING_PROFILE_HASH")


def original_reviews(raw, projected):
    """Use only actually supplied originals. No reviewer, note or raw profile enters the checkpoint."""
    if raw is None:
        return {}
    require(encode(legacy.public_state("research", raw)) == encode(projected), "RESEARCH_SOURCE")
    evidence = {}
    for key, item in raw["proposals"].items():
        profile = item.get("proposedProfile") or {}
        review = item.get("review") or {}
        if "bandId" in profile:
            require(profile["bandId"] == key, "PROFILE_ID")
            if "proposalContentSha256" in item:
                require(item["proposalContentSha256"] == compute_proposal_content_sha256(profile), "PROFILE_HASH")
        if item["status"] not in ("APPROVED", "APPLIED", "REJECTED"):
            continue
        if not (review.keys() - {"status"} or "bandId" in profile):
            continue  # Historical projection. Never promote it to proof of a new approval.
        require(isinstance(review.get("reviewedBy"), str) and review["reviewedBy"].strip(), "REVIEWER")
        when = timestamp(review.get("reviewedAt"))
        updated = timestamp(item.get("lastUpdatedAt"))
        require(when <= updated if item["status"] == "APPLIED" else when == updated, "REVIEW_CLOCK")
        if item["status"] == "REJECTED":
            require(review.get("approvedContentSha256") is None and isinstance(review.get("note"), str)
                    and review["note"].strip(), "REJECTION_PROOF")
        else:
            require(verify_proposal_approval(item, key, allow_applied=True)[0], "APPROVAL_PROOF")
        evidence[key] = when
    return evidence


def check_review(previous, item, start, end, reviewed_at):
    """Validate a decision independently of monitor success or progress of a research attempt."""
    prior = previous or {}
    old_status = prior.get("status")
    status = item["status"]
    changed = status != old_status
    content = ("proposalContentSha256", "proposedProfile")
    edited = any(prior.get(k) != item.get(k) for k in content)
    if previous and prior["proposedProfile"] != item["proposedProfile"]:
        require(prior.get("proposalContentSha256") != item.get("proposalContentSha256"), "STALE_PROFILE_HASH")
    if item["review"]["status"] == "UNREVIEWED":
        require(old_status not in ("APPROVED", "REJECTED", "APPLIED"), "LOST_REVIEW")
        return False

    if not changed and not edited and item["lastUpdatedAt"] == prior.get("lastUpdatedAt"):
        return False  # Existing decision, possibly with an independent, later lookup.

    updated = timestamp(item["lastUpdatedAt"])
    require(start < updated <= end, "REVIEW_CLOCK")
    for field in ("lastUpdatedAt", "lastAttemptAt", "researchedAt"):
        if field in prior:
            require(updated > timestamp(prior[field]), "REVIEW_CLOCK")
    if "lastAttemptAt" in item:
        require(updated >= timestamp(item["lastAttemptAt"]), "REVIEW_BEFORE_ATTEMPT")
    if status == "APPLIED":
        require(old_status == "APPROVED" and not edited and reviewed_at == timestamp(prior["lastUpdatedAt"]),
                "APPLICATION_PROOF")
    elif status == "APPROVED":
        require(reviewed_at == updated, "APPROVAL_PROOF")
    elif old_status in ("APPROVED", "APPLIED") or edited:
        # A first, separately dated veto of an unchanged pending proposal may already
        # exist only in the legacy projection. Reversals and new contents need the original.
        require(reviewed_at == updated, "REJECTION_PROOF")
    return True


def validate(data, year):
    """Verify the projected 09F representation again, including types and chronology."""
    checker = data["checker.json"]
    research = data["research.json"]
    private = data["private.json"]
    for key, record in (("checker", checker), ("research", research)):
        if key == "research" and record is None:
            continue
        require(encode(legacy.public_state(key, record)) == encode(record), "PROJECTION")
    snapshot = checker["lastSuccessfulSnapshot"]
    require(checker["targetYear"] == year and snapshot.get("targetYear", year) == year, "YEAR")
    last = timestamp(checker["lastCheckAt"])
    success = timestamp(checker["lastSuccessfulCheckAt"])
    require(success == timestamp(snapshot["checkedAt"]) <= last, "SUCCESS_CLOCK")
    if checker["lastResult"].startswith("ERROR_"):
        require(timestamp(checker["lastFailedCheck"]["checkedAt"]) == last, "FAILURE_CLOCK")
    else:
        require(last == success, "SUCCESS_CLOCK")
    for value in (checker.get("lastPublishedAt"), checker.get("lastDataChangeAt"),
                  checker["lastFailedCheck"].get("checkedAt"), snapshot.get("publishedAt")):
        if value is not None:
            require(timestamp(value) <= last, "FUTURE")
    for obj, names in ((checker, ("baselineDataVersion", "candidateDataVersion", "newestNewsId")),
                       (snapshot, ("knownBandCount", "observedBandCount"))):
        for name in names:
            if name in obj:
                require(type(obj[name]) is int and obj[name] >= 0, "COUNT")
    if research is not None:
        saved_at = timestamp(research["updatedAt"]) if "updatedAt" in research else None
        for item in research["proposals"].values():
            validate_proposal(item, saved_at)
    observations = checker["observations"]
    for key, row in observations.items():
        require(2026 <= row["year"] <= 2099 and int(key.split("_")[1 if key.startswith("hint_") else 2])
                == row["year"], "OBSERVATION_YEAR")
        when = timestamp(row["firstSeen"])
        require("decision" in row, "UNKNOWN_DECISION")
        previous = None
        for change in row.get("decisionHistory", []):
            require(previous is None or previous == change["from"], "DECISION_HISTORY")
            require(when <= timestamp(change["at"]) <= last, "DECISION_CLOCK")
            when = timestamp(change["at"])
            previous = change["to"]
        require(when <= last and (previous is None or row.get("decision") == previous), "DECISION")
        for field, inverse in (("supersedes", "supersededBy"), ("supersededBy", "supersedes")):
            if field in row:
                other = observations.get(row[field], {})
                require(row[field] != key and other.get(inverse) == key and other.get("year") == row["year"],
                        "REVISION")
    # Each revision chain must terminate. Check each node at most once.
    checked = set()
    for key in observations:
        chain = set()
        while key is not None and key not in checked:
            require(key not in chain, "REVISION_CYCLE")
            chain.add(key)
            key = observations[key].get("supersedes")
        checked.update(chain)
    for key, value in checker["pendingChangeDetectedAt"].items():
        require(key in observations and timestamp(value) <= last, "PENDING")
    require(type(private) is dict and set(private) == {"editorial", "conflicts", "originals"}, "PRIVATE")
    require(type(private["originals"]) is dict and (private["conflicts"] is None or type(private["conflicts"]) is dict), "PRIVATE")
    if private["editorial"] is not None:
        with TemporaryDirectory() as work:
            path = Path(work) / "decisions.json"
            path.write_bytes(encode(private["editorial"]))
            decisions = load_decisions(path, observations)
        for key, row in observations.items():
            require(row.get("decision") == decisions.get(key, "PENDING"), "EDITORIAL_MISMATCH")


def check_failed_comparison(before, after):
    """The persisted 09F failure contains only attempt metadata, never a new observation."""
    require(after["lastSuccessfulSnapshot"] == before["lastSuccessfulSnapshot"], "FALSE_SUCCESS")
    # lastError, reason and request details have already been filtered by public_state.
    attempt = {"lastCheckAt", "lastResult", "lastFailedCheck"}
    for field in (before.keys() | after.keys()) - attempt:
        require(field in before and field in after and encode(after[field]) == encode(before[field]),
                "FAILED_CHECK_CHANGED_STATE")


def check_editorial(old, new):
    """Check all explicit decisions, including keys the monitor has never observed."""
    previous = old["private.json"]["editorial"]
    register = new["private.json"]["editorial"]
    if previous is None:
        return
    require(register is not None, "LOST_EDITORIAL")
    observations = old["checker.json"]["observations"]
    decisions = register["decisions"]
    for key, decision in previous["decisions"].items():
        require(key in decisions, "LOST_REGISTER_ENTRY")
        # A first sighting cannot explain a replacement. For an existing observation,
        # validate binds both endpoints and continuity checks the appended transitions.
        require(decisions[key] == decision or key in observations, "UNPROVEN_REPLACEMENT")

    for key, row in new["checker.json"]["observations"].items():
        if key in observations or "supersedes" not in row or row["decision"] == "PENDING":
            continue
        # A revision can inherit firstSeen, never a decision trail from the old key.
        history = row.get("decisionHistory", [])
        require(history and history[0]["from"] == "PENDING"
                and timestamp(history[0]["at"]) > timestamp(old["checker.json"]["lastCheckAt"]),
                "UNPROVEN_REVISION")


def check_research(old, new, reviews=None):
    """Check editorial transitions for every outcome, independently of research progress."""
    before, after = old["research.json"], new["research.json"]
    if before is None or before == after:
        return
    require(after is not None, "LOST_RESEARCH")
    previous, current = before["proposals"], after["proposals"]
    require(previous.keys() <= current.keys(), "LOST_RESEARCH")
    # Research has its own clock and can be saved outside the monitor attempt.
    if "updatedAt" in before:
        require("updatedAt" in after and timestamp(after["updatedAt"]) >= timestamp(before["updatedAt"]),
                "RESEARCH_CLOCK")
    start = timestamp(before.get("updatedAt", old["checker.json"]["lastCheckAt"]))
    end = timestamp(after.get("updatedAt", new["checker.json"]["lastCheckAt"]))
    failed = new["checker.json"]["lastResult"].startswith("ERROR_")
    if failed:
        require(previous != current, "UNPROVEN_RESEARCH")
    for key, later in current.items():
        proposal = previous.get(key)
        if proposal == later:
            continue
        if proposal is not None:
            require(not proposal["retryProtected"] or later["retryProtected"], "LOST_RESEARCH")
            require(later.get("researchAttempts", 0) >= proposal.get("researchAttempts", 0), "LOST_ATTEMPTS")
            for field in ("researchedAt", "lastAttemptAt", "lastUpdatedAt"):
                if field in proposal:
                    require(field in later and timestamp(later[field]) >= timestamp(proposal[field]), "RESEARCH_CLOCK")
            # Missing information cannot resolve an open review, even on a later success.
            for field in ("spotifyStatus", "identityStatus", "proposalContentSha256"):
                require(field not in proposal or field in later, "LOST_RESEARCH_FIELD")
            require("status" not in proposal["imageResearch"] or "status" in later["imageResearch"],
                    "LOST_IMAGE_STATUS")
        prior_attempts = proposal.get("researchAttempts", 1) if proposal else 0
        attempt = (later.get("researchAttempts", 0) > prior_attempts and "lastAttemptAt" in later
                   and start < timestamp(later["lastAttemptAt"]) <= end
                   and (not proposal or timestamp(later["lastAttemptAt"]) >
                        timestamp(proposal.get("lastAttemptAt", proposal["researchedAt"]))))
        review = check_review(proposal, later, start, end, (reviews or {}).get(key))
        if proposal is not None:
            if any(proposal.get(k) != later.get(k) for k in ("researchAttempts", "lastAttemptAt", "researchedAt")):
                require(attempt, "UNPROVEN_RESEARCH")
            if not attempt and not review and any(proposal.get(k) != later.get(k) for k in
                                                   ("status", "proposedProfile", "proposalContentSha256")):
                # A pending profile may be edited independently of an automatic retry.
                require("lastUpdatedAt" in later and start < timestamp(later["lastUpdatedAt"]) <= end
                        and "proposalContentSha256" in later, "UNPROVEN_EDIT")
        if failed:
            require(attempt or review, "UNPROVEN_RESEARCH")
            if not attempt:
                allowed = {"review", "status", "lastUpdatedAt", "retryProtected"}
                require(proposal is not None and
                        all(later.get(k) == proposal.get(k) for k in (later.keys() | proposal.keys()) - allowed),
                        "UNPROVEN_RESEARCH")
        if proposal is not None:
            # A human profile review alone does not establish a new Spotify or image lookup.
            for field in ("spotifyStatus", "imageResearch", "identityStatus"):
                if later.get(field) != proposal.get(field):
                    require(attempt, "UNPROVEN_RESEARCH")


def continuity(old, new, reviews=None):
    """This lab imports forward snapshots of the same installation, never a partial reset."""
    before, after = old["checker.json"], new["checker.json"]
    for field in ("lastCheckAt", "lastSuccessfulCheckAt", "lastDataChangeAt", "lastPublishedAt"):
        if field in before:
            require(field in after and timestamp(after[field]) >= timestamp(before[field]), "ROLLBACK")
    if timestamp(after["lastCheckAt"]) == timestamp(before["lastCheckAt"]):
        require(after == before, "AMBIGUOUS_CHECK")
    for field in ("baselineDataVersion", "candidateDataVersion"):
        if field in before:
            require(field in after, "LOST_VERSION")
    for field in ("newsArticles", "articleRecheckCursor", "targetYear", "baselineManifestSha256"):
        if field in before["lastSuccessfulSnapshot"]:
            require(field in after["lastSuccessfulSnapshot"], "LOST_SNAPSHOT")
    for key in before["lastSuccessfulSnapshot"].get("newsArticles", {}):
        require(key in after["lastSuccessfulSnapshot"]["newsArticles"], "LOST_ARTICLE")
    for key, first in before["pendingChangeDetectedAt"].items():
        if key in after["pendingChangeDetectedAt"]:
            require(after["pendingChangeDetectedAt"][key] == first, "PENDING_CHANGED")
    if "newestNewsId" in before:
        require(after.get("newestNewsId", -1) >= before["newestNewsId"], "LOST_NEWS")
    if "checkedAt" in before["lastFailedCheck"]:
        require("checkedAt" in after["lastFailedCheck"] and
                timestamp(after["lastFailedCheck"]["checkedAt"]) >= timestamp(before["lastFailedCheck"]["checkedAt"]),
                "LOST_FAILURE")
    if after["lastResult"].startswith("ERROR_"):
        check_failed_comparison(before, after)
    for key, row in before["observations"].items():
        later = after["observations"].get(key)
        require(later is not None and all(row[k] == later[k] for k in ("year", "firstSeen")), "LOST_OBSERVATION")
        history = row.get("decisionHistory", [])
        current = later.get("decisionHistory", [])
        require(current[:len(history)] == history, "LOST_HISTORY")
        appended = current[len(history):]
        if appended:
            require(appended[0]["from"] == row["decision"]
                    and timestamp(appended[0]["at"]) > timestamp(before["lastCheckAt"]), "UNPROVEN_TRANSITION")
        else:
            require(row["decision"] == later["decision"], "LOST_DECISION")
        for link in ("supersedes", "supersededBy"):
            if link in row:
                require(later.get(link) == row[link], "LOST_REVISION")
    require(new["private.json"]["conflicts"] is not None, "UNKNOWN_CONFLICTS")
    for key, value in old["private.json"]["originals"].items():
        require(key in new["private.json"]["originals"] and
                encode(new["private.json"]["originals"][key]) == encode(value), "LOST_ORIGINAL")
    for k, conflict in old["private.json"]["conflicts"].items():
        require(new["private.json"]["conflicts"].get(k) == conflict, "LOST_CONFLICT")
    check_editorial(old, new)
    check_research(old, new, reviews)


class LegacyLab:
    """Synthetic locked issue and comments. The test transport never invokes gh."""
    def __init__(self, channel="production"):
        self.channel = channel
        self.issue = dict(title=legacy.TITLE, locked=True, body=legacy.EMPTY, comments=0)
        self.comments = {}
        self.private = dict(editorial=None, conflicts=None, originals={})
        self._research_input = None
        self.lock = RLock()

    def request(self, method, route, payload=None):
        if method == "PATCH":
            self.issue.update(payload)
        elif method == "POST":
            number = len(self.comments) + 1
            self.comments[number] = dict(payload, id=number, user={"login": "github-actions[bot]"},
                                         issue_url="https://example.invalid/repos/local/test/issues/1")
            self.issue["comments"] = number
            return {"id": number}
        elif "/comments?" in route:
            return deepcopy(list(self.comments.values()))
        elif "/comments/" in route:
            return deepcopy(self.comments[int(route.rsplit("/", 1)[1])])
        else:
            require(method == "GET", "TRANSPORT")
        return deepcopy(self.issue)

    def checkpoint(self):
        return legacy.IssueCheckpoint("local/test", "1", request=self.request)

    def save(self, checker, research, supplements):
        with self.lock, TemporaryDirectory() as temp:
            path = Path(temp) / "state"
            cp = self.checkpoint()
            cp.restore(path)
            (path / legacy.FILES["checker"]).write_bytes(encode(checker))
            if research is not None:
                (path / legacy.FILES["research"]).write_bytes(encode(research))
            cp.save(path)
            self.private = deepcopy(supplements)
            # Volatile input to the lab only. public_state deliberately discards review evidence.
            self._research_input = deepcopy(research)

    def migration_input(self, year):
        with self.lock:
            data = self.capture(year)
            return data, original_reviews(self._research_input, data["research.json"])

    def capture(self, year):
        with self.lock, TemporaryDirectory() as temp:
            path = Path(temp) / "restore"
            cp = self.checkpoint()
            body, records = cp.current()
            require(body != legacy.EMPTY, "EMPTY_CHECKPOINT")
            require(self.issue["locked"] is True and len(body) <= 65000 and
                    body.split("\n", 2)[2].encode() == encode(records), "INDEX")
            for entry in records.values():
                require(set(entry) == {"blocks", "sha256"}, "ENTRY")
                for block in entry["blocks"]:
                    require(set(block) in ({"inline", "sha256"}, {"comment", "sha256"}), "BLOCK")
            cp.restore(path)
            checker = parse((path / legacy.FILES["checker"]).read_bytes())
            research = parse((path / legacy.FILES["research"]).read_bytes()) if "research" in records else None
            # Verify canonical payloads against the old block index, before converting to the private format.
            old_checker = checker.copy()
            history = old_checker.pop("observations")
            parts = dict(checker=old_checker, history=history, research=research)
            comments = {}
            for name, entry in records.items():
                require(digest(encode(parts[name])) == entry["sha256"], "SOURCE_HASH")
                for block in entry["blocks"]:
                    if "comment" in block:
                        number = block["comment"]
                        require("inline" not in block and self.comments[number]["id"] == number, "BLOCK")
                        comments[str(number)] = deepcopy(self.comments[number])
            # Unreferenced comments (including orphans) cannot change the logical checkpoint.
            source = dict(channel=self.channel, title=self.issue["title"], locked=True, body=body,
                          comments=comments, bodySha256=digest(body.encode()))
            data = {"source.json": source, "checker.json": checker, "research.json": research,
                    "private.json": deepcopy(self.private)}
            validate(data, year)
            return data


def inventory(data):
    return {name: digest(encode(value)) for name, value in data.items()}


def noop(_):
    pass


@dataclass(frozen=True)
class Recovery:
    generation: int
    available: tuple
    state: dict | None
    status: str


class Migration:
    """The protected SQLite reference is a separate local service model, outside both stores."""
    def __init__(self, root, year, channel, public_key):
        require(type(year) is int and 2026 <= year <= 2099 and channel in ("production", "archive_test"), "SCOPE")
        self.root = root
        self.reference = root / "reference.sqlite"
        self.key = public_key
        self.scope = dict(format=FORMAT, year=year, festivalId=f"rhz-{year}", channel=channel,
                          source="local/test#1", simulationOnly=True)
        self.year = year

    def initialize(self, source, key):
        # Administrative bootstrap. Never called by restore, retry or repair.
        require(source.channel == self.scope["channel"], "CHANNEL")
        origin = inventory(source.capture(self.year))
        _assert_no_symlink_components(self.root, "Installation")
        self.root.mkdir(exist_ok=False)
        for side in ("A", "B"):
            (self.root / side).mkdir()
        receipt = signed(dict(scope=self.scope, generation=0, parent=None, files=origin), key)
        authenticated(receipt, self.key)
        with closing(sqlite3.connect(self.reference)) as db, db:
            db.execute("CREATE TABLE ledger (generation INTEGER PRIMARY KEY, receipt BLOB NOT NULL)")
            db.execute("INSERT INTO ledger VALUES (0, ?)", (encode(receipt),))
            db.execute("CREATE TABLE tip (hash TEXT NOT NULL)")
            db.execute("INSERT INTO tip VALUES (?)", (digest(encode(receipt)),))

    def _chain(self, db):
        previous = None
        chain = []
        for number, raw in db.execute("SELECT generation, receipt FROM ledger ORDER BY generation"):
            receipt = parse(raw)
            row = authenticated(receipt, self.key)
            require(set(receipt) == {"body", "signature"} and set(row) == {"scope", "generation", "parent", "files"}
                    and type(row["files"]) is dict
                    and all(legacy.matches(h, legacy.HASH) for h in row["files"].values()), "RECEIPT")
            require(type(row["generation"]) is int and row["generation"] == number == len(chain)
                    and row["parent"] == previous and encode(row["scope"]) == encode(self.scope)
                    and set(row["files"]) == FILES, "REFERENCE_CHAIN")
            if number == 1:
                require(row["files"] == chain[0]["files"], "ORIGIN")
            previous = digest(raw)
            chain.append(row)
        require(chain and db.execute("SELECT hash FROM tip").fetchall() == [(previous,)], "REFERENCE")
        return chain, previous

    def _load_chain(self, db):
        try:
            return self._chain(db)
        except Exception as exc:
            raise Stop("REFERENCE") from exc

    def _read(self, side, row):
        path = self.folder(side, row)
        _assert_no_symlink_components(path, "Kopie")
        require({p.name for p in path.iterdir()} == FILES | {"manifest.json"}, "INVENTORY")
        result = {}
        for name in FILES | {"manifest.json"}:
            file = path / name
            _assert_no_symlink_components(file, "Datei")
            require(file.is_file() and file.stat().st_nlink == 1, "FILE")
            raw = file.read_bytes()
            if name == "manifest.json":
                require(raw == encode(row), "MANIFEST")
            else:
                require(digest(raw) == row["files"][name], "CONTENT")
                result[name] = parse(raw)
        validate(result, self.year)
        return result

    def folder(self, side, row):
        require(side in ("A", "B"), "SIDE")
        return self.root / side / (str(row["generation"]) + "-" + digest(encode(row)))

    def _inspect(self, row):
        if row["generation"] == 0:
            return Recovery(0, (), None, "INITIALIZED")
        copies = {}
        for side in ("A", "B"):
            try:
                copies[side] = self._read(side, row)
            except Exception:
                continue  # Any unavailable or unverified store blocks ordinary operation.
        data = next(iter(copies.values()), None)
        if len(copies) != 2:
            status = "INVESTIGATE" if copies else "NO_COPY"
        elif data["private.json"]["conflicts"]:
            status = "IDENTITY_CONFLICT"
        elif (data["private.json"]["editorial"] is None or data["research.json"] is None
              or data["private.json"]["conflicts"] is None):
            status = "INCOMPLETE"
        else:
            status = "VERIFIED"
        return Recovery(row["generation"], tuple(copies), data, status)

    def inspect(self):
        try:
            with transaction(self.reference) as db:
                rows, _ = self._load_chain(db)
                return self._inspect(rows[-1])
        except Exception as exc:
            raise Stop("REFERENCE") from exc

    def _place(self, side, row, data, hook, *, repair=False):
        target = self.folder(side, row)
        _assert_no_symlink_components(target, "Speicherbereich")
        if repair:
            target.parent.mkdir(exist_ok=True)
        require(target.parent.is_dir(), "MISSING_STORE")
        with TemporaryDirectory(dir=target.parent) as tmp:
            stage = Path(tmp) / "copy"
            stage.mkdir()
            for name in sorted(FILES):
                (stage / name).write_bytes(encode(data[name]))
                if name == "checker.json":
                    hook("writing_" + side)
            (stage / "manifest.json").write_bytes(encode(row))
            if repair and target.exists():
                target.rename(target.parent / ("quarantine-" + uuid.uuid4().hex))
            try:
                stage.rename(target)
            except OSError:
                # A concurrent writer or a previous attempt may already have completed this copy.
                if not target.is_dir():
                    raise
                self._read(side, row)

    def repair(self, expected, hook=noop):
        """Explicit operator action under the reference lock. Never advances the head."""
        with transaction(self.reference) as db:
            rows, _ = self._load_chain(db)
            row = rows[-1]
            current = self._inspect(row)
            require(type(expected) is int and current.generation == expected and current.status == "INVESTIGATE", "REPAIR_DENIED")
            side = "B" if current.available == ("A",) else "A"
            self._place(side, row, current.state, hook, repair=True)
            result = self._inspect(row)
            require(len(result.available) == 2, "REPAIR_FAILED")
            return result

    def migrate(self, source, key, expected, hook=noop):
        """Prepare copies away from the head, then compare and commit under both local locks."""
        require(type(expected) is int and expected >= 0, "GENERATION")
        data, reviews = source.migration_input(self.year)
        require(data["source.json"]["channel"] == self.scope["channel"], "CHANNEL")
        files = inventory(data)
        with transaction(self.reference) as db:
            chain, parent = self._load_chain(db)
            last = chain[-1]
            current = self._inspect(last)
            if last["generation"] == 0:
                require(last["files"] == files, "ORIGIN")
            else:
                require(current.status == "VERIFIED", current.status)
                if files == last["files"]:
                    return current
                require(files not in [item["files"] for item in chain], "ROLLBACK")
                continuity(current.state, data, reviews)
            require(expected == last["generation"], "STALE_WRITER")
        row = dict(scope=self.scope, generation=expected + 1, parent=parent, files=files)
        hook("before_write")
        for side in ("A", "B"):
            self._place(side, row, data, hook)
            hook("written_" + side)
        for side in ("A", "B"):
            require(encode(self._read(side, row)) == encode(data), "READBACK")
            hook("read_" + side)
        hook("before_commit")
        with source.lock, transaction(self.reference) as db:
            latest, pointer = self._load_chain(db)
            if latest[-1] == row:
                return self._inspect(row)
            require(pointer == parent, "STALE_WRITER")
            current_data, current_reviews = source.migration_input(self.year)
            require(inventory(current_data) == files and current_reviews == reviews, "SOURCE_CHANGED")
            if expected:
                require(self._inspect(last).status == "VERIFIED", "PARENT_UNAVAILABLE")
            result = self._inspect(row)
            require(len(result.available) == 2, "READBACK")
            receipt = signed(row, key)
            authenticated(receipt, self.key)
            raw = encode(receipt)
            db.execute("INSERT INTO ledger VALUES (?, ?)", (row["generation"], raw))
            db.execute("UPDATE tip SET hash=?", (digest(raw),))
        hook("committed")
        return result

"""Private, synthetic package fixtures for the offline release rehearsal only."""
from base64 import b64decode, b64encode
from contextlib import chdir, contextmanager, nullcontext
import hashlib
import json
from pathlib import Path
import shutil
import sys
from unittest.mock import patch
from uuid import uuid4

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
import time_observer_fixture as clock
from comparison_selection_fixture import ROLES, VERSION, SelectionLab, digest
from fixture_builder import build_bands_page_html, build_daily_split_html, write_fixture_set
from rockharz_checker import release_gate as gate, release_checkpoint as cp
from rockharz_checker import release_provenance as provenance, source_provenance as source
from rockharz_checker import signing, time_observer as rule, runner
from rockharz_checker.diff_engine import _canonical_json_bytes as encode
from rockharz_checker.release_gate import canonical, read_json, require

# The wire schema has only two channel labels. This one never sees the real root.
CHANNEL = "production"
KEY_ID = "synthetic-windows-09g"
YEAR = "json/festival_2027.json"
INDEX = "package_index.json"
SIG = INDEX + ".sig"
SLOTS = {1: "17:45", 2: "18:00", 3: "18:15"}
NAMES = ("Zirkelmond Labor", "Kupferwelle Labor", "Frostzinn Labor",
         "Kieselwind Labor", "Nebelfalter Labor", "Zinnblitz Labor")
WEEK = ("Mittwoch", "Donnerstag", "Freitag", "Samstag")
DAYS = (7, 7, 8, 8, 9, 10)
START = "2026-12-14T11:59:30Z"
NOW = clock.NOW
LATER = "2026-12-14T12:30:00Z"


def public(raw):
    return b64encode(raw).decode("ascii")


def save(path, value):
    path.write_bytes(canonical(value))


def slot(seq):
    start = "2027-07-07T" + SLOTS[seq]
    return start, clock.plus(start, 30)


def origin_files():
    """Pure reference vector. No input directory, application assets or candidate."""
    bands = [dict(bandId=f"lab_{i}", name=name) for i, name in enumerate(NAMES)]
    registry = dict(version=1, bands=[
        dict(bandId=b["bandId"], canonicalName=b["name"], knownAliases=[], requiresManualReview=False)
        for b in bands], events=[])
    years = []
    data = {"bands.json": bands, "themes.json": [], "changelog.json": [], "id_registry.json": registry}
    for year in (2026, 2027):
        festival = f"rhz-{year}"
        events = []
        for i, b in enumerate(bands):
            identity = dict(eventId=f"slot_{year}_{i}", festivalId=festival, bandId=b["bandId"], type="BAND")
            registry["events"].append(dict(identity, slotIndex=1))
            day = f"{year}-07-{DAYS[i]:02d}"
            start = day + "T" + (SLOTS[1] if i == 0 else f"{11+i:02d}:00")
            events.append(dict(identity, status="SCHEDULED", dayDate=day, stage="Rock Stage",
                               startTime=start, endTime=clock.plus(start, 30), sources=[]))
        path = f"json/festival_{year}.json"
        data[path] = dict(festivalId=festival, year=year, name=f"Klanglabor {year}",
                          startDate=f"{year}-07-07", endDate=f"{year}-07-10", timeZone="Europe/Berlin",
                          programStatus="ARCHIVED" if year == 2026 else "FULL_RUNNING_ORDER",
                          bandIds=[b["bandId"] for b in bands], eventIds=[e["eventId"] for e in events],
                          dataVersion=1, events=events, publishedAt=None, sources=[])
        years.append(dict(dataUrl=path, festivalId=festival, year=year, dataVersion=1,
                          checksumSha256=gate.digest(encode(data[path]))))
    data["manifest.json"] = dict(schemaVersion=1, latestYear=2027, years=years)
    return {name: encode(value) for name, value in data.items()}


# Fixed before any candidate or test run, independently serialized outside this fixture.
EXPECTED = {
    "bands.json": "4c852dfb3988752e55d752abed36ff777210681d3606bdff8975ac123e1c4151",
    "changelog.json": "37517e5f3dc66819f61f5a7bb8ace1921282415f10551d2defa5c3eb0985b570",
    "id_registry.json": "a67d9ab4290cddc34d8fd6799851f79d0dc5f7568ebeb1247339e19ab94f787b",
    "json/festival_2026.json": "3e02cabdba56f6f43b580d786423408f70e0da8730f231fe2b28a70fd9177205",
    "json/festival_2027.json": "0ed833698bc500b3c4a02f59ed83cccdd840084e1d3cca99ed62574bbbf74bf8",
    "manifest.json": "b284c5d835fcaba36c4268d7f527cb853e8dd0ca890dd25d36481ec1a0f6fb89",
    "themes.json": "37517e5f3dc66819f61f5a7bb8ace1921282415f10551d2defa5c3eb0985b570"
}
ANCHOR = "dbba5dbc257a7f7209a2f54c0d4bec7ad1c426b7b372dd43663133f756aa4b4a"
require(digest(EXPECTED) == ANCHOR, "LAB_INVENTORY")


def write_base(path):
    path.mkdir()
    for name, raw in origin_files().items():
        dest = path / name
        dest.parent.mkdir(exist_ok=True)
        dest.write_bytes(raw)
    require(gate.files(path) == EXPECTED, "BASE")


@contextmanager
def adapter(root):
    # Replace module attributes only inside the disposable test context.
    def bootstrap(channel):
        require(channel == CHANNEL, "CHANNEL")
        return root / "origin"
    with patch.object(gate, "bootstrap", bootstrap), patch.object(gate, "GENESIS", {CHANNEL: ANCHOR}):
        yield


def fixture(work, seq):
    """Five local API responses including a complete timetable and a daily post."""
    daily, rows = {}, []
    for day, weekday in enumerate(WEEK, 7):
        names = daily[f"{weekday}, {day}. Juli 2027"] = []
        rows.append(f"<h3>{weekday}, {day:02d}.07.2027</h3>")
        for i, name in enumerate(NAMES):
            if DAYS[i] == day:
                names.append(name)
                start = slot(seq)[0] if not i else f"2027-07-{day:02d}T{11+i:02d}:00"
                rows.append(f"<p>{start[-5:]} - {clock.plus(start, 30)[-5:]} Rock Stage: {name}</p>")
    post = dict(id=91001, slug=clock.DAYS.rsplit("/", 1)[1], link=clock.DAYS,
                date_gmt="2026-12-10T10:00:00", modified_gmt="2026-12-10T10:00:00",
                title={"rendered": "Tagesaufteilung 2027"}, content={"rendered": build_daily_split_html(daily)})
    page = dict(id=91002, slug="running-order-2027", link=clock.ORDER, modified_gmt=NOW[:-1],
                title={"rendered": "Running Order 2027"}, content={"rendered": "".join(rows)})
    return write_fixture_set(work / "sources", build_bands_page_html(NAMES), [post],
                             signings_html="<h3>Autogrammstunden 2026</h3>", running_order_pages=[page])


def catalog():
    tree = {k: v.replace(b"\r\n", b"\n") if k.endswith(".py") else v
            for k, v in source.worktree(gate.ROOT).items()}
    commit = hashlib.sha1(("synthetic-only:" + source.inventory_hash(tree)).encode()).hexdigest()
    return dict(commit=commit, **source.compare(tree, source.worktree(gate.ROOT)))


def choice(report, seq):
    items = report["changes"]
    require(len(items) == 1, "CHANGE_COUNT_" + str(len(items)))
    require(not report["metadataChanges"], "METADATA")
    for hint in report["reviewHints"]:
        require(hint["severity"] == "INFO", "HINT_" + hint["code"])
    item = items[0]
    require(item["type"] == "TIME_SHIFT" and item["bandId"] == "lab_0"
            and item["eventId"] == "slot_2027_0" and item["dataVersion"] == seq
            and item["oldValue"] == " - ".join(slot(seq - 1))
            and item["newValue"] == " - ".join(slot(seq)), "PERSONAL_SCOPE")
    return item["changeId"]


def observe(root, seq, scope, measurement, *, initial=False, repeat=False):
    """Unprivileged capture. The signer replays this from the recorded bytes."""
    work = root / str(seq)
    base = package(root, seq) if repeat else work / "baseline"
    fixtures = fixture(work, seq) if initial else work / "sources"
    editorial = work / "pending.json" if initial else root / "editorial.json"
    if initial:
        save(editorial, dict(schemaVersion=1, decisions={}))
    recorder = clock.RecordedFetch(fixtures, dict.fromkeys(ROLES, "2026-12-14T11:59:00Z"))
    folder = work / uuid4().hex
    require(catalog() == measurement, "CHECKOUT")
    # Relative monitor output keeps the original signed report free of machine paths.
    with chdir(work), patch.object(source, "measure", return_value=measurement):
        origin = gate.monitor_origin(base)
        result = runner.execute_check(root / "origin", gate.SCHEMA, Path(folder.name),
                                      published_baseline_dir=base, editorial_file=editorial,
                                      now_iso=NOW, fixture_dir=fixtures, fetcher=recorder)
        require(not result.exit_code, "CHECK_" + result.status.last_result)
        gate.write_origin(folder, origin, base)
    require(catalog() == measurement, "CHECKOUT")
    report = result.report_payload
    if repeat:
        require(result.status.last_result == "NO_CHANGES" and not report["changes"]
                and not report["metadataChanges"] and result.candidate_dir is None
                and not (folder / "candidate_package").exists(), "REPEAT")
        return dict(status=result.status.last_result, candidate=False)
    require(result.candidate_dir is not None, "NO_CANDIDATE")
    key = choice(report, seq)
    selected = dict(scope["origin"], runId=seq, attempt=1)
    contents = clock.role_bytes(recorder.responses)
    hashes = {k: gate.digest(v) for k, v in contents.items()}
    save(folder / "inputs.json", dict(origin=selected, versions=recorder.revisions, hashes=hashes, hasCandidate=True))
    shutil.copyfile(editorial, folder / "editorial.json")
    witness = dict(schema=rule.WITNESS_SCHEMA, simulationOnly=True, origin=selected, capture=folder.name,
                   checkoutBefore=measurement["checkerSha256"], checkoutAfter=measurement["checkerSha256"],
                   head=dict(channel=CHANNEL, sequence=seq-1, sha256=scope["parent"]),
                   sequence=seq, festivalId="rhz-2027", checkedAt=NOW, hadRunningOrder=True,
                   candidateSha256=digest(gate.files(folder / "candidate_package")), reportSha256=digest(report),
                   orderHtml=json.loads(contents["order"])["content"]["rendered"],
                   conflicts=[], declaredOther=[], responses=recorder.responses,
                   sources={k: dict(url=url, status=200, complete=True, year=2027, read=NOW,
                                    version=recorder.revisions[k], sha=hashes[k])
                            for k, url in dict(rule.SOURCE_URLS, days=clock.DAYS, order=clock.ORDER).items()})
    if initial:
        require(report["openReviewIds"] == [key], "OPEN")
    return witness


def package(root, seq):
    return gate.output(root / "authority" / CHANNEL, seq) if seq > 1 else root / "origin"


def selection(root, seq, config):
    m = config["measurement"]
    trust = config["trust"]
    scope = dict(schema=VERSION, simulationOnly=True, observer=trust.observer_key,
                 witnessKey=config["witness"], reviewer=trust.reviewer, signer=trust.signer,
                 parent=config["parentInventory"], sequence=seq-1, channel=CHANNEL,
                 festivalYear=2027, festivalId="rhz-2027",
                 origin=dict(commit=m["commit"], gitSourceSha256=m["gitSourceSha256"],
                             executedSourceSha256=m["checkerSha256"]))
    return SelectionLab(root / str(seq) / "selection.db", scope)


def compare(work, scope, proof, *, newer=False):
    w = provenance.authenticated(proof, scope["witnessKey"])
    run = scope["sequence"] + 1 + int(newer)
    folder = work / w["capture"]
    report = read_json(folder / "change_report.json")
    result = rule.observe(work / "baseline", folder / "candidate_package", report, proof,
                          observer_key=scope["witnessKey"], head=w["head"], editorial=folder / "editorial.json",
                          selected_run=dict(scope["origin"], runId=run, attempt=1))
    require(result["packageResult"] == "AUTO_ELIGIBLE" and result["releaseAuthorized"] is False,
            "TIME_" + result["packageResult"] + str([x["code"] for x in result["findings"]]))
    return dict(scope=digest(scope), run=run, attempt=1, start=NOW if newer else START, end=NOW, status="complete",
                sources={k: {field: item[field] for field in ("url", "sha", "version", "read")}
                         for k, item in w["sources"].items()}, witness=proof, comparison=result)


def attest(root, seq, config, private):
    work = root / str(seq)
    lab = selection(root, seq, config)
    body = compare(work, lab.scope, read_json(work / "proof.json"))
    lab.finish(provenance.signed(body, private))
    folder = work / body["witness"]["body"]["capture"]
    # Bind the selected seven-role witness through the signed receipt, before zipping.
    origin = read_json(folder / "monitor_origin.json")
    save(folder / "monitor_origin.json", dict(origin, comparison=lab.ticket(NOW)))
    m, trust = config["measurement"], config["trust"]
    run = dict(runId=seq, attempt=1, commit=m["commit"])
    artifact = provenance.monitor_artifact(folder)
    evidence = provenance.simulated_observation(
        trust, run, gate.digest(artifact),
        dict(m, workflowSha256=gate.digest((gate.ROOT / trust.workflow).read_bytes())), private)
    save(work / "observation.json", dict(run=run, evidence=evidence))
    return dict(comparison=body["comparison"], roles=body["sources"], evidence=evidence)

def folder_for(root, seq):
    work = root / str(seq)
    capture = read_json(work / "proof.json")["body"]["capture"]
    require(len(capture) == 32 and all(c in "0123456789abcdef" for c in capture), "CAPTURE")
    return work / capture


def material(root, seq):
    record = read_json(root / str(seq) / "observation.json")
    return record["run"], record["evidence"], provenance.monitor_artifact(folder_for(root, seq))


def replay(root, seq, config, db, receipt, now):
    """Use the step clock under the selection write lock, including at the final commit."""
    lab = selection(root, seq, config)
    ticket = lab.selected(db, now)
    row = db.execute("SELECT start,result,signature FROM runs WHERE run=? AND attempt=1", (seq,)).fetchone()
    require(row is not None and row[0] == START and row[1] and row[2], "RUN")
    start, raw, sig = row
    body = provenance.authenticated(dict(body=json.loads(raw), signature=sig), lab.scope["observer"])
    require(digest(body) == ticket, "SUPERSEDED")
    lab.validate_result(body, start, (seq, 1))  # includes verify_roles and a fresh rule.observe
    folder = folder_for(root, seq)
    grant = json.loads(receipt)
    require(grant["origin"]["comparison"] == ticket and body["witness"] == read_json(root / str(seq) / "proof.json")
            and body["witness"]["body"]["capture"] == folder.name
            and canonical(body["witness"]["body"]) == (root / str(seq) / "capture.json").read_bytes()
            and grant["files"] == gate.files(folder / "candidate_package")
            and digest(grant["files"]) == body["comparison"]["candidateSha256"]
            and grant["previousSha256"] == lab.scope["parent"]
            and grant["previousSequence"] == seq-1 and grant["sequence"] == seq, "BINDING")
    key = choice(read_json(folder / "change_report.json"), seq)
    require(grant["decisions"] == {key: "APPROVED"}
            and grant["decisions"] == read_json(root / "editorial.json")["decisions"]
            and (root / "editorial.json").read_bytes() == (folder / "editorial.json").read_bytes(), "DECISION")
    run, evidence, artifact = material(root, seq)
    require(run == dict(runId=seq, attempt=1, commit=config["measurement"]["commit"]), "RUN")
    provenance.verify_run(config["trust"], evidence, run, artifact, receipt)


def open_request(root, seq, cfg):
    """Identifies one review, including the first comparison before a signature exists."""
    work = root / str(seq)
    witness = read_json(work / "open.json")
    order = witness["capture"]
    require(len(order) == 32 and all(c in "0123456789abcdef" for c in order), "ORDER_ID")
    folder = work / order
    report = read_json(folder / "change_report.json")
    require(witness["sequence"] == seq and digest(report) == witness["reportSha256"]
            and witness["head"] == dict(channel=CHANNEL, sequence=seq-1, sha256=cfg["parentInventory"])
            and digest(gate.files(folder / "candidate_package")) == witness["candidateSha256"], "OPEN_REPORT")
    key = choice(report, seq)
    require(report["openReviewIds"] == [key], "OPEN")
    return dict(action="decision", channel=CHANNEL, identity=cfg["trust"].identity,
                sequence=seq, order=order, change=key, expected="PENDING", parent=cfg["parent"],
                comparison=digest(witness), files=witness["candidateSha256"],
                report=gate.digest((folder / "change_report.json").read_bytes()),
                inputs=gate.digest((folder / "inputs.json").read_bytes()))


def withdrawal_view(cfg, seq, accepted):
    decision = cfg["decisions"][seq]
    receipt = decision["receipt"]
    return dict(action="withdraw", expected="APPROVED", request=digest(cfg["request"]),
                grant=digest(decision), comparison=receipt["origin"]["comparison"], accepted=accepted)


def event(db, seq, action):
    row = db.execute("SELECT request FROM commands WHERE seq=? AND action=?", (seq, action)).fetchone()
    return row[0] if row else None


def current_order(root, seq, cfg, db):
    latest, = db.execute("SELECT max(seq) FROM commands").fetchone()
    require(type(seq) is int and latest == seq, "STALE_ORDER")
    raw = event(db, seq, "open")
    require(raw is not None and raw == canonical(cfg.get("request"))
            and raw == canonical(open_request(root, seq, cfg)), "ORDER_BINDING")
    return cfg["request"]


def require_approval(root, seq, cfg, db, receipt):
    request = current_order(root, seq, cfg, db)
    require(not db.execute("SELECT 1 FROM withdrawals WHERE seq=?", (seq,)).fetchone()
            and event(db, seq, "withdraw") is None, "REVOKED")
    require(event(db, seq, "decision") == canonical(request)
            and receipt["decisions"] == {request["change"]: "APPROVED"}
            and digest(receipt["files"]) == request["files"], "ORDER_BINDING")


def approve(root, seq, config, private):
    folder = folder_for(root, seq)
    with cp.transaction(selection(root, seq, config).path) as db, cp.transaction(root / "orders.db") as orders:
        raw = gate.prepare(root / "authority", CHANNEL, folder, seq)
        replay(root, seq, config, db, raw, config["now"])
        receipt = json.loads(raw)
        require_approval(root, seq, config, orders, receipt)
        require(not orders.execute("SELECT 1 FROM approvals WHERE seq=?", (seq,)).fetchone(), "DUPLICATE")
        decision = dict(receipt=receipt, signature=public(signing.sign_bytes_ed25519(raw, private)))
        orders.execute("INSERT INTO approvals VALUES (?,?)", (seq, canonical(decision)))
    return decision


def approval(root, seq):
    with cp.transaction(root / "orders.db") as db:
        row = db.execute("SELECT grant FROM approvals WHERE seq=?", (seq,)).fetchone()
        require(row is not None, "NO_APPROVAL")
        return json.loads(row[0])


def publish(root, seq, config, private, now):
    trust = config["trust"]
    original = gate.review
    with cp.transaction(selection(root, seq, config).path) as db, cp.transaction(root / "orders.db") as orders:
        row = orders.execute("SELECT grant FROM approvals WHERE seq=?", (seq,)).fetchone()
        require(row is not None, "NO_APPROVAL")
        decision = json.loads(row[0])

        def reviewed(directory, ledger, policy, monitor, sequence, snapshot):
            receipt, previous = original(directory, ledger, policy, monitor, sequence, snapshot)
            require(policy["signer"] == trust.signer and policy["reviewer"] == trust.reviewer
                    and policy["keyId"] == KEY_ID and policy["anchor"] == ANCHOR, "POLICY")
            require(gate.files(snapshot) == decision["receipt"]["files"], "SNAPSHOT")
            replay(root, seq, config, db, receipt, now)
            require_approval(root, seq, config, orders, json.loads(receipt))
            require(cp.head(root / "live.db", trust) == config["parent"]
                    and digest(gate.files(previous)) == config["parentInventory"], "PARENT")
            return receipt, previous

        with patch.object(gate, "review", reviewed):
            gate.publish(root / "authority", CHANNEL, folder_for(root, seq), seq,
                         canonical(decision["receipt"]), b64decode(decision["signature"], validate=True), private)


def read_chain(root, limit, trust, decisions, expected=None, *, locked=None):
    """Public verification material only. Validate every link and the ledger's exact exports."""
    require(gate.files(package(root, 1)) == EXPECTED, "ANCHOR")
    previous = ANCHOR
    inventories = {}
    transaction = gate.locked(root / "authority", CHANNEL) if locked is None else nullcontext(locked)
    with transaction as (_, db, policy):
        require((policy["reviewer"], policy["signer"], policy["keyId"], policy["anchor"]) ==
                (trust.reviewer, trust.signer, KEY_ID, ANCHOR), "POLICY")
        rows = db.execute("SELECT seq,receipt,signature,inventory FROM releases ORDER BY seq").fetchall()
        require([row[0] for row in rows] == list(range(2, limit+1)), "LEDGER_SEQUENCE")
        for seq, receipt, sig, inventory in rows:
            grant = gate.verified_grant(policy, seq, receipt, sig)
            require(decisions[seq] == dict(receipt=grant, signature=public(sig))
                    and receipt == canonical(grant) and grant["previousSha256"] == previous
                    and grant["previousSequence"] == seq-1, "AUTHORIZATION")
            data = package(root, seq)
            before = package(root, seq-1)
            key = signing.TrustedKeyEntry(KEY_ID, trust.signer, CHANNEL)
            checked = signing.verify_signed_package(data, gate.SCHEMA, [key], CHANNEL, seq, before)
            require(checked.is_valid and checked.verified_key_id == KEY_ID, "PACKAGE")
            idx = checked.index_data
            require(type(idx["packageSequence"]) is int and idx["packageSequence"] == seq, "EXACT_SEQUENCE")
            raw = (data / INDEX).read_bytes()
            require(raw == encode(signing.build_package_index(data, CHANNEL, seq, idx["publishedAt"], KEY_ID))
                    and signing.verify_bytes_ed25519(raw, b64decode((data / SIG).read_text().strip(), validate=True),
                                                     b64decode(trust.signer)), "INDEX_BYTES")
            actual = gate.files(data)
            require(set(actual) == EXPECTED.keys() | {INDEX, SIG} and digest(actual) == inventory
                    and {p: actual[p] for p in EXPECTED} == grant["files"], "INVENTORY")
            stored = dict(db.execute("SELECT path,contents FROM payload WHERE seq=?", (seq,)))
            require(stored.keys() == actual.keys() and all((data / p).read_bytes() == b for p, b in stored.items()),
                    "EXPORT_BYTES")
            logs = read_json(data / "changelog.json")
            require(logs[:-1] == read_json(before / "changelog.json")
                    and grant["decisions"] == {choice(dict(changes=logs[-1:], metadataChanges=[], reviewHints=[]),
                                                     seq): "APPROVED"}, "LOG")
            old, new = (read_json(d / YEAR)["events"] for d in (before, data))
            require(new[1:] == old[1:] and (new[0]["startTime"], new[0]["endTime"]) == slot(seq)
                    and new[0] == dict(old[0], startTime=slot(seq)[0], endTime=slot(seq)[1],
                                       status="SHIFTED", sources=new[0]["sources"]), "EVENT")
            inventories[seq] = actual
            previous = inventory
    if expected is not None:
        require(inventories == expected, "EXPECTED_CHAIN")
    return inventories

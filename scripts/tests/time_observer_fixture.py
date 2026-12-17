"""Isolated synthetic running orders; feeds the real monitor. Never signs a production release."""
import base64
import hashlib
import json
from datetime import datetime, timedelta
from html import escape
from pathlib import Path
import shutil
import sys

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from fixture_builder import baseline_2027_daily_split_from_assets, build_bands_page_html, build_daily_split_html, write_fixture_set
from rockharz_checker import release_gate as gate, time_observer as rule
from rockharz_checker.diff_engine import _canonical_json_bytes
from rockharz_checker import source_provenance as source
from rockharz_checker.release_provenance import signed
from rockharz_checker.runner import execute_check
from rockharz_checker.signing import generate_ed25519_keypair

NOW = "2026-12-14T12:00:00Z"
YEAR_FILE = "json/festival_2027.json"
ORDER = "https://www.rockharz-festival.com/running-order-2027"
DAYS = "https://www.rockharz-festival.com/tagesaufteilung-und-tagestickets-fuer-das-rockharz-2027"


def write(path, data):
    path.write_bytes(_canonical_json_bytes(data))


def year_file(directory, year):
    write(directory / YEAR_FILE, year)
    manifest = gate.read_json(directory / "manifest.json")
    next(r for r in manifest["years"] if r["year"] == 2027)["checksumSha256"] = gate.digest((directory / YEAR_FILE).read_bytes())
    write(directory / "manifest.json", manifest)


def plus(value, minutes):
    return (datetime.fromisoformat(value) + timedelta(minutes=minutes)).isoformat(timespec="minutes")


class Trial:
    def __init__(self, work, start="2027-07-07T18:00", parallel=False, unknown=False):
        self.work = work
        self.base = work / "baseline"
        shutil.copytree(gate.ROOT / "app/src/main/assets", self.base)
        year = gate.read_json(self.base / YEAR_FILE)
        self.names = {b["bandId"]:b["name"] for b in gate.read_json(self.base / "bands.json")}
        self.events = [e for e in year["events"] if e["dayDate"] == "2027-07-07" and e["type"] == "BAND"][:3]
        for i, e in enumerate(self.events):
            if unknown and i == 0:
                continue
            t = start if i == 0 else ("2027-07-07T18:20" if parallel and i == 1 else f"2027-07-07T{12+i:02d}:00")
            e.update(startTime=t, endTime=plus(t, 30), stage="Dark Stage" if parallel and i == 1 else "Rock Stage",
                     status="SCHEDULED")
        year_file(self.base, year)
        self.editorial = work / "editorial.json"
        write(self.editorial, {"schemaVersion":1, "decisions":{}})
        self.private, public = generate_ed25519_keypair()
        self.public = base64.b64encode(public).decode()
        self.head = dict(channel="production", sequence=1, sha256=rule.fingerprint(gate.files(self.base)))
        # Separate local control-plane selection. The Git identity below belongs only to a virtual test tree.
        checkout = source.worktree(gate.ROOT)
        tree = {k:v.replace(b"\r\n",b"\n") if k.endswith(".py") else v for k,v in checkout.items()}
        committed = source.inventory_hash(tree)
        self.selection = dict(runId=1, attempt=1, commit=hashlib.sha1(("synthetic:"+committed).encode()).hexdigest(),
                              gitSourceSha256=committed, executedSourceSha256=source.inventory_hash(checkout))
        self.html = ""

    def monitor(self, moves=(15,), *, duration=0, stage=None, day=None, extra_artist=None, replacement=False, signing=False):
        names, days = baseline_2027_daily_split_from_assets(self.base)
        if extra_artist:
            names.append(extra_artist)
            days["Samstag, 10. Juli 2027"].append(extra_artist)
        posts = []
        if replacement:
            names.remove("Gutalax")
            names.append("Sodom")
            for members in days.values():
                if "Gutalax" in members:
                    members.remove("Gutalax")
                    members.append("Sodom")
            posts.append(dict(id=90001,slug="billing-update-fuer-das-rockharz-2027",
                              link="https://www.rockharz-festival.com/billing-update-fuer-das-rockharz-2027",
                              date_gmt="2026-12-10T10:00:00",modified_gmt="2026-12-10T10:00:00",
                              title={"rendered":"BILLING-UPDATE FÜR DAS ROCKHARZ 2027"},
                              content={"rendered":"<p>Aus persönlichen Gründen mussten Gutalax ihren Auftritt auf dem ROCKHARZ 2027 leider absagen.</p>"
                                       "<p>Als Ersatz freuen uns sehr, Sodom für das ROCKHARZ 2027 ankündigen zu dürfen!</p>"}))
        daily = dict(id=85254, slug="tagesaufteilung-und-tagestickets-fuer-das-rockharz-2027", link=DAYS,
                     date_gmt="2026-11-19T12:00:00", modified_gmt="2026-12-04T09:03:33",
                     title={"rendered":"Tagesaufteilung 2027"}, content={"rendered":build_daily_split_html(days)})
        heading = "Donnerstag, 08.07.2027" if day else "Mittwoch, 07.07.2027"
        rows = [f"<h3>{heading}</h3>"]
        for e, delta in zip(self.events, moves):
            old = e.get("startTime") or "2027-07-07T18:00"
            start = plus(old, delta)
            end = plus(start, 30 + duration)
            rows.append(f"<p>{start[11:16]} - {end[11:16]} {stage or e.get('stage') or 'Rock Stage'}: "
                        f"{escape(self.names[e['bandId']])}</p>")
        self.html = "".join(rows)
        page = dict(id=999991, slug="running-order-2027", link=ORDER, modified_gmt="2026-12-14T12:00:00",
                    title={"rendered":"Running Order 2027"}, content={"rendered":self.html})
        fixtures = write_fixture_set(self.work / "sources", build_bands_page_html(names), [*posts, daily], running_order_pages=[page],
                                     signings_html=("<h3>Mittwoch, 07.07.2027</h3><p>16:00 ARCH ENEMY</p>"
                                                    if signing else "<h3>Autogrammstunden 2026</h3>"))
        before = source.inventory_hash(source.worktree(gate.ROOT))
        result = execute_check(self.base, gate.SCHEMA, self.work / "monitor", fixture_dir=fixtures,
                               editorial_file=self.editorial, now_iso=NOW)
        if result.exit_code:
            raise AssertionError(result.status.last_error)
        self.report = result.report_payload
        self.candidate = result.candidate_dir or self.base
        self.witness = dict(origin=self.selection.copy(),checkoutBefore=before,checkoutAfter=source.inventory_hash(source.worktree(gate.ROOT)),
                            schema=rule.WITNESS_SCHEMA, simulationOnly=True, head=self.head.copy(),
                            sequence=1 + int(result.candidate_dir is not None), festivalId="rhz-2027",
                            checkedAt=NOW, hadRunningOrder=True, orderHtml=self.html, conflicts=[], declaredOther=[],
                            sources={role:dict(url=url, status=200, complete=True, year=2027) for role,url in
                                     dict(rule.SOURCE_URLS, days=DAYS, order=ORDER).items()})
        self.bind()
        return self

    def refresh_candidate_inventory(self):
        checksums = gate.files(self.candidate)
        self.report["candidateChecksumsSha256"] = checksums
        self.report["status"]["lastSuccessfulSnapshot"]["candidateDigest"] = gate.digest(
            json.dumps(checksums, sort_keys=True).encode())

    def bind(self):
        self.witness.update(candidateSha256=rule.fingerprint(gate.files(self.candidate)),
                            reportSha256=rule.fingerprint(self.report))

    def observe(self):
        return rule.observe(self.base, self.candidate, self.report, signed(self.witness, self.private),
                            observer_key=self.public, head=self.head, editorial=self.editorial, selected_run=self.selection)

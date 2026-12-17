"""Synthetic runner/control-plane fixtures. No credentials, commits or network services required."""
import base64
from dataclasses import asdict
import hashlib
import json
import os
from pathlib import Path
import sys
from unittest.mock import patch

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
import check_rockharz_data
from rockharz_checker import release_gate as gate, release_checkpoint as state, release_site as site
from rockharz_checker import source_provenance as source
from rockharz_checker.release_provenance import Trust, monitor_artifact, simulated_observation
from rockharz_checker.signing import generate_ed25519_keypair, sign_bytes_ed25519
from test_release_gate import monitored_fixture


def public(raw):
    return base64.b64encode(raw).decode()


def catalog(path):
    # This is the protected service's synthetic Git tree, captured BEFORE the runner starts.
    tree = {k: (v.replace(b"\r\n", b"\n") if k.endswith(".py") else v) for k,v in source.worktree(gate.ROOT).items()}
    path.write_bytes(gate.canonical({k: public(v) for k,v in tree.items()}))


def read_catalog(path):
    tree = {k: base64.b64decode(v) for k,v in gate.read_json(path).items()}
    # A fixture identifier only; no Git commit is created or claimed at this ID.
    commit = hashlib.sha1(("synthetic-only:" + source.inventory_hash(tree)).encode()).hexdigest()
    return tree, commit


def observe(trust, treefile, number, artifact, private):
    tree, commit = read_catalog(treefile)
    selection = {"runId": number, "attempt": 1, "commit": commit}
    measured = {"commit": commit, "workflowSha256": gate.digest((gate.ROOT / trust.workflow).read_bytes()),
                **source.compare(tree, source.worktree(gate.ROOT))}
    evidence = simulated_observation(trust, selection, gate.digest(artifact), measured, private)
    return selection, evidence


def make_trust(channel, signer, reviewer, key_id, cp, observer):
    return Trust(channel, key_id, signer, reviewer, cp, observer, "fixture/RHZ", 901,
                 ".github/workflows/rockharz-data-check.yml", 902,
                 gate.digest((gate.ROOT / ".github/workflows/rockharz-data-check.yml").read_bytes()), "refs/heads/master")


def run():
    action, folder, *args = sys.argv[1:]
    work = Path(folder)
    if action == "catalog":
        catalog(work / "fixture-tree.json")
        return
    if action == "host":
        cp, cp_pub = generate_ed25519_keypair()
        observer, obs_pub = generate_ed25519_keypair()
        with gate.locked(work / "authority", "production") as (_, _, policy):
            trust = make_trust("production", policy["signer"], policy["reviewer"], policy["keyId"], public(cp_pub), public(obs_pub))
        # Retain only public verification material in the private evidence directory.
        (work / "fixture-trust.json").write_bytes(gate.canonical(asdict(trust)))
        objects, refs = work / "private-objects.sqlite3", work / "independent-ref.sqlite3"
        state.create_store(objects, references=False)
        state.create_store(refs, references=True)
        state.provision(refs, trust)
        artifact = monitor_artifact(work / "approved")
        selection, evidence = observe(trust, work / "fixture-tree.json", 701, artifact, observer)
        (work / "fixture-selection.json").write_bytes(gate.canonical(selection))
        selected = state.seal(work / "authority", objects, refs, trust, state.head(refs, trust),
                              selection, evidence, artifact, cp)
        state.restore(work / "fresh-authority", objects, refs, trust, work / "editorial.json")
        ref, version = site.upload(work / "hosting", objects, refs, trust)
        assert ref == selected
        active = site.activate(work / "hosting", objects, refs, trust, ref, version)
        (work / "served-path.txt").write_text(str(active), encoding="utf-8")
        return
    tree, commit = read_catalog(work / "fixture-tree.json")
    with patch.object(source, "git_tree", return_value=tree), patch.object(source, "revision", return_value=commit):
        if action == "monitor":
            sys.exit(check_rockharz_data.main(args))
        if action != "produce":
            raise ValueError(action)
        cfg = gate.read_json(work / "request.json")
        trust = Trust(**cfg["trust"])
        if cfg["first"]:
            gate.initialize(work / "authority", trust.channel, trust.reviewer, trust.signer, trust.key_id, work / "editorial.json")
        with gate.locked(work / "authority", trust.channel) as (directory, db, policy):
            seq, _, baseline = gate.predecessor(directory, db, policy)
        prior = gate.read_json(work / "editorial.json")["decisions"]
        monitor = monitored_fixture(work, baseline, work / "editorial.json", cfg["artist"], prior)
        receipt = gate.prepare(work / "authority", trust.channel, monitor, seq+1)
        gate.publish(work / "authority", trust.channel, monitor, seq+1, receipt,
                     sign_bytes_ed25519(receipt, os.environ["FIXTURE_REVIEW"].encode()), os.environ["FIXTURE_PACKAGE"].encode())
        (work / "artifact.zip").write_bytes(monitor_artifact(monitor))


if __name__ == "__main__":
    run()

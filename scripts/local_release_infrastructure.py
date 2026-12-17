#!/usr/bin/env python3
"""Operate the offline checkpoint and hosting models. There is no network adapter."""
import argparse
import json
import os
from pathlib import Path
import sys

from rockharz_checker import release_checkpoint as state, release_site as site
from rockharz_checker.release_gate import read_json
from rockharz_checker.release_provenance import Trust


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    commands = parser.add_subparsers(dest="action", required=True)
    for name in ("create-objects", "create-references", "provision-channel", "head", "status", "seal", "restore", "upload", "activate"):
        sub = commands.add_parser(name)
        if name.startswith("create-"):
            sub.add_argument("--path", type=Path, required=True)
            continue
        sub.add_argument("--trust", type=Path, required=True)
        sub.add_argument("--references", type=Path, required=True)
        if name in ("head", "status", "provision-channel"):
            continue
        sub.add_argument("--objects", type=Path, required=True)
        if name in ("seal", "restore"):
            sub.add_argument("--root", type=Path, required=True)
        if name == "seal":
            for arg in ("parent", "selection", "evidence", "artifact"):
                sub.add_argument("--" + arg, type=Path, required=True)
            sub.add_argument("--checkpoint-key-env", required=True)
        if name == "restore":
            sub.add_argument("--editorial-file", type=Path, required=True)
        if name in ("upload", "activate"):
            sub.add_argument("--host", type=Path, required=True)
        if name == "activate":
            sub.add_argument("--deployment", type=Path, required=True)
    args = parser.parse_args()
    if args.action.startswith("create-"):
        return state.create_store(args.path, references=args.action == "create-references")
    trust = Trust(**read_json(args.trust))
    if args.action == "provision-channel":
        return state.provision(args.references, trust)
    if args.action == "status":
        return site.deployment_status(args.references, trust)
    if args.action == "head":
        return state.head(args.references, trust)
    common = args.objects, args.references, trust
    if args.action == "seal":
        return state.seal(args.root, *common, read_json(args.parent), read_json(args.selection),
                          read_json(args.evidence), args.artifact.read_bytes(), os.environ[args.checkpoint_key_env].encode())
    if args.action == "restore":
        return state.restore(args.root, *common, args.editorial_file)
    if args.action == "upload":
        ref, version = site.upload(args.host, *common)
        return {"head": ref, "deploymentId": version}
    deployment = read_json(args.deployment)
    return str(site.activate(args.host, *common, deployment["head"], deployment["deploymentId"]))


if __name__ == "__main__":
    try:
        print(json.dumps(main(), ensure_ascii=False))
    except Exception as exc:
        sys.exit(f"Lokale Infrastrukturprüfung fehlgeschlagen: {exc}")

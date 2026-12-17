#!/usr/bin/env python3
"""Verify packages or prepare, authorize and export immutable local releases."""
import argparse
import os
from pathlib import Path
import sys
import json
from typing import List

from rockharz_checker import release_gate as gate
from rockharz_checker.signing import TrustedKeyEntry, verify_signed_package


def _load_keyring(keyring_path: Path) -> List[TrustedKeyEntry]:
    data = json.loads(keyring_path.read_text(encoding="utf-8"))
    entries: List[TrustedKeyEntry] = []
    for item in data.get("keys") or []:
        entries.append(
            TrustedKeyEntry(
                key_id=str(item["keyId"]),
                public_key_base64=str(item["publicKeyBase64"]),
                channel=str(item["channel"]),
                status=str(item.get("status", "ACTIVE")),
            )
        )
    return entries


def main(argv=None):
    argv = sys.argv[1:] if argv is None else argv
    parser = argparse.ArgumentParser(description=__doc__)
    if "--verify-only" in argv:
        parser.add_argument("--verify-only", action="store_true", required=True)
        for option in ("output-dir", "schema-dir", "keyring-file"):
            parser.add_argument("--" + option, type=Path, required=True)
        parser.add_argument("--channel", choices=gate.FLOORS, default="production")
        parser.add_argument("--package-sequence", type=int, default=1)
        parser.add_argument("--previous-published-dir", type=Path)
        args = parser.parse_args(argv)
        result = verify_signed_package(args.output_dir, args.schema_dir, _load_keyring(args.keyring_file),
                                       args.channel, args.package_sequence, args.previous_published_dir)
        print("OK" if result.is_valid else "\n".join(result.errors))
        return 0 if result.is_valid else 1

    modes = parser.add_subparsers(dest="action", required=True)
    for name in ("init", "prepare", "publish", "export"):
        sub = modes.add_parser(name)
        sub.add_argument("--release-root", type=Path, required=True)
        sub.add_argument("--channel", choices=gate.FLOORS, required=True)
        if name == "init":
            sub.add_argument("--review-public-key", required=True)
            sub.add_argument("--signing-public-key", required=True)
            sub.add_argument("--key-id", required=True)
            sub.add_argument("--editorial-file", type=Path, required=True)
        else:
            sub.add_argument("--package-sequence", type=int, required=True)
        if name in ("prepare", "publish"):
            sub.add_argument("--monitor-dir", type=Path, required=True)
            sub.add_argument("--approval-file", type=Path, required=True)
        if name == "publish":
            sub.add_argument("--approval-signature", type=Path, required=True)
            sub.add_argument("--private-key-env", required=True)
    args = parser.parse_args(argv)
    common = args.release_root, args.channel
    if args.action == "init":
        gate.initialize(*common, args.review_public_key, args.signing_public_key, args.key_id, args.editorial_file)
    elif args.action == "export":
        print(gate.export(*common, args.package_sequence))
    elif args.action == "prepare":
        receipt = gate.prepare(*common, args.monitor_dir, args.package_sequence)
        with args.approval_file.open("xb") as target:
            target.write(receipt)
    else:
        print(gate.publish(*common, args.monitor_dir, args.package_sequence, args.approval_file.read_bytes(),
                           args.approval_signature.read_bytes(), os.environ[args.private_key_env].encode()))
    return 0


if __name__ == "__main__":
    try:
        sys.exit(main())
    except Exception as exc:
        print(f"Freigabeprüfung fehlgeschlagen: {exc}", file=sys.stderr)
        sys.exit(1)

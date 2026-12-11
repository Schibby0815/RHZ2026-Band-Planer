#!/usr/bin/env python3
"""Gated CLI to sign, verify, and stage a validated ROCKHARZ data package for static hosting (Phase 08).

Strictly separates unpublished candidates/reports from published signed packages.
Never embeds or commits private keys.
"""

from __future__ import annotations

import argparse
import json
import os
import sys
from pathlib import Path
from typing import List, Optional

from rockharz_checker.signing import (
    SigningError,
    TrustedKeyEntry,
    sign_and_publish_package,
    verify_signed_package,
)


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


def build_arg_parser() -> argparse.ArgumentParser:
    p = argparse.ArgumentParser(
        description="RHZ Band Planer – Freigabe-, Signier- und Prüfwerkzeug für Online-Datenpakete (Phase 08)."
    )
    p.add_argument("--verify-only", action="store_true", help="Nur bestehendes signiertes Paket prüfen.")
    p.add_argument("--candidate-dir", type=Path, help="Pfad zum geprüften, unveröffentlichten Kandidatenpaket.")
    p.add_argument("--output-dir", type=Path, required=True, help="Zielverzeichnis für signiertes Paket (oder Prüfziel bei --verify-only).")
    p.add_argument("--schema-dir", type=Path, required=True, help="Pfad zu app/src/main/resources/schema.")
    p.add_argument("--channel", choices=["production", "archive_test"], default="production")
    p.add_argument("--package-sequence", type=int, default=1, help="Monoton steigende Paket-Sequenznummer.")
    p.add_argument("--key-id", type=str, help="Key-ID des signierenden Ed25519-Schlüssels.")
    p.add_argument(
        "--private-key-env",
        type=str,
        default="RHZ_DATA_SIGNING_PRIVATE_KEY_PEM",
        help="Name der Umgebungsvariable mit PKCS#8-PEM-Privatschlüssel.",
    )
    p.add_argument("--private-key-file", type=Path, default=None, help="Lokaler Pfad zu privater PEM-Datei (nur lokal/Test).")
    p.add_argument("--keyring-file", type=Path, default=None, help="JSON-Keyring mit vertrauenswürdigen Public Keys (für --verify-only).")
    p.add_argument("--previous-published-dir", type=Path, default=None, help="Vorheriger veröffentlichter Stand für Archiv-/Versionsschutz.")
    p.add_argument("--publish-state-file", type=Path, default=None, help="Persistente publish_state.json.")
    p.add_argument("--published-at", type=str, default=None, help="Optionaler ISO-8601-UTC-Zeitstempel.")
    p.add_argument("--target-year", type=int, default=None, help="Zieljahr für publishedAt-Stempel.")
    p.add_argument("--allow-unchanged-version", action="store_true", help="Baseline-Prüfung erlaubt gleiche dataVersion.")
    return p


def main(argv: Optional[List[str]] = None) -> int:
    args = build_arg_parser().parse_args(argv)

    if args.verify_only:
        if not args.keyring_file or not args.keyring_file.is_file():
            print("FEHLER: --verify-only erfordert eine gültige --keyring-file.", file=sys.stderr)
            return 2
        keys = _load_keyring(args.keyring_file)
        res = verify_signed_package(
            package_dir=args.output_dir,
            schema_dir=args.schema_dir,
            trusted_keys=keys,
            expected_channel=args.channel,
            min_package_sequence=args.package_sequence,
            previous_verified_dir=args.previous_published_dir,
        )
        if not res.is_valid:
            print("VERIFIKATION FEHLGESCHLAGEN:", file=sys.stderr)
            for err in res.errors:
                print(f"  - {err}", file=sys.stderr)
            return 1
        print(
            f"OK: Signiertes Paket verifiziert (channel={args.channel}, "
            f"sequence={res.index_data['packageSequence']}, keyId={res.verified_key_id})."  # type: ignore[index]
        )
        return 0

    if not args.candidate_dir or not args.key_id:
        print("FEHLER: Signierung erfordert --candidate-dir und --key-id.", file=sys.stderr)
        return 2

    priv_pem_bytes: Optional[bytes] = None
    if args.private_key_file is not None:
        priv_pem_bytes = args.private_key_file.read_bytes()
    else:
        env_val = os.environ.get(args.private_key_env, "").strip()
        if env_val:
            priv_pem_bytes = (env_val + "\n").encode("utf-8")

    if not priv_pem_bytes:
        print(
            f"FEHLER: Kein Ed25519-Privatschlüssel bereitgestellt (weder --private-key-file noch ${args.private_key_env}).",
            file=sys.stderr,
        )
        return 2

    try:
        pub = sign_and_publish_package(
            candidate_dir=args.candidate_dir,
            output_published_dir=args.output_dir,
            schema_dir=args.schema_dir,
            private_key_pem=priv_pem_bytes,
            key_id=args.key_id,
            channel=args.channel,
            package_sequence=args.package_sequence,
            published_at=args.published_at,
            previous_published_dir=args.previous_published_dir,
            target_year=args.target_year,
            expect_data_change=not args.allow_unchanged_version,
            publish_state_file=args.publish_state_file,
        )
        print(
            f"VERÖFFENTLICHUNGSPAKET ERZEUGT: dir={pub.published_dir}, channel={pub.channel}, "
            f"sequence={pub.package_sequence}, files={pub.file_count}, indexSha256={pub.index_sha256}"
        )
        return 0
    except (SigningError, Exception) as exc:
        print(f"FEHLER BEI SIGNIERUNG/FREIGABE: {exc}", file=sys.stderr)
        return 1


if __name__ == "__main__":
    raise SystemExit(main())

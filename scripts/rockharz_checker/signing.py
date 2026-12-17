"""Ed25519 package index signing, verification, and gated publish pipeline (Phase 08).

Uses standard cryptographic providers exclusively (Python `cryptography` if installed,
otherwise OpenSSL 3.x CLI with Ed25519). Zero custom cryptographic primitives.
"""

from __future__ import annotations

import base64
import json
import shutil
import subprocess
import tempfile
from dataclasses import dataclass, field
from datetime import datetime, timezone
from pathlib import Path
from typing import Any, Dict, Iterable, List, Optional, Sequence, Tuple

from .runner import PathSafetyError, _assert_no_symlink_components, _assert_no_symlinks_inside, _paths_overlap
from .validator import (
    ValidationReport,
    compute_sha256,
    is_allowed_binary_media_path,
    strict_json_loads,
    validate_against_schema,
    validate_candidate_against_baseline,
    validate_package_directory,
)

# RFC 8410 DER SubjectPublicKeyInfo prefix for Ed25519 (OID 1.3.101.112)
_ED25519_SPKI_PREFIX = bytes.fromhex("302a300506032b6570032100")
_VALID_CHANNELS = ("production", "archive_test")
_VALID_KEY_STATUSES = ("ACTIVE", "VERIFY_ONLY", "REVOKED")
_PACKAGE_INDEX_NAME = "package_index.json"
_PACKAGE_SIG_NAME = "package_index.json.sig"

_REPO_ROOT = Path(__file__).resolve().parent.parent.parent
_PROTECTED_ASSET_DIRS = (
    (_REPO_ROOT / "app" / "src" / "main" / "assets").resolve(),
    (_REPO_ROOT / "app" / "src" / "archiveTest" / "assets").resolve(),
)


class SigningError(Exception):
    """Raised when Ed25519 signing, key handling, or publish gating fails."""


@dataclass(frozen=True)
class TrustedKeyEntry:
    key_id: str
    public_key_base64: str
    channel: str
    status: str = "ACTIVE"  # ACTIVE, VERIFY_ONLY, REVOKED

    def raw_public_key_bytes(self) -> bytes:
        try:
            raw = base64.b64decode(self.public_key_base64, validate=True)
        except Exception as exc:
            raise SigningError(f"Ungültige Base64-Kodierung für Public Key '{self.key_id}': {exc}") from exc
        if len(raw) != 32:
            raise SigningError(
                f"Ungültige Ed25519-Public-Key-Länge für '{self.key_id}': {len(raw)} Bytes (erwartet 32)."
            )
        return raw


@dataclass
class PublishResult:
    published_dir: Path
    index_path: Path
    signature_path: Path
    package_sequence: int
    published_at: str
    channel: str
    key_id: str
    file_count: int
    index_sha256: str


@dataclass
class SignatureVerificationResult:
    is_valid: bool
    errors: List[str] = field(default_factory=list)
    index_data: Optional[Dict[str, Any]] = None
    verified_key_id: Optional[str] = None


def _has_cryptography_ed25519() -> bool:
    try:
        from cryptography.hazmat.primitives.asymmetric import ed25519  # noqa: F401
        return True
    except ImportError:
        return False


def _locate_openssl() -> str:
    found = shutil.which("openssl")
    if found:
        return found
    for candidate in (
        Path(r"C:\Program Files\Git\usr\bin\openssl.exe"),
        Path(r"C:\Program Files\Git\mingw64\bin\openssl.exe"),
        Path("/usr/bin/openssl"),
        Path("/usr/local/bin/openssl"),
    ):
        if candidate.is_file():
            return str(candidate)
    raise SigningError(
        "Weder Python-Paket 'cryptography' noch 'openssl'-Binary verfügbar. "
        "Ed25519-Signierung erfordert einen Standard-Kryptografie-Provider."
    )


def _run_openssl(args: Sequence[str], cwd: Optional[Path] = None) -> bytes:
    exe = _locate_openssl()
    proc = subprocess.run(
        [exe, *args],
        cwd=str(cwd) if cwd else None,
        capture_output=True,
        check=False,
    )
    if proc.returncode != 0:
        err_msg = proc.stderr.decode("utf-8", errors="replace").strip()
        raise SigningError(f"OpenSSL-Befehl fehlgeschlagen ({' '.join(args[:2])}): {err_msg}")
    return proc.stdout


def generate_ed25519_keypair() -> Tuple[bytes, bytes]:
    """Generates a new Ed25519 keypair and returns (private_key_pem_bytes, raw_32byte_public_key)."""
    if _has_cryptography_ed25519():
        from cryptography.hazmat.primitives import serialization
        from cryptography.hazmat.primitives.asymmetric import ed25519

        priv = ed25519.Ed25519PrivateKey.generate()
        priv_pem = priv.private_bytes(
            encoding=serialization.Encoding.PEM,
            format=serialization.PrivateFormat.PKCS8,
            encryption_algorithm=serialization.NoEncryption(),
        )
        raw_pub = priv.public_key().public_bytes(
            encoding=serialization.Encoding.Raw,
            format=serialization.PublicFormat.Raw,
        )
        return priv_pem, raw_pub

    with tempfile.TemporaryDirectory(prefix="rhz_ed25519_gen_") as tmp:
        tmp_path = Path(tmp)
        priv_file = tmp_path / "private.pem"
        pub_der_file = tmp_path / "public.der"
        _run_openssl(["genpkey", "-algorithm", "ED25519", "-out", str(priv_file)])
        _run_openssl(["pkey", "-in", str(priv_file), "-pubout", "-outform", "DER", "-out", str(pub_der_file)])
        priv_pem = priv_file.read_bytes()
        pub_der = pub_der_file.read_bytes()
        if not pub_der.startswith(_ED25519_SPKI_PREFIX) or len(pub_der) != 44:
            raise SigningError("Unerwartetes DER-Format für erzeugten Ed25519-Public-Key.")
        return priv_pem, pub_der[len(_ED25519_SPKI_PREFIX):]


def extract_raw_public_key_from_private_pem(private_key_pem: bytes) -> bytes:
    """Derives the 32-byte raw Ed25519 public key from a PKCS#8 PEM private key."""
    if _has_cryptography_ed25519():
        from cryptography.hazmat.primitives import serialization
        from cryptography.hazmat.primitives.asymmetric import ed25519

        priv = serialization.load_pem_private_key(private_key_pem, password=None)
        if not isinstance(priv, ed25519.Ed25519PrivateKey):
            raise SigningError("Schlüssel ist kein Ed25519-Privatschlüssel.")
        return priv.public_key().public_bytes(
            encoding=serialization.Encoding.Raw,
            format=serialization.PublicFormat.Raw,
        )

    with tempfile.TemporaryDirectory(prefix="rhz_ed25519_pub_") as tmp:
        tmp_path = Path(tmp)
        priv_file = tmp_path / "private.pem"
        pub_der_file = tmp_path / "public.der"
        priv_file.write_bytes(private_key_pem)
        _run_openssl(["pkey", "-in", str(priv_file), "-pubout", "-outform", "DER", "-out", str(pub_der_file)])
        pub_der = pub_der_file.read_bytes()
        if not pub_der.startswith(_ED25519_SPKI_PREFIX) or len(pub_der) != 44:
            raise SigningError("Privatschlüssel ist kein gültiger Ed25519-Schlüssel.")
        return pub_der[len(_ED25519_SPKI_PREFIX):]


def sign_bytes_ed25519(message: bytes, private_key_pem: bytes) -> bytes:
    """Computes a standard 64-byte RFC 8032 Ed25519 signature over `message`."""
    if _has_cryptography_ed25519():
        from cryptography.hazmat.primitives import serialization
        from cryptography.hazmat.primitives.asymmetric import ed25519

        priv = serialization.load_pem_private_key(private_key_pem, password=None)
        if not isinstance(priv, ed25519.Ed25519PrivateKey):
            raise SigningError("Privatschlüssel ist kein Ed25519-Schlüssel.")
        sig = priv.sign(message)
        if len(sig) != 64:
            raise SigningError(f"Unerwartete Signaturlänge: {len(sig)}")
        return sig

    with tempfile.TemporaryDirectory(prefix="rhz_ed25519_sign_") as tmp:
        tmp_path = Path(tmp)
        priv_file = tmp_path / "private.pem"
        msg_file = tmp_path / "message.bin"
        sig_file = tmp_path / "message.sig"
        priv_file.write_bytes(private_key_pem)
        msg_file.write_bytes(message)
        _run_openssl(
            [
                "pkeyutl",
                "-sign",
                "-inkey",
                str(priv_file),
                "-rawin",
                "-in",
                str(msg_file),
                "-out",
                str(sig_file),
            ]
        )
        sig = sig_file.read_bytes()
        if len(sig) != 64:
            raise SigningError(f"Unerwartete Signaturlänge von OpenSSL: {len(sig)}")
        return sig


def verify_bytes_ed25519(message: bytes, signature: bytes, raw_public_key: bytes) -> bool:
    """Verifies a 64-byte RFC 8032 Ed25519 signature against a 32-byte raw public key."""
    if len(signature) != 64 or len(raw_public_key) != 32:
        return False

    if _has_cryptography_ed25519():
        from cryptography.exceptions import InvalidSignature
        from cryptography.hazmat.primitives.asymmetric import ed25519

        try:
            pub = ed25519.Ed25519PublicKey.from_public_bytes(raw_public_key)
            pub.verify(signature, message)
            return True
        except InvalidSignature:
            return False
        except Exception:
            return False

    with tempfile.TemporaryDirectory(prefix="rhz_ed25519_verify_") as tmp:
        tmp_path = Path(tmp)
        pub_der_file = tmp_path / "public.der"
        msg_file = tmp_path / "message.bin"
        sig_file = tmp_path / "message.sig"
        pub_der_file.write_bytes(_ED25519_SPKI_PREFIX + raw_public_key)
        msg_file.write_bytes(message)
        sig_file.write_bytes(signature)

        exe = _locate_openssl()
        proc = subprocess.run(
            [
                exe,
                "pkeyutl",
                "-verify",
                "-pubin",
                "-inkey",
                str(pub_der_file),
                "-keyform",
                "DER",
                "-rawin",
                "-in",
                str(msg_file),
                "-sigfile",
                str(sig_file),
            ],
            capture_output=True,
            check=False,
        )
        return proc.returncode == 0


def _collect_package_files(package_dir: Path) -> List[Tuple[str, bytes]]:
    """Collects all canonical data package files (excluding package_index.json / .sig) sorted by POSIX path."""
    manifest_path = package_dir / "manifest.json"
    if not manifest_path.is_file():
        raise SigningError(f"manifest.json fehlt im Paketverzeichnis: {package_dir}")

    manifest = strict_json_loads(manifest_path.read_text(encoding="utf-8"))
    expected_paths = [
        "manifest.json",
        "bands.json",
        "id_registry.json",
        "themes.json",
        "changelog.json",
    ]
    for yr in manifest.get("years") or []:
        data_url = yr.get("dataUrl")
        if data_url:
            expected_paths.append(data_url)

    # Include verified/referenced binary band image assets (`band_images/...`) from bands.json
    bands_path = package_dir / "bands.json"
    if bands_path.is_file() and not bands_path.is_symlink():
        bands_obj = strict_json_loads(bands_path.read_text(encoding="utf-8"))
        if isinstance(bands_obj, list):
            for band_entry in bands_obj:
                for img in band_entry.get("images") or []:
                    lp = img.get("localAssetPath")
                    if lp and is_allowed_binary_media_path(lp):
                        expected_paths.append(lp)

    expected_paths = sorted(set(expected_paths))
    collected: List[Tuple[str, bytes]] = []
    for rel in expected_paths:
        fpath = package_dir / rel
        if not fpath.is_file() or fpath.is_symlink():
            raise SigningError(f"Erforderliche Paketdatei fehlt oder ist ein Symlink: {rel}")
        collected.append((rel, fpath.read_bytes()))
    return collected


def build_package_index(
    package_dir: Path,
    channel: str,
    package_sequence: int,
    published_at: str,
    key_id: str,
) -> Dict[str, Any]:
    """Constructs the canonical `package_index.json` dict cryptographically binding all package files."""
    if channel not in _VALID_CHANNELS:
        raise SigningError(f"Ungültiger Kanal '{channel}'. Erlaubt: {_VALID_CHANNELS}")
    if package_sequence < 1:
        raise SigningError(f"packageSequence muss >= 1 sein, erhalten: {package_sequence}")

    manifest = strict_json_loads((package_dir / "manifest.json").read_text(encoding="utf-8"))
    files = _collect_package_files(package_dir)

    years_summary = [
        {
            "festivalId": str(yr["festivalId"]),
            "year": int(yr["year"]),
            "dataVersion": int(yr["dataVersion"]),
        }
        for yr in sorted(manifest["years"], key=lambda y: int(y["year"]))
    ]
    file_entries = [
        {
            "path": rel,
            "sizeBytes": len(raw),
            "sha256": compute_sha256(raw),
        }
        for rel, raw in files
    ]

    return {
        "schemaVersion": 1,
        "channel": channel,
        "packageSequence": int(package_sequence),
        "publishedAt": published_at,
        "keyId": key_id,
        "latestYear": int(manifest["latestYear"]),
        "years": years_summary,
        "files": file_entries,
    }


def _assert_safe_publish_paths(
    candidate_dir: Path,
    output_published_dir: Path,
    schema_dir: Path,
    previous_published_dir: Optional[Path],
    publish_state_file: Optional[Path],
) -> None:
    _assert_no_symlink_components(candidate_dir, "Kandidaten-Verzeichnis")
    _assert_no_symlinks_inside(candidate_dir, "Kandidaten-Verzeichnis")
    _assert_no_symlink_components(output_published_dir, "Veröffentlichungs-Verzeichnis")
    _assert_no_symlink_components(schema_dir, "Schema-Verzeichnis")
    if previous_published_dir is not None:
        _assert_no_symlink_components(previous_published_dir, "Vorheriges Veröffentlichungs-Verzeichnis")
    if publish_state_file is not None:
        _assert_no_symlink_components(publish_state_file, "Veröffentlichungs-Statusdatei")

    protected = [
        ("Kandidaten-Verzeichnis", candidate_dir),
        ("Schema-Verzeichnis", schema_dir),
        ("Geschütztes Produktions-Asset-Verzeichnis", _PROTECTED_ASSET_DIRS[0]),
        ("Geschütztes Archiv-Test-Asset-Verzeichnis", _PROTECTED_ASSET_DIRS[1]),
    ]
    if previous_published_dir is not None:
        protected.append(("Vorheriges Veröffentlichungs-Verzeichnis", previous_published_dir))

    for label, path in protected:
        if _paths_overlap(output_published_dir, path):
            raise PathSafetyError(
                f"Pfadschutz: Veröffentlichungs-Verzeichnis '{output_published_dir}' darf sich nicht mit "
                f"{label} ('{path}') überschneiden."
            )
        if publish_state_file is not None and _paths_overlap(publish_state_file, path):
            raise PathSafetyError(
                f"Pfadschutz: Veröffentlichungs-Statusdatei '{publish_state_file}' darf sich nicht mit "
                f"{label} ('{path}') überschneiden."
            )


def _stamp_published_at_on_target_year(
    staging_dir: Path,
    published_at: str,
    target_year: Optional[int],
) -> None:
    """Sets `publishedAt` on the target year (if null) and refreshes its manifest SHA-256 checksum."""
    manifest_path = staging_dir / "manifest.json"
    manifest = strict_json_loads(manifest_path.read_text(encoding="utf-8"))
    yr_to_stamp = target_year if target_year is not None else int(manifest["latestYear"])

    updated = False
    for yr_entry in manifest["years"]:
        if int(yr_entry["year"]) == yr_to_stamp:
            y_path = staging_dir / yr_entry["dataUrl"]
            y_data = strict_json_loads(y_path.read_text(encoding="utf-8"))
            if y_data.get("programStatus") == "ARCHIVED":
                # Never touch archived historical year files!
                return
            if not y_data.get("publishedAt"):
                y_data["publishedAt"] = published_at
                y_bytes = (json.dumps(y_data, ensure_ascii=False, indent=2) + "\n").encode("utf-8")
                y_path.write_bytes(y_bytes)
                yr_entry["checksumSha256"] = compute_sha256(y_bytes)
                updated = True
            break

    if updated:
        manifest_bytes = (json.dumps(manifest, ensure_ascii=False, indent=2) + "\n").encode("utf-8")
        manifest_path.write_bytes(manifest_bytes)


def _stage_signed_package(
    candidate_dir: Path,
    output_published_dir: Path,
    schema_dir: Path,
    private_key_pem: bytes,
    key_id: str,
    channel: str,
    package_sequence: int,
    published_at: Optional[str] = None,
    previous_published_dir: Optional[Path] = None,
    target_year: Optional[int] = None,
    expect_data_change: bool = True,
    publish_state_file: Optional[Path] = None,
    stamp_year: bool = True,
) -> PublishResult:
    """
    Validates an unpublished candidate package, stamps `publishedAt` on non-archived target year,
    generates and Ed25519-signs `package_index.json` + `package_index.json.sig`, self-verifies the
    signed result, and writes it cleanly into `output_published_dir` (strictly separated from
    reports and unpublished candidates).
    """
    candidate_dir = Path(candidate_dir)
    output_published_dir = Path(output_published_dir)
    schema_dir = Path(schema_dir)
    if previous_published_dir is not None:
        previous_published_dir = Path(previous_published_dir)
    if publish_state_file is not None:
        publish_state_file = Path(publish_state_file)

    if channel not in _VALID_CHANNELS:
        raise SigningError(f"Ungültiger Kanal: {channel}")
    if package_sequence < 1:
        raise SigningError(f"packageSequence muss >= 1 sein: {package_sequence}")

    _assert_safe_publish_paths(
        candidate_dir=candidate_dir,
        output_published_dir=output_published_dir,
        schema_dir=schema_dir,
        previous_published_dir=previous_published_dir,
        publish_state_file=publish_state_file,
    )

    if publish_state_file is not None and publish_state_file.exists():
        raise SigningError("Statusdatei für historisches Testpaket existiert bereits.")
    if output_published_dir.exists():
        raise SigningError("Veröffentlichungsziel existiert bereits.")
    pub_ts = published_at or datetime.now(timezone.utc).replace(microsecond=0).strftime("%Y-%m-%dT%H:%M:%SZ")

    # Enforce monotonic packageSequence against previous published index if present
    if previous_published_dir is not None:
        prev_index_path = previous_published_dir / _PACKAGE_INDEX_NAME
        if prev_index_path.is_file():
            prev_idx = strict_json_loads(prev_index_path.read_text(encoding="utf-8"))
            prev_seq = int(prev_idx.get("packageSequence", 0))
            if package_sequence <= prev_seq:
                raise SigningError(
                    f"Versionsrückschritt verhindert: packageSequence {package_sequence} <= bisherige {prev_seq}."
                )

    output_published_dir.parent.mkdir(parents=True, exist_ok=True)
    staging_dir = Path(tempfile.mkdtemp(prefix="rhz_publish_stage_", dir=str(output_published_dir.parent)))
    try:
        # 1. Copy ONLY valid package files from candidate (never copy reports, stray files, or old sigs)
        cand_files = _collect_package_files(candidate_dir)
        for rel, raw in cand_files:
            dest = staging_dir / rel
            dest.parent.mkdir(parents=True, exist_ok=True)
            dest.write_bytes(raw)

        # 2. Stamp publishedAt on active non-archived year if null
        if stamp_year:
            _stamp_published_at_on_target_year(staging_dir, pub_ts, target_year)

        # 3. Full schema + domain validation
        val_report = validate_package_directory(staging_dir, schema_dir, allow_signed_index_files=False)
        if not val_report.is_valid:
            raise SigningError("Paket-Validierung vor Signierung fehlgeschlagen: " + "; ".join(val_report.errors))

        # 4. Baseline & archive protection against previous published state (if provided)
        if previous_published_dir is not None:
            manifest_staged = strict_json_loads((staging_dir / "manifest.json").read_text(encoding="utf-8"))
            eff_year = target_year if target_year is not None else int(manifest_staged["latestYear"])
            guard_report = validate_candidate_against_baseline(
                baseline_dir=previous_published_dir,
                candidate_dir=staging_dir,
                target_year=eff_year,
                expect_data_change=expect_data_change,
            )
            if not guard_report.is_valid:
                raise SigningError(
                    "Baseline-/Archivschutz vor Signierung fehlgeschlagen: " + "; ".join(guard_report.errors)
                )

        # 5. Build canonical package_index.json & validate against package_index.schema.json
        index_obj = build_package_index(
            package_dir=staging_dir,
            channel=channel,
            package_sequence=package_sequence,
            published_at=pub_ts,
            key_id=key_id,
        )
        index_schema_path = schema_dir / "package_index.schema.json"
        index_schema = strict_json_loads(index_schema_path.read_text(encoding="utf-8"))
        idx_errs = validate_against_schema(index_obj, index_schema, path=_PACKAGE_INDEX_NAME)
        if idx_errs:
            raise SigningError("package_index.json Schemafehler: " + "; ".join(idx_errs))

        index_bytes = (json.dumps(index_obj, ensure_ascii=False, indent=2) + "\n").encode("utf-8")
        (staging_dir / _PACKAGE_INDEX_NAME).write_bytes(index_bytes)

        # 6. Sign exact index_bytes with Ed25519
        sig_bytes = sign_bytes_ed25519(index_bytes, private_key_pem)
        sig_b64 = base64.b64encode(sig_bytes).decode("ascii") + "\n"
        (staging_dir / _PACKAGE_SIG_NAME).write_text(sig_b64, encoding="ascii")

        # 7. Self-verify complete signed package before moving into output_published_dir
        raw_pub = extract_raw_public_key_from_private_pem(private_key_pem)
        pub_b64 = base64.b64encode(raw_pub).decode("ascii")
        verify_res = verify_signed_package(
            package_dir=staging_dir,
            schema_dir=schema_dir,
            trusted_keys=[TrustedKeyEntry(key_id=key_id, public_key_base64=pub_b64, channel=channel, status="ACTIVE")],
            expected_channel=channel,
            min_package_sequence=package_sequence,
        )
        if not verify_res.is_valid:
            raise SigningError("Selbstprüfung des signierten Pakets fehlgeschlagen: " + "; ".join(verify_res.errors))

        # The caller owns a fresh staging parent. Never remove an existing release.
        if output_published_dir.exists():
            raise SigningError("Veröffentlichungsziel existiert bereits.")
        staging_dir.rename(output_published_dir)

        # 9. Update persistent publish_state.json if requested
        if publish_state_file is not None:
            publish_state_file.parent.mkdir(parents=True, exist_ok=True)
            state_payload = {
                "channel": channel,
                "packageSequence": package_sequence,
                "publishedAt": pub_ts,
                "keyId": key_id,
                "latestYear": index_obj["latestYear"],
                "years": index_obj["years"],
                "indexSha256": compute_sha256(index_bytes),
            }
            with publish_state_file.open("x", encoding="utf-8") as state:
                json.dump(state_payload, state, ensure_ascii=False, indent=2)
                state.write("\n")

        return PublishResult(
            published_dir=output_published_dir,
            index_path=output_published_dir / _PACKAGE_INDEX_NAME,
            signature_path=output_published_dir / _PACKAGE_SIG_NAME,
            package_sequence=package_sequence,
            published_at=pub_ts,
            channel=channel,
            key_id=key_id,
            file_count=len(index_obj["files"]),
            index_sha256=compute_sha256(index_bytes),
        )
    except Exception:
        if staging_dir.exists():
            shutil.rmtree(staging_dir, ignore_errors=True)
        raise


def sign_and_publish_package(candidate_dir, output_published_dir, schema_dir, private_key_pem,
                             key_id, channel, package_sequence, published_at=None, previous_published_dir=None,
                             target_year=None, expect_data_change=True, publish_state_file=None):
    """Compatibility entry point exclusively for the historical archive fixtures #1–#14."""
    if (channel != "archive_test" or not 1 <= package_sequence <= 14
            or not key_id.startswith(("rhz-test-", "rhz-archivetest-"))):
        raise SigningError("Reguläre Pakete benötigen die inhaltsgebundene Veröffentlichungsfreigabe.")
    return _stage_signed_package(candidate_dir, output_published_dir, schema_dir, private_key_pem,
                                 key_id, channel, package_sequence, published_at, previous_published_dir,
                                 target_year, expect_data_change, publish_state_file)


def verify_signed_package(
    package_dir: Path,
    schema_dir: Path,
    trusted_keys: Iterable[TrustedKeyEntry],
    expected_channel: str,
    min_package_sequence: int = 1,
    previous_verified_dir: Optional[Path] = None,
) -> SignatureVerificationResult:
    """
    Performs full end-to-end verification of a signed package directory:
    1. Reads `package_index.json` and `package_index.json.sig` (no symlinks, valid UTF-8, no duplicate JSON keys).
    2. Validates `package_index.json` against `package_index.schema.json`.
    3. Checks channel match, monotonic `packageSequence`, and trusted key status (`ACTIVE`/`VERIFY_ONLY`, rejecting unknown or `REVOKED`).
    4. Verifies Ed25519 signature over the exact `package_index.json` byte payload.
    5. Verifies exact file inventory, exact `sizeBytes`, and exact `sha256` for every bound file (rejecting missing, extra, or tampered files).
    6. Runs full `validate_package_directory` (schemas, domain rules, HTTPS URLs, archive & ID consistency).
    7. Optionally enforces archive & identity stability against `previous_verified_dir`.
    """
    package_dir = Path(package_dir)
    schema_dir = Path(schema_dir)
    errors: List[str] = []

    if not package_dir.is_dir() or package_dir.is_symlink():
        return SignatureVerificationResult(False, [f"Ungültiges Paketverzeichnis: {package_dir}"])

    index_path = package_dir / _PACKAGE_INDEX_NAME
    sig_path = package_dir / _PACKAGE_SIG_NAME
    if not index_path.is_file() or index_path.is_symlink():
        return SignatureVerificationResult(False, [f"Fehlende Datei '{_PACKAGE_INDEX_NAME}'."])
    if not sig_path.is_file() or sig_path.is_symlink():
        return SignatureVerificationResult(False, [f"Fehlende Signaturdatei '{_PACKAGE_SIG_NAME}'."])

    index_bytes = index_path.read_bytes()
    try:
        index_text = index_bytes.decode("utf-8")
        index_obj = strict_json_loads(index_text)
    except (UnicodeDecodeError, json.JSONDecodeError, ValueError) as exc:
        return SignatureVerificationResult(False, [f"Ungültige '{_PACKAGE_INDEX_NAME}': {exc}"])

    index_schema_path = schema_dir / "package_index.schema.json"
    if not index_schema_path.is_file():
        return SignatureVerificationResult(False, [f"Fehlende Schema-Datei: {index_schema_path}"])
    index_schema = strict_json_loads(index_schema_path.read_text(encoding="utf-8"))
    schema_errs = validate_against_schema(index_obj, index_schema, path=_PACKAGE_INDEX_NAME)
    if schema_errs:
        return SignatureVerificationResult(False, schema_errs)

    if index_obj["channel"] != expected_channel:
        errors.append(
            f"Falscher Paket-Kanal: erwartet '{expected_channel}', erhalten '{index_obj['channel']}'."
        )

    seq = int(index_obj["packageSequence"])
    if seq < min_package_sequence:
        errors.append(
            f"Versionsrückschritt abgelehnt: packageSequence {seq} < Mindestversion {min_package_sequence}."
        )

    # Resolve trusted key (supports rotation: ACTIVE and VERIFY_ONLY verify; REVOKED or unknown rejected)
    key_id = str(index_obj["keyId"])
    matching_keys = [k for k in trusted_keys if k.key_id == key_id]
    if not matching_keys:
        errors.append(f"Unbekannter Signaturschlüssel '{key_id}'.")
        return SignatureVerificationResult(False, errors, index_data=index_obj)

    key_entry = matching_keys[0]
    if key_entry.channel != expected_channel:
        errors.append(
            f"Schlüssel '{key_id}' gehört zu Kanal '{key_entry.channel}', nicht '{expected_channel}'."
        )
    if key_entry.status == "REVOKED":
        errors.append(f"Signaturschlüssel '{key_id}' wurde widerrufen (REVOKED).")
    elif key_entry.status not in ("ACTIVE", "VERIFY_ONLY"):
        errors.append(f"Unbekannter Schlüsselstatus '{key_entry.status}' für '{key_id}'.")

    # Decode & verify Ed25519 signature
    try:
        sig_raw = base64.b64decode(sig_path.read_text(encoding="ascii").strip(), validate=True)
    except Exception as exc:
        errors.append(f"Ungültige Base64-Signatur in '{_PACKAGE_SIG_NAME}': {exc}")
        return SignatureVerificationResult(False, errors, index_data=index_obj)

    if len(sig_raw) != 64:
        errors.append(f"Ungültige Ed25519-Signaturlänge: {len(sig_raw)} Bytes (erwartet 64).")

    if not errors:
        try:
            raw_pub = key_entry.raw_public_key_bytes()
        except SigningError as exc:
            return SignatureVerificationResult(False, [str(exc)], index_data=index_obj)
        if not verify_bytes_ed25519(index_bytes, sig_raw, raw_pub):
            errors.append(f"Ed25519-Signaturprüfung fehlgeschlagen für Schlüssel '{key_id}'.")

    if errors:
        return SignatureVerificationResult(False, errors, index_data=index_obj)

    # Verify exact file list, sizes, and SHA-256 bindings
    expected_checksums: Dict[str, str] = {}
    seen_paths: set[str] = set()
    for entry in index_obj["files"]:
        rel = entry["path"]
        if rel in seen_paths:
            errors.append(f"Doppelter Dateieintrag im Paketindex: '{rel}'")
            continue
        seen_paths.add(rel)
        if ".." in rel or rel.startswith("/") or "\\" in rel or ":" in rel:
            errors.append(f"Unzulässiger Pfad im Paketindex: '{rel}'")
            continue
        fpath = package_dir / rel
        if not fpath.is_file() or fpath.is_symlink():
            errors.append(f"Im Paketindex gebundene Datei fehlt oder ist Symlink: '{rel}'")
            continue
        raw = fpath.read_bytes()
        if len(raw) != int(entry["sizeBytes"]):
            errors.append(
                f"Dateigrößen-Abweichung für '{rel}': Index={entry['sizeBytes']}, tatsächlich={len(raw)}"
            )
        actual_sha = compute_sha256(raw)
        if actual_sha.lower() != entry["sha256"].lower():
            errors.append(
                f"SHA-256-Manipulation erkannt für '{rel}': Index={entry['sha256']}, tatsächlich={actual_sha}"
            )
        expected_checksums[rel] = entry["sha256"]

    # Ensure every required top-level file is bound in index
    for req in ("manifest.json", "bands.json", "id_registry.json", "themes.json", "changelog.json"):
        if req not in seen_paths:
            errors.append(f"Pflichtdatei '{req}' ist nicht im signierten Paketindex gebunden.")

    if errors:
        return SignatureVerificationResult(False, errors, index_data=index_obj)

    # Run full domain & schema validation over package directory
    val_report = validate_package_directory(
        package_dir=package_dir,
        schema_dir=schema_dir,
        expected_checksums=expected_checksums,
        allow_signed_index_files=True,
    )
    if not val_report.is_valid:
        return SignatureVerificationResult(False, val_report.errors, index_data=index_obj)

    # Verify manifest years & versions match signed index metadata
    manifest = strict_json_loads((package_dir / "manifest.json").read_text(encoding="utf-8"))
    if int(manifest["latestYear"]) != int(index_obj["latestYear"]):
        errors.append(
            f"latestYear-Abweichung zwischen package_index.json ({index_obj['latestYear']}) "
            f"und manifest.json ({manifest['latestYear']})."
        )
    idx_years = {(int(y["year"]), str(y["festivalId"]), int(y["dataVersion"])) for y in index_obj["years"]}
    man_years = {(int(y["year"]), str(y["festivalId"]), int(y["dataVersion"])) for y in manifest["years"]}
    if idx_years != man_years:
        errors.append("Jahres-/Versionsliste in package_index.json weicht von manifest.json ab.")

    for yr in manifest["years"]:
        if yr["dataUrl"] not in seen_paths:
            errors.append(f"Jahresdatei '{yr['dataUrl']}' ist nicht im signierten Paketindex gebunden.")

    # Optional archive & identity regression check against previous verified package
    if previous_verified_dir is not None and not errors:
        prev_man = strict_json_loads((previous_verified_dir / "manifest.json").read_text(encoding="utf-8"))
        prev_years = {int(y["year"]): y for y in prev_man["years"]}
        for yr in manifest["years"]:
            y_num = int(yr["year"])
            if y_num in prev_years and int(yr["dataVersion"]) < int(prev_years[y_num]["dataVersion"]):
                errors.append(
                    f"Versionsrückschritt für Jahr {y_num}: {yr['dataVersion']} < {prev_years[y_num]['dataVersion']}."
                )

    return SignatureVerificationResult(
        is_valid=len(errors) == 0,
        errors=errors,
        index_data=index_obj,
        verified_key_id=key_id if not errors else None,
    )

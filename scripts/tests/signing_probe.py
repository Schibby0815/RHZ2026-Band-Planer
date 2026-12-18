"""unittest fixtures for the two archive probes. Only load in a fresh lab copy."""

import hashlib
import json
import os
import sys
import tempfile
import time
import unittest
from collections import Counter
from pathlib import Path
from unittest.mock import patch


_TESTS = Path(__file__).resolve().parent
_ROOT = _TESTS.parents[1]
_IDS = {
    32: "test_rockharz_checker.RockharzDataCheckerTest.test_32_ed25519_package_index_signing_verification_and_security_guards",
    33: "test_rockharz_checker.RockharzDataCheckerTest.test_33_checker_diffs_against_last_published_baseline_not_bundled_assets",
}


def _require(condition, label):
    if not condition:
        raise RuntimeError(label)


def _windows_arch(version, maxsize):
    # CPython's compiler tag describes the interpreter, including under emulation.
    _require(isinstance(version, str) and type(maxsize) is int, "invalid Windows runtime data")
    prefix, _, tag = version.partition("[MSC v.")
    compiler, _, target = tag.partition(" ")
    arches = {
        ("32 bit (Intel)]", 2**31 - 1): "win32",
        ("32 bit (ARM)]", 2**31 - 1): "win-arm32",
        ("64 bit (AMD64)]", 2**63 - 1): "win-amd64",
        ("64 bit (ARM64)]", 2**63 - 1): "win-arm64",
    }
    arch = arches.get((target, maxsize))
    _require(prefix.strip() and "[" not in prefix and "]" not in prefix
             and compiler.isascii() and compiler.isdecimal() and arch,
             "unknown or inconsistent Windows interpreter architecture")
    return arch


class _Guard:
    """Process-local tripwires for trusted, inventoried code, not an OS sandbox."""

    def __init__(self, work):
        self.work = work
        self.blocked = 0

    def audit(self, event, args):
        denied = event.startswith(("socket.", "subprocess.", "os.exec", "os.spawn",
                                    "os.posix_spawn", "os.fork", "os.startfile")) or event == "os.system"
        if event == "open" and not isinstance(args[0], int):
            name, _, flags = args
            path = Path(os.fsdecode(name)).resolve()
            if flags & (os.O_WRONLY | os.O_RDWR | os.O_CREAT | os.O_TRUNC | os.O_APPEND):
                denied = not path.is_relative_to(self.work) or path.suffix.lower() == ".pem"
            else:
                denied = not any(path.is_relative_to(p) for p in
                                 (self.work, _ROOT, sys.prefix, sys.base_prefix))
        if denied:
            self.blocked += 1
            raise PermissionError("signing probe policy")


class _ProbeSuite(unittest.TestSuite):
    def __init__(self, number):
        self.number = number
        work = _ROOT.parent / "work"
        _require(_ROOT.name == "input" and work.is_dir() and not work.is_symlink()
                 and not any(work.iterdir()) and sys.dont_write_bytecode
                 and sys.flags.ignore_environment and sys.flags.no_user_site, "lab layout or flags")
        tempfile.tempdir = str(work)
        self.guard = _Guard(work)
        sys.addaudithook(self.guard.audit)

        import test_rockharz_checker
        from rockharz_checker import signing
        self.signing = signing
        self.test_module = test_rockharz_checker
        case = test_rockharz_checker.RockharzDataCheckerTest(_IDS[number].rsplit(".", 1)[1])
        _require(case.id() == _IDS[number], "unexpected test")
        super().__init__([case])

    def run(self, result, debug=False):
        import cryptography
        from cryptography.hazmat.primitives import serialization
        from cryptography.hazmat.primitives.asymmetric import ed25519

        signing = self.signing
        original_provider = signing._has_cryptography_ed25519
        generate = signing.generate_ed25519_keypair
        verify = signing.verify_signed_package
        execute = self.test_module.execute_check
        fingerprints, checks, comparisons = [], [], []

        def observe_check(*args, **kwargs):
            _require(kwargs.get("fixture_dir") and not kwargs.get("research_new_bands"), "offline only")
            run = execute(*args, **kwargs)
            comparisons.append(dict(publishedBaseline=kwargs.get("published_baseline_dir") is not None,
                                    code=run.exit_code, status=run.status.last_result,
                                    changes=run.report_payload.get("changesCount"),
                                    candidate=run.candidate_dir is not None))
            return run

        calls = Counter()

        def provider():
            _require(original_provider(), "cryptography required")
            calls[sys._getframe(1).f_code.co_name] += 1
            return True

        def keypair():
            private, public = generate()
            fingerprints.append(hashlib.sha256(public).hexdigest())
            return private, public

        def verification(*args, **kwargs):
            checked = verify(*args, **kwargs)
            checks.append(checked.is_valid)
            return checked

        _require(original_provider() and serialization.load_pem_private_key
                 and ed25519.Ed25519PrivateKey, "missing provider")
        case, = self
        with patch.object(self.test_module, "execute_check", observe_check), \
                patch.object(signing, "_has_cryptography_ed25519", provider), \
                patch.object(signing, "generate_ed25519_keypair", keypair), \
                patch.object(signing, "verify_signed_package", verification):
            started = time.perf_counter_ns()
            super().run(result, debug)
            elapsed = time.perf_counter_ns() - started

        _require(result.testsRun == 1 and result.wasSuccessful() and not result.skipped
                 and not result.expectedFailures and not self.guard.blocked, "probe failed")
        count = 2 if self.number == 32 else 1
        _require(len(fingerprints) == len(set(fingerprints)) == count, "key count or reuse")
        _require(calls["generate_ed25519_keypair"] == count and calls["sign_bytes_ed25519"] == 1
                 and calls["extract_raw_public_key_from_private_pem"] == 1
                 and calls["verify_bytes_ed25519"] > 0, "provider coverage")
        # First verification is the signer's own check, then the explicit assertions.
        _require(checks == ([True] * 3 + [False] * 7 if self.number == 32 else [True]),
                 "verification sequence")
        _require(not case.tmp_root.exists() and not any(self.guard.work.iterdir()), "cleanup")
        modules = sorted(Path(m.__file__).resolve().relative_to(_ROOT).as_posix()
                         for name, m in sys.modules.copy().items()
                         if name in ("fixture_builder", "test_rockharz_checker", "rockharz_checker")
                         or name.startswith("rockharz_checker."))
        # platform.uname() can query the host name via socket on Windows.
        if sys.platform == "win32":
            system = "Windows"
            version = ".".join(map(str, sys.getwindowsversion().platform_version))
            arch = _windows_arch(sys.version, sys.maxsize)
        else:
            system, _, version, _, arch = os.uname()
        _require(not self.guard.blocked, "blocked operation")
        print(json.dumps(dict(id=case.id(), testNs=elapsed, tests=result.testsRun,
                              skipped=len(result.skipped), python=sys.version.split()[0],
                              os=system, version=version, arch=arch, comparisons=comparisons,
                              provider="cryptography", providerVersion=cryptography.__version__,
                              calls=calls, publicSha256=fingerprints, verification=checks,
                              blocked=self.guard.blocked, workEmpty=True, modules=modules)))
        return result


def case32():
    return _ProbeSuite(32)


def case33():
    return _ProbeSuite(33)

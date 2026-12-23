#!/usr/bin/env python3
"""Read-only preflight for replacing the published ELECTRO APK with CircuitScope."""
from __future__ import annotations

import argparse
import hashlib
import re
import subprocess
import sys
from dataclasses import dataclass
from pathlib import Path

PACKAGE = "com.electrokit.app"
BASELINE_NAME = "4.7.3"
BASELINE_CODE = 39
BASELINE_SHA256 = "2377c7d9c1a2b6b5404555d0396ca2f6f28b6cc5e34cbb41b954adcbff3034ea"
BASELINE_500 = ("5.0.0", 42, "8a4e797d27ddb80899ee64ba03f3047de8fe25a9b5edb61f4ae82c191b8ebcb8")
BASELINE_501 = ("5.0.1", 43, "32467867aeae42b51421694ced8fe337fe45bdadbe29e5a7c6cf79a2de51e18c")
BASELINE_502 = ("5.0.2", 44, "9b3b97bd8686810cd7420e3db53f600e6bfb6729d001f46216e090f9efa2cecc")
RELEASE_CERTIFICATE = "a91eebe326f10f654f74afa00a51a38066b79d662ff01406ecf870e1bba8b2b5"
VERSION = re.compile(r"(?:0|[1-9][0-9]{0,6})(?:\.(?:0|[1-9][0-9]{0,6})){2}")
FIELD = re.compile(r"([A-Za-z][A-Za-z0-9]*)='([^']*)'")
SHA = re.compile(r"[0-9a-fA-F]{64}")


class VerificationError(ValueError):
    """Input or APK evidence failed a required check."""


@dataclass(frozen=True)
class Identity:
    package: str
    name: str
    code: int


def checked_version(value: str) -> tuple[int, ...]:
    """Accept only an unambiguous numeric version triplet."""
    if not VERSION.fullmatch(value):
        raise VerificationError("Expected a numeric version in major.minor.patch form")
    return tuple(map(int, value.split(".")))


def parse_badging(output: str) -> Identity:
    """Read only the primary package line and reject debuggable builds."""
    rows = [line for line in output.splitlines() if line.startswith("package: ")]
    if len(rows) != 1 or any(line.strip() == "application-debuggable" for line in output.splitlines()):
        raise VerificationError("APK must have one package line and must not be debuggable")
    pairs = FIELD.findall(rows[0])
    fields = dict(pairs)
    code = fields.get("versionCode", "")
    if len(pairs) != len(fields) or fields.get("versionCodeMajor", "0") != "0":
        raise VerificationError("APK has ambiguous or unsupported version metadata")
    if not re.fullmatch(r"[1-9][0-9]{0,9}", code) or int(code) > 2_100_000_000:
        raise VerificationError("APK versionCode is missing or outside the supported range")
    name = fields.get("versionName", "")
    checked_version(name)
    return Identity(fields.get("name", ""), name, int(code))


def parse_signer(output: str) -> str:
    """Require one verified APK signer and no alternate certificate digest."""
    lines = output.splitlines()
    counts = [line.strip() for line in lines if line.strip().startswith("Number of signers:")]
    possible = [line.strip() for line in lines
                if re.match(r"\s*Signer #[0-9]+ certificate SHA-256 digest:", line)]
    if counts != ["Number of signers: 1"] or len(possible) != 1:
        raise VerificationError("APK must have exactly one verified signing certificate")
    match = re.fullmatch(r"Signer #1 certificate SHA-256 digest: ([0-9a-fA-F]{64})", possible[0])
    if not match or not SHA.fullmatch(match[1]):
        raise VerificationError("APK signing certificate fingerprint is invalid")
    return match[1].lower()


def apk_sha256(path: Path) -> str:
    """Hash a regular local APK with bounded streaming memory."""
    with path.open("rb") as source:
        return hashlib.file_digest(source, "sha256").hexdigest()


def tool_output(executable: Path, *args: str) -> str:
    """Call one Android SDK binary without a shell; avoid emitting raw tool logs."""
    try:
        return subprocess.run(
            [str(executable), *args], capture_output=True, check=True,
            text=True, encoding="utf-8", errors="replace", timeout=60,
        ).stdout
    except (OSError, subprocess.SubprocessError) as exc:
        raise VerificationError(f"{executable.name} failed or timed out") from exc


def verify(
    baseline: Path, candidate: Path, sdk_build_tools: Path,
    expected_name: str, expected_code: int, *, baseline_500: bool = False,
    baseline_501: bool = False, baseline_502: bool = False,
) -> None:
    """Reject anything other than the pinned baseline and expected signed upgrade."""
    if sum((baseline_500, baseline_501, baseline_502)) > 1:
        raise VerificationError("Choose only one public upgrade baseline")
    if baseline_502:
        base_name, base_code, base_sha = BASELINE_502
    elif baseline_501:
        base_name, base_code, base_sha = BASELINE_501
    elif baseline_500:
        base_name, base_code, base_sha = BASELINE_500
    else:
        base_name, base_code, base_sha = BASELINE_NAME, BASELINE_CODE, BASELINE_SHA256
    if checked_version(expected_name) <= checked_version(base_name):
        raise VerificationError(f"Candidate versionName must be newer than {base_name}")
    if not base_code < expected_code <= 2_100_000_000:
        raise VerificationError(f"Candidate versionCode must be higher than {base_code} and Android-compatible")
    for apk in (baseline, candidate):
        if not apk.is_file() or not 1 <= apk.stat().st_size <= 150 * 1024 * 1024:
            raise VerificationError("Both APKs must be regular nonempty files up to 150 MiB")
    if baseline.samefile(candidate):
        raise VerificationError("Baseline and candidate must be different APKs")
    if apk_sha256(baseline) != base_sha:
        raise VerificationError(f"Baseline APK checksum does not match the published ELECTRO {base_name} asset")
    aapt = sdk_build_tools.resolve() / "aapt"
    apksigner = sdk_build_tools.resolve() / "apksigner"
    for apk, expected in ((baseline, Identity(PACKAGE, base_name, base_code)),
                          (candidate, Identity(PACKAGE, expected_name, expected_code))):
        observed = parse_badging(tool_output(aapt, "dump", "badging", str(apk.resolve())))
        if observed != expected:
            raise VerificationError("APK package, versionName or versionCode does not match the expected identity")
        signer = parse_signer(tool_output(apksigner, "verify", "--verbose", "--print-certs", str(apk.resolve())))
        if signer != RELEASE_CERTIFICATE:
            raise VerificationError("APK signing certificate does not match the pinned ELECTRO release certificate")


def main() -> int:
    """Return a nonzero status on all unsupported or unverifiable inputs."""
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--baseline", type=Path, required=True)
    parser.add_argument("--candidate", type=Path, required=True)
    parser.add_argument("--build-tools", type=Path, required=True)
    parser.add_argument("--expected-version-name", required=True)
    parser.add_argument("--expected-version-code", type=int, required=True)
    baseline_group = parser.add_mutually_exclusive_group()
    baseline_group.add_argument("--baseline-500", action="store_true")
    baseline_group.add_argument("--baseline-501", action="store_true")
    baseline_group.add_argument("--baseline-502", action="store_true")
    options = parser.parse_args()
    try:
        verify(options.baseline, options.candidate, options.build_tools,
               options.expected_version_name, options.expected_version_code,
               baseline_500=options.baseline_500, baseline_501=options.baseline_501,
               baseline_502=options.baseline_502)
    except (OSError, VerificationError) as exc:
        print(f"APK preflight failed: {exc if isinstance(exc, VerificationError) else 'file inaccessible'}", file=sys.stderr)
        return 1
    print("APK preflight passed: package, version and release signer match. Device upgrade not tested.")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())

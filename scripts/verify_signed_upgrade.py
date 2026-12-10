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
BASELINE_NAME = "4.7.1"
BASELINE_CODE = 37
BASELINE_SHA256 = "6e9bc50632651a594d3fa61be96f7d4e6a2514b4ca77b8774d40de76e30d8caa"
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
    expected_name: str, expected_code: int,
) -> None:
    """Reject anything other than the pinned baseline and expected signed upgrade."""
    if checked_version(expected_name) <= checked_version(BASELINE_NAME):
        raise VerificationError("Candidate versionName must be newer than 4.7.1")
    if not BASELINE_CODE < expected_code <= 2_100_000_000:
        raise VerificationError("Candidate versionCode must be higher than 37 and Android-compatible")
    for apk in (baseline, candidate):
        if not apk.is_file() or not 1 <= apk.stat().st_size <= 150 * 1024 * 1024:
            raise VerificationError("Both APKs must be regular nonempty files up to 150 MiB")
    if baseline.samefile(candidate):
        raise VerificationError("Baseline and candidate must be different APKs")
    if apk_sha256(baseline) != BASELINE_SHA256:
        raise VerificationError("Baseline APK checksum does not match the published ELECTRO 4.7.1 asset")
    aapt = sdk_build_tools.resolve() / "aapt"
    apksigner = sdk_build_tools.resolve() / "apksigner"
    for apk, expected in ((baseline, Identity(PACKAGE, BASELINE_NAME, BASELINE_CODE)),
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
    options = parser.parse_args()
    try:
        verify(options.baseline, options.candidate, options.build_tools,
               options.expected_version_name, options.expected_version_code)
    except (OSError, VerificationError) as exc:
        print(f"APK preflight failed: {exc if isinstance(exc, VerificationError) else 'file inaccessible'}", file=sys.stderr)
        return 1
    print("APK preflight passed: package, version and release signer match. Device upgrade not tested.")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())

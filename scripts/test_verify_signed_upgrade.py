"""Synthetic regression tests: do not read real APKs, secrets or Android SDK files."""
import subprocess
import tempfile
import unittest
from pathlib import Path
from unittest.mock import patch

import verify_signed_upgrade as preflight


def badging(name, code, package=preflight.PACKAGE):
    return f"package: name='{package}' versionCode='{code}' versionName='{name}'\n"


def signer(digest=preflight.RELEASE_CERTIFICATE):
    return f"Number of signers: 1\nSigner #1 certificate SHA-256 digest: {digest}\n"


class VerifySignedUpgradeTest(unittest.TestCase):
    def setUp(self):
        temporary = tempfile.TemporaryDirectory()
        self.addCleanup(temporary.cleanup)
        self.root = Path(temporary.name)
        self.base = self.root / "original.apk"
        self.next = self.root / "candidate.apk"
        self.base.write_bytes(b"synthetic original")
        self.next.write_bytes(b"synthetic upgrade")
        self.good = [badging("4.7.3", 39), signer(), badging("4.7.4", 40), signer()]

    def call(self, results=None, name="4.7.4", code=40, digest=preflight.BASELINE_SHA256):
        with patch.object(preflight, "apk_sha256", return_value=digest), \
                patch.object(preflight, "tool_output", side_effect=results or self.good) as android:
            preflight.verify(self.base, self.next, self.root, name, code)
            return android.call_args_list

    def test_happy_path(self):
        calls = self.call()
        self.assertEqual([x.args[0].name for x in calls], ["aapt", "apksigner"] * 2)
        self.assertIn("--print-certs", calls[1].args)

    def test_v500_accepts_exact_package_signer_and_next_version(self):
        tools = [badging("5.0.0", 42), signer(), badging("5.0.1", 43), signer()]
        with patch.object(preflight, "apk_sha256", return_value=preflight.BASELINE_500[2]), \
                patch.object(preflight, "tool_output", side_effect=tools):
            preflight.verify(self.base, self.next, self.root, "5.0.1", 43, baseline_500=True)

    def test_v500_rejects_legacy_digest_and_stale_candidate(self):
        with patch.object(preflight, "apk_sha256", return_value=preflight.BASELINE_SHA256), \
                patch.object(preflight, "tool_output") as android:
            with self.assertRaisesRegex(preflight.VerificationError, "5.0.0 asset"):
                preflight.verify(self.base, self.next, self.root, "5.0.1", 43, baseline_500=True)
            with self.assertRaisesRegex(preflight.VerificationError, "higher than 42"):
                preflight.verify(self.base, self.next, self.root, "5.0.1", 42, baseline_500=True)
            android.assert_not_called()

    def test_v501_accepts_exact_package_signer_and_next_version(self):
        tools = [badging("5.0.1", 43), signer(), badging("5.0.2", 44), signer()]
        with patch.object(preflight, "apk_sha256", return_value=preflight.BASELINE_501[2]), \
                patch.object(preflight, "tool_output", side_effect=tools):
            preflight.verify(self.base, self.next, self.root, "5.0.2", 44, baseline_501=True)

    def test_v501_rejects_other_digest_stale_candidate_and_conflicting_baselines(self):
        with patch.object(preflight, "apk_sha256", return_value=preflight.BASELINE_500[2]), \
                patch.object(preflight, "tool_output") as android:
            with self.assertRaisesRegex(preflight.VerificationError, "5.0.1 asset"):
                preflight.verify(self.base, self.next, self.root, "5.0.2", 44, baseline_501=True)
            with self.assertRaisesRegex(preflight.VerificationError, "higher than 43"):
                preflight.verify(self.base, self.next, self.root, "5.0.2", 43, baseline_501=True)
            with self.assertRaisesRegex(preflight.VerificationError, "Choose only one"):
                preflight.verify(self.base, self.next, self.root, "5.0.2", 44,
                                 baseline_500=True, baseline_501=True)
            android.assert_not_called()

    def test_v502_accepts_exact_package_signer_and_next_version(self):
        tools = [badging("5.0.2", 44), signer(), badging("5.0.3", 45), signer()]
        with patch.object(preflight, "apk_sha256", return_value=preflight.BASELINE_502[2]), \
                patch.object(preflight, "tool_output", side_effect=tools):
            preflight.verify(self.base, self.next, self.root, "5.0.3", 45, baseline_502=True)

    def test_v502_rejects_other_digest_stale_candidate_and_conflicting_baselines(self):
        with patch.object(preflight, "apk_sha256", return_value=preflight.BASELINE_501[2]), \
                patch.object(preflight, "tool_output") as android:
            with self.assertRaisesRegex(preflight.VerificationError, "5.0.2 asset"):
                preflight.verify(self.base, self.next, self.root, "5.0.3", 45, baseline_502=True)
            with self.assertRaisesRegex(preflight.VerificationError, "higher than 44"):
                preflight.verify(self.base, self.next, self.root, "5.0.3", 44, baseline_502=True)
            with self.assertRaisesRegex(preflight.VerificationError, "Choose only one"):
                preflight.verify(self.base, self.next, self.root, "5.0.3", 45,
                                 baseline_501=True, baseline_502=True)
            android.assert_not_called()

    def test_bad_baseline_checksum_stops_before_tools(self):
        with patch.object(preflight, "apk_sha256", return_value="0" * 64), \
                patch.object(preflight, "tool_output") as android:
            with self.assertRaisesRegex(preflight.VerificationError, "checksum"):
                preflight.verify(self.base, self.next, self.root, "4.7.4", 40)
            android.assert_not_called()

    def test_wrong_candidate_package(self):
        with self.assertRaisesRegex(preflight.VerificationError, "identity"):
            self.call([*self.good[:2], badging("4.7.4", 40, "example.wrong"), signer()])

    def test_stale_code(self):
        with self.assertRaisesRegex(preflight.VerificationError, "higher"):
            self.call(code=39)

    def test_stale_name(self):
        with self.assertRaisesRegex(preflight.VerificationError, "newer"):
            self.call(name="4.7.3")

    def test_malformed_name(self):
        with self.assertRaisesRegex(preflight.VerificationError, "numeric"):
            self.call(name="4.07.1-beta")

    def test_different_public_signature(self):
        with self.assertRaisesRegex(preflight.VerificationError, "pinned"):
            self.call([*self.good[:3], signer("f" * 64)])

    def test_missing_certificate_fails(self):
        with self.assertRaisesRegex(preflight.VerificationError, "exactly one"):
            preflight.parse_signer("Number of signers: 1\n")

    def test_second_certificate_fails(self):
        with self.assertRaisesRegex(preflight.VerificationError, "exactly one"):
            preflight.parse_signer(signer() + f"Signer #2 certificate SHA-256 digest: {'e' * 64}")

    def test_debuggable_rejected(self):
        with self.assertRaisesRegex(preflight.VerificationError, "debuggable"):
            preflight.parse_badging(badging("4.7.4", 40) + "application-debuggable\n")

    def test_duplicate_metadata_rejected(self):
        with self.assertRaisesRegex(preflight.VerificationError, "ambiguous"):
            preflight.parse_badging(badging("4.7.4", 40).rstrip() + " versionCode='41'")

    def test_unexpected_version_code_rejected(self):
        with self.assertRaisesRegex(preflight.VerificationError, "identity"):
            self.call([*self.good[:2], badging("4.7.4", 41), signer()])

    def test_failed_android_tool_output_not_propagated(self):
        with patch.object(preflight.subprocess, "run",
                          side_effect=subprocess.CalledProcessError(1, ["apksigner"], "raw text")):
            with self.assertRaisesRegex(preflight.VerificationError, r"^apksigner failed or timed out$"):
                preflight.tool_output(Path("/sdk/apksigner"), "verify")


if __name__ == "__main__":
    unittest.main()

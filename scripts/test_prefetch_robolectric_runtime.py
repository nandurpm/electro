"""Validate Robolectric download behavior with a fake HTTP downloader."""
import hashlib
import os
from pathlib import Path
import shutil
import subprocess
import tempfile
import unittest


@unittest.skipUnless(all(shutil.which(tool) for tool in ("bash", "sha256sum")), "Linux CI tools required")
class PrefetchRobolectricRuntimeTests(unittest.TestCase):
    def setUp(self):
        work = tempfile.TemporaryDirectory()
        self.addCleanup(work.cleanup)
        self.root = Path(work.name)
        self.dest = self.root / "runtime"
        self.dest.mkdir()
        self.jar = self.dest / "android-all-instrumented-test-coordinate.jar"
        self.payload = "synthetic sdk jar"
        self.digest = hashlib.sha256(self.payload.encode()).hexdigest()
        self.script = Path(__file__).with_name("prefetch_robolectric_runtime.sh").resolve()
        self.tool = self.root / "curl"
        self.tool.write_text("""#!/usr/bin/env bash
set -eu
while [[ ${1:-} != --output ]]; do shift; done
output=$2
url=$3
printf '%s\\n' "$url" >> "$TRACE"
case "$MODE:$url" in
   fallback:*repo.maven.apache.org*) exit 22 ;;
   bad:*) printf '%s' corrupted > "$output" ;;
   *) printf '%s' "$PAYLOAD" > "$output" ;;
esac
""")
        self.tool.chmod(0o700)
        self.trace = self.root / "trace"

    def invoke(self, mode="ok"):
        env = dict(os.environ, PATH=f"{self.root}:{os.environ['PATH']}", MODE=mode,
                   PAYLOAD=self.payload, TRACE=str(self.trace))
        return subprocess.run(
            ["bash", "-c", 'source "$1"; fetch_runtime "$2" test-coordinate "$3"',
             "prefetch-test", str(self.script), str(self.dest), self.digest],
            capture_output=True, check=False, env=env,
        )

    def test_primary_and_verified_cache(self):
        self.assertEqual(self.invoke().returncode, 0)
        self.assertEqual(self.jar.read_text(), self.payload)
        self.assertEqual(len(self.trace.read_text().splitlines()), 1)
        self.assertEqual(self.invoke().returncode, 0)
        self.assertEqual(len(self.trace.read_text().splitlines()), 1)

    def test_fallback_uses_same_pinned_content(self):
        self.assertEqual(self.invoke("fallback").returncode, 0)
        self.assertEqual(self.jar.read_text(), self.payload)
        self.assertIn("maven-central.storage-download.googleapis.com", self.trace.read_text())

    def test_mismatches_cannot_create_a_runtime(self):
        self.assertNotEqual(self.invoke("bad").returncode, 0)
        self.assertFalse(self.jar.exists())
        self.assertEqual(list(self.dest.iterdir()), [])


if __name__ == "__main__":
    unittest.main()

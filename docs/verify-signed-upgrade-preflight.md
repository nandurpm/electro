# CircuitScope private signed-upgrade preflight

This local helper reads two APKs through official Android SDK Build Tools. It will not download, sign, install, upload, modify, or release anything. It pins the original public ELECTRO 4.7.1 asset checksum and production certificate and asserts exact candidate identity/version and a strictly newer version. Run in the protected test job only after the APKs exist there.

```sh
python3 verify_signed_upgrade.py \
  --baseline /runner-temp/ELECTRO-4.7.1.apk \
  --candidate /runner-temp/candidate.apk \
  --build-tools "$ANDROID_HOME/build-tools/36.0.0" \
  --expected-version-name 4.7.2 --expected-version-code 38

python3 -m unittest -v test_verify_signed_upgrade.py
```

4.7.2 and 38 are runner-local test examples, not a release decision. Use exact reviewed candidate values in testing. Requires Python 3.11+; the CI repo uses Linux. A pass is not emulator evidence.

Next test on a disposable offline Android emulator: install the verified baseline; star Ohm c4; enter 17 V and 2000 Ω, leaving I/P blank; save the 8.5 mA / 144.5 mW result; choose the Light theme while device appearance is Dark. Restart and verify baseline persistence before running `adb install -r` on the candidate. Then verify same package/UID, CircuitScope label, saved favorite/history and input/theme state, and native offline tools after force-stop/relaunch. Exact selector timing and formatting require first device rehearsal.

The public release workflow is not private (its nonstable mode publishes a public prerelease). No existing workflow was changed. The eventual protected build-only job must emit sanitized pass/fail only and should not upload signed binaries.

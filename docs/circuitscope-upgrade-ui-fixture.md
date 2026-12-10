# Disposable CircuitScope Android UI fixture

Never run this on a user device or include actual user data. Use the release identity checker separately, then install and seed the official ELECTRO 4.7.1 APK on a fresh emulator with networking disabled. Seed these demo values: select Light while system appearance stays Dark; star Ohm’s Law; enter **17 V**, **2000 Ω**, current and power blank; save the calculation (**8.5 mA**, **144.5 mW**). Start from a cold launch before collecting evidence, without re-entering any values.

Use the built-in Android UIAutomator dump command on each open screen and save the resulting XML under a private temporary directory, never as CI artifacts. Under both `before/` and `after/`, save:

- `home.xml`: public home with CircuitScope/Home/Tools before the upgrade; integrated home with CircuitScope/Electro and the learning heading afterward.
- `appearance.xml`: expanded Appearance setting with the selected Light chip.
- `favorites.xml`: top of Favorites with the starred Ohm’s Law item.
- `history.xml`: Saved calculations heading and visible saved Ohm’s Law result. Scroll as needed.
- `calculator.xml`: re-open Ohm’s Law without changing fields, hide keyboard, and capture the prefilled controls and result together.

In a protected job after separately checking package/version/signer, replace-install the signed candidate using `adb install -r`. Confirm the installed package and UID are unchanged and the code is higher; never uninstall, clear, restore or reseed. Force-stop/reopen, then capture the after files. If the installed build exposes different UIAutomator node labels or no selected/checked state, stop and review the exact emulator image/snapshot; do not weaken the asserted checks or mark the migration passed.

```sh
python3 scripts/verify_upgrade_ui_fixture.py /runner-temp/upgrade-ui
python3 -m unittest discover -s scripts -p 'test_verify_upgrade_ui_fixture.py'
```

This checker reads XML only. It does not download or install APKs, access an emulator or account, synthesize evidence, read app storage, collect snapshots, or prove snapshot provenance. All current tests use synthetic XML. Notification-channel/OEM behavior is a separate live test.

## Run the private check

Use a fresh emulator on a protected workstation with emulator network access blocked at the host. Enable airplane mode and disable Wi-Fi and mobile data before starting. Do not use a personal device, an existing installation, or real account data. Obtain the original public ELECTRO APK and build the candidate with a higher versionName and versionCode in an isolated checkout; use the existing release signer in the protected signing environment. Do not commit a test version bump or run the publishing workflow. Keep the signing key and both APKs out of the PR, logs and uploaded artifacts.

```sh
bash scripts/run_private_signed_upgrade.sh emulator-5554 \
  /private/ELECTRO-4.7.1.apk /private/candidate.apk \
  "$ANDROID_HOME/build-tools/36.0.0" 4.7.2 38
```

The last two arguments must match the signed candidate. The example is a private test version, not a public version decision. The script checks the original certificate, baseline checksum, package and version before installing anything, then guides the operator through collecting evidence. It validates the baseline before replacement, does not uninstall or clear data, and checks the original UID and fixture after a cold restart. Temporary XML is removed on exit. The runner needs ADB, Python 3, Bash and GNU timeout. A passing run does not verify online update fetching, device notification behavior or push delivery.

### Automated private smoke check

The separate **Private signed Android upgrade** workflow is manual and uses a reviewed main commit and the existing protected signing environment. It builds 4.7.2/38 only in the runner checkout, verifies the original signer, replaces the genuine 4.7.1 install, checks package UID and version, and verifies that the non-default Dark theme persists through a cold launch. It does not upload APKs or snapshots or publish a release. The full interactive check above remains necessary to verify favorites, saved calculations and inputs. Neither procedure checks remote notification delivery.

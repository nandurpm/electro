# Disposable CircuitScope Android UI fixture

Never run this on a user device or include actual user data. Use the release identity checker separately, then install and seed the official ELECTRO 4.7.0 APK on a fresh emulator with networking disabled. Seed these demo values: select Light while system appearance stays Dark; star Ohm’s Law; enter **17 V**, **2000 Ω**, current and power blank; save the calculation (**8.5 mA**, **144.5 mW**). Start from a cold launch before collecting evidence, without re-entering any values.

Use the built-in Android UIAutomator dump command on each open screen and save the resulting XML under a private temporary directory, never as CI artifacts. Under both `before/` and `after/`, save:

- `home.xml`: home dashboard showing the brand and native Home/Tools.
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

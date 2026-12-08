# CircuitScope Android upgrade verification

The visible name changes from ELECTRO to CircuitScope. Keep `com.electrokit.app`, the existing signing certificate, app storage names, bundled assets, and navigation IDs. Keep the official GitHub repository and legacy version-matched `ELECTRO-<version>.apk` asset names: the previous app will not discover a renamed-only download. No version bump is included in the development branch because merging a bump to main automatically starts publishing.

The native app opens CircuitScope, web ElectroLab and Ask CircuitScope only when the user chooses one of those links. Existing native calculators, pin-outs, lessons, component artwork and saved preferences remain offline. Foreground update checks keep their existing cache and backoff. Opt-in Android system alerts use a network-constrained on-device job, roughly every 12 hours when Android permits, and do not use push, accounts, or analytics. The release check does not download or install APKs.

## Before a production release

1. Run Android CI, including lint, debug/release tests, and the minified offline emulator smoke test.
2. On an isolated emulator, install the currently published signed ELECTRO APK, save a favorite, calculator inputs, a result and a theme preference. Use the same signing identity and a higher versionCode for the candidate. Install as an upgrade and verify saved data, all main tabs, the app label and offline tools.
3. On Android 13 or newer, test grant, deny and revoke on the separate app-update channel. With synthetic verified new-version metadata, verify one notification, suppression of a postponed patch, tapping back into the app and behavior while offline. Repeat on a pre-Android-13 device without the runtime prompt.
4. Confirm the website buttons open the intended HTTPS pages and that the previous ELECTRO app can still see the official release with its original filename convention.
5. Only after explicit release approval, choose the major version and bump versionName and versionCode together. Review the signed build before changing the website's Android download copy.

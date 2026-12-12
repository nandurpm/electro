#!/usr/bin/env bash
# Run on a private workstation with a fresh, network-isolated Android emulator.
# Usage: bash scripts/run_private_signed_upgrade.sh SERIAL BASELINE.apk CANDIDATE.apk BUILD_TOOLS VERSION CODE
# Inputs are existing APKs. This script never signs, downloads, uploads, tags or publishes.
set -euo pipefail
umask 077

fail() { printf 'Private upgrade check: %s\n' "$1" >&2; exit 1; }
[[ $# == 6 ]] || fail 'expected SERIAL BASELINE.apk CANDIDATE.apk BUILD_TOOLS VERSION CODE'
[[ -t 0 ]] || fail 'interactive emulator console required'
serial=$1
[[ "$serial" =~ ^emulator-[0-9]+$ ]] || fail 'a local emulator serial is required'
scripts=$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd)
pkg=com.electrokit.app
baseline=$2
candidate=$3
version_code=$6
python3 "$scripts/verify_signed_upgrade.py" --baseline "$baseline" --candidate "$candidate" \
  --build-tools "$4" --expected-version-name "$5" --expected-version-code "$version_code"

device() { timeout 120 adb -s "$serial" "$@"; }
clean_line() { tr -d '\r'; }
[[ "$(device get-state)" == device && "$(device shell getprop ro.kernel.qemu | clean_line)" == 1 ]] ||
  fail 'selected emulator is not online'
assert_offline() {
  [[ "$(device shell settings get global airplane_mode_on | clean_line)" == 1 &&
     "$(device shell settings get global wifi_on | clean_line)" == 0 &&
     "$(device shell settings get global mobile_data | clean_line)" == 0 &&
     -z "$(device shell 'ip route show default; ip -6 route show default' | clean_line)" ]] ||
    fail 'emulator is not offline; disable Wi-Fi and mobile data, enable airplane mode, and isolate network access'
}
package_entry() {
  device shell cmd package list packages -U --user 0 "$pkg" | clean_line |
    awk -v p="package:$pkg" '$1==p'
}
installed_code() {
  device shell dumpsys package "$pkg" | clean_line |
    awk '/^[[:space:]]*versionCode=/ && !seen++ {split($1,a,"="); print a[2]}'
}
install_release() {
  local outcome
  outcome=$(device install "$@" | clean_line) || fail 'APK installation failed'
  [[ "${outcome##*$'\n'}" == Success ]] || fail 'APK installation did not report success'
}
launch_cold() {
  device shell am force-stop "$pkg" >/dev/null
  device shell monkey -p "$pkg" -c android.intent.category.LAUNCHER 1 >/dev/null
}
pause() {
  printf '%s Press Enter to continue.\n' "$1" >&2
  IFS= read -r _
}

assert_offline
[[ -z "$(package_entry)" ]] || fail 'ELECTRO already exists; use a fresh emulator, not an existing installation'
pause 'Confirm this is a fresh disposable emulator, host network isolation is active, and no accounts are signed in.'
assert_offline
work=$(mktemp -d)
remote="/data/local/tmp/electro-upgrade-${work##*/}.xml"
cleanup() { device shell rm -f "$remote" >/dev/null 2>&1 || true; rm -rf -- "$work"; }
trap cleanup EXIT
trap 'exit 130' INT
trap 'exit 143' TERM
mkdir "$work/before" "$work/after"

capture() {
  local phase=$1 screen=$2
  pause "$3"
  assert_offline
  device shell rm -f "$remote" >/dev/null
  device shell uiautomator dump "$remote" >/dev/null
  device exec-out cat "$remote" > "$work/$phase/$screen.xml"
  [[ -s "$work/$phase/$screen.xml" ]] || fail "missing $phase $screen snapshot"
}
capture_stage() {
  local phase=$1
  capture "$phase" home 'Show the default landing page.'
  capture "$phase" appearance 'Show the expanded Appearance setting and selected theme.'
  capture "$phase" favorites 'Show Favorites with the Ohm’s Law item.'
  capture "$phase" history 'Show Saved calculations with the Ohm’s Law result.'
  capture "$phase" calculator 'Open Ohm’s Law without editing, hide the keyboard, and show inputs and results.'
}
verify_baseline_ui() {
  PYTHONDONTWRITEBYTECODE=1 python3 - "$scripts" "$work/before" <<'PY'
import sys
from pathlib import Path
sys.path.insert(0, sys.argv[1])
from verify_upgrade_ui_fixture import BASELINE_HOME, FixtureError, verify_stage
try:
    verify_stage(Path(sys.argv[2]), BASELINE_HOME, "baseline")
except FixtureError as exc:
    sys.exit(f"Baseline fixture failed: {exc}")
PY
}

install_release "$baseline"
before=$(package_entry)
[[ "$before" =~ ^package:com\.electrokit\.app[[:space:]]+uid:[0-9]+$ && "$(installed_code)" == 39 ]] ||
  fail 'installed baseline identity or version is wrong'
launch_cold
pause 'Seed the demo fixture: system Dark, app Light, favorite Ohm’s Law, and save 17 V / 2000 Ω (8.5 mA / 144.5 mW). Return to the default landing page.'
launch_cold
capture_stage before
verify_baseline_ui
assert_offline
install_release -r "$candidate"
[[ "$(package_entry)" == "$before" && "$(installed_code)" == "$version_code" ]] ||
  fail 'replacement changed the package UID or did not install the expected version'
launch_cold
printf 'Do not re-enter or change theme, favorites, inputs or saved results after the upgrade.\n'
capture_stage after
python3 "$scripts/verify_upgrade_ui_fixture.py" "$work"
printf 'PASS: signed upgrade preserved package, UID and the offline UI fixture.\n'

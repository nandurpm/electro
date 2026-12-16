#!/usr/bin/env bash
# Build the exact private candidate without signing or uploading it.
set -euo pipefail
umask 077
test "$#" -eq 1 || { test "$#" -eq 2 && test "$2" = --stage-v501; }
output=$1
export ELECTRO_PRIVATE_STAGE=${2:-legacy}
tmp=$(mktemp -d "${RUNNER_TEMP:-/tmp}/electro-candidate.XXXXXX")
cp app/build.gradle.kts "$tmp/base.gradle.kts"
restore() {
  cp "$tmp/base.gradle.kts" app/build.gradle.kts
  rm -rf -- "$tmp"
}
trap restore EXIT
echo '621008afc4f5d59357fcf06ffa644dd5aade5e091bdc363742710445f73cdaf8  gradle/wrapper/gradle-wrapper.jar' | sha256sum --check
python3 - <<'PY'
from pathlib import Path
import os
import re
p = Path('app/build.gradle.kts')
s = p.read_text()
code = re.findall(r'^\s*versionCode\s*=\s*(\d+)\s*$', s, re.M)
name = re.findall(r'^\s*versionName\s*=\s*"([^"]+)"\s*$', s, re.M)
if os.environ['ELECTRO_PRIVATE_STAGE'] == '--stage-v501':
    if (code, name) == (['42'], ['5.0.0']):
        s = re.sub(r'^([ \t]*versionCode[ \t]*=[ \t]*)42[ \t]*
elif (code, name) == (['39'], ['4.7.3']):
    s = re.sub(r'^([ \t]*versionCode[ \t]*=[ \t]*)39[ \t]*$', r'\g<1>40', s, flags=re.M)
    s = re.sub(r'^([ \t]*versionName[ \t]*=[ \t]*)"4\.7\.3"[ \t]*$', r'\g<1>"4.7.4"', s, flags=re.M)
elif (code, name) != (['40'], ['4.7.4']):
    raise SystemExit('Unexpected source version; review candidate inputs.')
p.write_text(s)
PY
# Retry resolution failures only, without changing repositories or versions.
for attempt in 1 2 3; do
  rm -f app/build/outputs/apk/release/app-release-unsigned.apk
  if ./gradlew :app:assembleRelease --no-daemon --no-build-cache --max-workers=4 --console=plain 2>&1 | tee "$tmp/build.log"; then
    install -m 600 app/build/outputs/apk/release/app-release-unsigned.apk "$output"
    rm -f app/build/outputs/apk/release/app-release-unsigned.apk
    exit 0
  fi
  if [[ "$attempt" == 3 ]] || ! grep -Eq '(could not resolve plugin artifact|Could not (resolve|GET|HEAD|download) .*(org\.jetbrains\.kotlin|https?://)|status code (429|5[0-9]{2}))' "$tmp/build.log"; then
    exit 1
  fi
  echo "Gradle dependency resolution failed; retrying unchanged build (attempt $((attempt + 1))/3)."
  sleep "$((attempt * 15))"
done
, r'\g<1>43', s, flags=re.M)
        s = re.sub(r'^([ \t]*versionName[ \t]*=[ \t]*)"5\.0\.0"[ \t]*
elif (code, name) == (['39'], ['4.7.3']):
    s = re.sub(r'^([ \t]*versionCode[ \t]*=[ \t]*)39[ \t]*$', r'\g<1>40', s, flags=re.M)
    s = re.sub(r'^([ \t]*versionName[ \t]*=[ \t]*)"4\.7\.3"[ \t]*$', r'\g<1>"4.7.4"', s, flags=re.M)
elif (code, name) != (['40'], ['4.7.4']):
    raise SystemExit('Unexpected source version; review candidate inputs.')
p.write_text(s)
PY
# Retry resolution failures only, without changing repositories or versions.
for attempt in 1 2 3; do
  rm -f app/build/outputs/apk/release/app-release-unsigned.apk
  if ./gradlew :app:assembleRelease --no-daemon --no-build-cache --max-workers=4 --console=plain 2>&1 | tee "$tmp/build.log"; then
    install -m 600 app/build/outputs/apk/release/app-release-unsigned.apk "$output"
    rm -f app/build/outputs/apk/release/app-release-unsigned.apk
    exit 0
  fi
  if [[ "$attempt" == 3 ]] || ! grep -Eq '(could not resolve plugin artifact|Could not (resolve|GET|HEAD|download) .*(org\.jetbrains\.kotlin|https?://)|status code (429|5[0-9]{2}))' "$tmp/build.log"; then
    exit 1
  fi
  echo "Gradle dependency resolution failed; retrying unchanged build (attempt $((attempt + 1))/3)."
  sleep "$((attempt * 15))"
done
, r'\g<1>"5.0.1"', s, flags=re.M)
    elif (code, name) != (['43'], ['5.0.1']):
        raise SystemExit('Private 5.0.1 staging requires exactly 5.0.0 (42) or 5.0.1 (43).')
elif (code, name) == (['39'], ['4.7.3']):
    s = re.sub(r'^([ \t]*versionCode[ \t]*=[ \t]*)39[ \t]*$', r'\g<1>40', s, flags=re.M)
    s = re.sub(r'^([ \t]*versionName[ \t]*=[ \t]*)"4\.7\.3"[ \t]*$', r'\g<1>"4.7.4"', s, flags=re.M)
elif (code, name) != (['40'], ['4.7.4']):
    raise SystemExit('Unexpected source version; review candidate inputs.')
p.write_text(s)
PY
# Retry resolution failures only, without changing repositories or versions.
for attempt in 1 2 3; do
  rm -f app/build/outputs/apk/release/app-release-unsigned.apk
  if ./gradlew :app:assembleRelease --no-daemon --no-build-cache --max-workers=4 --console=plain 2>&1 | tee "$tmp/build.log"; then
    install -m 600 app/build/outputs/apk/release/app-release-unsigned.apk "$output"
    rm -f app/build/outputs/apk/release/app-release-unsigned.apk
    exit 0
  fi
  if [[ "$attempt" == 3 ]] || ! grep -Eq '(could not resolve plugin artifact|Could not (resolve|GET|HEAD|download) .*(org\.jetbrains\.kotlin|https?://)|status code (429|5[0-9]{2}))' "$tmp/build.log"; then
    exit 1
  fi
  echo "Gradle dependency resolution failed; retrying unchanged build (attempt $((attempt + 1))/3)."
  sleep "$((attempt * 15))"
done

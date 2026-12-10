#!/usr/bin/env bash
# Verify the Java 17 Robolectric jars once before unit tests.
set -euo pipefail

# Maven Central SHA-256 sidecars for Robolectric 4.18.1's API 34 and 35.
readonly API34_VERSION=14-robolectric-10818077-i7
readonly API34_SHA256=3fdac2d463f431c6b8d83b9d0ca739e795de75fffedee648c6761bd4bd864701
readonly API35_VERSION=15-robolectric-14663667-2-i7
readonly API35_SHA256=725bfeef52877008fda3ee2ab764577f50d4195ac8954ee54b937f1266bf48bb

verify_runtime() {
  printf '%s  %s\n' "$1" "$2" | sha256sum --check --status
}

fetch_runtime() (
  destination="$1"
  version="$2"
  digest="$3"
  jar="android-all-instrumented-$version.jar"
  output="$destination/$jar"
  if test -f "$output" && verify_runtime "$digest" "$output"; then
    printf '%s\n' "Using verified Robolectric runtime $version"
    exit 0
  fi
  umask 077
  staging=$(mktemp -d "$destination/.robolectric-XXXXXX")
  trap 'rm -rf -- "$staging"' EXIT
  for repository in \
    'https://repo.maven.apache.org/maven2' \
    'https://maven-central.storage-download.googleapis.com/maven2'
  do
    url="$repository/org/robolectric/android-all-instrumented/$version/$jar"
    if curl --fail --silent --show-error --location --proto '=https' --proto-redir '=https' \
        --connect-timeout 15 --max-time 150 --retry 2 --retry-all-errors --retry-max-time 200 \
        --output "$staging/$jar" "$url" && verify_runtime "$digest" "$staging/$jar"; then
      mv -f -- "$staging/$jar" "$output"
      printf '%s\n' "Verified Robolectric runtime $version"
      exit 0
    fi
    printf '%s\n' "Runtime $version unavailable or failed checksum at $repository" >&2
  done
  printf '%s\n' "Cannot verify Robolectric runtime $version; Android tests were not started." >&2
  exit 1
)

if [[ ${BASH_SOURCE[0]} == "$0" ]]; then
  destination=${1:?Provide a private CI runtime directory}
  mkdir -p -- "$destination"
  fetch_runtime "$destination" "$API34_VERSION" "$API34_SHA256"
  fetch_runtime "$destination" "$API35_VERSION" "$API35_SHA256"
fi

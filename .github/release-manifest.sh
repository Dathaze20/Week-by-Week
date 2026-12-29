#!/usr/bin/env bash
# Refuses an APK with the wrong key or version, then writes the version.json the app's updater reads.
# Usage: EXPECTED_CERT_SHA256=... release-manifest.sh <folder with WeekByWeek.apk> <version name>
set -euo pipefail
apk="$1/WeekByWeek.apk"; name="$2"
tools="$(ls -d "$ANDROID_HOME"/build-tools/* | sort -V | tail -1)"
certs="$("$tools/apksigner" verify --print-certs "$apk")"
cert="$(grep -i 'certificate SHA-256 digest' <<<"$certs" | head -1 | awk '{print $NF}')"
[ "$cert" = "$EXPECTED_CERT_SHA256" ] || { echo "::error::Signed with an unexpected key ($cert). Phones would refuse this update."; exit 1; }
badging="$("$tools/aapt2" dump badging "$apk")"
code="$(grep -oP "versionCode='\K[0-9]+" <<<"$badging" | head -1)"
built="$(grep -oP "versionName='\K[^']+" <<<"$badging" | head -1)"
[ "$built" = "$name" ] || { echo "::error::The APK says $built but version.txt says $name."; exit 1; }
sha="$(sha256sum "$apk" | cut -d' ' -f1)"
printf '{"versionCode": %s, "versionName": "%s", "apk": "WeekByWeek.apk", "apkSha256": "%s"}\n' "$code" "$name" "$sha" | tee "$1/version.json"

#!/usr/bin/env bash
set -euo pipefail

EXPECTED_ANCESTOR="${1:?Usage: verify_release_candidate.sh <expected_ancestor_sha> <expected_version_name> <expected_version_code> <apk_path> [sha256sums_path]}"
EXPECTED_VERSION_NAME="${2:?Missing expected_version_name}"
EXPECTED_VERSION_CODE="${3:?Missing expected_version_code}"
APK_PATH="${4:?Missing apk_path}"
SUMS_PATH="${5:-}"

AUTH_CERT_SHA256="7de5d70c4322679acb03dddec35830beec6775d30b1195ed2cbba5f4dd6b47e4"
SDK_ROOT="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-/home/zero/opt/android-sdk}}"
APKSIGNER_BIN="$(command -v apksigner || find -L "$SDK_ROOT/build-tools" -maxdepth 2 -name apksigner 2>/dev/null | sort -V | tail -n 1)"
AAPT2_BIN="$(command -v aapt2 || find -L "$SDK_ROOT/build-tools" -maxdepth 2 -name aapt2 2>/dev/null | sort -V | tail -n 1)"

echo "1) Checking commit ancestry: $EXPECTED_ANCESTOR -> HEAD"
git merge-base --is-ancestor "$EXPECTED_ANCESTOR" HEAD

echo "2) Checking clean tracked working tree"
git diff --quiet
git diff --cached --quiet

echo "3) Checking app/build.gradle version ($EXPECTED_VERSION_NAME / $EXPECTED_VERSION_CODE)"
actual_name="$(grep -oP 'versionName\s+"\K[^"]+' app/build.gradle | head -n 1)"
actual_code="$(grep -oP 'versionCode\s+\K[0-9]+' app/build.gradle | head -n 1)"
test "$actual_name" = "$EXPECTED_VERSION_NAME"
test "$actual_code" = "$EXPECTED_VERSION_CODE"

echo "4) Checking APK exists: $APK_PATH"
test -f "$APK_PATH"

echo "5) Verifying APK signature matches authoritative Shanghai certificate"
test -n "$APKSIGNER_BIN"
cert_out="$("$APKSIGNER_BIN" verify --verbose --print-certs "$APK_PATH")"
echo "$cert_out" | grep -E "Verifies|Signer #1 certificate (DN|SHA-256)"
echo "$cert_out" | tr '[:upper:]' '[:lower:]' | grep -q "$AUTH_CERT_SHA256"

echo "6) Verifying APK badging"
test -n "$AAPT2_BIN"
badging_full="$("$AAPT2_BIN" dump badging "$APK_PATH")"
badging="$(printf '%s\n' "$badging_full" | head -n 3)"
echo "$badging"
echo "$badging" | grep -q "name='com.example.recordexpenses'"
echo "$badging" | grep -q "versionCode='$EXPECTED_VERSION_CODE'"
echo "$badging" | grep -q "versionName='$EXPECTED_VERSION_NAME'"

if [ -n "$SUMS_PATH" ]; then
  echo "7) Verifying SHA256SUMS: $SUMS_PATH"
  apk_dir="$(dirname "$APK_PATH")"
  apk_base="$(basename "$APK_PATH")"
  (cd "$apk_dir" && grep "$apk_base" "$SUMS_PATH" | sha256sum -c -)
fi

echo "PASS: Release candidate verified successfully."

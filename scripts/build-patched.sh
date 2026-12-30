#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$ROOT_DIR"

export JAVA_HOME="${JAVA_HOME:-/opt/homebrew/opt/openjdk@21/libexec/openjdk.jdk/Contents/Home}"
export ANDROID_HOME="${ANDROID_HOME:-/opt/homebrew/share/android-commandlinetools}"

BUILD_TOOLS_DIR=""
if [[ -d "$ANDROID_HOME/build-tools/35.0.0" ]]; then
  BUILD_TOOLS_DIR="$ANDROID_HOME/build-tools/35.0.0"
else
  BUILD_TOOLS_DIR="$(find "$ANDROID_HOME/build-tools" -mindepth 1 -maxdepth 1 -type d | sort -V | tail -n 1)"
fi
ZIPALIGN="$BUILD_TOOLS_DIR/zipalign"
APKSIGNER="$BUILD_TOOLS_DIR/apksigner"
AAPT2="$BUILD_TOOLS_DIR/aapt2"
KEYTOOL="$JAVA_HOME/bin/keytool"

if [[ ! -x "$ZIPALIGN" || ! -x "$APKSIGNER" ]]; then
  echo "Missing zipalign/apksigner in $BUILD_TOOLS_DIR" >&2
  exit 1
fi

INPUT_PATH="${1:-}"
if [[ -z "$INPUT_PATH" ]]; then
  LATEST_MERGED="$(ls -t work/reddit-*-merged.apk 2>/dev/null | head -n 1 || true)"
  if [[ -n "$LATEST_MERGED" ]]; then
    INPUT_PATH="$LATEST_MERGED"
  else
    LATEST_BUNDLE="$(ls -t work/*.apkm work/*.xapk work/*.apks 2>/dev/null | head -n 1 || true)"
    if [[ -n "$LATEST_BUNDLE" ]]; then
      INPUT_PATH="$LATEST_BUNDLE"
    fi
  fi
fi

if [[ -z "$INPUT_PATH" || ! -f "$INPUT_PATH" ]]; then
  echo "No host APK or split bundle found. Pass path as first argument or place under work/." >&2
  exit 1
fi

HOST_APK="$INPUT_PATH"
case "$INPUT_PATH" in
  *.apkm|*.xapk|*.apks)
    if [[ ! -f "tools/APKEditor.jar" ]]; then
      echo "Missing tools/APKEditor.jar required to merge split bundle: $INPUT_PATH" >&2
      exit 1
    fi
    BUNDLE_BASE="$(basename "$INPUT_PATH")"
    BUNDLE_STEM="${BUNDLE_BASE%.*}"
    SPLIT_DIR="work/tmp-splits"
    MERGED_OUT="work/reddit-${BUNDLE_STEM}-merged.apk"
    echo "Unpacking split bundle $INPUT_PATH..."
    rm -rf "$SPLIT_DIR"
    mkdir -p "$SPLIT_DIR"
    unzip -q -o "$INPUT_PATH" -d "$SPLIT_DIR"
    echo "Merging splits into $MERGED_OUT..."
    rm -f "$MERGED_OUT"
    "$JAVA_HOME/bin/java" -Xmx4g -jar tools/APKEditor.jar m -i "$SPLIT_DIR" -o "$MERGED_OUT"
    rm -rf "$SPLIT_DIR"
    HOST_APK="$MERGED_OUT"
    ;;
esac

VERSION_TAG="${VERSION_TAG:-}"
if [[ -z "$VERSION_TAG" && -x "$AAPT2" ]]; then
  BADGING="$("$AAPT2" dump badging "$HOST_APK" 2>/dev/null | head -n 1 || true)"
  VERSION_NAME="$(echo "$BADGING" | sed -n "s/.*versionName='\([^']*\)'.*/\1/p")"
  VERSION_CODE="$(echo "$BADGING" | sed -n "s/.*versionCode='\([^']*\)'.*/\1/p")"
  if [[ -n "$VERSION_NAME" ]]; then
    VERSION_TAG="$VERSION_NAME"
    echo "Detected host APK: versionName=$VERSION_NAME versionCode=${VERSION_CODE:-unknown}"
  fi
fi
if [[ -z "$VERSION_TAG" ]]; then
  VERSION_TAG="$(basename "$HOST_APK" .apk | sed -E 's/^reddit-//; s/-merged$//')"
fi

KEYSTORE_DIR="work/keystore"
KEYSTORE_PATH="$KEYSTORE_DIR/romaddit-release.p12"
PASS_PATH="$KEYSTORE_DIR/romaddit-release.pass"
KEY_ALIAS="romaddit"

UNSIGNED_APK="out/romaddit-${VERSION_TAG}-unsigned.apk"
ALIGNED_APK="out/romaddit-${VERSION_TAG}-aligned.apk"
SIGNED_APK="out/romaddit-${VERSION_TAG}-signed.apk"
MODULE_APK="app/build/outputs/apk/nativePayload/app-nativePayload.apk"

mkdir -p "$KEYSTORE_DIR" out
if [[ ! -f "$KEYSTORE_PATH" ]]; then
  echo "Generating local release keystore at $KEYSTORE_PATH..."
  PASS="$(openssl rand -base64 24 | tr -d '\n/+=')"
  printf '%s' "$PASS" > "$PASS_PATH"
  chmod 600 "$PASS_PATH"
  "$KEYTOOL" -genkeypair \
    -storetype PKCS12 \
    -keystore "$KEYSTORE_PATH" \
    -storepass "$PASS" \
    -keypass "$PASS" \
    -alias "$KEY_ALIAS" \
    -keyalg RSA \
    -keysize 2048 \
    -validity 10000 \
    -dname "CN=Romaddit Release, O=Romaddit Community, C=US"
  chmod 600 "$KEYSTORE_PATH"
else
  if [[ ! -f "$PASS_PATH" ]]; then
    echo "Existing keystore found at $KEYSTORE_PATH but password file $PASS_PATH is missing." >&2
    exit 1
  fi
  echo "Reusing existing release keystore at $KEYSTORE_PATH (safe for in-place adb install -r upgrades)."
fi

STORE_PASS="$(cat "$PASS_PATH")"

echo "Building :app native payload..."
./gradlew :app:assembleNativePayload --console=plain

echo "Resolving structural anchors and host symbols against $HOST_APK..."
./gradlew :patcher:run --args="--resolve-anchors $HOST_APK" --console=plain

echo "Patching host APK..."
rm -f "$UNSIGNED_APK" "$ALIGNED_APK" "$SIGNED_APK" out/*.dm "${SIGNED_APK}.sha256" "${SIGNED_APK}.idsig"
./gradlew :patcher:run --args="$HOST_APK $MODULE_APK $UNSIGNED_APK" --console=plain

echo "Aligning APK to 16 KiB page boundaries..."
"$ZIPALIGN" -f -P 16 4 "$UNSIGNED_APK" "$ALIGNED_APK"

echo "Signing APK (v2 + v3)..."
"$APKSIGNER" sign \
  --ks "$KEYSTORE_PATH" \
  --ks-type PKCS12 \
  --ks-key-alias "$KEY_ALIAS" \
  --ks-pass "pass:$STORE_PASS" \
  --key-pass "pass:$STORE_PASS" \
  --v2-signing-enabled true \
  --v3-signing-enabled true \
  --out "$SIGNED_APK" \
  "$ALIGNED_APK"

rm -f "$UNSIGNED_APK" "$ALIGNED_APK"

echo "Verifying alignment..."
"$ZIPALIGN" -c -P 16 4 "$SIGNED_APK"

echo "Verifying signature..."
"$APKSIGNER" verify --verbose --print-certs "$SIGNED_APK"

echo "Verifying output DEX integrity and stamped HostSymbols..."
./gradlew :patcher:run --args="--verify-output $SIGNED_APK" --console=plain

shasum -a 256 "$SIGNED_APK" > "${SIGNED_APK}.sha256"
echo "Built signed standalone APK: $SIGNED_APK"
cat "${SIGNED_APK}.sha256"
echo "Install directly on device (no adb or root required):"
echo "  Tap $SIGNED_APK on the phone (uninstall stock Reddit once on first install)."
echo "  Optional developer update without losing session data:"
echo "    adb install -r $SIGNED_APK"

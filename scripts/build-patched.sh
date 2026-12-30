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

MODE="full"
INPUT_PATH=""
for arg in "$@"; do
  case "$arg" in
    --full) MODE="full" ;;
    --clone) MODE="clone" ;;
    --all) MODE="all" ;;
    *)
      if [[ -z "$INPUT_PATH" ]]; then
        INPUT_PATH="$arg"
      fi
      ;;
  esac
done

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
  echo "No host APK or split bundle found. Pass path as argument or place under work/." >&2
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
  echo "Reusing existing release keystore at $KEYSTORE_PATH (safe for in-place updates)."
fi

STORE_PASS="$(cat "$PASS_PATH")"

echo "Building :app native payload..."
./gradlew :app:assembleNativePayload --console=plain

build_variant() {
  local variant="$1"
  local source_apk="$2"
  local patch_extra_args="$3"
  local prefix="romaddit-${VERSION_TAG}"
  if [[ "$variant" == "clone" ]]; then
    prefix="romaddit-clone-${VERSION_TAG}"
  fi
  local unsigned_apk="out/${prefix}-unsigned.apk"
  local aligned_apk="out/${prefix}-aligned.apk"
  local signed_apk="out/${prefix}-signed.apk"

  echo "=== Building variant: $variant ==="
  echo "Resolving structural anchors and host symbols against $source_apk..."
  ./gradlew :patcher:run --args="--resolve-anchors $source_apk" --console=plain

  echo "Patching host APK ($variant)..."
  rm -f "$unsigned_apk" "$aligned_apk" "$signed_apk" out/*.dm "${signed_apk}.sha256" "${signed_apk}.idsig"
  if [[ -n "$patch_extra_args" ]]; then
    ./gradlew :patcher:run --args="$patch_extra_args $source_apk $MODULE_APK $unsigned_apk" --console=plain
  else
    ./gradlew :patcher:run --args="$source_apk $MODULE_APK $unsigned_apk" --console=plain
  fi

  echo "Aligning APK to 16 KiB page boundaries..."
  "$ZIPALIGN" -f -P 16 4 "$unsigned_apk" "$aligned_apk"

  echo "Signing APK (v2 + v3)..."
  "$APKSIGNER" sign \
    --ks "$KEYSTORE_PATH" \
    --ks-type PKCS12 \
    --ks-key-alias "$KEY_ALIAS" \
    --ks-pass "pass:$STORE_PASS" \
    --key-pass "pass:$STORE_PASS" \
    --v2-signing-enabled true \
    --v3-signing-enabled true \
    --out "$signed_apk" \
    "$aligned_apk"

  rm -f "$unsigned_apk" "$aligned_apk" "${signed_apk}.idsig"

  echo "Verifying alignment..."
  "$ZIPALIGN" -c -P 16 4 "$signed_apk"

  echo "Verifying signature..."
  "$APKSIGNER" verify --verbose --print-certs "$signed_apk"

  echo "Verifying output DEX integrity and stamped HostSymbols..."
  ./gradlew :patcher:run --args="--verify-output $signed_apk" --console=plain

  shasum -a 256 "$signed_apk" > "${signed_apk}.sha256"
  echo "Built signed standalone APK ($variant): $signed_apk"
  cat "${signed_apk}.sha256"
}

if [[ "$MODE" == "full" || "$MODE" == "all" ]]; then
  build_variant "full" "$HOST_APK" ""
fi

if [[ "$MODE" == "clone" || "$MODE" == "all" ]]; then
  CLONE_HOST="work/reddit-${VERSION_TAG}-clone-host.apk"
  echo "Preparing side-by-side Clone host APK ($CLONE_HOST)..."
  uv run python scripts/prepare-clone-host.py "$HOST_APK" "$CLONE_HOST" \
    --package com.romaddit.clone \
    --label "Romaddit Clone" \
    --account-type com.romaddit.clone.account \
    --icon site/assets/app-icon.png
  build_variant "clone" "$CLONE_HOST" "--clone-account-type com.romaddit.clone.account"
fi

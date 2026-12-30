# Build and upgrade guide

## Prerequisites

- JDK 21 (or 17+ matching Gradle)
- Android SDK 35 (`platform-tools`, `platforms;android-35`, `build-tools;35.0.0`)
- `uv` (for Python tests and tooling)
- Local `tools/APKEditor.jar` (only needed when merging `.apkm` / `.xapk` / `.apks` split bundles)

## Preparing the base Reddit APK

Obtain an official `arm64-v8a` Reddit `.apk` or `.apkm` bundle legally and place it inside `work/`. Never commit anything inside `work/`, `out/`, or `tools/`.

Do not bypass CAPTCHAs or anti-bot challenges when fetching APKs.

## Building a patched APK

```bash
./scripts/build-patched.sh
```

The script performs these steps:

1. Auto-detects the input `.apk` or merges `.apkm`/`.xapk`/`.apks` via `tools/APKEditor.jar`.
2. Extracts `versionName` and `versionCode` via `aapt2`.
3. Reuses the persistent release keystore at `work/keystore/romaddit-release.p12` (creating one on first run).
4. Builds the R8-shrunk payload via `:app:assembleNativePayload`.
5. Resolves all 11 structural anchors and dynamic host symbols via `:patcher:run --args="--resolve-anchors ..."`.
6. Patches host DEX files, spills any 64K-overflow classes into `classesN.dex`, stamps `HostSymbols`, and updates `baseline.prof` / `baseline.profm`.
7. Runs `zipalign -f -P 16 4`, signs with `apksigner` (APK Signature Scheme v3), verifies alignment and signature, and checks output DEX integrity with `--verify-output`.

Output lands at `out/romaddit-<version>-signed.apk`.

## Upgrading to a new Reddit base APK

1. Drop the new Reddit `.apk` or `.apkm` into `work/`.
2. Check structural anchors before patching:
   ```bash
   ./gradlew :patcher:run --args="--verify-anchors work/reddit-<new-version>-merged.apk"
   ```
3. Run `./scripts/build-patched.sh`.
4. Install over the existing patched build without losing login or preferences:
   ```bash
   adb install -r out/romaddit-<new-version>-signed.apk
   ```

First-time installation over stock Reddit requires uninstalling stock Reddit once because the release signature differs.

## Running verification checks

```bash
# Runtime payload and patcher unit tests
./gradlew :app:testDebugUnitTest :app:assembleNativePayload :patcher:test

# Site, translation, asset, and repository governance tests
uv run python -m unittest discover -s tests -v
```

## Serving the landing page locally

```bash
./scripts/serve-site.sh 8000
```

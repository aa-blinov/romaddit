# Build and upgrade guide

## Prerequisites

- JDK 21 (or 17+ matching Gradle)
- Android SDK 35 (`platform-tools`, `platforms;android-35`, `build-tools;35.0.0`)
- `uv` (for Python tests and tooling)
- Local `tools/APKEditor.jar` (only needed when merging `.apkm` / `.xapk` / `.apks` split bundles)

## Preparing the base Reddit APK

Obtain an official `arm64-v8a` Reddit `.apk` or `.apkm` bundle legally and place it inside `work/`. Never commit anything inside `work/`, `out/`, or `tools/`.

Do not bypass CAPTCHAs or anti-bot challenges when fetching APKs.

## Building patched APKs

```bash
./scripts/build-patched.sh          # Full APK (com.reddit.frontpage, default)
./scripts/build-patched.sh --clone  # Side-by-side Clone APK (com.romaddit.clone)
./scripts/build-patched.sh --all    # Build both Full and Clone APKs
```

The script performs these steps:

1. Auto-detects the input `.apk` or merges `.apkm`/`.xapk`/`.apks` via `tools/APKEditor.jar`.
2. For `--clone` / `--all`, runs `scripts/prepare-clone-host.py` to produce `work/reddit-<version>-clone-host.apk` (`APKEditor.jar d -t xml -dex -f` keeping raw DEX untouched, rewriting package `com.romaddit.clone`, authorities, permissions, `taskAffinity`, `strings.xml`, and custom launcher icons, then rebuilding via `APKEditor.jar b`).
3. Extracts `versionName` and `versionCode` via `aapt2`.
4. Reuses the persistent release keystore at `work/keystore/romaddit-release.p12` (creating one on first run).
5. Builds the R8-shrunk payload via `:app:assembleNativePayload`.
6. Resolves all 26 structural anchors, 15 dynamic host symbols, `VISIBLE_VISIBILITY`, and `SETTINGS_ICON` via `:patcher:run --args="--resolve-anchors ..."`.
7. Patches host DEX files (30 hook sites; adds `--clone-account-type com.romaddit.clone.account` for Clone), spills any 64K-overflow classes into `classesN.dex`, stamps `HostSymbols`, and updates `baseline.prof` / `baseline.profm`.
8. Runs `zipalign -f -P 16 4`, signs with `apksigner` (APK Signature Scheme v2 + v3), verifies alignment and signature, and checks output DEX integrity with `--verify-output`.

Outputs land at `out/romaddit-<version>-signed.apk` (Full) and `out/romaddit-clone-<version>-signed.apk` (Clone) as single standalone APKs (no `.dm`, `adb`, or root required on device).

## Upgrading to a new Reddit base APK

1. Drop the new Reddit `.apk` or `.apkm` into `work/`.
2. Check structural anchors before patching:
   ```bash
   ./gradlew :patcher:run --args="--verify-anchors work/reddit-<new-version>-merged.apk"
   ```
3. Run `./scripts/build-patched.sh`.
4. Tap the new APK directly on your phone to install over the existing patched build without losing login or preferences (or use `adb install -r`):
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

# Romaddit

An Android mod for the official Reddit app (`com.reddit.frontpage`, `arm64-v8a`) built on the same native bytecode-patching architecture as `romagram` (no root, no LSPatch required).

## Disclaimer

Romaddit is an independent community project and is not affiliated with, endorsed by, or sponsored by Reddit Inc. Patched APKs are self-signed and provided as-is under the MIT License without warranty. Modifying third-party apps may violate Reddit's Terms of Service and carries account-risk warnings. Do not commit proprietary APKs or signing keys to this repository.

## Quick start

1. Supply your own legally obtained official Reddit APK or split bundle (`com.reddit.frontpage`, `arm64-v8a`, latest observed `v2026.52.0`) and place it under `work/` (ignored by git).
   - From a browser: download from APKMirror (`https://www.apkmirror.com/apk/reddit-inc/reddit/`) or Uptodown (`https://reddit-official-app.en.uptodown.com/android/download`).
   - Or pull from an Android device with `adb`:
     ```bash
     adb shell pm path com.reddit.frontpage
     adb pull <remote-apk-path> work/
     ```
2. If you downloaded split APKs (`.apkm` / `.xapk` / `.apks`), unpack them into a directory (e.g. `work/splits/`) and merge with `APKEditor.jar`:
   ```bash
   java -Xmx4g -jar tools/APKEditor.jar m -i work/splits -o work/reddit-merged.apk
   ```
3. Inspect the merged host APK with `tools/jadx` and plan native DEX hooks using the `:app` + `:patcher` architecture.

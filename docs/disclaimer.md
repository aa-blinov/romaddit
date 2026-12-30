# Disclaimer and third-party notice

Romaddit is an independent community project shared for personal use, auditing, and learning. Read this page before building, patching, or installing anything.

## No affiliation

Romaddit is not affiliated with, endorsed by, sponsored by, or approved by Reddit, Inc., Google, or any other platform vendor. Reddit is a trademark of its respective owner. All product names are used only to describe compatibility with a specific app build.

## Self-signed package

Patched APKs built by `./scripts/build-patched.sh` are signed locally with your own self-signed release key (`CN=Romaddit Release`, stored under `work/keystore/romaddit-release.p12`). They are not signed by Reddit, Google Play, or any recognized store authority. Android and Google Play Protect may display a warning about an unknown developer during installation.

Never commit `work/keystore/` or share your private keystore password. Reusing the same local keystore across Reddit base-APK updates allows `adb install -r` to upgrade in place without losing login or app data.

## Patched builds and redistribution

This repository ships source code, the standalone `:patcher` bytecode rewriter, and the R8-shrunk `:app` runtime payload. It does not commit or redistribute Reddit's proprietary APK or split bundles. To build a patched APK, supply an arm64-v8a Reddit APK or `.apkm` bundle locally inside `work/`.

## Account and terms-of-service risk

Modifying or patching the official Reddit app may violate Reddit's User Agreement and Terms of Service. Consequences can include rate limits, feature restrictions, or permanent account suspension. Test with a secondary account first and do not use Romaddit on an account you cannot afford to lose. The maintainer does not accept responsibility for account actions taken by Reddit.

## Compatibility and warranty

Structural anchors in `:patcher` are verified against Reddit `2026.49.0` (`versionCode 2649050`, `arm64-v8a`). Other versions, other ABIs, or future Reddit updates may fail anchor verification, skip hooks, or behave differently. The project is provided as-is under the MIT License without warranties of fitness, stability, security, or compatibility.

## Download safety

Download release archives (`romaddit-patcher-*.zip` and `romaddit-payload-*.apk`) only from the official repository `https://github.com/aa-blinov/romaddit` and its GitHub Releases page. Verify `SHA256SUMS-*.txt` before running or patching.

## Privacy

Romaddit runs locally inside the Reddit process. It stores toggle preferences in `romaddit_prefs` (`SharedPreferences`), blocks telemetry requests locally via `TelemetryInterceptor`, and operates no external servers. It collects no user data and sends no analytics to the maintainer.

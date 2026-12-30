# Romaddit

Open-source native DEX bytecode mod for the official Reddit Android app (`com.reddit.frontpage`, `arm64-v8a`) with no root, Xposed, or LSPatch required.

Romaddit compiles a compact R8-shrunk runtime payload (`:app`, `20` classes / `77 KiB` in `classes12.dex`) and injects it directly into a locally supplied Reddit APK via a `dexlib2` bytecode rewriter (`:patcher`).

## Features

All eight toggles default to enabled and can be toggled inside Reddit (tap the floating `Romaddit` pill in User Settings, or send `adb shell am broadcast -a dev.romaddit.mod.OPEN_SETTINGS`):

| Feature | Behavior |
| --- | --- |
| Remove Ads | Filters promoted feed elements, suppresses comment ad placeholders, and blocks in-thread comment ad loads |
| Disable Telemetry | Drops EventKit, ad pixels, Firebase logging, Crashlytics, AppsFlyer, and Branch requests on OkHttp with synthetic `200 OK` `{}` responses while preserving a strict core API/media allowlist |
| Hide Recommended | Hides suggested posts carrying recommendation context cells while keeping subscribed subreddit posts |
| Hide Feed Clutter | Removes surveys, contribution copilot cards, community guidance, and contributor inspiration prompts |
| Remove Watermarks | Forces clean gallery downloads without attribution banners and skips watermarked clipboard copies |
| Clean Share Links | Strips `share_id`, `rdt`, `ref*`, `p`, `correlation_id`, `sh`, `st`, and `utm_*` tracking params while preserving functional query params and fragments; bypasses `/s/` shortlinks |
| Email-Only Login | Hides broken Google, Phone, Apple, and Passkey sign-in buttons on self-signed builds, leaving Email/Username and Magic Link login |
| Skip Play Integrity | Skips local device attestation and enables the OAuth login relay so email/password sign-in works on self-signed builds |

## Verified on Android 15 emulator

Tested on `romagram_api35` (API 35, `arm64-v8a`, software SwiftShader) with Reddit `2026.49.0` (`versionCode 2649050`):

- Install (`adb install -r`): `319 ms` from stock Reddit, `10.6 s` for incremental update of the current build
- Cold start: `TotalTime=1114 ms`, `WaitTime=1128 ms`
- Hot start: `TotalTime=100 ms`, `WaitTime=106 ms`
- Memory (`dumpsys meminfo`): `180 MiB` total PSS (`21.4 MiB` Dalvik heap, `23.0 MiB` native heap)
- Rendering (`dumpsys gfxinfo`, 30 frames under SwiftShader): `p50=32ms`, `p90=46ms`, `p95=48ms`, `0` missed vsyncs
- Stability: `Romaddit v0.1.0 initialized` with zero `FATAL EXCEPTION`, `VerifyError`, `NoSuchMethodError`, `NoSuchFieldError`, or `LinkageError`
- Live telemetry interception: `SettingsDialog` displayed `telemetry=2` on launch
- Email-only login verified on both the `IntroductionActivity` Log In sheet and `AuthActivityKt`: only `Use Email or Username`, `Email Me a Login Link`, and `Forgot password?` remain
- Build integrity: `16/16` structural anchors `EXACT_UNIQUE`, `17/17` hooks applied, `0` cross-DEX collisions, `Missing host ABI refs: 0/0`

### One-time OAuth login setup

The stock Email/Username + Password form stays unchanged. `Skip Play Integrity` routes those credentials through Reddit's official OAuth2 password grant for a user-owned **script** app, so Play Integrity and reCAPTCHA Enterprise are never involved.

1. Open `https://www.reddit.com/prefs/apps` while logged in on any browser, click **create another app**, choose **script**, set redirect URI to `http://localhost:8080`, and note the `client ID` and `secret`.
2. In Reddit open the Romaddit settings panel (floating `Romaddit` pill or `adb shell am broadcast -a dev.romaddit.mod.OPEN_SETTINGS`), paste both values into **OAuth login (one-time setup)** and tap **Apply & Restart**.
3. Sign in with your Reddit email/username and password as usual. Romaddit exchanges them via `POST /api/v1/access_token` with your script credentials, resolves `GET /api/v1/me`, and feeds synthetic `LoginSuccess` / `AccessTokenSuccess` responses into Reddit's own `RedditSessionManager`.

Credentials are stored in `romaddit_prefs` on your device only; no third-party server is contacted. Reddit's official API terms apply to script apps (personal, low-volume use). Authenticated feed scrolling and comment-thread ad counters were verified against a local mock Reddit API endpoint; real account credentials are supplied by the user at runtime.

## Quick start

1. Place an `arm64-v8a` Reddit `.apk` or `.apkm` bundle inside `work/` (never commit proprietary APKs or signing keys).
2. Build, align (16 KiB), sign, and verify:
   ```bash
   ./scripts/build-patched.sh
   ```
3. First install over stock Reddit requires removing stock Reddit once (signatures differ). Install the patched APK:
   ```bash
   adb install out/romaddit-2026.49.0-signed.apk
   ```
4. Upgrade later to a newer Reddit base APK by placing the new `.apk`/`.apkm` in `work/`, re-running `./scripts/build-patched.sh` (which reuses `work/keystore/romaddit-release.p12`), and upgrading in place without losing login or preferences:
   ```bash
   adb install -r out/romaddit-<new-version>-signed.apk
   ```

See [docs/build.md](docs/build.md) for prerequisites and anchor verification commands.

## Documentation

- [docs/README.md](docs/README.md) - Documentation index and reading order
- [docs/architecture.md](docs/architecture.md) - Payload design, structural anchors, DEX overflow spilling, and ABI safety
- [docs/build.md](docs/build.md) - Patching, base-APK upgrades, and verification checks
- [docs/disclaimer.md](docs/disclaimer.md) - Self-signed package, non-affiliation, and account-risk notices
- [PRODUCT.md](PRODUCT.md) - Product scope, constraints, and recorded emulator evidence
- [DESIGN.md](DESIGN.md) - Landing page and UI design system
- [CHANGELOG.md](CHANGELOG.md) - Release history
- [CONTRIBUTING.md](CONTRIBUTING.md) - Contribution rules and checks
- [SECURITY.md](SECURITY.md) - Vulnerability reporting policy
- [AGENTS.md](AGENTS.md) - Agent context and known engineering traps

## Checks

```bash
# Runtime payload and bytecode patcher tests + R8 payload build
./gradlew :app:testDebugUnitTest :app:assembleNativePayload :patcher:test

# Verify output APK integrity and payload-to-host ABI references
./gradlew :patcher:run --args="--verify-output out/romaddit-2026.49.0-signed.apk"

# Site, translation, asset, and repository tests
uv run python -m unittest discover -s tests -v
```

## Disclaimer

Romaddit is an independent, self-signed community project and is not affiliated with, endorsed by, or sponsored by Reddit, Inc. or Google. Android will show an unknown developer warning during installation because patched APKs are signed with your local release key (`CN=Romaddit Release`). Modifying the Reddit app may violate Reddit's Terms of Service and carries risk of temporary restrictions or permanent account suspension; test with a secondary account first. Provided as-is under the [MIT License](LICENSE) without warranty.

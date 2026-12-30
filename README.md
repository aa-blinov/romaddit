# Romaddit

Open-source native DEX bytecode mod for the official Reddit Android app (`com.reddit.frontpage`, `arm64-v8a`) with no root, Xposed, or LSPatch required.

Romaddit compiles a compact R8-shrunk runtime payload (`:app`, `29` classes / `95 KiB` in `classes12.dex`, including 2 spilled host classes) and injects it directly into a locally supplied Reddit APK via a `dexlib2` bytecode rewriter (`:patcher`).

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
| Browser Login | Hides local device attestation and adds a `"Log in via browser"` button on `AuthActivityKt` that opens `https://www.reddit.com/login/` in a WebView overlay and hands the authenticated session off to `ExternalAuthActivity` |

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
- Build integrity: `19/19` structural anchors `EXACT_UNIQUE`, `20/20` hooks applied, `0` cross-DEX collisions, `Missing host ABI refs: 0/0`
- Authenticated live Home feed verified after in-place `adb install -r` upgrade (login persisted): `ads=6`, `telemetry=2`, `attestation=1`, `0` promoted posts across initial Home view, 5 feed scrolls, and comment thread, zero crashes or linkage errors

### Browser Login (zero-setup for anyone installing the APK)

End users configure nothing: no OAuth app registration, no client ID/secret, no root, and no Xposed.

On `AuthActivityKt`, tap **Log in via browser** to open `https://www.reddit.com/login/` inside an embedded WebView overlay (with `"; wv"` stripped from the User-Agent). After signing in on Reddit's own web login page, `BrowserLogin` captures the authenticated `reddit_session` and `token_v2` cookies (requiring JWT `sub` starting with `t2_` so anonymous `loid` cookies are ignored) or bearer token, resolves `/api/v1/me` on a background thread, and launches `com.reddit.session.ui.external.ExternalAuthActivity`.

The `external_auth_on_create` hook overrides Reddit's hardcoded `"release" == "benchmark"` check while a captured browser session is pending, and `ScriptAuthInterceptor` delivers synthetic `LoginSuccess` and `AccessTokenSuccess` responses so `RedditLoginUseCase` -> `ResolveUsernameAuthTokenUseCaseImpl` -> `RedditSessionManager` persists a normal session. Once `AccountManager` contains the authenticated account, `RomadditRuntime` relaunches `MainActivity`; on failure or cancellation, it returns cleanly to `AuthActivityKt`.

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

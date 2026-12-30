# Romaddit

Open-source native DEX bytecode mod for the official Reddit Android app (`com.reddit.frontpage`, `arm64-v8a`) with no root, Xposed, or LSPatch required.

Romaddit compiles a compact R8-shrunk runtime payload (`:app`, `52` classes / `144 KiB` in `classes12.dex`, including 2 spilled host classes) and injects it directly into a locally supplied Reddit APK via a `dexlib2` bytecode rewriter (`:patcher`).

## Features

16 toggles, 4 multi-option selectors, and 3 one-tap presets (`Default`, `Data Saver`, `Max Quality`) are customizable inside Reddit (open **You -> Settings -> Romaddit** at the top of **General**, or send `adb shell am broadcast -a dev.romaddit.mod.OPEN_SETTINGS`):

| Feature | Behavior |
| --- | --- |
| Remove Ads | Filters promoted feed elements, suppresses comment ad placeholders, and blocks in-thread comment ad loads |
| Disable Telemetry | Drops EventKit, ad pixels, Firebase logging, Crashlytics, AppsFlyer, and Branch requests on OkHttp with synthetic `200 OK` `{}` responses while preserving a strict core API/media allowlist |
| Hide Recommended | Hides suggested posts carrying recommendation context cells or `MetadataHeaderElement.isRecommended`, with a non-empty page guard so `For You` never stalls on a spinner |
| Hide Feed Clutter | Removes surveys, contribution copilot cards, community guidance, and contributor inspiration prompts |
| Hide Drawer Promos | 5 independent toggles for `Games on Reddit`, `Reddit Pro`, `Resources` (`Reddit Premium`, `Earn`, `Reddit Ads`), `Recently Visited`, and `About` in the left side drawer |
| Remove Watermarks | Forces clean gallery downloads without attribution banners and skips watermarked clipboard copies |
| Clean Share Links | Strips `share_id`, `rdt`, `ref*`, `p`, `correlation_id`, `sh`, `st`, and `utm_*` tracking params while preserving functional query params and fragments, plus an independent toggle to bypass `/s/` shortlinks |
| Email-Only Login | Hides broken Google, Phone, Apple, and Passkey sign-in buttons on self-signed builds, leaving Email/Username and Magic Link login |
| Browser Login | Hides local device attestation and adds a `"Log in via browser"` button on `AuthActivityKt` that opens `https://www.reddit.com/login/` in a WebView overlay and hands the authenticated session off to `ExternalAuthActivity` |
| Redgifs Audio | Rewrites Redgifs `VideoElement` entries (including numeric IDs) and native `VideoElement.G` prefetch items (`Smart`/`Meta only`/`Off`), caches both HD and SD URLs over pooled OkHttp HTTP/2 (`Cache`/`Cronet`/`DefaultHttp`/`RedditVideo` data sources), auto-picks HD on Wi-Fi and SD on cellular (`4x-10x` smaller), and supports configurable download quality (`HD` or `Match`) |
| 120+ Hz Refresh Rate | Configurable refresh policy (`Max`, `90 Hz`, `System`), `setFrameRateBoostOnTouchEnabled(true)` on API 34+, and independent `Block Video FPS Downclock` toggle stopping Media3/ExoPlayer `Surface.setFrameRate` drops |

## Verified on Android 15 emulator

Tested on `romagram_api35` (API 35, `arm64-v8a`, host GPU) with Reddit `2026.49.0` (`versionCode 2649050`):

- Standalone single-APK install (no `.dm`, no root, no `adb` required on device); `ProfileInstallerInitializer` installs the embedded `baseline.prof`/`baseline.profm` automatically and Android compiles cleanly to `status=speed-profile`
- Cold start: `TotalTime=461 ms` on first launch, `TotalTime=339 ms` after `speed-profile`
- Hot start: `TotalTime=100 ms`, `WaitTime=106 ms`
- Scrolling UI thread (`dumpsys gfxinfo framestats`, 120 frames): `p50=1.18 ms`, `p90=2.00 ms`, `p95=2.30 ms` (`120/120` frames within the `8.33 ms` 120 fps budget; `0` missed vsyncs, `0` slow UI thread, `0` slow bitmap uploads)
- Anti-downclock hook live: `fpsThrottle=6` blocked Media3 `Surface.setFrameRate` downclock attempts during Home feed scroll (`EMU_display_0` itself is fixed at `60 Hz`; real 120/144/165 Hz devices stay at peak refresh rate)
- Redgifs Audio live on custom feed: `redgifsAudio=8` with `c2.android.aac.decoder` stereo 44.1 kHz playback
- Memory (`dumpsys meminfo`): `~180 MiB` baseline PSS (`21.4 MiB` Dalvik heap, `23.0 MiB` native heap)
- Stability: `Romaddit v0.2.3 initialized` with zero `FATAL EXCEPTION`, `VerifyError`, `NoSuchMethodError`, `NoSuchFieldError`, or `LinkageError`
- Native Settings entry verified: `Romaddit` row with native wrench leading icon renders at the top of `General` inside Reddit Settings and opens grouped bilingual `SettingsDialog v0.2.3` (3 quick presets, 16 toggles, 4 selectors, live diagnostics, cache clear, reset)
- Clean side drawer verified: `Games on Reddit`, `Reddit Pro`, and `Resources` (`Reddit Premium`, `Earn`, `Reddit Ads`) are hidden with clean hairline dividers
- Side-by-side Clone APK verified: `com.romaddit.clone` (`Romaddit Clone`) installs and cold-launches cleanly alongside `com.reddit.frontpage` with separate storage/accounts (`31` `"com.reddit.account"` literals rewritten across 6 DEX files)
- Email-only login verified on both the `IntroductionActivity` Log In sheet and `AuthActivityKt`: only `Use Email or Username`, `Email Me a Login Link`, and `Forgot password?` remain
- Build integrity: `28/28` structural anchors `EXACT_UNIQUE`, `32/32` hooks applied, `18` stamped `HostSymbols`, `0` cross-DEX collisions, `Missing host ABI refs: 0/0`
- Authenticated live Home feed verified after in-place `adb install -r` upgrade (login persisted): `ads=6`, `telemetry=1`, `fpsThrottle=6`, `0` promoted posts, zero crashes or linkage errors

### Browser Login (zero-setup for anyone installing the APK)

End users configure nothing: no OAuth app registration, no client ID/secret, no root, and no Xposed.

On `AuthActivityKt`, tap **Log in via browser** to open `https://www.reddit.com/login/` inside an embedded WebView overlay (with `"; wv"` stripped from the User-Agent). After signing in on Reddit's own web login page, `BrowserLogin` captures the authenticated `reddit_session` and `token_v2` cookies (requiring JWT `sub` starting with `t2_` so anonymous `loid` cookies are ignored) or bearer token, resolves `/api/v1/me` on a background thread, and launches `com.reddit.session.ui.external.ExternalAuthActivity`.

The `external_auth_on_create` hook overrides Reddit's hardcoded `"release" == "benchmark"` check while a captured browser session is pending, and `ScriptAuthInterceptor` delivers synthetic `LoginSuccess` and `AccessTokenSuccess` responses so `RedditLoginUseCase` -> `ResolveUsernameAuthTokenUseCaseImpl` -> `RedditSessionManager` persists a normal session. Once `AccountManager` contains the authenticated account, `RomadditRuntime` relaunches `MainActivity`; on failure or cancellation, it returns cleanly to `AuthActivityKt`.

## Quick start

1. Place an `arm64-v8a` Reddit `.apk` or `.apkm` bundle inside `work/` (never commit proprietary APKs or signing keys).
2. Build, align (16 KiB), sign, and verify (Full, Clone, or both):
   ```bash
   ./scripts/build-patched.sh        # Full APK (com.reddit.frontpage)
   ./scripts/build-patched.sh --clone # Side-by-side Clone APK (com.romaddit.clone)
   ./scripts/build-patched.sh --all   # Build both Full and Clone APKs
   ```
3. First install over stock Reddit requires removing stock Reddit once (signatures differ). Install the single standalone APK directly on the phone (no `adb` or root required), or optionally via `adb`:
   ```bash
   adb install out/romaddit-2026.49.0-signed.apk
   ```
4. Upgrade later to a newer Reddit base APK by placing the new `.apk`/`.apkm` in `work/`, re-running `./scripts/build-patched.sh` (which reuses `work/keystore/romaddit-release.p12`), and installing the new APK directly over the existing one (or via `adb install -r`) without losing login or preferences:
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

## Development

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

## License

Released under the [MIT License](LICENSE).

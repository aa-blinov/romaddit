# Product

<!-- impeccable:product-schema 1 -->

## Platform

android

The deliverable is a native DEX bytecode mod (`:app` runtime payload + `:patcher` rewriter) for the official Reddit Android app (`com.reddit.frontpage`, `arm64-v8a`) and a bilingual static landing page in `site/`.

## Users

Reddit power users on Android who want an ad-free, lower-telemetry, clutter-free client with watermark-free media saving and clean share links without root, Xposed, or LSPatch. A second audience is developers who want to audit the bytecode anchors, extend hooks, or rebuild locally across Reddit base-APK updates.

## Product Purpose

Romaddit patches six focused privacy and feed improvements plus login-surface and Play Integrity controls directly into a user-supplied Reddit APK using structural `dexlib2` anchors and dynamic symbol resolution. It keeps no companion app and no Xposed runtime, preserves Reddit's native UI, and reuses a persistent local release keystore so later Reddit updates install in place with `adb install -r` without losing login state.

## Positioning

Unlike Xposed/LSPatch modules or third-party API clients, Romaddit rewrites the official Reddit APK bytecode directly with zero external runtime frameworks. Every hook is anchored structurally (no hardcoded obfuscated class names outside dynamic fallback), runtime hot paths avoid Kotlin stdlib dependencies so host R8-shrinking cannot trigger `NoSuchMethodError` or `NoSuchFieldError`, and `HostSymbols` are stamped into the payload DEX at patch time.

## Operating Context

A user supplies an `arm64-v8a` Reddit `.apk` or `.apkm` bundle in `work/` and runs `./scripts/build-patched.sh` (or uses the published `romaddit-patcher` and `romaddit-payload` release archives). After a one-time removal of stock Reddit on first install, subsequent updates built with the same local `work/keystore/romaddit-release.p12` keystore upgrade in place via `adb install -r`. Inside Reddit, users open User Settings and tap the floating `Romaddit` pill button (or send `adb shell am broadcast -a dev.romaddit.mod.OPEN_SETTINGS`) to toggle features stored in `romaddit_prefs` (`SharedPreferences`) and view live session counters.

## Capabilities and Constraints

- Remove Ads: filters promoted feed elements, suppresses comment ad placeholders, and blocks in-thread comment ad loads.
- Disable Telemetry: singleton OkHttp `Interceptor` short-circuits EventKit, ad pixels, Firebase logging, Crashlytics, AppsFlyer, and Branch requests with synthetic `200 OK` `{}` responses while preserving a strict core API/media allowlist.
- Hide Recommended: removes recommendation context cells from feeds while keeping subscribed subreddit posts.
- Hide Feed Clutter: removes surveys, contribution copilot cards, community guidance, and contributor inspiration prompts.
- Remove Watermarks: forces clean gallery downloads (preserving `h1i0.c` inverted polarity) and skips watermarked attribution copies.
- Clean Share Links: strips `share_id`, `rdt`, `ref*`, `p`, `correlation_id`, `sh`, `st`, and `utm_*` parameters while keeping functional params (`context`, `t`, `sort`, `q`) and fragments; bypasses `/s/` shortlink generation.
- Email-Only Login: hides Google, Phone, Apple, and Passkey sign-in buttons on self-signed builds while preserving Email/Username and Magic Link login.
- Browser Login: stubs local device attestation and opens `https://www.reddit.com/login/` in an embedded WebView overlay from `AuthActivityKt`, capturing authenticated `reddit_session` + `token_v2` cookies (or bearer token) and handing off to `ExternalAuthActivity` with zero per-user API setup.
- In-app settings dialog: pure Android framework `AlertDialog` with dark/light theme awareness, live session counters, disclaimer, and task restart.
- Supported environment: Android 10+ (`minSdk 29`), `arm64-v8a`, verified on Reddit `2026.49.0` (`versionCode 2649050`) on Android 15 emulator. Other Reddit versions require passing `--verify-anchors` before patching.
- Zero-setup login: end users configure nothing (no OAuth app registration, no client ID/secret, no root, no Xposed). Tapping **Log in via browser** on `AuthActivityKt` opens Reddit's own web login page in a WebView overlay and feeds the authenticated session directly into `ExternalAuthActivity` and `RedditSessionManager`.
- Verification scope: real authenticated Browser Login was verified end-to-end on Android 15 (`romagram_api35`) via `https://www.reddit.com/login/` -> `ExternalAuthActivity` -> `ScriptAuthInterceptor` -> `RedditSessionManager` -> `MainActivity`. In-place `adb install -r` upgrade (`261 ms`) preserved the real session, and live Home feed filtering blocked `6` ads (`ads=6`, `0` promoted posts across 5 scrolls and a comment thread).
- Release artifacts are self-signed (`CN=Romaddit Release`); the repository does not redistribute Reddit's proprietary APK.

## Brand Commitments

The name is Romaddit everywhere. Visual identity uses the generated orange-red squircle `R` icon, self-hosted `Onest` variable font, a flat white (`#ffffff`) and cool-gray (`#f6f7f9`) editorial landing page with accessible `#c93700` primary actions, and a warm showcase stage framing the real emulator settings dialog. English and Russian are equal first-class copies synced through `site/site.js`. The product must not present itself as an official Reddit or Google app, and must carry the self-signed, non-affiliation, and account-risk disclaimer on the landing page, README, and docs.

## Evidence on Hand

- `work/app-settings-raw.png` (exported to `site/assets/app-settings.png` and `.webp`) captures the live `SettingsDialog` rendered inside patched Reddit `2026.49.0` on Android 15 (`romagram_api35`, SwiftShader).
- Emulator run verified on `out/romaddit-2026.49.0-signed.apk` (`SHA-256: eb14752d02f768a97bad604b1ecbf53a38ab56764f07f0a935e75fdb75df38c7`):
  - `adb install -r` completed in `319 ms` over stock Reddit and `10.6 s` for the current incremental update.
  - Cold start: `TotalTime=1114 ms`, `WaitTime=1128 ms` (down from `2656 ms` prior to eliminating host `kotlin-stdlib` mismatches).
  - Hot start: `TotalTime=100 ms`, `WaitTime=106 ms`.
  - Logcat: `Romaddit v0.1.0 initialized` with zero `FATAL EXCEPTION`, `VerifyError`, `NoSuchMethodError`, `NoSuchFieldError`, `ClassNotFoundException`, `LinkageError`, or `Rejecting re-init` errors.
  - Memory (`dumpsys meminfo`): `180 MiB` total PSS (`21.4 MiB` Dalvik heap, `23.0 MiB` native heap).
  - Rendering (`dumpsys gfxinfo`, 30 frames under software SwiftShader): `p50=32ms`, `p90=46ms`, `p95=48ms`, `p99=105ms`, `0` missed vsyncs.
  - Telemetry hook verified live prior to login (`telemetry=1` displayed in `SettingsDialog`), plus `attestation=2` from the Play Integrity bypass hooks.
  - Email-only login verified on both the `IntroductionActivity` Log In sheet and `AuthActivityKt`: Google, Phone, Apple, and Passkey buttons are hidden while Email/Username and Magic Link remain.
  - Toggle tap, close, and reopen succeeded with zero runtime errors.
- Payload verification: `classes12.dex` contains `29` classes (`27` `dev.romaddit.mod`, `2` spilled host classes, `0` `kotlin.*` definitions, `95 KiB`), `0` cross-DEX collisions, `0` missing host fields, `0` missing host methods, `19/19` anchors `EXACT_UNIQUE`, `20/20` hooks applied, `zipalign -c -P 16 4` and `apksigner verify` (v3) passed.
- Live authenticated check: Browser Login persisted across `adb install -r`, Home feed cold start `TotalTime=1132 ms`, `SettingsDialog` showed `ads=6`, `telemetry=2`, `attestation=1`, and `0` `promoted_post_unit` cards appeared across initial Home view, 5 scrolls, and a comment thread.

## Product Principles

1. **Zero external runtime overhead.** Hooks run directly inside the host DEX with no Xposed, LSPatch, or background companion service.
2. **Survive host updates.** Structural anchors, dynamic symbol stamping, and pure `java.*` hot paths keep base-APK upgrades reliable.
3. **Fail safe.** Every runtime hook is wrapped in `try/catch` with safe fallbacks and avoids strong `Activity`/`View` references.
4. **Verify against the real host.** Build-time ABI checks and live emulator runs catch R8-shrinking mismatches before release.
5. **Be honest about limits.** State unauthenticated test scope, self-signed warnings, and account risks plainly in both English and Russian.

## Accessibility & Inclusion

The landing page targets WCAG 2.2 AA: semantic landmarks, skip link, browser-locale auto-detection with segmented `EN / RU` switcher, visible focus rings, `44px` minimum action heights, reduced-motion support, contrast-checked orange-red action colors (`#c93700` on white), and `lang` updates. The Android settings dialog uses native Android widgets, dark/light mode detection, and system font scaling.

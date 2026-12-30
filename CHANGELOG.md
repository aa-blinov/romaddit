# Changelog

All notable changes to Romaddit are documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/),
and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [Unreleased]

### Added
- `Email-Only Login` toggle and `AuthButtonFilter` hiding Google, Phone, Apple, and Passkey sign-in options across Reddit welcome/auth sheets and `AuthActivityKt` while preserving Email/Username and Magic Link login.
- Added `sso_button_group` (`gwg0.k`) and `auth_sso_button` (`tvg0.b`) structural anchors in `:patcher`.
- `Browser Login` toggle (8th default-true toggle) and `BrowserLogin` / `BrowserAuthParser` replacing the removed script-app OAuth setup (`ScriptAuthClient`, `ScriptAuthRelay`, `scripts/setup-oauth.sh`). Opens `https://www.reddit.com/login/` in a WebView overlay with `"; wv"` stripped from the User-Agent, captures authenticated `reddit_session` + `token_v2` cookies (ignoring anonymous `loid` tokens) or bearer token, resolves `/api/v1/me` off the UI thread, and hands off to `ExternalAuthActivity`.
- Added `external_auth_activity` (`com.reddit.session.ui.external.ExternalAuthActivity`) structural anchor and `DexPatchPrimitives.injectAfterStringComparisonResult` helper overriding the hardcoded `"release" == "benchmark"` gate via `RomadditRuntime.allowExternalAuth`.
- Added `paged_feed_data` (`Ll920;`, `PagedData`) and `hero_paged_feed_data` (`Luap;`, `HeroPagedData`) structural anchors hooking Home and modern `FeedPagingDataSource` constructors (now 19 anchors / 20 hook sites) after live testing showed `xmj.<init>` alone did not intercept Home feed ads (`promoted_post_unit`).
- Guarded post-`ExternalAuthActivity` relaunch in `RomadditRuntime.onActivityDestroyed` with `AccountManager` verification so successful real logins land on `MainActivity` while failed attempts stay cleanly on `AuthActivityKt`.
- `ScriptAuthInterceptor` returning synthetic `LoginSuccess` and `AccessTokenSuccess` responses (with the captured `reddit_session` cookie) to `RedditLoginUseCase` and `RedditSessionManager`.

### Verified
- Android 15 emulator (`romagram_api35`) run on `out/romaddit-2026.49.0-signed.apk` (`SHA-256: eb14752d02f768a97bad604b1ecbf53a38ab56764f07f0a935e75fdb75df38c7`): `19/19` anchors `EXACT_UNIQUE`, `20/20` hooks applied, `classes12.dex` (`29` classes, `95 KiB`, `2` spilled), `0` cross-DEX collisions, `Missing host ABI refs: 0/0`.
- Real authenticated Browser Login succeeded end-to-end on `https://www.reddit.com/login/` (`browser login token captured` -> `ExternalAuthActivity` -> `ScriptAuthInterceptor` -> `RedditSessionManager` -> `MainActivity`), and login persisted across an in-place `adb install -r` upgrade (`261 ms`).
- Live authenticated Home feed filtering verified: `ads=6` blocked, `0` `promoted_post_unit` cards across initial Home view, 5 scrolls, and comment thread, `telemetry=2`, `attestation=1`, cold start `TotalTime=1132 ms`, zero crashes or linkage errors.

## [0.1.0] - 2026-12-30

### Added
- `:app` R8-shrunk native runtime payload (`dev.romaddit.mod`) with six default-true toggles: Remove Ads, Disable Telemetry, Hide Recommended, Hide Feed Clutter, Remove Watermarks, and Clean Share Links.
- `:patcher` standalone `dexlib2` bytecode rewriter with 11 structural anchors (12 hook sites), dynamic `HostSymbolResolver` stamping into `HostSymbols.<clinit>`, automatic 64K DEX overflow spilling into `classes12.dex`, and P010/M002 ART baseline profile remapping.
- Build-time payload-to-host ABI check inside `--verify-output` verifying every referenced host field and method exists across the host class hierarchy.
- `scripts/build-patched.sh` end-to-end build pipeline supporting `.apk` and split bundles (`.apkm`, `.xapk`, `.apks`), `zipalign -f -P 16 4`, persistent local release keystore signing, and `--verify-output`.
- Pure Android framework `SettingsDialog` with dark/light theme awareness, live session counters, floating `"Romaddit"` button in Reddit User Settings, and `dev.romaddit.mod.OPEN_SETTINGS` broadcast trigger.
- Bilingual EN/RU static landing page in `site/` with self-hosted Onest font, real Android 15 emulator screenshot, dynamic release version sync, and `scripts/serve-site.sh`.
- Full repository governance docs, GitHub workflows (`ci.yml`, `house-style.yml`, `pages.yml`, `release.yml`), issue/PR templates, and Python stdlib test suite (`tests/test_repo.py`, `tests/test_site.py`).

### Fixed
- Eliminated `NoSuchMethodError` (`CollectionsKt.listOf`) and `NoSuchFieldError` (`kotlin.Unit.INSTANCE`) triggered against Reddit's R8-shrunk `kotlin-stdlib` in `classes4.dex` by converting runtime hot paths to pure `java.*` APIs and `ReentrantLock`, and enabling `-Xno-param-assertions -Xno-call-assertions -Xno-receiver-assertions`.
- Reduced payload DEX `classes12.dex` from 45 classes (`56 KiB`) to 20 classes (`48 KiB`, `0` `kotlin.*` definitions) with `0` missing host fields and `0` missing host methods.
- Converted `TelemetryInterceptor` to a zero-allocation singleton reading `request.url.host` and `request.url.encodedPath` directly, avoiding per-request `toString()` and reparsing.
- Verified on Android 15 emulator (`romagram_api35`): cold start improved from `2656 ms` to `1230 ms`, hot start `74 ms`, total PSS `183-189 MiB`, live `telemetry=1` blocked on launch, and zero runtime/linkage errors.

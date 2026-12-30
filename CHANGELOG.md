# Changelog

All notable changes to Romaddit are documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/),
and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [Unreleased]

### Added
- `Email-Only Login` toggle and `AuthButtonFilter` hiding Google, Phone, Apple, and Passkey sign-in options across Reddit welcome/auth sheets and `AuthActivityKt` while preserving Email/Username and Magic Link login.
- Added `sso_button_group` (`gwg0.k`) and `auth_sso_button` (`tvg0.b`) structural anchors in `:patcher`.
- `Skip Play Integrity` toggle (8th default-true toggle) and `device_token_repository` / `attestation_scheduler` / `login_request_v2` structural anchors stubbing local attestation and relaying the stock email/password form through a user-owned Reddit "script" OAuth2 app (now 16 anchors / 17 hook sites).
- `ScriptAuthRelay` / `ScriptAuthClient` / `ScriptAuthInterceptor` returning synthetic `LoginSuccess` and `AccessTokenSuccess` responses to `RedditSessionManager`, with launcher-supplied script credentials embedded at build time via `scripts/setup-oauth.sh` + `work/oauth.properties` (gitignored) for zero-setup end-user installs, plus optional in-app override fields.

### Verified
- Android 15 emulator (`romagram_api35`) run on `out/romaddit-2026.49.0-signed.apk` (`SHA-256: 2a0c4fd6c7df04130402db773a9d43b1f2c2459fcc8b5a74b5898bc81a49b864`): `16/16` anchors `EXACT_UNIQUE`, `17/17` hooks applied, `0` collisions, `Missing host ABI refs: 0/0`, `attestation=2` on launch, and email-only login confirmed on both `IntroductionActivity` and `AuthActivityKt`.
- OAuth relay verified end-to-end against a local mock Reddit API: script password grant, `GET /api/v1/me`, synthetic `LoginSuccess` and `AccessTokenSuccess`, and the host's subsequent authenticated `gql.reddit.com` request with the relayed bearer token.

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

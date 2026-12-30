# AGENTS.md - agent context for `romaddit`

Romaddit is a native DEX bytecode mod for the official Reddit Android app (`com.reddit.frontpage`, `arm64-v8a`), following the architecture established in sibling repository `../romagram`.

## Architecture and file map

| Path | Role |
| --- | --- |
| `app/src/main/java/dev/romaddit/mod/` | R8-shrunk runtime payload (`RomadditRuntime`, `RomadditPrefs`, `HostSymbols`, `FeedFilterRules`, `TelemetryUrlFilter`, `TelemetryInterceptor`, `ShareUrlSanitizer`, `AuthButtonFilter`, `BrowserLogin`, `BrowserAuthParser`, `ScriptAuthInterceptor`, `RedgifsParser`, `RedgifsResolver`, `RedgifsDownloadInterceptor`, `DisplayModeSelector`, `SettingsDialog`) |
| `app/src/test/java/dev/romaddit/mod/` | JUnit tests for `ShareUrlSanitizer`, `TelemetryUrlFilter`, `FeedFilterRules`, `BrowserAuthParser`, `RedgifsParser`, `DisplayModeSelector`, and `RomadditPrefs` |
| `patcher/src/main/kotlin/dev/romaddit/patcher/` | `dexlib2` bytecode rewriter (`Main`, `ApkPatcher`, `PatchAnchors`, `AnchorResolver`, `HostSymbolResolver`, `RedditPatches`, `DexPatchPrimitives`, `BaselineProfileFilter`) |
| `patcher/src/test/kotlin/dev/romaddit/patcher/` | JUnit tests for `DexPatchPrimitives`, `AnchorResolver`, and `BaselineProfileFilter` |
| `scripts/build-patched.sh` | End-to-end merge, optional Clone host prep, payload build, anchor check, patch, 16 KiB align, sign, and `--verify-output` pipeline (`--full` / `--clone` / `--all`) |
| `scripts/prepare-clone-host.py` | Rewrites manifest/resources/icons (`APKEditor.jar d -t xml -dex -f`) for side-by-side `com.romaddit.clone` |
| `scripts/serve-site.sh` | Local HTTP server for `site/` |
| `site/` | Zero-CDN bilingual EN/RU static landing page with self-hosted Onest font and real emulator screenshot |
| `docs/` | `architecture.md`, `build.md`, `disclaimer.md`, and `screenshots/` |
| `tests/` | Python stdlib tests (`test_repo.py`, `test_site.py`) |

## Host APK baseline

- Merged host APK: `work/reddit-2026.49.0-merged.apk` (`80 MiB`, merged from the `arm64-v8a` `.apkm` bundle via `tools/APKEditor.jar`).
- Package: `com.reddit.frontpage`, `versionName`: `2026.49.0`, `versionCode`: `2649050`.
- SDK: `minSdkVersion`: `29` (Android 10), `targetSdkVersion`: `36` (Android 16), `compileSdkVersion`: `36`.
- Application class: `com.reddit.frontpage.FrontpageApplication`.
- DEX layout: 11 standard multidex files (`classes.dex` .. `classes11.dex`), plus appended payload `classes12.dex` (`52` classes, `144 KiB`).
- ART profiles: `assets/dexopt/baseline.prof` (P010) and `assets/dexopt/baseline.profm` (M002), remapped 1:1 with spilled classes excluded and synthetic `classes12.dex` profile appended (installed automatically by `ProfileInstallerInitializer` from the standalone APK).

## Common commands

```bash
# Runtime payload and patcher unit tests + R8 payload build
./gradlew :app:testDebugUnitTest :app:assembleNativePayload :patcher:test

# Verify structural anchors against local merged Reddit APK
./gradlew :patcher:run --args="--verify-anchors work/reddit-2026.49.0-merged.apk"

# Build, align (16 KiB), sign, and verify patched APK
./scripts/build-patched.sh

# Verify output DEX collisions, HostSymbols, and payload-to-host ABI refs
./gradlew :patcher:run --args="--verify-output out/romaddit-2026.49.0-signed.apk"

# Repository, asset, and bilingual site tests
uv run python -m unittest discover -s tests -v

# Serve landing page locally
./scripts/serve-site.sh 8000
```

## Known traps (read before editing)

1. **Host R8-shrunk `kotlin-stdlib` trap**: Reddit strips/renames `kotlin.*` members in `classes4.dex` (for example `CollectionsKt.listOf`, `StringsKt.trim`, and `kotlin.Unit.INSTANCE` -> `Unit.a`). Keep `:app` runtime classes on pure `java.*` APIs and `ReentrantLock` (never `synchronized(this) { ... }` lambdas returning `Unit`), and keep `-Xno-param-assertions -Xno-call-assertions -Xno-receiver-assertions` enabled in `app/build.gradle.kts`. `--verify-output` enforces `Missing host ABI refs: 0/0`.
2. **DEX 64K method limit**: `classes.dex` (`65535`) and `classes5.dex` (`65536`) are packed tight. `ApkPatcher.buildFittingDexPool` spills non-pinned classes into `classes12.dex`; keep `FrontpageApplication` pinned in `classes.dex`.
3. **OkHttp 5.x ABI compatibility**: Host uses OkHttp 5.x. Compile against `compileOnly("com.squareup.okhttp3:okhttp:4.12.0")` using Kotlin properties (`request.url`, `httpUrl.host`, `httpUrl.encodedPath`), `toMediaTypeOrNull()`, and `toResponseBody()`.
4. **Inverted watermark gate polarity**: In `ImageSharingHandler.h`, `h1i0.c() == true` selects the **unwatermarked** gallery download branch, while `v7s0.B(...) == false` disables watermark burning.
5. **Persistent keystore**: Always reuse `work/keystore/romaddit-release.p12` so base-APK upgrades install in place via `adb install -r` without wiping user login/data.
6. **JobScheduler safety**: Never disable `BIND_JOB_SERVICE` services in `PackageManager`.
7. **Play Integrity / reCAPTCHA on self-signed builds**: `com.reddit.attestation.data.b` -> `PlayIntegrityTokenDataSource` -> `IntegrityManagerFactory` prepares a Standard Integrity token (cloud project `933360113277`), and `com.google.android.recaptcha` embeds its verdict into `recaptcha_token`. Self-signed APKs get `UNRECOGNIZED_VERSION` and `401 recaptcha_token: INVALID` on `POST /auth/v2/login/password` in both `google_apis` and `google_apis_playstore` images. The working solution is **Browser Login** (`BrowserLogin` + `BrowserAuthParser` + `ScriptAuthInterceptor`) paired with the `external_auth_activity` and `login_request_v2` hooks: tapping `"Log in via browser"` on `AuthActivityKt` opens `https://www.reddit.com/login/` in a WebView overlay (with `"; wv"` stripped from User-Agent), captures the authenticated `reddit_session` + `token_v2` cookies (requiring JWT `sub` starting with `t2_` so anonymous `loid` cookies are ignored) or bearer token, resolves `/api/v1/me` on a background thread, and launches `com.reddit.session.ui.external.ExternalAuthActivity` (`external_auth_on_create` overrides the hardcoded `"release" == "benchmark"` gate via `RomadditRuntime.allowExternalAuth`). `ScriptAuthInterceptor` returns synthetic `LoginSuccess` and `AccessTokenSuccess` (`access_token`, `expires_in`, `expiry_ts`) so `RedditLoginUseCase` -> `ResolveUsernameAuthTokenUseCaseImpl` -> `RedditSessionManager` persists a real session, and `RomadditRuntime.onActivityDestroyed` relaunches `MainActivity` once `AccountManager` contains the authenticated account. Avoid Kotlin `String.contains`/`trim`/`indexOf`, `apply`/`let` returning `Unit`, and `okio.Buffer` in `:app` (host R8-remaps or strips them); use `java.lang.String` Java calls and reflection-free OkHttp APIs.
8. **Home feed uses `PagedData` (`l920`) / `HeroPagedData` (`uap`), not just `FeedData` (`xmj`)**: On Reddit `2026.49.0`, `HomePagingDataSourceV2` constructs `l920`/`uap` (implementing `Lutj;`) before mapping into UI elements. Both constructors are hooked via `paged_feed_data` and `hero_paged_feed_data` (`28/28` anchors, `32/32` hooks, `18` stamped `HostSymbols`).
9. **Spilled classes in `baseline.prof` / `baseline.profm` and standalone APK**: Exclude spilled classes (`typeIdToClassDefIdx[newTid] < 0`) when remapping `baseline.prof` so `prof` and `profm` stay 1:1. Always ship a single standalone v2+v3 signed APK (`no .dm`); `ProfileInstallerInitializer` installs the embedded P010 profile automatically on first launch.
10. **Native Settings row and leading icon**: `settings_test_crash_item` (`Lcom/reddit/settings/usersettings/employeeonly/a;`) + `settings_test_crash_click` repurpose a hidden Compose `UserSettingsItem` into the visible `Romaddit` row (`General`, order `-100`). Both `VISIBLE_VISIBILITY` (`Lpnp0;->a`) and `SETTINGS_ICON` (`Llrs0;->Z`, resolved via `IconEnum` -> `Function2` switch -> `ComposableLambda` singleton) are resolved dynamically by `HostSymbolResolver`.

## Local ignored directories

| Path | Purpose |
| --- | --- |
| `work/` | User-supplied Reddit APK/splits, merged host APK, emulator raw captures, and local release keystore |
| `out/` | Built, aligned, and signed APK outputs |
| `tools/` | Local toolchain (`APKEditor.jar`, `jadx`) |

## Rules

- Never commit APKs, `.apkm` bundles, `work/`, `out/`, `tools/`, `local.properties`, or signing keys.
- Use `uv run python` for all Python invocations (and `uv` instead of `pip`).
- No emojis in any tracked file.
- Keep repository documentation in English; keep `site/` bilingual EN/RU with informal Russian ("ты") and zero em dashes or dot separators.
- Wrap all hot-path runtime hooks in `try/catch` with safe fallbacks and avoid strong `View`/`Activity` references.
- Always keep the self-signed / non-affiliated / account-risk disclaimer visible in public-facing copy.

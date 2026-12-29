# AGENTS.md — agent context for `romaddit`

Romaddit is a native DEX bytecode mod for the official Reddit Android app (`com.reddit.frontpage`, `arm64-v8a`), following the architecture established in sibling repository `../romagram`.

## Architecture target

- `:app` — lightweight Kotlin runtime payload shrunk with R8 and embedded directly into the host APK (no Xposed/LSPatch dependency required at runtime).
- `:patcher` — `dexlib2` bytecode rewriter with structural anchor verification/resolution, 16 KiB zip alignment (`zipalign -f -P 16 4`), and signing with a dedicated release keystore stored locally in `work/keystore/`.
- Keep all hot-path runtime hooks wrapped in `try/catch` with safe fallbacks, avoid strong `View`/`Activity` references, and keep any `PackageManager` component disabling safe for `JobScheduler` (`BIND_JOB_SERVICE` services must never be disabled in `PackageManager`).

## Host APK baseline

- Merged host APK: `work/reddit-2026.49.0-merged.apk` (`80 MiB`, merged from the `arm64-v8a` APKMirror `.apkm` bundle via `tools/APKEditor.jar`).
- Package: `com.reddit.frontpage`, `versionName`: `2026.49.0`, `versionCode`: `2649050`.
- SDK: `minSdkVersion`: `29` (Android 10), `targetSdkVersion`: `36` (Android 16), `compileSdkVersion`: `36`.
- Application class: `com.reddit.frontpage.FrontpageApplication`, label resource: `@0x7f13044d` (`Reddit`).
- DEX layout: 11 standard multidex files (`classes.dex` .. `classes11.dex`, `91.49 MiB` uncompressed, all `DEFLATED`). No custom `secondary-program-dex-jars` metadata or canary manifest.
- Native libs (`lib/arm64-v8a/`, 4 total, `STORED`): `libcronet.155.0.8059.16.so` (`7170.9 KiB`), `libreddit-ndk.so` (`23.4 KiB`), `libdatastore_shared_counter.so` (`10.1 KiB`), `libandroidx.graphics.path.so` (`9.9 KiB`).
- ART profiles: `assets/dexopt/baseline.prof` (`100197` bytes) and `assets/dexopt/baseline.profm` (`6867` bytes).
- Key observed stack: OkHttp3, Retrofit2, Apollo GraphQL, Jetpack Compose, RecyclerView, Media3 ExoPlayer, Kotlin Coroutines, Firebase (Analytics, Crashlytics, Messaging), Play Integrity, GMS Ads, and Reddit's `com/reddit/ads`, `com/reddit/video`, and `com/reddit/analytics` packages.

## Local ignored directories

| Path | Purpose |
| --- | --- |
| `work/` | User-supplied Reddit APK/splits, merged host APK, decompiled scratch files, and local release keystore |
| `out/` | Built, aligned, and signed APK outputs |
| `tools/` | Local toolchain (`APKEditor.jar` and `jadx` symlinked from `../romagram/tools/`) |

## Rules

- Never commit APKs, `work/`, `out/`, `tools/`, or signing keys.
- Use `uv run python` for all Python invocations (and `uv` instead of `pip`).
- No emojis in any tracked file.
- Keep repository documentation in English.
- Never bypass CAPTCHAs, Cloudflare challenges, or anti-bot gates when fetching APKs or external assets; ask the user to provide the APK directly in `work/`.
- Always keep the self-signed / non-affiliated / account-risk disclaimer visible in public-facing copy.

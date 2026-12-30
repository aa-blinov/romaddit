# Changelog

All notable changes to Romaddit are documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/),
and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [0.2.3] - 2026-12-30

### Added
- **Smart Redgifs quality & download controls**: Added `Redgifs Quality` (`Auto` Wi-Fi HD / Mobile SD, `SD`, `HD`) and `Redgifs Downloads` (`HD` / `Match Playback`) selectors backed by dual HD+SD caching in `RedgifsResolver` and a cached `ConnectivityManager` check (`2 s` TTL).
- **Native `VideoElement.G` prefetch rewriting**: Added `Redgifs Prefetch` (`Smart`, `Meta only`, `Off`). `Smart` rewrites Reddit's native prefetch item (`ln60` / `VideoUrls`) to the real Redgifs MP4 stream instead of wasting bandwidth on silent `v.redd.it`, while `Meta only` and `Off` clear `VideoElement.G` to the empty list singleton (`afi0.b`).
- **3 new dynamically resolved `HostSymbols`** (`15 -> 18`): `VIDEO_PREFETCH_FIELD`, `EMPTY_PERSISTENT_LIST_CLASS`, and `EMPTY_PERSISTENT_LIST_FIELD` resolved dynamically from `VideoElement.<init>`.
- **Granular customization**: Split side-drawer filtering into 5 independent toggles (`Games on Reddit`, `Reddit Pro`, `Resources`, `Recently Visited`, `About`), decoupled `Bypass /s/ Shortlinks` from `Clean Share Links`, added `Refresh Rate` selector (`Max`, `90 Hz`, `System`) via `DisplayModeSelector.pickModeForTargetHz`, and decoupled `Block Video FPS Downclock`.
- **Revamped grouped bilingual `SettingsDialog` (EN/RU)**: Added 3 one-tap Quick Presets (`Default`, `Data Saver`, `Max Quality`), 6 grouped sections, orange value chips with native single-choice pickers, `Clear Redgifs Cache`, `Reset to Defaults`, and a live Diagnostics card showing network type, cache count, HD/SD resolution counts, and prefetch counts. Legacy `v0.1.x - v0.2.2` preference keys migrate automatically.

### Verified
- Android 15 emulator (`romagram_api35`, VPN active):
  - `Default (Smart)` on `1www`: 6 screens (`13` Redgifs posts), `errors=0`, `armed=28`, `prefetch=28/0` (all native `VideoElement.G` rewritten), `Redgifs=25 (HD=25, SD=0)`, `aac decoder=11`, `fpsThrottle=9`, `cache=12`, zero crashes/timeouts/linkage errors.
  - `Data Saver` on `1www`: `refresh policy=1 (90Hz)`, `armed prefetch=2 (28)`, `resolved [SD]=4`, `aac decoder=3`, `errors=0`.
  - Build integrity: `28/28 EXACT_UNIQUE` anchors, `32/32` hooks applied, `18` stamped `HostSymbols`, `classes12.dex` (`52` classes, `144 KiB`), `Cross-DEX collisions: 0`, `Missing host ABI refs: 0/0`.

## [0.2.2] - 2026-12-30

### Fixed
- **CacheDataSource disk cache poisoning**: Hooked `CacheDataSource` (`Lo57;.a`, `cache_data_source_open`) to rewrite Redgifs sentinel URIs and clear `DataSpec.key` before `SimpleCache` lookup/write, eliminating poisoned disk cache entries and bypassing stale `v0.2.0`/`v0.2.1` entries on upgrade.
- **Playable DASH-to-MP4 fallback**: Added `RedgifsParser.isDashManifestUrl` and `RedgifsParser.extractMp4FromDashManifest` so failed Redgifs API lookups never pass `DASHPlaylist.mpd` XML into ExoPlayer's `ProgressiveMediaSource` (`Mp4Extractor`). Unresolvable streams now throw a clean `IOException` so retry works reliably.
- **Interrupted load handling**: Propagated `InterruptedIOException` cleanly during scroll/cancel instead of swallowing `InterruptedException` and triggering fallback errors.
- **Redgifs transport reliability**: Switched `RedgifsResolver` to pooled OkHttp HTTP/2 (`6s/8s/10s` timeouts with `HttpURLConnection` fallback), added automatic retry on transient failures, isolated `prefetchInFlight`/`onDemandInFlight` pools so playback never waits on prefetch, stopped negative cache entries from blocking retries, added `\uXXXX` JSON escape decoding in `RedgifsParser`, and set a browser `User-Agent` while stripping `x-reddit-*` and `authorization` headers on `media.redgifs.com` playback and downloads.
- Anchor/hook totals updated to `28/28 EXACT_UNIQUE` anchors and `32/32` applied hooks across `classes12.dex` (`44` classes, `Missing host ABI refs: 0/0`, `Cross-DEX collisions: 0`).

### Verified
- Android 15 emulator (`romagram_api35`): `1www` custom feed scrolled across 6 screens (including `tenseanycougar` and `tremendouswrithingadamsstaghornedbeetle`) with `errors=0` in UI XML, `armed=27`, `resolved=14`, `aac decoder=12`, `fallback mp4=0`, `unavailable=0`, `interrupted=0`, `timeout=0`, `unrecognized=0`, and zero crashes or linkage errors.

## [0.2.1] - 2026-12-30

### Added
- **Hide Drawer Promos** (11th toggle, default enabled): Hooks `Lqgo0;.h` (`drawer_section_helper` / `drawer_section_add`) to hide `Games on Reddit`, `Reddit Pro` (`Try Reddit Pro`, `Content`/`Links`), and `Resources` (`Reddit Premium`, `Earn`, `Reddit Ads`) inside the left side drawer cleanly with no leftover dividers or gaps.
- **Numeric Redgifs ID support**: `RedgifsParser.normalizeSlug` now accepts 6 to 24 digit Redgifs IDs (such as `925790171699463062`, which return `HTTP 200` with `hasAudio: true` on Redgifs v2 API) and strips `.gif`, `.webm`, `.jpg`, `.jpeg`, `-sd`, and `-hd` suffixes.

### Fixed
- **Redgifs playback reliability**: Split `RedgifsResolver` into a capped background `prefetchExecutor` (`MAX_PREFETCH_PENDING = 3`, plus one-shot token pre-warming) and a dedicated 4-thread `onDemandExecutor` so active playback never stalls behind a 25-post feed prefetch burst. Raised HTTP timeouts to `2500/3500 ms`, blocking playback wait to `4000 ms`, lowered `NEGATIVE_TTL_MS` to `8 s`, and added diagnostic `Log.w` logging on HTTP/parse failures.
- Anchor/hook totals updated to `27/27 EXACT_UNIQUE` anchors and `31/31` applied hooks across `classes12.dex` (`43` classes, `116 KiB`, `Missing host ABI refs: 0/0`, `Cross-DEX collisions: 0`).

### Verified
- Android 15 emulator (`romagram_api35`): side drawer confirmed free of `Games on Reddit`, `Reddit Pro`, and `Resources` items; `1www` custom feed confirmed `armed=27`, `parse_failed=0`, `fallback=0`, numeric IDs armed cleanly, and `c2.android.aac.decoder` active on fullscreen playback.

## [0.2.0] - 2026-12-30

### Added
- **Native `Romaddit` row inside Reddit Settings**: Repurposed the hidden `employeeonly` Compose `UserSettingsItem` inside `UserSettingsScreen` (`General` section, order `-100`) with a dynamically resolved native `icon_tools` wrench leading icon (`IconEnum` -> `Function2` switch -> `ComposableLambda` singleton), replacing the floating orange overlay pill.
- **Side-by-side Clone APK (`romaddit-clone-0.2.0.apk`)**: Package `com.romaddit.clone`, label `Romaddit Clone`, custom Romaddit launcher icon, rewritten manifest authorities/permissions/`taskAffinity`, `provider_authority_file`, `account_type`, and 31 `"com.reddit.account"` string literals across host DEX files (`scripts/prepare-clone-host.py` + `:patcher --clone-account-type`). Installs and runs cleanly alongside `com.reddit.frontpage`.
- **Redgifs video downloads with audio**: Added `RedgifsDownloadInterceptor` and `DownloadFileParams` (`Lg3h;`) constructor hook (`download_file_params_init`) so saving a Redgifs video resolves the real HD/SD MP4 with stereo sound and CDN headers.
- Fresh `720x1600` Settings screenshot on `site/` showing `v0.2.0` and all 10 toggles.

### Improved
- Reduced Redgifs API resolution timeouts (`1800 ms` connect / `2500 ms` read, `1800 ms` blocking playback wait) so blocked networks fall back quickly instead of stalling video start.
- Anchor/hook totals updated to `26/26 EXACT_UNIQUE` anchors and `30/30` applied hooks across `classes12.dex` (`42` classes, `113 KiB`, `Missing host ABI refs: 0/0`, `Cross-DEX collisions: 0`).

### Verified
- Android 15 emulator (`romagram_api35`): `com.reddit.frontpage` and `com.romaddit.clone` installed side-by-side; native `Romaddit` row verified at top of `General` opening `SettingsDialog v0.2.0` with all 10 toggles; Clone cold-launched cleanly to `IntroductionActivity` with zero crashes while keeping Full login intact.

## [0.1.0] - 2026-12-30

### Added
- Standalone single-APK build (`romaddit-full-0.1.0.apk`, v2+v3 signed, 16 KiB aligned, no `.dm`, `adb`, or root required) based on Reddit `2026.49.0` (`versionCode 2649050`, `arm64-v8a`).
- `:app` R8-shrunk native runtime payload (`dev.romaddit.mod`, `40` classes / `113 KiB` in `classes12.dex`) with 10 default-true toggles:
  - **Remove Ads**: Filters promoted posts across Home/For You/Following/Popular, suppresses comment ad placeholders, and blocks in-thread comment ad loads.
  - **Disable Telemetry**: Drops EventKit, ad pixels, Firebase logging, Crashlytics, AppsFlyer, and Branch requests on OkHttp with synthetic `200 OK {}` responses and a strict core API/media allowlist.
  - **Hide Recommended**: Hides recommendation context cells and `MetadataHeaderElement.isRecommended` with a non-empty page guard so `For You` never stalls on a spinner.
  - **Hide Feed Clutter**: Removes feed surveys, contribution copilot cards, community guidance, and contributor inspiration prompts.
  - **Remove Watermarks**: Forces clean gallery downloads and skips watermarked attribution copies.
  - **Clean Share Links**: Strips `share_id`, `rdt`, `ref*`, `p`, `correlation_id`, `sh`, `st`, and `utm_*` tracking params and bypasses `/s/` shortlinks.
  - **Email-Only Login**: Hides broken Google, Phone, Apple, and Passkey sign-in buttons on self-signed builds.
  - **Browser Login**: Opens `https://www.reddit.com/login/` in a WebView overlay and hands the authenticated session off to `ExternalAuthActivity` without Play Integrity or OAuth setup.
  - **Redgifs Audio**: Resolves Redgifs HD/SD MP4 streams via Redgifs v2 API inside `Cronet`, `DefaultHttp`, and `RedditVideo` data sources for native stereo audio playback.
  - **120+ Hz Refresh Rate**: Selects the highest matching `Display.Mode`, enables `setFrameRateBoostOnTouchEnabled(true)` on API 34+, and blocks Media3 `Surface.setFrameRate` downclocking during video autoplay.
- `:patcher` standalone `dexlib2` bytecode rewriter with 23 structural anchors (`24` hook sites), 15 stamped `HostSymbols`, automatic 64K DEX overflow spilling into `classes12.dex`, and 1:1 P010/M002 ART baseline profile remapping.
- Hot-path optimizations: bounded class-mask cache (`FeedFilterRules`), host-decision cache (`TelemetryUrlFilter`), single-pass `KeptItemListener` (zero `kotlin.Unit.INSTANCE`), and `RedgifsResolver.hasArmedSlugs()` fast path.
- Pure Android framework `SettingsDialog` (dark/light aware) with live session counters (`ads`, `rec`, `clutter`, `telemetry`, `watermarks`, `links`, `attestation`, `browserLogin`, `redgifsAudio`, `fpsThrottle`), floating `"Romaddit"` button in User Settings, and `dev.romaddit.mod.OPEN_SETTINGS` broadcast trigger.
- Bilingual EN/RU static landing page in `site/` with direct single-APK download, self-hosted Onest font, and real Android 15 emulator screenshot.

### Fixed
- Eliminated `NoSuchMethodError`/`NoSuchFieldError` against Reddit's R8-shrunk `kotlin-stdlib` by keeping runtime hot paths on pure `java.*` APIs and `ReentrantLock` (`Missing host ABI refs: 0/0`).
- Excluded spilled classes when remapping `baseline.prof` so `prof` and `profm` stay 1:1 and `ProfileInstallerInitializer` installs cleanly for automatic `speed-profile` compilation from the standalone APK.

### Verified
- Android 15 emulator (`romagram_api35`): `23/23` anchors `EXACT_UNIQUE`, `24/24` hooks applied, `0` cross-DEX collisions, `Missing host ABI refs: 0/0`.
- Standalone single-APK install -> automatic `ProfileInstallerInitializer` -> `status=speed-profile`, cold start `TotalTime=339 ms`, scrolling UI thread `p50=1.18 ms` / `p90=2.00 ms` / `p95=2.30 ms` (`120/120` frames `<= 8.33 ms`).
- Live Browser Login, Home feed ad blocking (`ads=6`), `fpsThrottle=6`, and Redgifs stereo AAC audio (`redgifsAudio=8`) verified with zero crashes or linkage errors.

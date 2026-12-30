# Architecture

Romaddit is a two-module native DEX bytecode mod for `com.reddit.frontpage` (`arm64-v8a`) with no Xposed, LSPatch, or root runtime dependency.

## Module layout

| Module | Path | Role |
| --- | --- | --- |
| `:app` | `app/src/main/java/dev/romaddit/mod/` | R8-shrunk runtime payload injected into a new host `classesN.dex` file |
| `:patcher` | `patcher/src/main/kotlin/dev/romaddit/patcher/` | `dexlib2` bytecode rewriter, structural anchor resolver, `HostSymbols` stamper, DEX overflow spiller, and ART baseline profile remapper |

## `:app` runtime payload

- `RomadditRuntime.kt`: `@JvmStatic` entry points invoked by patched host hooks. Registers `ActivityLifecycleCallbacks` (using a `WeakReference<Activity>` updated only when the active activity changes), applies the max matching `Display.Mode` and `setFrameRateBoostOnTouchEnabled(true)` (API 34+), registers the exported `dev.romaddit.mod.OPEN_SETTINGS` broadcast receiver, serves native Settings row title/click hooks (`getNativeSettingsTitle()`, `openSettingsFromCurrentActivity()`), registers `RedgifsDownloadInterceptor` alongside `TelemetryInterceptor` and `ScriptAuthInterceptor`, detects `com.romaddit.clone.account` vs `com.reddit.account` for Clone isolation, keeps bounded reflection caches (`512` entries max) and `===` class-pointer fast paths for feed filtering/Redgifs arming, and tracks session counters.
- `RomadditPrefs.kt`: 16 boolean toggles (with legacy key migration for `hide_drawer_promos`, `clean_share_links`, and `high_refresh_rate`), 4 integer selectors (`redgifs_quality`, `redgifs_download_quality`, `redgifs_prefetch`, `refresh_rate_mode`), and 3 one-tap presets (`Default`, `Data Saver`, `Max Quality`) persisted in `romaddit_prefs` (`SharedPreferences`) with `@JvmField @Volatile` cached fields for lock-free hot paths. Uses `ReentrantLock` and `java.util.Arrays.asList` instead of Kotlin stdlib helpers.
- `DisplayModeSelector.kt`: Pure-JVM helper choosing either the highest refresh rate `Display.Mode` or the best mode matching a target cap (`90 Hz` with `1.5 Hz` tolerance) at the current physical resolution.
- `RedgifsParser.kt`, `RedgifsResolver.kt`, `RedgifsDownloadInterceptor.kt`: Pure-Java Redgifs v2 API resolver (supports alphanumeric slugs, 6-24 digit numeric IDs, `\uXXXX` JSON escapes, and `.gif`/`.webm`/`.jpg`/`.jpeg`/`-sd`/`-hd` suffixes) caching both HD and SD URLs per slug over pooled OkHttp HTTP/2 (`6s/8s/10s` timeouts with `HttpURLConnection` fallback), configurable prefetch pool (`Smart` / `Meta only` / `Off`), separate 6-thread `onDemandExecutor`, clean `InterruptedIOException` propagation, cache clear (`clearCaches()`), header scrubbing + browser `User-Agent`, and playable MP4 extraction from DASH `.mpd` manifests.
- `AuthButtonFilter.kt`: Pure-JVM classifier hiding non-email sign-in buttons (Google, Phone, Apple, Passkey) by drawable entry name with localized label fallback.
- `BrowserLogin.kt`, `BrowserAuthParser.kt`, `ScriptAuthInterceptor.kt`: Opens `https://www.reddit.com/login/` in a WebView overlay (stripping `"; wv"` from the User-Agent), captures authenticated `reddit_session` + `token_v2` cookies (requiring JWT `sub` starting with `t2_` to ignore anonymous `loid` cookies) or bearer token, resolves `/api/v1/me` on a background thread, launches `ExternalAuthActivity`, and returns synthetic `LoginSuccess` / `AccessTokenSuccess` responses so `RedditSessionManager` persists a normal session without Play Integrity or per-user OAuth setup.
- `HostSymbols.kt`: 18 `@JvmField var` strings stamped directly into `<clinit>` by `:patcher` at patch time (`AD_POST_CLASS`, `PROMOTED_CELL_CLASS`, `RECOMMENDATION_CELL_CLASS`, `SURVEY_CELL_CLASS`, `POST_CELLS_METHOD`, `METADATA_CELL_CLASS`, `METADATA_IS_RECOMMENDED_FIELD`, `METADATA_DOMAIN_FIELD`, `METADATA_PATH_FIELD`, `VIDEO_ELEMENT_CLASS`, `VIDEO_URL_FIELD`, `VIDEO_IS_GIF_FIELD`, `VIDEO_TYPE_FIELD`, `VIDEO_MP4_DETAILS_FIELD`, `VIDEO_MEDIA_SYNTHESIS_FIELD`, `VIDEO_PREFETCH_FIELD`, `EMPTY_PERSISTENT_LIST_CLASS`, `EMPTY_PERSISTENT_LIST_FIELD`).
- `FeedFilterRules.kt`: Pure-JVM classifier with a bounded `Class<*> -> Int` bitmask cache (`512` entries), single-pass `KeptItemListener` (returning `void` so no `kotlin.Unit` ref is emitted), `MetadataHeaderElement.isRecommended` checks, and a non-empty page guard so `For You` never stalls on `Loading...`.
- `TelemetryUrlFilter.kt`: Pure-JVM host/path matcher with a bounded host-decision cache (`256` entries) and an explicit core API/media allowlist (`gql.reddit.com`, `gql-fed.reddit.com`, `oauth.reddit.com`, `i.redd.it`, `v.redd.it`, `preview.redd.it`, `matrix.redditspace.com`, etc.) checked before any block rule.
- `TelemetryInterceptor.kt`: Stateless singleton OkHttp `Interceptor` (`INSTANCE`) that reads `request.url.host` and `request.url.encodedPath` directly (zero `toString()` or reparsing) and returns a synthetic `200 OK` `{}` JSON response so EventKit drains its queue without retrying.
- `ShareUrlSanitizer.kt`: Pure-JVM sanitizer stripping `share_id`, `rdt`, `ref`, `ref_source`, `ref_campaign`, `ref_share`, `p`, `correlation_id`, `sh`, `st`, and `utm_*` while keeping functional parameters (`context`, `t`, `sort`, `q`) and fragments.
- `SettingsDialog.kt`: Pure Android framework `AlertDialog` (dark/light aware, automatic EN/RU localization) with 3 one-tap Quick Presets (`Default`, `Data Saver`, `Max Quality`), 6 grouped sections, 16 toggles, 4 single-choice selector chips, `Clear Redgifs Cache`, `Reset to Defaults`, live diagnostics card (network, cache count, HD/SD counts, prefetch counts), disclaimer, and task restart.

## Why `:app` avoids Kotlin stdlib helpers

Reddit ships its own R8-shrunk `kotlin.*` classes inside `classes4.dex`, where methods like `CollectionsKt.listOf`, `StringsKt.trim`, and fields like `Unit.INSTANCE` are removed or renamed (`Unit.a`, `StringsKt.V`). Compiler flags `-Xno-param-assertions`, `-Xno-call-assertions`, and `-Xno-receiver-assertions` plus pure `java.*` implementations ensure `classes12.dex` ships zero `kotlin.*` class definitions (`20` classes total, `48 KiB`) and zero missing host field or method references.

## `:patcher` bytecode rewriter

### Structural anchors (28 anchors, 32 hook sites)

All anchors in `PatchAnchors.kt` match structurally with wildcard (`"*"`) slots for R8-renamed parameter types:

| Anchor ID | Host target (2026.49.0) | Hook site(s) | Effect |
| --- | --- | --- | --- |
| `frontpage_application` | `com.reddit.frontpage.FrontpageApplication` | `onCreate` | Calls `RomadditRuntime.onApplicationCreate(this)` |
| `base_screen` | `com.reddit.screen.BaseScreen` | `U3` (`onAttach`), `g4` (`onDetach`) | Tracks active screen lifecycle callbacks (kept as no-ops after replacing the floating pill with the native Settings row) |
| `feed_page_model` | `xmj` | `<init>` | Filters feed element list through `RomadditRuntime.filterFeedElements` |
| `comment_ad_placeholder` | `com.reddit.ads.impl.commentspage.placeholder.a` | `g` | Suppresses comment ad placeholder eligibility |
| `comment_ad_repository` | `com.reddit.ads.impl.postdetail.e` | `g` | Short-circuits comment ad fetches when ad removal is enabled |
| `okhttp_client` | `okhttp3.OkHttpClient` | `<init>(Builder)` | Registers `TelemetryInterceptor.INSTANCE` once per client |
| `media_watermark_gate` | `v7s0` | `B` | Returns `false` to disable watermark burning during download |
| `share_feature_flags` | `h1i0` | `c` | Returns `true` to select the clean gallery download branch (note inverted polarity) |
| `image_sharing_handler` | `com.reddit.sharing.actions.handler.action.b` | `k` | Skips watermarked attribution image copy |
| `share_url_params` | `a9l` | `a` | Sanitizes built share URLs via `ShareUrlSanitizer` |
| `share_link_factory` | `com.reddit.sharing.custom.url.a` | `c` | Bypasses `/s/` shortlink generation |
| `sso_button_group` | `gwg0` | `k` | Skips rendering Google/Phone SSO button group and divider on login screen |
| `auth_sso_button` | `tvg0` | `b` | Hides Google, Phone, Apple, and Passkey buttons while keeping Email/Username and Magic Link buttons |
| `device_token_repository` | `com.reddit.auth.core.accesstoken.attestation.repository.b` | `i` | Returns `null` from device-token lookup so auth requests reach Reddit without local attestation |
| `attestation_scheduler` | `com.reddit.auth.core.accesstoken.attestation.b` | `a` | Suppresses background Play Integrity scheduler launch on self-signed builds |
| `login_request_v2` | `com.reddit.auth.login.model.LoginRequestV2` | `<init>` | Consumes pending browser session and arms `ScriptAuthInterceptor` |
| `external_auth_activity` | `com.reddit.session.ui.external.ExternalAuthActivity` | `onCreate` | Overrides the hardcoded `"release" == "benchmark"` gate via `RomadditRuntime.allowExternalAuth` while a browser session is pending |
| `paged_feed_data` | `l920` (`PagedData`) | `<init>` | Filters Home/modern `FeedPagingDataSource` element lists through `RomadditRuntime.filterFeedElements` |
| `hero_paged_feed_data` | `uap` (`HeroPagedData`) | `<init>` | Filters hero-backed paged feed element lists through `RomadditRuntime.filterFeedElements` |
| `cronet_data_source` | `jje` (`CronetDataSource`) | `a` (`open`) | Rewrites Redgifs sentinel `DataSpec` to resolved MP4 with audio headers |
| `cache_data_source` | `o57` (`CacheDataSource`) | `a` (`open`) | Rewrites Redgifs sentinel `DataSpec` and clears its cache key before `SimpleCache` lookup/write |
| `default_http_data_source` | `unf` (`DefaultHttpDataSource`) | `a` (`open`) | Rewrites Redgifs sentinel `DataSpec` to resolved MP4 with audio headers |
| `reddit_video_data_source` | `wmb0` (`RedditVideoDataSource`) | `a` (`open`) | Rewrites Redgifs sentinel `DataSpec` to resolved MP4 with audio headers |
| `video_surface_frame_rate` | `xg0` (Media3 `VideoFrameReleaseHelper`) | `l` (`setSurfaceFrameRate`) | Blocks video autoplay from calling `Surface.setFrameRate` to downclock 120+ Hz displays |
| `settings_test_crash_item` | `com.reddit.settings.usersettings.employeeonly.a` | `b` (`section`), `getOrder`, `getVisibility`, `d` (`content`) | Repurposes the hidden employee Compose item into the visible `Romaddit` row at the top of `General` (`order = -100`) with a native `icon_tools` leading icon |
| `settings_test_crash_click` | `com.reddit.settings.usersettings.employeeonly.SendTestCrashUserSettingsItem$Content$1$1` | `invoke` | Opens `SettingsDialog` via `RomadditRuntime.openSettingsFromCurrentActivity()` |
| `download_file_params` | `g3h` (`DownloadFileParams`) | `<init>` | Rewrites Redgifs download URLs through `RomadditRuntime.resolveDownloadUrl()` |
| `drawer_section_helper` | `qgo0` | `h` | Skips adding `GAMES_ON_REDDIT`, `REDDIT_PRO`, and `RESOURCES` sections to the left side drawer when `Hide Drawer Promos` is enabled |

### Dynamic symbol stamping

`HostSymbolResolver.kt` inspects host coroutine/mapper classes and stamps all 18 `HostSymbols` fields into `HostSymbols.<clinit>` during payload generation (ad/promoted/recommendation/survey/metadata/video classes, fields, `postCellsMethod`, `videoPrefetchField`, and empty persistent list singleton). It also resolves:

- `COMMENT_AD_ERROR_TYPE` and `COMMENT_AD_WRAPPER_TYPE` for the comment ad stub.
- `VISIBLE_VISIBILITY` (`Lpnp0;->a:Lpnp0;`) from `Lymp0;.getVisibility()` so the repurposed Settings row stays visible.
- `SETTINGS_ICON` (`Llrs0;->Z:Landroidx/compose/runtime/internal/a;`) structurally from `IconEnum` (`Tools` > `Settings` > `Mod`) -> `Function2` switch lambda -> public static `ComposableLambda` singleton, injected as the leading icon parameter of the Compose settings row.

### Clone APK isolation (`--clone-account-type`)

When building `com.romaddit.clone`, `scripts/prepare-clone-host.py` rewrites the manifest package, authorities, permissions, `taskAffinity`, `strings.xml`, and launcher icon while keeping raw DEX bytes intact (`APKEditor.jar d -t xml -dex -f`). `ApkPatcher` accepts `--clone-account-type com.romaddit.clone.account` to rewrite all `"com.reddit.account"` literals in `CONST_STRING`/`CONST_STRING_JUMBO` instructions and static `StringEncodedValue` fields across host DEX files (`31` occurrences across 6 DEX files on `2026.49.0`) so Clone accounts do not collide with official Reddit.

### DEX 64K overflow spilling and ART profiles

Reddit `2026.49.0` packs `classes.dex` (`65535` methods) and `classes5.dex` (`65536` methods) right against the 16-bit DEX table limit. `ApkPatcher.buildFittingDexPool` automatically spills non-pinned classes into the appended payload DEX (`classes12.dex`) while keeping `FrontpageApplication` pinned in `classes.dex`. `BaselineProfileFilter` remaps P010 `assets/dexopt/baseline.prof` and M002 `assets/dexopt/baseline.profm` across all 11 DEX entries (excluding spilled classes so `prof` and `profm` stay 1:1) and appends a synthetic profile for `classes12.dex`. On-device `androidx.profileinstaller.ProfileInstallerInitializer` installs this profile automatically on first launch so the standalone APK compiles cleanly to `speed-profile` with no `.dm`, `adb`, or root required.

## OkHttp 5.x ABI note

Reddit `2026.49.0` ships OkHttp 5.x. `:app` compiles with `compileOnly("com.squareup.okhttp3:okhttp:4.12.0")` and uses Kotlin property `request.url` (`httpUrl.host`, `httpUrl.encodedPath`), `toMediaTypeOrNull()`, `toResponseBody()`, and `Response.Builder`, which are binary-compatible with host OkHttp 5.x.

# Architecture

Romaddit is a two-module native DEX bytecode mod for `com.reddit.frontpage` (`arm64-v8a`) with no Xposed, LSPatch, or root runtime dependency.

## Module layout

| Module | Path | Role |
| --- | --- | --- |
| `:app` | `app/src/main/java/dev/romaddit/mod/` | R8-shrunk runtime payload injected into a new host `classesN.dex` file |
| `:patcher` | `patcher/src/main/kotlin/dev/romaddit/patcher/` | `dexlib2` bytecode rewriter, structural anchor resolver, `HostSymbols` stamper, DEX overflow spiller, and ART baseline profile remapper |

## `:app` runtime payload

- `RomadditRuntime.kt`: `@JvmStatic` entry points invoked by patched host hooks. Registers `ActivityLifecycleCallbacks` (using a `WeakReference<Activity>` updated only when the active activity changes), registers the exported `dev.romaddit.mod.OPEN_SETTINGS` broadcast receiver, injects the floating `"Romaddit"` pill button on `UserSettingsScreen`, keeps bounded reflection caches (`512` entries max) for feed cell extraction, and tracks session counters.
- `RomadditPrefs.kt`: 8 default-true toggles persisted in `romaddit_prefs` (`SharedPreferences`) with `@JvmField @Volatile` cached booleans for lock-free hot-path reads. Uses `ReentrantLock` and `java.util.Arrays.asList` instead of Kotlin stdlib helpers.
- `AuthButtonFilter.kt`: Pure-JVM classifier hiding non-email sign-in buttons (Google, Phone, Apple, Passkey) by drawable entry name with localized label fallback.
- `BrowserLogin.kt`, `BrowserAuthParser.kt`, `ScriptAuthInterceptor.kt`: Opens `https://www.reddit.com/login/` in a WebView overlay (stripping `"; wv"` from the User-Agent), captures authenticated `reddit_session` + `token_v2` cookies (requiring JWT `sub` starting with `t2_` to ignore anonymous `loid` cookies) or bearer token, resolves `/api/v1/me` on a background thread, launches `ExternalAuthActivity`, and returns synthetic `LoginSuccess` / `AccessTokenSuccess` responses so `RedditSessionManager` persists a normal session without Play Integrity or per-user OAuth setup.
- `HostSymbols.kt`: 5 `@JvmField var` strings stamped directly into `<clinit>` by `:patcher` at patch time (`AD_POST_CLASS`, `PROMOTED_CELL_CLASS`, `RECOMMENDATION_CELL_CLASS`, `SURVEY_CELL_CLASS`, `POST_CELLS_METHOD`).
- `FeedFilterRules.kt`: Pure-JVM classifier removing promoted posts, recommendation context cells, surveys, contribution copilot cards, and community guidance prompts.
- `TelemetryUrlFilter.kt`: Pure-JVM host/path matcher with an explicit core API/media allowlist (`gql.reddit.com`, `gql-fed.reddit.com`, `oauth.reddit.com`, `i.redd.it`, `v.redd.it`, `preview.redd.it`, `matrix.redditspace.com`, etc.) checked before any block rule.
- `TelemetryInterceptor.kt`: Stateless singleton OkHttp `Interceptor` (`INSTANCE`) that reads `request.url.host` and `request.url.encodedPath` directly (zero `toString()` or reparsing) and returns a synthetic `200 OK` `{}` JSON response so EventKit drains its queue without retrying.
- `ShareUrlSanitizer.kt`: Pure-JVM sanitizer stripping `share_id`, `rdt`, `ref`, `ref_source`, `ref_campaign`, `ref_share`, `p`, `correlation_id`, `sh`, `st`, and `utm_*` while keeping functional parameters (`context`, `t`, `sort`, `q`) and fragments.
- `SettingsDialog.kt`: Pure Android framework `AlertDialog` (dark/light aware) displaying all 8 toggles, live session counters, disclaimer, and task restart via `FLAG_ACTIVITY_NEW_TASK | FLAG_ACTIVITY_CLEAR_TASK`.

## Why `:app` avoids Kotlin stdlib helpers

Reddit ships its own R8-shrunk `kotlin.*` classes inside `classes4.dex`, where methods like `CollectionsKt.listOf`, `StringsKt.trim`, and fields like `Unit.INSTANCE` are removed or renamed (`Unit.a`, `StringsKt.V`). Compiler flags `-Xno-param-assertions`, `-Xno-call-assertions`, and `-Xno-receiver-assertions` plus pure `java.*` implementations ensure `classes12.dex` ships zero `kotlin.*` class definitions (`20` classes total, `48 KiB`) and zero missing host field or method references.

## `:patcher` bytecode rewriter

### Structural anchors (19 anchors, 20 hook sites)

All anchors in `PatchAnchors.kt` match structurally with wildcard (`"*"`) slots for R8-renamed parameter types:

| Anchor ID | Host target (2026.49.0) | Hook site(s) | Effect |
| --- | --- | --- | --- |
| `frontpage_application` | `com.reddit.frontpage.FrontpageApplication` | `onCreate` | Calls `RomadditRuntime.onApplicationCreate(this)` |
| `base_screen` | `com.reddit.screen.BaseScreen` | `U3` (`onAttach`), `g4` (`onDetach`) | Attaches/removes floating `"Romaddit"` button on `UserSettingsScreen` |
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

### Dynamic symbol stamping

`HostSymbolResolver.kt` inspects host coroutine/mapper classes and stamps `AD_POST_CLASS`, `PROMOTED_CELL_CLASS`, `RECOMMENDATION_CELL_CLASS`, `SURVEY_CELL_CLASS`, and `POST_CELLS_METHOD` into `HostSymbols.<clinit>` during payload generation. It also resolves `COMMENT_AD_ERROR_TYPE` and `COMMENT_AD_WRAPPER_TYPE` for the comment ad stub.

### DEX 64K overflow spilling and ART profiles

Reddit `2026.49.0` packs `classes.dex` (`65535` methods) and `classes5.dex` (`65536` methods) right against the 16-bit DEX table limit. `ApkPatcher.buildFittingDexPool` automatically spills non-pinned classes into the appended payload DEX (`classes12.dex`) while keeping `FrontpageApplication` pinned in `classes.dex`. `BaselineProfileFilter` remaps P010 `assets/dexopt/baseline.prof` and M002 `assets/dexopt/baseline.profm` across all 11 DEX entries and appends a synthetic profile for `classes12.dex`.

## OkHttp 5.x ABI note

Reddit `2026.49.0` ships OkHttp 5.x. `:app` compiles with `compileOnly("com.squareup.okhttp3:okhttp:4.12.0")` and uses Kotlin property `request.url` (`httpUrl.host`, `httpUrl.encodedPath`), `toMediaTypeOrNull()`, `toResponseBody()`, and `Response.Builder`, which are binary-compatible with host OkHttp 5.x.

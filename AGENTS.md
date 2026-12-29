# AGENTS.md — agent context for `romaddit`

Romaddit is a native DEX bytecode mod for the official Reddit Android app (`com.reddit.frontpage`, `arm64-v8a`), following the architecture established in sibling repository `../romagram`.

## Architecture target

- `:app` — lightweight Kotlin runtime payload shrunk with R8 and embedded directly into the host APK (no Xposed/LSPatch dependency required at runtime).
- `:patcher` — `dexlib2` bytecode rewriter with structural anchor verification/resolution, 16 KiB zip alignment (`zipalign -f -P 16 4`), and signing with a dedicated release keystore stored locally in `work/keystore/`.
- Keep all hot-path runtime hooks wrapped in `try/catch` with safe fallbacks, avoid strong `View`/`Activity` references, and keep any `PackageManager` component disabling safe for `JobScheduler` (`BIND_JOB_SERVICE` services must never be disabled in `PackageManager`).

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

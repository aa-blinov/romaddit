# Screenshots

Captured images used in the bilingual landing page (`site/`) and documentation.

| File | Source |
| --- | --- |
| `site/assets/app-settings.png` / `.webp` | Real Android 15 (`romagram_api35`) emulator capture of `SettingsDialog` opened inside patched Reddit `2026.49.0` |
| `docs/screenshots/landing-en.png` | Headless Chromium capture of `site/?lang=en` at `1440x900` |
| `docs/screenshots/landing-ru.png` | Headless Chromium capture of `site/?lang=ru` at `1440x900` |

## Refreshing captures

1. Serve the site locally with `./scripts/serve-site.sh 8765`.
2. Open `http://127.0.0.1:8765/?lang=en` and `http://127.0.0.1:8765/?lang=ru` at `1440x900` and save screenshots to `docs/screenshots/`.
3. Keep `site/assets/app-settings.png` free of personal account details, tokens, or private messages.

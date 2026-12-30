---
name: romaddit
description: Flat editorial white-and-gray landing system with Reddit orange-red accents and a native Android settings dialog.
colors:
  primary: "#ff4500"
  primary-action: "#c93700"
  primary-action-hover: "#a82e00"
  primary-link: "#b83200"
  primary-soft: "#fff1eb"
  canvas: "#ffffff"
  surface: "#f6f7f9"
  surface-hover: "#eef1f5"
  border: "#e2e6ec"
  border-strong: "#c9d1dc"
  ink: "#0b0d10"
  ink-soft: "#4a5562"
  green-ink: "#0a6b4b"
  green-soft: "#e6f6ef"
  warn-bg: "#fff8eb"
  warn-border: "#e5c687"
  warn-ink: "#8a4b00"
  stage-start: "#fff1eb"
  stage-mid: "#fff4e8"
  stage-end: "#fdeee9"
typography:
  code:
    fontFamily: "ui-monospace, SFMono-Regular, Menlo, Consolas, monospace"
    fontSize: "0.82rem"
    fontWeight: 400
    lineHeight: 1.55
  display:
    fontFamily: "Onest, ui-sans-serif, system-ui, -apple-system, sans-serif"
    fontSize: "clamp(2.25rem, 1.45rem + 3.4vw, 4rem)"
    fontWeight: 700
    lineHeight: 1.06
    letterSpacing: "-0.035em"
  section-h2:
    fontFamily: "Onest, ui-sans-serif, system-ui, -apple-system, sans-serif"
    fontSize: "clamp(1.75rem, 1.35rem + 1.5vw, 2.45rem)"
    fontWeight: 700
    lineHeight: 1.12
    letterSpacing: "-0.028em"
  body:
    fontFamily: "Onest, ui-sans-serif, system-ui, -apple-system, sans-serif"
    fontSize: "16px"
    fontWeight: 400
    lineHeight: 1.55
rounded:
  sm: "8px"
  md: "16px"
  lg: "20px"
  stage: "28px"
  phone: "34px"
  pill: "999px"
spacing:
  header: "68px"
  container: "1120px"
  section-desktop: "72px"
  section-mobile: "48px"
---

# Design System: Romaddit

## Overview

A clean, flat editorial product site built on white (`#ffffff`) and soft cool-gray (`#f6f7f9`) surfaces, near-black ink (`#0b0d10`), accessible Reddit orange-red primary actions (`#c93700`, hover `#a82e00`), and a single warm backdrop stage (`#fff1eb` to `#fff4e8` to `#fdeee9`) framing the three-phone showcase. English and Russian are equal first-class copies synced through `site/site.js`.

## Colors

- **Brand orange** (`#ff4500`): App icon, mock brand wordmark, and OG top bar.
- **Action orange** (`#c93700`, hover `#a82e00`): Primary buttons with white text (AA contrast).
- **Link orange** (`#b83200`): Inline links, step numbers, and default-on chips on light surfaces.
- **Soft orange** (`#fff1eb`): Chip and badge tint fills.
- **Canvas & Surface** (`#ffffff`, `#f6f7f9`): Alternating sections with `#e2e6ec` hairline borders.
- **Ink & Soft Ink** (`#0b0d10`, `#4a5562`): High-contrast body and secondary copy.
- **Green status** (`#0a6b4b` on `#e6f6ef`): Active state pills inside phone mocks.
- **Warning amber** (`#8a4b00` on `#fff8eb`, border `#e5c687`): Disclaimer card.

## Typography

- **UI & Headings**: Self-hosted `Onest` variable font (`site/assets/fonts/Onest-Variable.woff2` and `.ttf`, SIL OFL 1.1). Zero external font requests.
- **Monospace**: System monospace stack for filenames, release commands, and URL diffs.

## Layout

- Maximum wrapper width `1120px` with `48px` total horizontal gutter (`32px` on phones).
- Header with brand mark + version pill, section links, segmented `EN / RU` switcher, primary action button, and accessible mobile menu drawer.
- Centered hero with 3-phone warm stage (collapsing to accessible `role="tablist"` tabs below `960px`).
- Alternating bands: 2x2 highlights, editorial spec grid, release assets/local patching cards, 3-step install/upgrade guide, single-open FAQ accordion, amber disclaimer card, and compact footer bar.

## Components

- **Buttons**: `999px` pill radius, `44px` minimum height (`50px` for hero `.btn-large`).
- **Phone frames**: Dark bezel (`#14181f`), `34px` outer radius, `25px` inner screen radius, single subtle shadow.
- **Disclaimer card**: Two-column amber bordered box on desktop, stacked below `960px`.
- **Motion**: Minimal `150ms` hover/focus/tab transitions only; full `prefers-reduced-motion` support.

## Do's and Don'ts

### Do:

- **Do** keep the flat white/cool-gray canvas, `#0b0d10` ink, `#c93700` primary CTAs, and single warm showcase stage.
- **Do** keep the feature catalog honest and matched to `RomadditPrefs.kt`.
- **Do** keep EN and RU dictionaries in complete parity in `site/site.js`, using informal Russian ("ты").
- **Do** keep the self-signed, non-affiliation, and account-risk disclaimer visible in both hero and disclaimer card.
- **Do** preserve focus rings, skip link, reduced-motion behavior, single-h1 structure, and semantic landmarks.

### Don't:

- **Don't** use emojis, em dashes (`—`), or dot separators (`•`, `·`) in tracked copy or site files.
- **Don't** add external CDN links, remote fonts, or tracking scripts to `site/`.
- **Don't** use `backdrop-filter`, gradient text, or cursor-tracking parallax gimmicks.
- **Don't** imply Romaddit is affiliated with Reddit, Inc. or Google.
- **Don't** commit proprietary Reddit APKs or signing keys.

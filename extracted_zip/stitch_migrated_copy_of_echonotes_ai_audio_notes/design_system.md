---
name: "EchoNotes — Tactile Voice Intelligence"
description: "Dual-theme (Crisp Alabaster Light & Obsidian-Indigo Dark) Material 3 design system for EchoNotes with coral-orange gradient CTAs, ambient glow depth, and Plus Jakarta Sans / Inter typography."
---

## Overview

EchoNotes is an AI-powered voice capture, transcription, live translation, and study intelligence workspace designed for students, researchers, and product teams. Its visual language pairs **Tactile Modern Minimalism** with **Warm Coral-Orange** (`#ff5a26` → `#ff7a4d`) energy accents.

- **Light Mode (Crisp Alabaster):** Airy `#f9f9fa` ground with pure `#ffffff` elevated cards, subtle `#e8e8e9` hairline borders, and soft multi-layered ambient shadows for distraction-free reading.
- **Dark Mode (Obsidian-Indigo):** Deep `#0b0d13` ground with a subtle top radial coral-and-indigo atmospheric glow, `#131722`–`#252d40` stepped slate-indigo surfaces, and luminous coral-orange gradient shadows.
- **Iconography:** `Material Symbols Outlined` (`wght 400–500`; `FILL 0` by default, `FILL 1` for active navigation states, favorited hearts, and primary recording controls).

---

## Colors

EchoNotes uses a coral-orange brand accent paired with neutral alabaster surfaces in Light Mode and Obsidian-Indigo surfaces in Dark Mode. Semantic status colors (`error`, `tertiary` info) adapt per theme for WCAG AA contrast.

- **Brand Coral-Orange (`primary-container`):** `#ff5a26` (gradient pair `#ff7a4d` → `#ff5a26`) for primary CTAs, active recording states, favorite hearts, and brand waveforms.
- **Light Mode Primary Text / Action (`on-surface`):** `#1a1c1d` on `#f9f9fa` ground and `#ffffff` cards.
- **Dark Mode Primary Text (`on-surface`):** `#f3f5f9` on `#0b0d13` ground and `#131722`–`#1d2333` cards, with `#94a0b8` secondary labels.

```yaml
colors:
  primary-container: "#ff5a26"
  primary-glow-start: "#ff7a4d"
  primary-glow-end: "#ff5a26"
  tertiary-container: "#009cd8"
  success: "#10b981"
  warning: "#f59e0b"
  light:
    primary: "#b02f00"
    on-primary: "#ffffff"
    primary-fixed: "#ffdbd1"
    primary-fixed-dim: "#ffb5a0"
    on-primary-fixed: "#3b0a00"
    on-primary-fixed-variant: "#862200"
    on-primary-container: "#561200"
    secondary: "#5f5e61"
    on-secondary: "#ffffff"
    secondary-container: "#e4e1e6"
    on-secondary-container: "#656467"
    secondary-fixed: "#e4e1e6"
    secondary-fixed-dim: "#c8c5ca"
    on-secondary-fixed: "#1b1b1e"
    on-secondary-fixed-variant: "#47464a"
    tertiary: "#00658e"
    on-tertiary: "#ffffff"
    tertiary-fixed: "#c6e7ff"
    tertiary-fixed-dim: "#83cfff"
    on-tertiary-fixed: "#001e2e"
    on-tertiary-fixed-variant: "#004c6c"
    on-tertiary-container: "#002f44"
    surface: "#f9f9fa"
    surface-bright: "#f9f9fa"
    surface-dim: "#dadadb"
    surface-container-lowest: "#ffffff"
    surface-container-low: "#f3f3f4"
    surface-container: "#eeeeef"
    surface-container-high: "#e8e8e9"
    surface-container-highest: "#e2e2e3"
    surface-variant: "#e2e2e3"
    surface-tint: "#b02f00"
    background: "#f9f9fa"
    on-surface: "#1a1c1d"
    on-background: "#1a1c1d"
    on-surface-variant: "#5b4039"
    outline: "#8f7067"
    outline-variant: "#e4beb4"
    inverse-surface: "#2f3132"
    inverse-on-surface: "#f0f1f2"
    inverse-primary: "#ffb5a0"
    error: "#ba1a1a"
    on-error: "#ffffff"
    error-container: "#ffdad6"
    on-error-container: "#93000a"
  dark:
    primary: "#ff7a4d"
    on-primary: "#383838"
    primary-fixed: "#381810"
    primary-fixed-dim: "#ffb5a0"
    on-primary-fixed: "#ffb5a0"
    on-primary-fixed-variant: "#ff9875"
    on-primary-container: "#2B2B2B"
    secondary: "#94a0b8"
    on-secondary: "#0b0d13"
    secondary-container: "#1e2536"
    on-secondary-container: "#b8c2d6"
    secondary-fixed: "#1e2536"
    secondary-fixed-dim: "#334155"
    on-secondary-fixed: "#f3f5f9"
    on-secondary-fixed-variant: "#cbd5e1"
    tertiary: "#38bdf8"
    on-tertiary: "#0b0d13"
    tertiary-fixed: "#0e293d"
    tertiary-fixed-dim: "#38bdf8"
    on-tertiary-fixed: "#bae6fd"
    on-tertiary-fixed-variant: "#7dd3fc"
    on-tertiary-container: "#292C2F"
    surface: "#0b0d13"
    surface-bright: "#111520"
    surface-dim: "#07080c"
    surface-container-lowest: "#131722"
    surface-container-low: "#181d2b"
    surface-container: "#1d2333"
    surface-container-high: "#252d40"
    surface-container-highest: "#2d364d"
    surface-variant: "#252d40"
    surface-tint: "#ff7a4d"
    background: "#0b0d13"
    on-surface: "#f3f5f9"
    on-background: "#f3f5f9"
    on-surface-variant: "#a3adc2"
    outline: "#64748b"
    outline-variant: "#2a3347"
    inverse-surface: "#f3f5f9"
    inverse-on-surface: "#1a1c1d"
    inverse-primary: "#b02f00"
    error: "#f87171"
    on-error: "#343434"
    error-container: "#4c1419"
    on-error-container: "#ffb4ab"
```

---

## Typography

EchoNotes pairs **Plus Jakarta Sans** (600–700) for display titles and screen headers with **Inter** (400–600) for UI controls, body transcripts, and metadata labels. Use `-mobile` display levels on `390px` viewports.

```yaml
typography:
  display-lg:
    fontFamily: "Plus Jakarta Sans"
    fontSize: 36px
    fontWeight: 600
    lineHeight: 44px
    letterSpacing: -0.02em
  display-lg-mobile:
    fontFamily: "Plus Jakarta Sans"
    fontSize: 32px
    fontWeight: 600
    lineHeight: 40px
    letterSpacing: -0.02em
  headline-lg:
    fontFamily: "Plus Jakarta Sans"
    fontSize: 28px
    fontWeight: 700
    lineHeight: 34px
    letterSpacing: -0.015em
  headline-md:
    fontFamily: "Plus Jakarta Sans"
    fontSize: 22px
    fontWeight: 600
    lineHeight: 28px
    letterSpacing: -0.01em
  headline-sm:
    fontFamily: "Plus Jakarta Sans"
    fontSize: 18px
    fontWeight: 600
    lineHeight: 24px
    letterSpacing: -0.005em
  title-md:
    fontFamily: "Inter"
    fontSize: 16px
    fontWeight: 600
    lineHeight: 22px
  body-lg:
    fontFamily: "Inter"
    fontSize: 16px
    fontWeight: 400
    lineHeight: 24px
  body-md:
    fontFamily: "Inter"
    fontSize: 14px
    fontWeight: 400
    lineHeight: 20px
  label-lg:
    fontFamily: "Inter"
    fontSize: 14px
    fontWeight: 500
    lineHeight: 20px
  label-md:
    fontFamily: "Inter"
    fontSize: 12px
    fontWeight: 500
    lineHeight: 16px
  label-sm:
    fontFamily: "Inter"
    fontSize: 12px
    fontWeight: 600
    lineHeight: 14px
    letterSpacing: 0.04em
```

---

## Layout & Spacing

Mobile screens target a `390px` viewport (`min-height: max(884px, 100dvh)`) with `20px` (`margin`) horizontal padding, `12px` (`gutter`) card list spacing, and `pb-28` bottom clearance on `<main>` to clear the floating 5-tab `BottomNavBar`.

```yaml
spacing:
  space-xs: 4px
  space-sm: 8px
  gutter: 12px
  space-md: 16px
  margin: 20px
  space-lg: 24px
  space-xl: 32px
```

---

## Shapes & Elevation

- **Light Mode Cards:** `bg-surface-container-lowest border border-surface-container-high rounded-xl shadow-[0_1px_2px_rgba(26,28,29,0.06),0_4px_12px_rgba(26,28,29,0.04)]`.
- **Dark Mode Ambient Backdrop:** `background-color: #0B0D13` with `background-image: radial-gradient(ellipse 95% 42% at 50% 0%, rgba(255, 90, 38, 0.14), rgba(56, 102, 204, 0.09) 55%, transparent 100%)`.
- **Dark Mode Surfaces (`.dark-grad-surface` & `.dark-grad-pill`):** Subtle vertical slate-indigo gradients (`#161b29` → `#111520`) with `1px` `#252d40` borders and deep drop shadows.
- **Primary Coral-Orange Gradient CTAs:** `bg-gradient-to-br from-[#ff7a4d] to-[#ff5a26] text-white rounded-full shadow-[0_4px_14px_rgba(255,90,38,0.35),0_10px_24px_rgba(255,90,38,0.22)]` (used for **Record New Note**, **Chat with Note**, and primary auth submit buttons).
- **Jarvis Mic Recording Glow:** Concentric pulsing coral-orange aura rings around the primary `mic` / pause-stop button on the Live Recording screen.

```yaml
rounded:
  DEFAULT: 4px
  lg: 8px
  xl: 12px
  full: 9999px
```

---

## Motion

Interactive controls use crisp scale feedback (`active:scale-95`), pulsing coral-orange loading dots (`1400ms`), and smooth ambient breathing for live voice capture.

```yaml
motion:
  fast:
    duration: 150ms
    timingFunction: ease-out
  standard:
    duration: 200ms
    timingFunction: ease-in-out
  pulse:
    duration: 1400ms
    timingFunction: ease-in-out
```

---

## App Shell & Screen Flow

All primary app destinations share a floating 5-tab pill `BottomNavBar` (`Home`, `Study AI`, `Record`, `Favorites`, `Settings`) with a subtle bottom gradient fade:
- **Record Icon:** Always uses the **outline** `mic` icon (`material-symbols-outlined` without `'FILL' 1`) across all screens in both Light and Dark modes.
- **Active Pill Polarity:** Light Mode uses ink-black (`bg-on-surface text-surface-container-lowest`) for highlighted pills; Dark Mode uses crisp white (`bg-white text-[#0B0D13]` / `text-on-surface`) rather than orange.
- **Single Active Destination:** Only one tab is highlighted at a time (for example, on **Settings**, only `Settings` carries the active pill while `Record` uses inactive tab styling).

1. **Splash Screen** (`Light` & `Dark`) — Centered tactile `graphic_eq` app icon, ambient coral-orange glow, wordmark, and pulsing 3-dot loader.
2. **Login** (`Light` & `Dark`) — Email/password authentication, social sign-in, and coral-orange gradient primary CTA.
3. **Registration** (`Light` & `Dark`) — Account creation with full name, email, password, and terms agreement.
4. **Home Notes Feed** (`Light` & `Dark`) — Recent voice notes list, quick search/filter chips, and recording entry point.
5. **Live Recording** (`Light` & `Dark`) — Real-time waveform, elapsed timer, and Jarvis-style coral-orange glowing `mic` pause/stop button.
6. **Chat with Note** (`Light` & `Dark`) — Conversational AI Q&A grounded in a selected voice transcript.
7. **Note Detail & Summary** (`Light` & `Dark`) — Audio playback bar, `Summary` / `Transcript` / `Action Items` tabs, and floating coral-orange **Chat with Note** pill CTA.
8. **Favorites** (`Light` & `Dark`) — Clean pinned voice note cards (without vertical side strips), interactive heart toggles, and coral-orange **Record New Note** CTA.
9. **AI Study Assistant** (`Light` & `Dark`) — Flashcards, quiz generation, and concept mastery from recorded lectures.
10. **Live Translation** (`Light` & `Dark`) — Real-time bilingual speech translation (e.g., English ↔ Amharic).
11. **Offline Voice Models** (`Light` & `Dark`) — Hugging Face on-device model manager (e.g., `OpenWhisper`, `Addis Scribe Streaming`) with download progress and active model selection.
12. **Settings** (`Light` & `Dark`) — Theme toggle, offline voice model routing, audio quality, and account preferences.

---

## Do's and Don'ts

- **Do:** Use the coral-orange gradient (`from-[#ff7a4d] to-[#ff5a26]`) with warm glow shadow for primary floating/card CTAs (`Record New Note`, `Chat with Note`, primary auth actions) in both Light and Dark modes.
- **Do:** Keep `pb-28` on `<main>` across all tabbed screens so the floating `BottomNavBar` never overlaps content.
- **Do:** Use the **outline** `mic` icon in `BottomNavBar` everywhere, keep Dark Mode bottom-nav active pills white (never orange), and highlight only one active tab per screen.
- **Do:** Maintain matching screen structure, copy, and flow order across Light and Dark variants.
- **Don't:** Add vertical orange accent strips (`w-1.5 bg-primary-container`) to note cards; rely on clean card borders, subtle shadows, and category pills instead.
- **Don't:** Mix legacy indigo (`#4f46e5`) or `Roboto Flex` tokens into EchoNotes screens; always use `Plus Jakarta Sans` + `Inter` and the Coral-Orange + Alabaster / Obsidian-Indigo palettes.

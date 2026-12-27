# TV Home

**A tiny, ad-free launcher for Android TV and Google TV.**

[![License: MIT](https://img.shields.io/badge/license-MIT-blue.svg)](LICENSE)
[![Platform](https://img.shields.io/badge/platform-Android%20TV%2011%2B-3DDC84.svg)](#requirements)
[![APK size](https://img.shields.io/badge/APK-50%20KB-brightgreen.svg)](#why-another-launcher)
[![Dependencies](https://img.shields.io/badge/dependencies-0-orange.svg)](#why-another-launcher)

<p align="center">
  <img src="docs/screenshots/dark.png" width="100%" alt="TV Home 2.0, dark theme with the default Sunset palette">
</p>

TV Home replaces the stock Android TV launcher with a single screen: your apps on
top, Settings and TV inputs below, and nothing else. No recommendations, no
"sponsored" rows, no banners, no telemetry. Version 2.0 ("Aurora Glass") wraps it
in frosted-glass cards and four Material You palettes over a generated aurora
background.

It is a single Activity written in plain Java, built only with framework views.

---

## Why another launcher?

| | TV Home | Stock Google TV launcher |
|---|---|---|
| APK size | **~50 KB** | ~15 MB |
| Idle RAM | **~34 MB** | ~66 MB (measured on an onn. 4K) |
| Dependencies | **none** | AndroidX, Compose, Play Services… |
| INTERNET permission | **no** | yes |
| Ads / sponsored rows | **impossible** | yes |
| Accounts required | **no** | yes |

Because the app does not request `android.permission.INTERNET`, it cannot show
ads or send telemetry even if it wanted to. The only permission it asks for is
`QUERY_ALL_PACKAGES`, which Android 11+ requires to list the installed apps.

## Features

- **Aurora Glass look** — frosted-glass cards, pills and floating menu over a
  palette-driven aurora background; no live blur, no wallpapers, no extra
  libraries.
- **Material You palettes** — 4 color schemes (Sunset, Mauve, Ocean, Forest) ×
  dark/light, **dark Sunset by default**. With the top-right switch focused, press
  **OK** to toggle light/dark and **◀ ▶** to change palette; both are remembered.
- **Row 1** — every app with a TV (`LEANBACK_LAUNCHER`) entry, plus sideloaded
  apps that only expose a regular launcher icon. Cards focus into an accent label
  pill and the row scrolls only as far as needed (the next card peeks at the edge).
- **Row 2** — Settings (shown right away) and the TV inputs reported by
  `TvInputManager` (Composite, HDMI 1, HDMI 2…) as compact glass pills, always
  with a generic input icon because some firmwares report blank or missing icons.
  Inputs are queried 5 s after start, with retries, so slow TVs have time to load
  the input module. HDMI sticks without a tuner (onn. 4K) report no inputs, so
  there only Settings is shown.
- **Reorder apps** from the TV: hold **OK** on a card, choose **Move**, use ◀ ▶,
  and press OK to drop. The order is saved.
- **Long-press menu** with *Move* and *Info* (opens the system app page).
- **Live refresh** when an app is installed or uninstalled, without losing focus.
- **Focus memory**: coming back from an app returns you to the same card.
- **Clock block** — time-of-day greeting, large clock with a small AM/PM suffix and
  the date, using the system's own format and locale.
- **Contextual hint dock** with keycaps and labels for normal use, the theme
  switch, the card menu and move mode.

## Screenshots

<p align="center">
  <img src="docs/screenshots/dark.png" width="49%" alt="Dark theme, Sunset palette (default)">
  <img src="docs/screenshots/light.png" width="49%" alt="Light theme, Sunset palette">
</p>

## Requirements

- Android TV or Google TV, **Android 11 (API 30) or newer**.
- A remote with a D-pad. Touch is not required.
- Tested on:
  - onn. 4K Streaming Box — Android 14
  - Google TV 2K (Motorola) — Android 14
  - Hisense HiSmart 2K ATV4 — Android 11

## Download

Grab the latest signed APK from the
[**Releases page**](../../releases/latest) (`tv-home-2.0.apk`, ~50 KB).

No Play Store account, no login, no extra downloads.

## Install

### Option A — ADB (recommended)

```bash
adb connect <TV_IP>:5555        # or the wireless-debugging TLS port
adb install -r tv-home-2.0.apk
```

Then make it the Home app:

```bash
adb shell cmd package set-home-activity --user 0 com.bumbu.tvhome/.MainActivity
```

### Option B — From the TV

1. Copy the APK to a USB drive, or download it on the TV with a file manager
   such as *Downloader*.
2. Open the APK and allow installs from unknown sources when prompted.
3. Press **Home**. Android will ask which launcher to use; pick **TV Home** and
   choose **Always**.

You can also set it later in **Settings → Apps → Default apps → Home**.

Your stock launcher stays installed: TV Home never disables or uninstalls
anything. To go back, pick the stock launcher again (or
`adb uninstall com.bumbu.tvhome`).

## Controls

| Key | Action |
|---|---|
| ◀ ▶ | Move through the focused row (scrolls automatically); with the theme switch focused, change palette |
| ▲ ▼ | Switch between the app row, the system row and the theme switch |
| OK | Open the focused app; with the theme switch focused, toggle light/dark |
| Hold OK | Card menu: **Move** / **Info** |
| Home | Jump back to the first card |
| Back | Does not leave the launcher; returns to the first card |

## Build from source

Requirements: **JDK 17** and **Android SDK 34** (build-tools + platform). The
Gradle wrapper is included, so you do not need Gradle installed.

```bash
cd tvhome
./gradlew assembleRelease        # gradlew.bat on Windows
```

Or open the `tvhome/` folder in Android Studio and build the `release` variant.

The output APK is `tvhome/app/build/outputs/apk/release/app-release.apk`.

### Signing

The release signing material is **not** in this repository (see `.gitignore`).
To build a signed release, create `tvhome/keystore.properties`:

```properties
storeFile=tvhome.jks
storePassword=YOUR_STORE_PASSWORD
keyAlias=YOUR_KEY_ALIAS
keyPassword=YOUR_KEY_PASSWORD
```

and put your own `tvhome.jks` next to it. Without that file the project still
builds, but the release APK will be unsigned.

## Project layout

```
.
├── tvhome/                     # Android app (Gradle project)
│   ├── app/src/main/
│   │   ├── AndroidManifest.xml
│   │   ├── java/com/bumbu/tvhome/MainActivity.java
│   │   └── res/                # vector icons, strings, theme
│   └── README.md               # detailed design/tech notes
├── docs/screenshots/           # images used in this README
├── mockups/                    # HTML/CSS design mocks
└── LICENSE
```

Everything UI-related lives in one file, `MainActivity.java`, including the
aurora background, palettes, geometry and navigation. Sizes are design pixels of
a 1280×720 canvas, scaled to the real screen width.

## Notes

- **No network code at all.** The app cannot phone home: there is no INTERNET
  permission, no analytics SDK and no third-party library.
- **Casting and the phone remote keep working.** TV Home is only a Home
  activity; it does not touch `mediashell`, the remote service, or Google
  accounts.
- **The system launcher is never modified.** Debloating scripts are intentionally
  not part of this repository: they are device-specific, they use hardware
  serial numbers, and one wrong package can break TV settings. Use them at your
  own risk if you write your own.
- **App names, icons and logos** belong to their respective owners. TV Home only
  displays the icons that are already installed on the device.

## License

[MIT](LICENSE) © 2026 Bumbu

Not affiliated with Google, Android TV, or any app shown in the screenshots.

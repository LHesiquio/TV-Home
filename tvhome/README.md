# TV Home — technical notes

Design and implementation details for the launcher. For the project overview,
screenshots and download links, see the [root README](../README.md).

## What it is

A single Activity written in plain Java, with **zero dependencies** (no
AndroidX, Compose, Kotlin or RecyclerView). It only uses framework views.

- **~50 KB APK** (the launcher it replaces is around 15 MB).
- **~34 MB idle RAM** (measured on an onn. 4K, Android 14).
- **No INTERNET permission**: by construction it cannot show ads or send
  telemetry.
- No services, no alarms, no database. A single package receiver, registered
  only while the launcher is visible.

## What it shows (Aurora Glass, 2.0)

- **Aurora background**: generated once per theme/palette into a 480×270
  bitmap (base color, soft blobs and a top veil) and scaled to the screen. No
  live blur, no `RenderEffect`, no wallpaper access.
- **Frosted glass surfaces**: cards, system pills, switch, hint dock and menu
  are translucent gradients with a thin light stroke and elevation. The
  background behind them is already soft, so the frosted look needs no
  runtime blur.
- **Row 1**: apps with a `LEANBACK_LAUNCHER` entry, plus user apps that only
  expose a regular `LAUNCHER` icon. Order: whatever the user set with *Move*;
  otherwise `PINNED`, then alphabetical. Each card is 196×124 design px with a
  76 px squircle icon and a label that becomes an accent pill when focused.
- **Row 2**: Settings + passthrough inputs detected through `TvInputManager`
  (sorted by name: Composite, HDMI 1, HDMI 2…). They are compact glass pills
  with a tonal icon box. Inputs always use the generic screen icon, because
  the one reported by the firmware is null, empty or blank depending on the
  device. Settings is added immediately; passthrough inputs are queried 5 s
  after start (up to 3 attempts, 5 s apart, and one more on returning home)
  because on slow TVs the input module is not ready at boot. Note: HDMI
  streaming boxes without a tuner (onn. 4K) usually report no passthrough
  inputs, so only Settings is shown there.
- **Material You palettes**: 4 palettes (Sunset/Atardecer, Mauve/Malva,
  Ocean/Océano, Forest/Bosque) × dark/light. **Dark + Sunset by default.** The
  switch at the top right toggles light/dark with OK and cycles the palette
  with ◀ ▶; both choices are stored in `SharedPreferences` (`dark`, `palette`).
- **Clock block** (top-left): time-of-day greeting, large clock with a
  smaller AM/PM suffix, and the date, using the system format and locale.
- **Hint dock** (bottom): keycaps plus contextual labels. It switches between
  default, theme-switch, context-menu and move-mode hints.
- **Horizontal carousel**: with more than 5–6 apps the last card peeks at the
  screen edge and the row scrolls **only as far as needed** while navigating.
- The list refreshes itself when an app is installed or uninstalled, without
  restarting the launcher and without losing focus.
- Every dimension is written in design pixels of a 1280×720 canvas and scaled
  by the real screen width, so 720p, 1080p and 4K TVs get the same layout.

## App menu (hold OK)

With a card focused, holding OK dims the rest of the screen and opens a glass
menu (to the right of the card, or to the left near the right edge):

| Option | What it does |
|---|---|
| **Move** | ◀ ▶ move the card (peach arrows mark the moving card); OK drops it and saves; Back cancels |
| **Info** | Opens the system app page (version, force stop, uninstall…) |

## Navigation

| Key | Action |
|---|---|
| ◀ ▶ | Move through the focused row; with the theme switch focused, change palette |
| ▲ ▼ | Switch between the app row, the system row and the theme switch |
| OK | Open the focused app; with the theme switch focused, toggle light/dark |
| Hold OK | Card menu: Move / Info |
| Home | Back to the first icon |
| Back | Closes the menu / cancels move; otherwise returns to the first icon |

Focus is remembered when coming back from an app.

## Structure

```
tvhome/
├── gradlew / gradlew.bat          # Gradle wrapper (8.9)
├── settings.gradle
├── build.gradle
├── app/build.gradle
└── app/src/main/
    ├── AndroidManifest.xml
    ├── java/com/bumbu/tvhome/MainActivity.java   # everything: UI, palettes, aurora, logic
    └── res/
        ├── drawable/ic_gear.xml      # Settings pill icon
        ├── drawable/ic_input.xml     # generic TV input icon
        ├── drawable/ic_sparkle.xml   # greeting orb icon
        ├── drawable/ic_sun.xml
        ├── drawable/ic_moon.xml
        ├── drawable/ic_chevron_left.xml
        ├── drawable/ic_chevron_right.xml
        ├── drawable/ic_move.xml      # "Move" icon
        ├── drawable/ic_info.xml      # "Info" icon
        ├── drawable/ic_launcher.xml
        ├── values/colors.xml         # window background while starting
        ├── values/strings.xml        # English (default)
        ├── values-es/strings.xml     # Spanish
        └── values/styles.xml
```

## Build

Requires JDK 17 and Android SDK 34. The wrapper downloads Gradle 8.9.

```powershell
cd tvhome
.\gradlew.bat assembleRelease
```

The APK is written to `app\build\outputs\apk\release\app-release.apk`.

Release signing is optional: without `keystore.properties` the project still
builds, but the APK is unsigned. Format:

```properties
storeFile=tvhome.jks
storePassword=YOUR_STORE_PASSWORD
keyAlias=YOUR_KEY_ALIAS
keyPassword=YOUR_KEY_PASSWORD
```

## Install

```bash
# build a release APK first, or use the one from the Releases page
adb install -r app/build/outputs/apk/release/app-release.apk

# make it the Home app
adb shell cmd package set-home-activity --user 0 com.bumbu.tvhome/.MainActivity

# give Home back to the stock launcher
adb shell cmd package set-home-activity --user 0 com.google.android.tvlauncher/.MainActivity

# uninstall completely
adb uninstall com.bumbu.tvhome
```

## Design constants

Everything lives in `MainActivity.java`; geometry is written in design pixels
of the 1280×720 canvas and converted with `px()`:

| Constant | Value (design px) | Controls |
|---|---|---|
| `MARGIN` | 64 | Left/right margin of rows, hero and switch |
| `CARD_W` / `CARD_H` / `CARD_R` | 196 × 124 / 30 | App glass card |
| `ICON` | 76 | App icon inside the card (centered, cropped to a squircle) |
| `GAP` | 20 | Space between app cards |
| `FOCUS_SCALE` / `CARD_LIFT` | 1.06 / 7 | Growth and lift of the focused card |
| `SYS_H` / `SYS_R` / `SYS_ICON_BOX` | 70 / 26 / 46 | System/input glass pill |
| `SW_W` / `SW_H` / `SW_KNOB_W` | 106 × 52 / 49 | Theme switch |
| `MENU_W` / `MENU_ITEM_H` | 240 / 54 | Context menu width and row height |
| `HINT_H` | 48 | Hint dock height |
| `PINNED` / `HIDDEN` | arrays | Pinned apps and packages never shown |
| `PAL_DARK` / `PAL_LIGHT` | color tables | 4 palettes × dark/light |
| `INPUTS_DELAY_MS` | 5000 ms | First TV input scan (×3 attempts) |

### Palettes

| Palette | Dark accent | Light accent | Notes |
|---|---|---|---|
| Sunset / Atardecer | `#FFB59B` | `#B44F2A` | Default; warm orange, magenta and gold aurora |
| Mauve / Malva | `#CFBCFF` | `#6A4FC2` | Material You baseline violet/teal |
| Ocean / Océano | `#9ECAFF` | `#2A62B8` | Blue, cyan and indigo |
| Forest / Bosque | `#B4D99E` | `#3D6B37` | Green, lime, teal and gold |

Each palette stores accent, on-accent, accent-2/3, four aurora blob colors and
a glow alpha; common glass/text/shadow alphas live in `loadPalette()`.

## Order and refresh

- The order chosen with *Move* is stored as a package list in
  `SharedPreferences` (key `order`). New apps go at the end.
- Theme (`dark`) and palette (`palette`) are also stored there.
- `refreshApps()` compares the real list with the one on screen and only
  rebuilds when something changed, keeping focus by package (not by position).

## Compatibility notes

- **Android 11+** (API 30). Tested on Android 11 (HiSmart 2K ATV4), Android 14
  (onn. 4K, Google TV) and Android 14 (Google TV 2K).
- The aurora background is drawn with stacked translucent circles instead of
  radial-gradient shaders: `RadialGradient` left a dark pixel at the gradient
  center on the onn. 4K GPU when the bitmap was scaled up.
- If you debloat the TV, **do not remove**
  `com.google.android.leanbacklauncher.partnercustomizer`. Its
  `tvlauncher.widget` provider is used by `com.mediatek.tv.service`; without it
  that service crashes when the network changes and takes
  *Settings → Network* down with it.
- App icons and logos belong to their respective owners; TV Home only renders
  the icons already installed on the device.

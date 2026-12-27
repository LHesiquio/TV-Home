# TV Home — technical notes

Design and implementation details for the launcher. For the project overview,
screenshots and download links, see the [root README](../README.md).

## What it is

A single Activity written in plain Java, with **zero dependencies** (no
AndroidX, Compose, Kotlin or RecyclerView). It only uses framework views.

- **~75 KB APK** (the launcher it replaces is around 15 MB).
- **~34 MB idle RAM** (measured on an onn. 4K, Android 14).
- **No INTERNET permission**: by construction it cannot show ads or send
  telemetry.
- No services, no alarms, no database. A single package receiver, registered
  only while the launcher is visible.

## What it shows (Aurora Glass, 2.1)

- **Aurora background**: generated once per theme/palette into a 480×270
  bitmap (base color, soft blobs and a top veil) and scaled to the screen. No
  live blur, no `RenderEffect`, no wallpaper access.
- **Frosted glass surfaces**: cards, system pills, switch, hint dock and menu
  are translucent gradients with a thin light stroke and elevation. The
  background behind them is already soft, so the frosted look needs no
  runtime blur.
- **Section labels**: plain text (`Anclados` / `Aplicaciones` / `Sistema y
  entradas`), no leading dot; 14 px, 8 px gap to the cards below.
- **Pinned row**: no container. A "Pinned" label and up to 5 individual glass
  cards (PINNED_H 100, PINNED_R 28, PINNED_ICON 54, gap 26, pill offset 10
  design px; icon centred, accent label pill below; focus lifts/scales the card,
  turns the pill accent and pops it; `clipToPadding(false)` lets the scaled card
  draw past the row bounds). On first run (or first upgrade from 2.1) the first
  five apps are pinned; the set and its order are stored in `SharedPreferences`
  under `pinned`. The row and its label are hidden when nothing is pinned.
  Pinning is toggled from the card menu (**Pin** / **Unpin**); pinning a 6th app
  shows a toast instead.
- **Applications box**: one glass tray (`appsBox`, radius 34, padding 12, glass
  gradient + stroke + elevation). Unpinned apps (up to 9, in `order` or default
  `PINNED` + alphabetical order) are frameless cells (icon 50 at top 7 + label 13
  px at bottom 6, 217×92 design px, gap 10) whose focus paints a tinted glass
  highlight, accent border and accent label; idle cells are transparent so the
  tray is a single glass layer. The accent **All apps** tile (`ic_apps`) always
  follows the last app, with no gaps or empty placeholder cells; the grid uses
  one row when `apps + 1 ≤ 5` and two rows otherwise (max 10 cells, row 2 hidden
  when unused). Rows and tray set `clipChildren(false)` + `clipToPadding(false)`
  so the scaled/lifted focus highlight keeps all four borders.
- **All-apps dock**: overlay with every installed app (pinned ones included) in a
  5-column grid inside a `ScrollView`; up to 5 rows fit and more scroll with
  focus. The panel is centered both horizontally and vertically
  (`Gravity.CENTER`), uses an opaque frosted background (`colPanelBg`) and the
  same frameless grid cells; ◀ ▶ ▲ ▼ moves by cells, OK opens the app, Back or
  the scrim closes it. The grid content has an 8 px (`DOCK_CELL_PAD`) inner
  padding and `clipChildren(false)` + `clipToPadding(false)` on the ScrollView,
  its column and every row, so the scaled/lifted focus highlight keeps all four
  borders at any position (including while scrolling). The dock has no per-card
  menu and its cells are not registered in the theme lists because the theme
  switch is unreachable while the dock is open.
- **Overlay panels** (notifications, card menu, all-apps dock): `colPanelBg` is
  an opaque theme colour (dark violet glass in dark mode, soft white in light
  mode) with the usual stroke and elevation, so cards behind never bleed through
  the panel.
- **Top bar (top right)**: three focusable glass controls: **Settings** (gear
  button, opens `ACTION_SETTINGS`), **Notifications** (bell button) and the
  light/dark switch. Settings is no longer part of the second row.
- **Row 2 (inputs only)**: passthrough inputs detected through `TvInputManager`
  (sorted by name: Composite, HDMI 1, HDMI 2…) as compact glass pills with a
  tonal icon box. Inputs always use the generic screen icon, because the one
  reported by the firmware is null, empty or blank depending on the device.
  Inputs are queried 5 s after start (up to 3 attempts, 5 s apart, and one more
  on returning home) because on slow TVs the input module is not ready at boot.
  The spacer, the "System & inputs" label and the row are **hidden while there
  are no input pills** (HDMI streaming boxes without a tuner, like the onn. 4K,
  report none, so no second section is drawn there).
- **Notifications panel**: the bell opens a glass panel under the top bar with up
  to 4 current notifications (app icon, title, text, time) plus a "+N more" line.
  It is backed by `TvHomeNotificationListener` (a `NotificationListenerService`
  that keeps an in-memory snapshot of clearable, non-ongoing notifications). The
  panel is a small selectable list: ▲ ▼ moves the highlight between the
  notification rows and the **Clear all** pill in the header (wrapping around);
  OK on a row sends its `contentIntent` (or launches the posting app) and closes
  the panel; holding OK on a row dismisses that notification
  (`cancelNotification(key)`); OK on **Clear all** dismisses every clearable
  notification in the snapshot; Back or clicking the scrim closes the panel. If
  notification access has not been granted yet, the panel explains it and OK
  opens Android's notification-access screen. Google TV has no system shade that
  third-party launchers can expand
  (`StatusBarManager.expandNotificationsPanel()` is a no-op there), hence the
  in-app panel. When there is nothing clearable, the panel shows an empty state
  (tonal bell circle with a check badge, "All caught up" title and a short
  subtitle) that pops in; `notif_empty_title` / `notif_empty_body` hold the
  strings.
- **Motion**: a one-time staggered entrance on start (hero, top buttons, app
  cards, hint dock), a springy card focus (scale + lift) with accent label
  colour, a scrim fade behind overlays, overlays (notifications, card menu,
  all-apps dock) that fade the scrim and scale/slide the panel in with an
  overshoot and fade out on close, staggered notification rows and dock rows,
  popping move arrows and a 420 ms `TransitionDrawable` cross-fade of the aurora
  background when the theme or palette changes. All of it uses framework
  animators only. The home tiles are never alpha-dimmed: a ViewGroup with
  `alpha < 1` is rendered through a layer clipped to its bounds, which ate the
  border of the scaled/lifted focused card during the animation; the overlay
  scrim alone dims what is behind.
- **Material You palettes**: 4 palettes (Sunset/Atardecer, Mauve/Malva,
  Ocean/Océano, Forest/Bosque) × dark/light. **Dark + Sunset by default.** The
  switch at the top right toggles light/dark with OK and cycles the palette
  when OK is held; both choices are stored in `SharedPreferences` (`dark`,
  `palette`).
- **Clock block** (top-left): time-of-day greeting, large clock with a
  smaller AM/PM suffix, and the date, using the system format and locale.
- **Hint dock** (bottom): keycaps plus contextual labels. It switches between
  default, top-bar buttons, context-menu, move-mode and notifications-panel
  hints.
- **Prefs**: `order` (app order), `pinned` (up to 5 pinned packages, in
  order), `dark` and `palette`. If `pinned` is absent on first run, the first
  five apps of the default order are pinned and saved.
- The list refreshes itself when an app is installed or uninstalled, without
  restarting the launcher and without losing focus; uninstalled apps are removed
  from `pinned` automatically.
- Every dimension is written in design pixels of a 1280×720 canvas and scaled
  by the real screen width, so 720p, 1080p and 4K TVs get the same layout.

## App menu (hold OK)

With a card focused, holding OK dims the rest of the screen and opens a glass
menu (to the right of the card, or to the left near the right edge):

| Option | What it does |
|---|---|
| **Pin / Unpin** | Toggles the pinned state (max 5; a 6th shows a toast). The menu label follows the current state |
| **Move** | ◀ ▶ move the card inside its section (pinned panel or 2×5 grid); accent arrows mark the moving card; OK drops and saves; Back cancels |
| **Info** | Opens the system app page (version, force stop, uninstall…) |

## Navigation

| Key | Action |
|---|---|
| ◀ ▶ ▲ ▼ | Move through the 2×5 application box, the pinned panel, TV inputs (when present), the top-bar buttons, the open panel/menu and the all-apps dock |
| OK | Open the focused app or notification; open the All apps dock; activate the focused top-bar button (Settings, notifications, light/dark) or the Clear all pill; close an empty panel |
| Hold OK | Card menu (Pin/Unpin, Move, Info) on a card; delete a notification in the notifications panel; change palette on the theme switch |
| Home | Back to the first pinned/grid card |
| Back | Closes the dock/panel/menu, cancels move; otherwise returns to the first card |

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
    ├── java/com/bumbu/tvhome/MainActivity.java              # UI, palettes, aurora, logic
    ├── java/com/bumbu/tvhome/TvHomeNotificationListener.java # snapshot of clearable notifications
    └── res/
        ├── drawable/ic_gear.xml      # Settings button icon
        ├── drawable/ic_bell.xml      # Notifications button icon
        ├── drawable/ic_apps.xml      # All-apps tile and dock icon
        ├── drawable/ic_pin.xml       # "Pin / Unpin" menu icon
        ├── drawable/ic_delete_sweep.xml # "Clear all" pill icon
        ├── drawable/ic_check.xml     # empty-state check badge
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
| `MARGIN` | 64 | Left/right margin of panels, hero and switch |
| `PINNED_H` / `PINNED_R` / `PINNED_ICON` | 100 / 28 / 54 | Pinned glass card, radius and icon |
| `PINNED_GAP` / `PINNED_LABEL_MT` / `PINNED_TILE_H` | 26 / 10 / 136 | Gap, pill offset and total tile height of the pinned row |
| `GRID_H` / `GRID_R` / `GRID_ICON` | 92 / 22 / 50 | Applications tray cell, highlight radius and icon |
| `GRID_ICON_TOP` / `GRID_LABEL_BOTTOM` | 7 / 6 | Inner spacing of a tray cell (label is kept apart from the icon) |
| `BOX_PAD` / `GRID_GAP` / `APP_COLS` | 12 / 10 / 5 | Tray padding, gap between cells and columns |
| `PINNED_MAX` / `GRID_MAX` | 5 / 9 | Pinned apps and apps shown in the grid before the dock tile |
| `FOCUS_SCALE` / `CARD_LIFT` | 1.05 / 4 | Pinned card focus growth and lift (cells use 1.04 / 2) |
| `DOCK_W` / `DOCK_PAD` / `DOCK_CELL_PAD` / `DOCK_MAX_SCROLL_H` | 1100 / 16 / 8 / 470 | All-apps dock width, panel padding, grid inner padding and max viewport height |
| `HINT_H` | 44 | Hint dock height |
| `SYS_H` / `SYS_R` / `SYS_ICON_BOX` | 54 / 20 / 38 | System/input glass pill |
| `SW_W` / `SW_H` / `SW_KNOB_W` | 106 × 52 / 49 | Theme switch (52 px round icon buttons for Settings and Notifications) |
| notifications panel | 470 wide, 4 rows | Glass panel under the top bar |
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
- Google TV (onn. 4K) has no expandable system notification shade, so the bell
  opens the in-app panel. On the onn. 4K notification access was granted with
  `adb shell cmd notification allow_listener com.bumbu.tvhome/.TvHomeNotificationListener 0`;
  without it the panel shows the one-step activation prompt instead. Only
  clearable, non-ongoing notifications are listed, and nothing is stored or sent.
- If you debloat the TV, **do not remove**
  `com.google.android.leanbacklauncher.partnercustomizer`. Its
  `tvlauncher.widget` provider is used by `com.mediatek.tv.service`; without it
  that service crashes when the network changes and takes
  *Settings → Network* down with it.
- App icons and logos belong to their respective owners; TV Home only renders
  the icons already installed on the device.

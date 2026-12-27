package com.bumbu.tvhome;

import android.app.Activity;
import android.app.NotificationManager;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.TransitionDrawable;
import android.media.tv.TvContract;
import android.media.tv.TvInputInfo;
import android.media.tv.TvInputManager;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.service.notification.NotificationListenerService;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.TextUtils;
import android.text.format.DateFormat;
import android.text.style.ForegroundColorSpan;
import android.text.style.RelativeSizeSpan;
import android.util.LruCache;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.OvershootInterpolator;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * TV Home - Aurora Glass: a tiny, ad-free launcher for Android TV.
 *
 * No network permission, no services, no AndroidX. One Activity with framework
 * views only: frosted-glass cards over a palette-driven aurora background,
 * Material You colors (4 palettes, light/dark), pill focus and a floating
 * context menu. All sizes are in design pixels of a 1280x720 canvas and are
 * scaled to the real screen width, so the layout is identical on 720p, 1080p
 * and 4K TVs.
 */
public class MainActivity extends Activity {

    /** Order of pinned apps, before the rest (then alphabetical). */
    private static final String[] PINNED = {
            "com.google.android.youtube.tv",
            "com.disney.disneyplus",
            "com.crunchyroll.crunchyroid",
            "com.netflix.ninja",
            "com.android.vending"
    };

    /** System apps that are not shown as icons (Settings has its own slot below). */
    private static final String[] HIDDEN = {
            "com.android.tv.settings",
            "com.google.android.tv.settings",
            "com.android.settings"
    };

    // ---- geometry in design pixels (1280x720 canvas, same as the mockup) ----
    private static final float MARGIN = 64f;

    // pinned apps: glass cards straight on the background (no container)
    private static final float PINNED_H = 100f;
    private static final float PINNED_R = 28f;
    private static final float PINNED_ICON = 54f;
    private static final float PINNED_GAP = 26f;
    private static final float PINNED_LABEL_MT = 10f;
    private static final float PINNED_TILE_H = 136f;
    private static final int PINNED_MAX = 5;
    private static final float FOCUS_SCALE = 1.05f;
    private static final float CARD_LIFT = 4f;
    private static final float ARROW = 40f;

    // applications tray: one glass box with a 2x5 grid of frameless cells
    private static final float GRID_H = 92f;
    private static final float GRID_R = 22f;
    private static final float GRID_ICON = 50f;
    private static final float GRID_ICON_TOP = 7f;
    private static final float GRID_LABEL_BOTTOM = 6f;
    private static final float BOX_PAD = 12f;
    private static final float GRID_GAP = 10f;
    private static final float CELL_SCALE = 1.04f;
    private static final float CELL_LIFT = 2f;
    private static final int APP_COLS = 5;
    private static final int GRID_MAX = 9; // 10 slots minus the all-apps dock tile
    private static final String DOCK_PKG = "__dock__";
    private static final int OVERLINE_PINNED = 0, OVERLINE_APPS = 1, OVERLINE_SYS = 2;
    private static final int TILE_PINNED = 0, TILE_CELL = 1, TILE_DOCK = 2;

    private static final float DOCK_W = 1100f;
    private static final float DOCK_PAD = 16f;
    private static final float DOCK_CELL_PAD = 8f;
    private static final float DOCK_MAX_SCROLL_H = 470f;

    private static final float SYS_H = 54f;
    private static final float SYS_R = 20f;
    private static final float SYS_ICON_BOX = 38f;
    private static final float SYS_ICON_BOX_R = 14f;
    private static final float SYS_ICON = 21f;
    private static final float SYS_ICON_GAP = 10f;
    private static final float SYS_GAP = 14f;

    private static final float SW_W = 106f;
    private static final float SW_H = 52f;
    private static final float SW_PAD = 3f;
    private static final float SW_KNOB_W = 49f;
    private static final float SW_KNOB_H = 44f;
    private static final float SW_ICON = 20f;

    private static final float MENU_W = 240f;
    private static final float MENU_PAD = 8f;
    private static final float MENU_R = 28f;
    private static final float MENU_ITEM_H = 54f;
    private static final float MENU_ITEM_R = 20f;
    private static final float HINT_H = 44f;

    private static final int FOCUS_MS = 160;
    private static final int CACHE_BYTES = 2 * 1024 * 1024;

    /** Delay before scanning TV inputs: slow TVs are not ready at boot. */
    private static final long INPUTS_DELAY_MS = 5000L;
    private static final int INPUTS_MAX_ATTEMPTS = 3;

    private static final Typeface MEDIUM = Typeface.create("sans-serif-medium", Typeface.NORMAL);
    private static final Typeface BOLD = Typeface.create("sans-serif", Typeface.BOLD);

    // ---- palettes -----------------------------------------------------------
    // {bg, accent, onAccent, accent2, accent3, b1, b2, b3, b4}
    private static final int P_SUNSET = 0, P_MAUVE = 1, P_OCEAN = 2, P_FOREST = 3;
    private static final int[] PALETTE_NAMES = {
            R.string.palette_sunset, R.string.palette_mauve,
            R.string.palette_ocean, R.string.palette_forest
    };
    private static final int[][] PAL_DARK = {
            {0xFF160A10, 0xFFFFB59B, 0xFF4A1D0D, 0xFFFFD27D, 0xFFF0A6D8, 0xFFFF6636, 0xFFFF3A86, 0xFFFFAD3A, 0xFF9C5CFF},
            {0xFF0B0A16, 0xFFCFBCFF, 0xFF2A1B4F, 0xFF7FDBC8, 0xFFFFB59B, 0xFF6F4BFF, 0xFFFF5CA8, 0xFF19C4B4, 0xFFFF8E57},
            {0xFF07101E, 0xFF9ECAFF, 0xFF0B2A4C, 0xFF6FE6D2, 0xFFB9C2FF, 0xFF2E78F5, 0xFF15C6E8, 0xFF5B7BFF, 0xFF1FC7B2},
            {0xFF08120C, 0xFFB4D99E, 0xFF18330F, 0xFFF0D47A, 0xFF7FE0CF, 0xFF2C9B54, 0xFFB9DC55, 0xFF1DB49F, 0xFFEFC24A}
    };
    private static final float[] GLOW_DARK = {.30f, .30f, .30f, .28f};
    private static final int[][] PAL_LIGHT = {
            {0xFFFBF2ED, 0xFFB44F2A, 0xFFFFFFFF, 0xFF9A6410, 0xFFA23E7A, 0xFFFFBD9A, 0xFFFFB2C9, 0xFFFFDC94, 0xFFDBBBFF},
            {0xFFF5F1FB, 0xFF6A4FC2, 0xFFFFFFFF, 0xFF1E8E80, 0xFFC2623F, 0xFFB49BFF, 0xFFFF9BC6, 0xFF63DFCE, 0xFFFFB48F},
            {0xFFEEF4FC, 0xFF2A62B8, 0xFFFFFFFF, 0xFF0F8F86, 0xFF5560D8, 0xFF9AC5FF, 0xFF8CE7F2, 0xFFB4BFFF, 0xFF96ECE0},
            {0xFFF2F7EE, 0xFF3D6B37, 0xFFFFFFFF, 0xFF1E8072, 0xFF8A6A1F, 0xFFB4DFA7, 0xFFE2EEA2, 0xFFA4E4DA, 0xFFF6DD98}
    };
    private static final float[] GLOW_LIGHT = {.24f, .26f, .25f, .23f};

    // ---- scaling ------------------------------------------------------------
    private float pxScale;

    // ---- current palette ----------------------------------------------------
    private boolean dark;
    private int palette;
    private int colBg, colAccent, colOnAccent, colAccent2, colAccent3;
    private int colText, colTextSoft, colTextDim;
    private int colAccentSoft, colAccentBorder, colAccentGlow, colTint;
    private int colGlass, colGlassTop, colGlassStrong, colGlassBorder, colGlassBorderStrong;
    private int colMenuBg, colPanelBg, colKeyBg, colKeyBorder, colScrim;
    private int colB1, colB2, colB3, colB4;
    private float blobOp, veilAlpha, bottomShade;
    private int swW, swH, swPad, swKnobW, swKnobH, swTravel;

    private SharedPreferences prefs;

    private final LruCache<String, Bitmap> icons = new LruCache<String, Bitmap>(CACHE_BYTES) {
        @Override
        protected int sizeOf(String key, Bitmap value) {
            return value.getByteCount();
        }
    };

    private View topAreaView, heroView, controlsRow;
    private FrameLayout rootView;
    private LinearLayout pinnedSection, pinnedRow, appsSection, appsBox, gridRow1, gridRow2;
    private LinearLayout sysSection, sysRow, hintDock;
    private View sysSpacer;
    private LinearLayout overlinePinned, overlineApps, overlineSys;
    private TextView overlinePinnedText, overlineAppsText, overlineSysText;
    private GradientDrawable appsPanelBg;
    // pinned apps (up to 5) + 2x5 applications grid (last slot opens the dock)
    private final List<String> pinnedPkgs = new ArrayList<String>();
    private boolean pinnedPrefExists;
    private final List<Item> pinnedItems = new ArrayList<Item>();
    private final List<Item> gridItems = new ArrayList<Item>();

    private TextView clockView, dateView, greetView;
    private ImageView orbIcon;
    private GradientDrawable orbBg;
    private Bitmap aurora;
    private Drawable auroraBg;

    private View switchView, knob;
    private ImageView sunIcon, moonIcon;
    private GradientDrawable trackBg, knobBg;
    private IconButton settingsButton, bellButton;
    private final List<Tile> tiles = new ArrayList<Tile>();

    private String lastFocusedPkg;
    private final List<String> displayedPkgs = new ArrayList<String>();
    private final List<Item> displayedItems = new ArrayList<Item>();
    private final List<String> savedOrder = new ArrayList<String>();
    private boolean receiverRegistered;
    private boolean appResumed;
    private boolean appsDirty;
    private boolean inputsLoaded;
    private int inputAttempts;

    // context menu (long press on OK)
    private FrameLayout menuOverlay;
    private final List<LinearLayout> menuRows = new ArrayList<LinearLayout>();
    private final List<Runnable> menuActions = new ArrayList<Runnable>();
    private int menuIndex;
    private LinearLayout menuPanel;
    private FrameLayout closingMenuOverlay, closingNotifOverlay;
    private boolean swallowEnterUp;

    // all-apps dock
    private FrameLayout dockOverlay, closingDockOverlay;
    private LinearLayout dockPanel;
    private final List<View> dockTileViews = new ArrayList<View>();

    // notifications panel (bell button)
    private FrameLayout notifOverlay;
    private View notifPanel;
    private boolean notifNeedsAccess;
    private final List<TvHomeNotificationListener.Entry> notifItems =
            new ArrayList<TvHomeNotificationListener.Entry>();
    private final List<LinearLayout> notifRows = new ArrayList<LinearLayout>();
    private final List<GradientDrawable> notifRowBgs = new ArrayList<GradientDrawable>();
    private LinearLayout notifClearView;
    private GradientDrawable notifClearBg;
    private ImageView notifClearIcon;
    private TextView notifClearText;
    private int notifHidden;
    private int notifIndex;
    private boolean notifEnterDown;
    private boolean notifHoldFired;

    private final Runnable notifHoldRunnable = new Runnable() {
        @Override
        public void run() {
            if (notifOverlay != null && notifEnterDown && !notifNeedsAccess
                    && notifIndex >= 0 && notifIndex < notifItems.size()) {
                notifHoldFired = true;
                notifEnterDown = false;
                dismissSelectedNotification();
            }
        }
    };

    // move mode
    private String movePkg;
    private List<Item> moveBackup;
    private List<String> movePinnedBackup;

    private final Handler handler = new Handler(Looper.getMainLooper());

    /** Fires when an app is installed, uninstalled or enabled/disabled. */
    private final BroadcastReceiver packageReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            appsDirty = true;
            if (!appResumed) return;   // it will be refreshed on resume
            // several broadcasts in a row (REMOVED + ADDED on update): refresh once
            handler.removeCallbacks(refreshRunnable);
            handler.postDelayed(refreshRunnable, 400);
        }
    };

    private final Runnable refreshRunnable = new Runnable() {
        @Override
        public void run() {
            appsDirty = false;
            refreshApps();
        }
    };

    private final Runnable inputsRunnable = new Runnable() {
        @Override
        public void run() {
            scanInputs();
        }
    };

    private final Runnable clockTick = new Runnable() {
        @Override
        public void run() {
            updateClock();
            handler.postDelayed(this, 30000L);
        }
    };

    // ------------------------------------------------------------- lifecycle

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        android.util.DisplayMetrics dm = getResources().getDisplayMetrics();
        pxScale = Math.max(dm.widthPixels, dm.heightPixels) / 1280f;

        prefs = getSharedPreferences("tvhome", MODE_PRIVATE);
        dark = prefs.getBoolean("dark", true);
        palette = prefs.getInt("palette", P_SUNSET);
        if (palette < 0 || palette >= PALETTE_NAMES.length) palette = P_SUNSET;
        loadOrder();
        loadPinned();
        loadPalette();

        setContentView(buildUi());
        loadApps();
        loadInputs();
        applyTheme();

        IntentFilter filter = new IntentFilter();
        filter.addAction(Intent.ACTION_PACKAGE_ADDED);
        filter.addAction(Intent.ACTION_PACKAGE_REMOVED);
        filter.addAction(Intent.ACTION_PACKAGE_REPLACED);
        filter.addAction(Intent.ACTION_PACKAGE_CHANGED);
        filter.addDataScheme("package");
        registerReceiver(packageReceiver, filter);
        receiverRegistered = true;

        handler.post(clockTick);
        rootView.post(new Runnable() {
            @Override
            public void run() {
                playIntro();
            }
        });
    }

    @Override
    protected void onResume() {
        super.onResume();
        appResumed = true;
        requestNotificationRebindIfNeeded();

        // only re-query the list if something changed while we were away
        if (appsDirty) {
            appsDirty = false;
            refreshApps();
        }
        // if the TV input module was still not ready after the boot retries,
        // try once more a few seconds after coming back home
        if (!inputsLoaded && inputAttempts >= INPUTS_MAX_ATTEMPTS) {
            inputAttempts = INPUTS_MAX_ATTEMPTS - 1;
            handler.removeCallbacks(inputsRunnable);
            handler.postDelayed(inputsRunnable, INPUTS_DELAY_MS);
        }
        restoreFocus();
    }

    @Override
    protected void onPause() {
        appResumed = false;
        if (menuOverlay != null) closeMenuImmediate();
        if (notifOverlay != null) closeNotifications();
        if (dockOverlay != null) closeDockImmediate();
        flushClosingOverlays();
        if (movePkg != null) endMove(true);

        handler.removeCallbacks(refreshRunnable);
        super.onPause();
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus && getCurrentFocus() == null) {
            restoreFocus();
        }
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        if (menuOverlay != null) closeMenuImmediate();
        if (notifOverlay != null) closeNotifications();
        if (dockOverlay != null) closeDockImmediate();
        flushClosingOverlays();
        if (movePkg != null) endMove(true);
        lastFocusedPkg = null;
        restoreFocus();
    }

    @Override
    protected void onDestroy() {
        handler.removeCallbacks(clockTick);
        handler.removeCallbacks(refreshRunnable);
        handler.removeCallbacks(inputsRunnable);
        if (receiverRegistered) {
            try {
                unregisterReceiver(packageReceiver);
            } catch (Exception ignored) {
            }
            receiverRegistered = false;
        }
        super.onDestroy();
    }

    @Override
    public void onBackPressed() {
        lastFocusedPkg = null;
        restoreFocus();
    }

    // ------------------------------------------------------- palette / theme

    private static int withAlpha(int color, float alpha) {
        int a = Math.round(Math.max(0f, Math.min(1f, alpha)) * 255f);
        return (color & 0x00FFFFFF) | (a << 24);
    }

    /** Fills col* from the current theme (dark/light) and palette. */
    private void loadPalette() {
        int[] p = (dark ? PAL_DARK : PAL_LIGHT)[palette];
        float glowA = (dark ? GLOW_DARK : GLOW_LIGHT)[palette];

        colBg = p[0];
        colAccent = p[1];
        colOnAccent = p[2];
        colAccent2 = p[3];
        colAccent3 = p[4];
        colB1 = p[5];
        colB2 = p[6];
        colB3 = p[7];
        colB4 = p[8];

        colAccentSoft = withAlpha(colAccent, dark ? .15f : .12f);
        colAccentBorder = withAlpha(colAccent, dark ? .90f : .85f);
        colAccentGlow = withAlpha(colAccent, glowA);
        colTint = withAlpha(colAccent, dark ? .19f : .17f);

        if (dark) {
            colText = 0xFFF4F0FF;
            colTextSoft = 0xFFDAD3EE;
            colTextDim = 0xFFA69EBD;
            colGlass = withAlpha(0xFFFFFFFF, .048f);
            colGlassTop = withAlpha(0xFFFFFFFF, .082f);
            colGlassStrong = withAlpha(0xFFFFFFFF, .075f);
            colGlassBorder = withAlpha(0xFFFFFFFF, .105f);
            colGlassBorderStrong = withAlpha(0xFFFFFFFF, .14f);
            colMenuBg = Color.argb(Math.round(255 * .62f), 26, 21, 44);
            colPanelBg = Color.rgb(27, 22, 46);
            colKeyBg = withAlpha(0xFFFFFFFF, .07f);
            colKeyBorder = withAlpha(0xFFFFFFFF, .11f);
            colScrim = Color.argb(Math.round(255 * .40f), 6, 4, 16);
            blobOp = .62f;
            veilAlpha = .07f;
            bottomShade = .32f;
        } else {
            colText = 0xFF1C1630;
            colTextSoft = 0xFF3D3459;
            colTextDim = 0xFF696083;
            colGlass = withAlpha(0xFFFFFFFF, .30f);
            colGlassTop = withAlpha(0xFFFFFFFF, .46f);
            colGlassStrong = withAlpha(0xFFFFFFFF, .44f);
            colGlassBorder = withAlpha(0xFFFFFFFF, .58f);
            colGlassBorderStrong = withAlpha(0xFFFFFFFF, .72f);
            colMenuBg = Color.argb(Math.round(255 * .62f), 255, 255, 255);
            colPanelBg = Color.rgb(253, 251, 255);
            colKeyBg = withAlpha(0xFFFFFFFF, .50f);
            colKeyBorder = withAlpha(0xFFFFFFFF, .74f);
            colScrim = Color.argb(Math.round(255 * .22f), 34, 20, 66);
            blobOp = .96f;
            veilAlpha = .45f;
            bottomShade = .05f;
        }
    }

    private void toggleTheme() {
        dark = !dark;
        prefs.edit().putBoolean("dark", dark).apply();
        loadPalette();
        applyTheme();
        Toast.makeText(this, dark ? R.string.theme_dark : R.string.theme_light, Toast.LENGTH_SHORT).show();
    }

    private void cyclePalette(int delta) {
        palette = (palette + delta + PALETTE_NAMES.length) % PALETTE_NAMES.length;
        prefs.edit().putInt("palette", palette).apply();
        loadPalette();
        applyTheme();
        Toast.makeText(this, getString(R.string.palette_toast, getString(PALETTE_NAMES[palette])),
                Toast.LENGTH_SHORT).show();
    }

    /** Aurora background, built once per theme/palette at 1/4 resolution. */
    private Bitmap buildAurora() {
        int w = 480, h = 270;
        Bitmap bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(bmp);
        c.scale(w / 1280f, h / 720f);
        c.drawColor(colBg);

        // same blob layout and opacities as the HTML mockup
        drawBlob(c, 160, 40, 310, 310, colB1, blobOp);
        drawBlob(c, 1130, 50, 280, 280, colB2, blobOp * .82f);
        drawBlob(c, 650, 510, 310, 260, colB3, blobOp * .50f);
        drawBlob(c, 1110, 740, 280, 280, colB4, blobOp * .85f);
        drawBlob(c, 90, 730, 250, 250, colB1, blobOp * .55f);
        // soft center veil ("bg::before" in the mockup)
        drawBlob(c, 307, 317, 260, 180, colB1, blobOp * .48f);
        drawBlob(c, 973, 302, 250, 170, colB2, blobOp * .48f);
        drawBlob(c, 666, 619, 280, 190, colB3, blobOp * .48f);
        // top-left light veil
        drawBlob(c, 205, -58, 560, 460, 0xFFFFFFFF, veilAlpha);

        Paint lp = new Paint();
        lp.setShader(new LinearGradient(0, 396, 0, 720,
                0x00000000, withAlpha(0xFF000000, bottomShade), Shader.TileMode.CLAMP));
        c.drawRect(0, 396, 1280, 720, lp);
        return bmp;
    }

    private static boolean isTimeSpace(char c) {
        return c == ' ' || c == '\u00A0' || c == '\u202F' || Character.isWhitespace(c);
    }

    /**
     * Soft blob made of stacked translucent circles. RadialGradient centers
     * left a dark pixel on some TV GPUs, and this stays smooth after the
     * quarter-resolution bitmap is scaled up.
     */
    private static void drawBlob(Canvas c, float cx, float cy, float rx, float ry, int color, float alpha) {
        float total = Math.max(0f, Math.min(1f, alpha));
        if (total <= 0f) return;
        int steps = 64;
        float per = 1f - (float) Math.pow(1f - total, 1f / steps);
        int col = (Math.round(per * 255f) << 24) | (color & 0x00FFFFFF);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setStyle(Paint.Style.FILL);
        p.setColor(col);
        c.save();
        c.translate(cx, cy);
        c.scale(rx / ry, 1f);
        for (int i = steps; i >= 1; i--) {
            c.drawCircle(0, 0, ry * i / steps, p);
        }
        c.restore();
    }

    private void applyTheme() {
        if (rootView != null) {
            aurora = buildAurora();
            BitmapDrawable bd = new BitmapDrawable(getResources(), aurora);
            bd.setFilterBitmap(true);
            if (auroraBg == null) {
                rootView.setBackground(bd);
            } else {
                // cross-fade theme/palette changes instead of snapping
                TransitionDrawable td = new TransitionDrawable(new Drawable[]{auroraBg, bd});
                td.setCrossFadeEnabled(true);
                rootView.setBackground(td);
                td.startTransition(420);
            }
            auroraBg = bd;
        }

        if (greetView != null) greetView.setTextColor(colTextSoft);
        if (orbBg != null) orbBg.setColors(new int[]{colAccent, colAccent3, colAccent2});
        if (orbIcon != null) orbIcon.setColorFilter(colOnAccent);
        if (clockView != null) {
            clockView.setTextColor(colText);
            updateClock();
        }
        if (dateView != null) dateView.setTextColor(colTextDim);

        if (overlinePinnedText != null) overlinePinnedText.setTextColor(colTextDim);
        if (overlineAppsText != null) overlineAppsText.setTextColor(colTextDim);
        if (overlineSysText != null) overlineSysText.setTextColor(colTextDim);
        applyPanelBg(appsPanelBg);

        for (Tile t : tiles) applyTileTheme(t);

        if (trackBg != null && switchView != null) {
            trackBg.setColors(new int[]{colGlassTop, colGlass});
            trackBg.setStroke(px(switchView.isFocused() ? 1.5f : 1f),
                    switchView.isFocused() ? colAccentBorder : colGlassBorder);
        }
        if (knobBg != null) knobBg.setColor(colAccent);
        if (knob != null) {
            knob.animate().translationX(dark ? swTravel : 0)
                    .setStartDelay(0)
                    .setDuration(220)
                    .setInterpolator(new DecelerateInterpolator())
                    .start();
        }
        if (sunIcon != null) sunIcon.setColorFilter(dark ? colTextDim : colOnAccent);
        if (moonIcon != null) moonIcon.setColorFilter(dark ? colOnAccent : colTextDim);
        if (settingsButton != null) styleIconButton(settingsButton, settingsButton.view.isFocused(), false);
        if (bellButton != null) styleIconButton(bellButton, bellButton.view.isFocused(), false);

        refreshHintDock();
        updateDim();
    }

    private void applyTileTheme(Tile t) {
        if (t.app) styleAppTile(t, t.box.isFocused(), false);
        else styleSysTile(t, t.box.isFocused(), false);
    }

    private void styleAppTile(Tile t, boolean focused, boolean animate) {
        if (t.kind == TILE_PINNED) {
            // glass card + accent label pill below (like the original app row)
            t.bg.setColors(focused ? new int[]{colTint, colGlassStrong} : new int[]{colGlassTop, colGlass});
            t.bg.setStroke(px(focused ? 1.5f : 1f), focused ? colAccentBorder : colGlassBorder);
            if (t.labelBg != null) t.labelBg.setColor(focused ? colAccent : Color.TRANSPARENT);
            t.label.setTextColor(focused ? colOnAccent : colTextSoft);
            t.label.setTypeface(focused ? BOLD : MEDIUM);
            t.card.setElevation(px(focused ? 9f : 2f));

            float scale = focused ? FOCUS_SCALE : 1f;
            float ty = focused ? -px(CARD_LIFT) : 0f;
            float ly = focused ? -px(3f) : 0f;
            float labelScale = focused ? 1.04f : 1f;
            if (animate) {
                // setStartDelay(0): this ViewPropertyAnimator is cached per view and
                // would otherwise keep the stagger delay left by the intro animation
                t.card.animate().scaleX(scale).scaleY(scale).translationY(ty)
                        .setStartDelay(0).setDuration(FOCUS_MS)
                        .setInterpolator(new DecelerateInterpolator()).start();
                t.label.animate().translationY(ly).scaleX(labelScale).scaleY(labelScale)
                        .setStartDelay(0).setDuration(FOCUS_MS)
                        .setInterpolator(new OvershootInterpolator(1.2f)).start();
            } else {
                t.card.setScaleX(scale);
                t.card.setScaleY(scale);
                t.card.setTranslationY(ty);
                t.label.setTranslationY(ly);
                t.label.setScaleX(labelScale);
                t.label.setScaleY(labelScale);
            }
            return;
        }
        // frameless cell inside the glass tray (or the dock): focus paints a highlight
        boolean dock = t.kind == TILE_DOCK;
        if (dock) {
            int top = focused ? withAlpha(colAccent, .42f) : withAlpha(colAccent, .22f);
            int bottom = focused ? withAlpha(colAccent, .20f) : withAlpha(colAccent, .08f);
            t.bg.setColors(new int[]{top, bottom});
            t.bg.setStroke(px(focused ? 1.5f : 1f), focused ? colAccent : withAlpha(colAccent, .45f));
            t.label.setTextColor(focused ? colText : colTextSoft);
        } else if (focused) {
            t.bg.setColors(new int[]{colTint, colGlassStrong});
            t.bg.setStroke(px(1.5f), colAccentBorder);
            t.label.setTextColor(colAccent);
        } else {
            t.bg.setColors(new int[]{Color.TRANSPARENT, Color.TRANSPARENT});
            t.bg.setStroke(px(1f), Color.TRANSPARENT);
            t.label.setTextColor(colTextSoft);
        }
        t.label.setTypeface(focused ? BOLD : MEDIUM);
        t.card.setElevation(px(focused ? 7f : (dock ? 1f : 0f)));

        float scale = focused ? CELL_SCALE : 1f;
        float ty = focused ? -px(CELL_LIFT) : 0f;
        if (animate) {
            t.card.animate().scaleX(scale).scaleY(scale).translationY(ty)
                    .setStartDelay(0).setDuration(FOCUS_MS)
                    .setInterpolator(new DecelerateInterpolator()).start();
        } else {
            t.card.setScaleX(scale);
            t.card.setScaleY(scale);
            t.card.setTranslationY(ty);
        }
    }

    private void styleSysTile(Tile t, boolean focused, boolean animate) {
        t.bg.setColors(focused ? new int[]{colTint, colGlassStrong} : new int[]{colGlassTop, colGlass});
        t.bg.setStroke(px(1f), focused ? colAccentBorder : colGlassBorder);
        t.iconBg.setColor(focused ? colAccent : colAccentSoft);
        t.iconView.setColorFilter(focused ? colOnAccent : colTextSoft);
        t.label.setTextColor(focused ? colText : colTextSoft);
        t.box.setElevation(px(focused ? 9f : 3f));

        float scale = focused ? 1.04f : 1f;
        float ty = focused ? -px(4f) : 0f;
        if (animate) {
            t.box.animate().scaleX(scale).scaleY(scale).translationY(ty)
                    .setStartDelay(0).setDuration(FOCUS_MS)
                    .setInterpolator(new DecelerateInterpolator()).start();
        } else {
            t.box.setScaleX(scale);
            t.box.setScaleY(scale);
            t.box.setTranslationY(ty);
        }
    }

    // -------------------------------------------------------------------- UI

    private View buildUi() {
        FrameLayout root = new FrameLayout(this);
        rootView = root;

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(0, px(22f), 0, px(16f));
        col.setClipChildren(false);
        col.setClipToPadding(false);
        root.addView(col, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        // ---- top area: greeting/clock/date on the left, theme switch on the right
        FrameLayout top = new FrameLayout(this);
        top.setClipChildren(false);
        topAreaView = top;

        LinearLayout hero = new LinearLayout(this);
        hero.setOrientation(LinearLayout.VERTICAL);
        hero.setClipChildren(false);
        heroView = hero;

        LinearLayout greetRow = new LinearLayout(this);
        greetRow.setOrientation(LinearLayout.HORIZONTAL);
        greetRow.setGravity(Gravity.CENTER_VERTICAL);

        orbBg = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{colAccent, colAccent3, colAccent2});
        orbBg.setShape(GradientDrawable.OVAL);
        orbIcon = new ImageView(this);
        orbIcon.setImageResource(R.drawable.ic_sparkle);
        orbIcon.setScaleType(ImageView.ScaleType.FIT_CENTER);
        orbIcon.setBackground(orbBg);
        orbIcon.setPadding(px(5.5f), px(5.5f), px(5.5f), px(5.5f));
        orbIcon.setColorFilter(colOnAccent);
        int orb = px(24f);
        greetRow.addView(orbIcon, new LinearLayout.LayoutParams(orb, orb));

        greetView = new TextView(this);
        greetView.setTextSize(TypedValue.COMPLEX_UNIT_PX, px(17.5f));
        greetView.setTextColor(colTextSoft);
        greetView.setTypeface(MEDIUM);
        greetView.setIncludeFontPadding(false);
        greetView.setSingleLine(true);
        LinearLayout.LayoutParams glp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        glp.leftMargin = px(9f);
        greetRow.addView(greetView, glp);
        hero.addView(greetRow, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        clockView = new TextView(this);
        clockView.setTextSize(TypedValue.COMPLEX_UNIT_PX, px(64f));
        clockView.setTextColor(colText);
        clockView.setTypeface(BOLD);
        clockView.setIncludeFontPadding(false);
        clockView.setSingleLine(true);
        clockView.setLetterSpacing(-0.03f);
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        clp.topMargin = px(2f);
        hero.addView(clockView, clp);

        dateView = new TextView(this);
        dateView.setTextSize(TypedValue.COMPLEX_UNIT_PX, px(16f));
        dateView.setTextColor(colTextDim);
        dateView.setTypeface(MEDIUM);
        dateView.setIncludeFontPadding(false);
        dateView.setSingleLine(true);
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        dlp.topMargin = px(4f);
        hero.addView(dateView, dlp);

        FrameLayout.LayoutParams hlp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.LEFT | Gravity.TOP);
        hlp.leftMargin = px(MARGIN);
        top.addView(hero, hlp);

        buildSwitch();
        settingsButton = buildIconButton(R.drawable.ic_gear, R.string.settings, new Runnable() {
            @Override
            public void run() {
                openSettings();
            }
        });
        bellButton = buildIconButton(R.drawable.ic_bell, R.string.hint_notifications, new Runnable() {
            @Override
            public void run() {
                openNotifications();
            }
        });
        // top-right cluster: Settings, Notifications, theme switch
        LinearLayout controls = new LinearLayout(this);
        controls.setOrientation(LinearLayout.HORIZONTAL);
        controls.setGravity(Gravity.CENTER_VERTICAL);
        controls.setClipChildren(false);
        LinearLayout.LayoutParams stlp = new LinearLayout.LayoutParams(px(52f), px(52f));
        stlp.rightMargin = px(12f);
        controls.addView(settingsButton.view, stlp);
        LinearLayout.LayoutParams btlp = new LinearLayout.LayoutParams(px(52f), px(52f));
        btlp.rightMargin = px(12f);
        controls.addView(bellButton.view, btlp);
        controls.addView(switchView, new LinearLayout.LayoutParams(swW, swH));
        controlsRow = controls;
        FrameLayout.LayoutParams ctlp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.RIGHT | Gravity.TOP);
        ctlp.rightMargin = px(MARGIN);
        ctlp.topMargin = px(10f);
        top.addView(controls, ctlp);

        col.addView(top, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        col.addView(spacer(px(9f)));

        // ---- pinned apps: glass cards straight on the background, no container
        pinnedSection = new LinearLayout(this);
        pinnedSection.setOrientation(LinearLayout.VERTICAL);
        pinnedSection.setClipChildren(false);
        pinnedSection.setClipToPadding(false);
        overlinePinned = buildOverline(getString(R.string.section_pinned), OVERLINE_PINNED);
        pinnedSection.addView(overlinePinned, overlineLp());
        pinnedRow = new LinearLayout(this);
        pinnedRow.setOrientation(LinearLayout.HORIZONTAL);
        pinnedRow.setClipChildren(false);
        pinnedRow.setClipToPadding(false);
        pinnedRow.setFocusable(false);
        pinnedSection.addView(pinnedRow, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        LinearLayout.LayoutParams pslp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        pslp.leftMargin = px(MARGIN);
        pslp.rightMargin = px(MARGIN);
        pslp.bottomMargin = px(7f);
        col.addView(pinnedSection, pslp);

        // ---- applications: one glass tray with a 2x5 grid of frameless cells
        appsSection = new LinearLayout(this);
        appsSection.setOrientation(LinearLayout.VERTICAL);
        appsSection.setClipChildren(false);
        appsSection.setClipToPadding(false);
        overlineApps = buildOverline(getString(R.string.section_apps), OVERLINE_APPS);
        appsSection.addView(overlineApps, overlineLp());
        appsBox = new LinearLayout(this);
        appsBox.setOrientation(LinearLayout.VERTICAL);
        appsBox.setClipChildren(false);
        appsBox.setClipToPadding(false);
        appsBox.setPadding(px(BOX_PAD), px(BOX_PAD), px(BOX_PAD), px(BOX_PAD));
        appsPanelBg = panelBg();
        appsBox.setBackground(appsPanelBg);
        appsBox.setElevation(px(2f));
        appsSection.addView(appsBox, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        gridRow1 = new LinearLayout(this);
        gridRow1.setOrientation(LinearLayout.HORIZONTAL);
        gridRow1.setClipChildren(false);
        gridRow1.setClipToPadding(false);
        gridRow1.setFocusable(false);
        appsBox.addView(gridRow1, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        gridRow2 = new LinearLayout(this);
        gridRow2.setOrientation(LinearLayout.HORIZONTAL);
        gridRow2.setClipChildren(false);
        gridRow2.setClipToPadding(false);
        gridRow2.setFocusable(false);
        LinearLayout.LayoutParams g2lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        g2lp.topMargin = px(GRID_GAP);
        appsBox.addView(gridRow2, g2lp);
        LinearLayout.LayoutParams aslp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        aslp.leftMargin = px(MARGIN);
        aslp.rightMargin = px(MARGIN);
        col.addView(appsSection, aslp);

        sysSpacer = spacer(px(5f));
        col.addView(sysSpacer);

        // ---- TV inputs only (hidden when the device reports none)
        sysSection = new LinearLayout(this);
        sysSection.setOrientation(LinearLayout.VERTICAL);
        sysSection.setClipChildren(false);
        overlineSys = buildOverline(getString(R.string.section_system), OVERLINE_SYS);
        sysSection.addView(overlineSys, overlineLp());
        sysRow = new LinearLayout(this);
        sysRow.setOrientation(LinearLayout.HORIZONTAL);
        sysRow.setClipChildren(false);
        sysRow.setClipToPadding(false);
        sysRow.setFocusable(false);
        sysRow.setPadding(px(MARGIN), 0, 0, 0);
        sysSection.addView(sysRow, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        col.addView(sysSection, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        View flex = new View(this);
        col.addView(flex, new LinearLayout.LayoutParams(1, 0, 1f));

        hintDock = new LinearLayout(this);
        hintDock.setOrientation(LinearLayout.HORIZONTAL);
        hintDock.setGravity(Gravity.CENTER_VERTICAL);
        hintDock.setFocusable(false);
        LinearLayout.LayoutParams hdlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, px(HINT_H));
        hdlp.gravity = Gravity.CENTER_HORIZONTAL;
        col.addView(hintDock, hdlp);

        updateSystemSection();
        refreshHintDock();
        return root;
    }

    private LinearLayout buildOverline(String text, int which) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        if (which == OVERLINE_SYS) row.setPadding(px(MARGIN), 0, 0, 0);

        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_PX, px(14f));
        tv.setTextColor(colTextDim);
        tv.setTypeface(MEDIUM);
        tv.setIncludeFontPadding(false);
        tv.setSingleLine(true);
        row.addView(tv, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        if (which == OVERLINE_PINNED) {
            overlinePinnedText = tv;
        } else if (which == OVERLINE_APPS) {
            overlineAppsText = tv;
        } else {
            overlineSysText = tv;
        }
        return row;
    }

    private LinearLayout.LayoutParams overlineLp() {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = px(8f);
        return lp;
    }

    private void buildSwitch() {
        swW = px(SW_W);
        swH = px(SW_H);
        swPad = px(SW_PAD);
        swKnobW = px(SW_KNOB_W);
        swKnobH = px(SW_KNOB_H);
        swTravel = swW - swKnobW - 2 * swPad;

        FrameLayout sw = new FrameLayout(this);
        sw.setFocusable(true);
        sw.setFocusableInTouchMode(false);
        sw.setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);
        sw.setClipChildren(false);
        switchView = sw;

        View track = new View(this);
        trackBg = new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[]{colGlassTop, colGlass});
        trackBg.setCornerRadius(swH / 2f);
        trackBg.setStroke(px(1f), colGlassBorder);
        track.setBackground(trackBg);
        sw.addView(track, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        knob = new View(this);
        knobBg = new GradientDrawable();
        knobBg.setShape(GradientDrawable.OVAL);
        knobBg.setColor(colAccent);
        knob.setBackground(knobBg);
        knob.setElevation(px(2f));
        FrameLayout.LayoutParams klp = new FrameLayout.LayoutParams(swKnobW, swKnobH);
        klp.leftMargin = swPad;
        klp.topMargin = (swH - swKnobH) / 2;
        sw.addView(knob, klp);

        int is = px(SW_ICON);
        float half = (swW - 2f * swPad) / 2f;
        sunIcon = new ImageView(this);
        sunIcon.setImageResource(R.drawable.ic_sun);
        sunIcon.setScaleType(ImageView.ScaleType.FIT_CENTER);
        FrameLayout.LayoutParams slp = new FrameLayout.LayoutParams(is, is);
        slp.leftMargin = Math.round(swPad + (half - is) / 2f);
        slp.topMargin = (swH - is) / 2;
        sw.addView(sunIcon, slp);

        moonIcon = new ImageView(this);
        moonIcon.setImageResource(R.drawable.ic_moon);
        moonIcon.setScaleType(ImageView.ScaleType.FIT_CENTER);
        FrameLayout.LayoutParams mlp = new FrameLayout.LayoutParams(is, is);
        mlp.leftMargin = Math.round(swPad + half + (half - is) / 2f);
        mlp.topMargin = (swH - is) / 2;
        sw.addView(moonIcon, mlp);
        sunIcon.setTranslationZ(px(2f));
        moonIcon.setTranslationZ(px(2f));

        sw.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                toggleTheme();
            }
        });
        // hold OK on the switch to cycle the palette
        sw.setOnLongClickListener(new View.OnLongClickListener() {
            @Override
            public boolean onLongClick(View v) {
                cyclePalette(1);
                return true;
            }
        });
        sw.setOnFocusChangeListener(new View.OnFocusChangeListener() {
            @Override
            public void onFocusChange(View v, boolean hasFocus) {
                trackBg.setStroke(px(hasFocus ? 1.5f : 1f), hasFocus ? colAccentBorder : colGlassBorder);
                refreshHintDock();
            }
        });
    }

    private void openSettings() {
        try {
            startActivity(new Intent(Settings.ACTION_SETTINGS));
        } catch (Exception ignored) {
        }
    }

    /** Round 52x52 glass button used for Settings and Notifications. */
    private IconButton buildIconButton(int iconRes, int descRes, final Runnable action) {
        final FrameLayout btn = new FrameLayout(this);
        btn.setFocusable(true);
        btn.setFocusableInTouchMode(false);
        btn.setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);
        btn.setClipChildren(false);
        btn.setContentDescription(getString(descRes));

        final GradientDrawable bg = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{colGlassTop, colGlass});
        bg.setShape(GradientDrawable.OVAL);
        bg.setStroke(px(1f), colGlassBorder);
        btn.setBackground(bg);
        btn.setElevation(px(3f));

        final ImageView icon = new ImageView(this);
        icon.setImageResource(iconRes);
        icon.setScaleType(ImageView.ScaleType.FIT_CENTER);
        icon.setColorFilter(colTextSoft);
        int is = px(22f);
        btn.addView(icon, new FrameLayout.LayoutParams(is, is, Gravity.CENTER));

        final IconButton ib = new IconButton(btn, bg, icon);
        btn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                action.run();
            }
        });
        btn.setOnFocusChangeListener(new View.OnFocusChangeListener() {
            @Override
            public void onFocusChange(View v, boolean hasFocus) {
                styleIconButton(ib, hasFocus, true);
                refreshHintDock();
            }
        });
        return ib;
    }

    private void styleIconButton(IconButton b, boolean focused, boolean animate) {
        b.bg.setColors(focused ? new int[]{colTint, colGlassStrong} : new int[]{colGlassTop, colGlass});
        b.bg.setStroke(px(focused ? 1.5f : 1f), focused ? colAccentBorder : colGlassBorder);
        b.icon.setColorFilter(focused ? colAccent : colTextSoft);
        b.view.setElevation(px(focused ? 9f : 3f));
        float s = focused ? 1.06f : 1f;
        if (animate) {
            b.view.animate().scaleX(s).scaleY(s)
                    .setStartDelay(0).setDuration(FOCUS_MS)
                    .setInterpolator(new DecelerateInterpolator()).start();
        } else {
            b.view.setScaleX(s);
            b.view.setScaleY(s);
        }
    }

    /** One-time entrance animation: hero, top buttons, cards and hint dock stagger in. */
    private void playIntro() {
        if (rootView == null) return;
        if (heroView != null) {
            heroView.setAlpha(0f);
            heroView.setTranslationY(-px(18f));
            heroView.animate().alpha(1f).translationY(0f)
                    .setDuration(420).setStartDelay(40).setInterpolator(new DecelerateInterpolator()).start();
        }
        if (controlsRow != null) {
            // fade the buttons themselves, never the row: alpha on a ViewGroup
            // renders it through a layer clipped to its bounds (eats scaled borders)
            controlsRow.setTranslationY(-px(12f));
            controlsRow.animate().translationY(0f)
                    .setDuration(380).setStartDelay(150).setInterpolator(new DecelerateInterpolator()).start();
            View[] kids = new View[]{
                    settingsButton != null ? settingsButton.view : null,
                    bellButton != null ? bellButton.view : null,
                    switchView};
            for (View k : kids) {
                if (k == null) continue;
                k.setAlpha(0f);
                k.animate().alpha(1f).setDuration(300).setStartDelay(150)
                        .setInterpolator(new DecelerateInterpolator()).start();
            }
        }
        boolean pinnedVisible = pinnedSection != null && pinnedSection.getVisibility() == View.VISIBLE;
        boolean sysVisible = sysSection != null && sysSection.getVisibility() == View.VISIBLE;
        long delay = 150;
        if (pinnedVisible && overlinePinned != null) {
            overlinePinned.setAlpha(0f);
            overlinePinned.setTranslationY(px(8f));
            overlinePinned.animate().alpha(1f).translationY(0f)
                    .setDuration(280).setStartDelay(delay).setInterpolator(new DecelerateInterpolator()).start();
        }
        if (overlineApps != null) {
            overlineApps.setAlpha(0f);
            overlineApps.setTranslationY(px(8f));
            overlineApps.animate().alpha(1f).translationY(0f)
                    .setDuration(300).setStartDelay(delay + 50).setInterpolator(new DecelerateInterpolator()).start();
        }
        delay += 90;
        int i = 0;
        long last = delay;
        for (Tile t : tiles) {
            if (!t.app) continue;
            long d = delay + i * 34L;
            // translate the box, fade only the card (and the pinned pill): a box
            // with alpha < 1 would be clipped to its bounds while animating
            t.box.setTranslationY(px(14f));
            t.box.animate().translationY(0f)
                    .setDuration(340).setStartDelay(d).setInterpolator(new DecelerateInterpolator()).start();
            t.card.setAlpha(0f);
            t.card.animate().alpha(1f).setDuration(300).setStartDelay(d)
                    .setInterpolator(new DecelerateInterpolator()).start();
            if (t.labelBg != null) {
                t.label.setAlpha(0f);
                t.label.animate().alpha(1f).setDuration(300).setStartDelay(d)
                        .setInterpolator(new DecelerateInterpolator()).start();
            }
            last = d;
            i++;
        }
        long sysDelay = last + 70;
        if (sysVisible) {
            if (overlineSys != null) {
                overlineSys.setAlpha(0f);
                overlineSys.setTranslationY(px(8f));
                overlineSys.animate().alpha(1f).translationY(0f)
                        .setDuration(300).setStartDelay(sysDelay).setInterpolator(new DecelerateInterpolator()).start();
            }
            sysDelay += 50;
            int j = 0;
            for (Tile t : tiles) {
                if (t.app) continue;
                t.box.setAlpha(0f);
                t.box.animate().alpha(1f).setDuration(320)
                        .setStartDelay(sysDelay + j * 42L).setInterpolator(new DecelerateInterpolator()).start();
                j++;
            }
            sysDelay += j * 42L + 40;
        }
        if (hintDock != null) {
            hintDock.setAlpha(0f);
            hintDock.setTranslationY(px(16f));
            hintDock.animate().alpha(1f).translationY(0f)
                    .setDuration(380).setStartDelay(Math.max(delay + 160, sysDelay))
                    .setInterpolator(new DecelerateInterpolator()).start();
        }
    }

    private View spacer(int h) {
        View v = new View(this);
        v.setLayoutParams(new LinearLayout.LayoutParams(1, h));
        return v;
    }

    private int px(float designPx) {
        return Math.round(designPx * pxScale);
    }

    // -------------------------------------------------------- hint dock

    private void refreshHintDock() {
        if (hintDock == null) return;
        hintDock.removeAllViews();
        GradientDrawable bg = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{colGlassTop, colGlass});
        bg.setCornerRadius(px(HINT_H) / 2f);
        bg.setStroke(px(1f), colGlassBorder);
        hintDock.setBackground(bg);
        hintDock.setPadding(px(22f), 0, px(22f), 0);
        hintDock.setElevation(px(3f));

        if (dockOverlay != null) {
            addHint("\u25C0 \u25B6 \u25B2 \u25BC", R.string.hint_move_around);
            addHint("OK", R.string.hint_open);
            addHint(getString(R.string.hint_back_key), R.string.hint_close);
        } else if (notifOverlay != null) {
            if (notifNeedsAccess) {
                addHint("OK", R.string.hint_grant_access);
                addHint(getString(R.string.hint_back_key), R.string.hint_close);
            } else if (notifItems.isEmpty()) {
                addHint("OK", R.string.hint_close);
                addHint(getString(R.string.hint_back_key), R.string.hint_close);
            } else if (notifIndex >= notifItems.size()) {
                addHint("\u25B2 \u25BC", R.string.hint_pick);
                addHint("OK", R.string.notif_clear_all);
                addHint(getString(R.string.hint_back_key), R.string.hint_close);
            } else {
                addHint("\u25B2 \u25BC", R.string.hint_pick);
                addHint("OK", R.string.hint_open);
                addHint(getString(R.string.key_hold_ok), R.string.hint_delete_one);
                addHint(getString(R.string.hint_back_key), R.string.hint_close);
            }
        } else if (menuOverlay != null) {
            addHint("\u25B2 \u25BC", R.string.hint_pick);
            addHint("OK", R.string.hint_accept);
            addHint(getString(R.string.hint_back_key), R.string.hint_close);
        } else if (movePkg != null) {
            addHint("\u25C0 \u25B6", R.string.hint_move_action);
            addHint("OK", R.string.hint_drop);
            addHint(getString(R.string.hint_back_key), R.string.hint_cancel);
        } else if (settingsButton != null && settingsButton.view.isFocused()) {
            addHint("OK", R.string.hint_open_settings);
            addHint("\u25C0 \u25B6", R.string.hint_navigate);
            addHint("\u25BC", R.string.hint_back_apps);
        } else if (bellButton != null && bellButton.view.isFocused()) {
            addHint("OK", R.string.hint_notifications);
            addHint("\u25C0 \u25B6", R.string.hint_navigate);
            addHint("\u25BC", R.string.hint_back_apps);
        } else if (switchView != null && switchView.isFocused()) {
            addHint("OK", R.string.hint_theme);
            addHint(getString(R.string.key_hold_ok), R.string.hint_palette);
            addHint("\u25C0 \u25B6", R.string.hint_navigate);
            addHint("\u25BC", R.string.hint_back_apps);
        } else {
            addHint("OK", R.string.hint_open);
            addHint("\u25C0 \u25B6", R.string.hint_navigate);
            addHint("\u25B2 \u25BC", R.string.hint_row);
            if (!sysHasFocus()) addHint(getString(R.string.key_hold_ok), R.string.hint_options);
            addHint("\u2302", R.string.hint_home);
        }
    }

    private boolean sysHasFocus() {
        for (Tile t : tiles) {
            if (!t.app && t.box.isFocused()) return true;
        }
        return false;
    }

    private void addHint(String key, int labelRes) {
        boolean first = hintDock.getChildCount() == 0;

        TextView k = new TextView(this);
        k.setText(key);
        k.setTextSize(TypedValue.COMPLEX_UNIT_PX, px(12.5f));
        k.setTypeface(BOLD);
        k.setGravity(Gravity.CENTER);
        k.setIncludeFontPadding(false);
        k.setSingleLine(true);
        k.setMinWidth(px(26f));
        k.setPadding(px(8f), 0, px(8f), 0);
        GradientDrawable kb = new GradientDrawable();
        kb.setCornerRadius(px(9f));
        kb.setColor(colKeyBg);
        kb.setStroke(px(1f), colKeyBorder);
        k.setBackground(kb);
        k.setTextColor(colTextSoft);
        LinearLayout.LayoutParams klp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, px(26f));
        if (!first) klp.leftMargin = px(20f);
        hintDock.addView(k, klp);

        TextView l = new TextView(this);
        l.setText(labelRes);
        l.setTextSize(TypedValue.COMPLEX_UNIT_PX, px(14.5f));
        l.setTypeface(MEDIUM);
        l.setIncludeFontPadding(false);
        l.setSingleLine(true);
        l.setTextColor(colTextDim);
        LinearLayout.LayoutParams llp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        llp.leftMargin = px(7f);
        hintDock.addView(l, llp);
    }

    // ------------------------------------------------------------ dimming

    /**
     * Overlays dim the home behind them with their scrim only. We deliberately
     * do not animate View alpha on the tiles: a ViewGroup with alpha < 1 is
     * rendered through a layer clipped to its bounds, which ate the border of
     * the scaled/lifted focused card (and of the move arrows) while the dim
     * animation ran.
     */
    private void updateDim() {
    }

    /** The "System & inputs" section only exists while there are input pills. */
    private void updateSystemSection() {
        boolean show = sysRow != null && sysRow.getChildCount() > 0;
        int v = show ? View.VISIBLE : View.GONE;
        if (sysSpacer != null) sysSpacer.setVisibility(v);
        if (sysSection != null) sysSection.setVisibility(v);
    }

    // --------------------------------------------------------------- clock

    private void updateClock() {
        Date now = new Date();
        String time = DateFormat.getTimeFormat(this).format(now);
        SpannableStringBuilder sb = new SpannableStringBuilder();
        int sp = -1;
        for (int i = 0; i < time.length(); i++) {
            if (isTimeSpace(time.charAt(i))) {
                sp = i;
                break;
            }
        }
        if (sp > 0) {
            int j = sp + 1;
            while (j < time.length() && isTimeSpace(time.charAt(j))) j++;
            sb.append(time, 0, sp);
            if (j < time.length()) {
                sb.append(' ');
                int start = sb.length();
                sb.append(time, j, time.length());
                // the AM/PM suffix is smaller and dimmer, like in the mockup
                sb.setSpan(new RelativeSizeSpan(0.30f), start, sb.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                sb.setSpan(new ForegroundColorSpan(colTextDim), start, sb.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            }
        } else {
            sb.append(time);
        }
        if (clockView != null) clockView.setText(sb);
        if (dateView != null) {
            try {
                String pattern = DateFormat.getBestDateTimePattern(Locale.getDefault(), "EEEEdMMMM");
                dateView.setText(new SimpleDateFormat(pattern, Locale.getDefault()).format(now));
            } catch (Exception e) {
                dateView.setText("");
            }
        }
        if (greetView != null) {
            int hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY);
            greetView.setText(hour < 12 ? R.string.greet_morning
                    : hour < 19 ? R.string.greet_afternoon : R.string.greet_evening);
        }
    }

    // ---------------------------------------------------------------- cards

    private int pinnedCellWidth() {
        return (px(1280f - 2f * MARGIN) - (PINNED_MAX - 1) * px(PINNED_GAP)) / PINNED_MAX;
    }

    private int gridCellWidth() {
        return (px(1280f - 2f * MARGIN) - 2 * px(BOX_PAD) - (APP_COLS - 1) * px(GRID_GAP)) / APP_COLS;
    }

    private int dockCellWidth() {
        return (px(DOCK_W) - 2 * px(DOCK_PAD) - 2 * px(DOCK_CELL_PAD)
                - (APP_COLS - 1) * px(GRID_GAP)) / APP_COLS;
    }

    private GradientDrawable panelBg() {
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{colGlassTop, colGlass});
        g.setCornerRadius(px(34f));
        g.setStroke(px(1f), colGlassBorder);
        return g;
    }

    private void applyPanelBg(GradientDrawable g) {
        if (g == null) return;
        g.setColors(new int[]{colGlassTop, colGlass});
        g.setStroke(px(1f), colGlassBorder);
    }

    /** Nearly opaque frosted panel for the overlays, so content behind does not bleed through. */
    private GradientDrawable overlayPanelBg() {
        GradientDrawable g = new GradientDrawable();
        g.setColor(colPanelBg);
        g.setCornerRadius(px(MENU_R));
        g.setStroke(px(1f), colGlassBorderStrong);
        return g;
    }

    private ImageView makeMoveArrow(int iconRes) {
        int a = px(ARROW);
        ImageView v = new ImageView(this);
        v.setImageResource(iconRes);
        v.setScaleType(ImageView.ScaleType.FIT_CENTER);
        v.setColorFilter(colOnAccent);
        GradientDrawable abg = new GradientDrawable();
        abg.setShape(GradientDrawable.OVAL);
        abg.setColor(colAccent);
        abg.setStroke(px(3f), colGlassBorder);
        v.setBackground(abg);
        int pad = px(9f);
        v.setPadding(pad, pad, pad, pad);
        v.setElevation(px(8f));
        return v;
    }

    private void animateArrowIn(View v) {
        v.setScaleX(0.4f);
        v.setScaleY(0.4f);
        v.setAlpha(0f);
        v.animate().scaleX(1f).scaleY(1f).alpha(1f)
                .setDuration(220).setStartDelay(50)
                .setInterpolator(new OvershootInterpolator(1.6f)).start();
    }

    /**
     * Pinned app: a glass card with the icon centered and an accent label pill
     * below, directly over the aurora background (no container box).
     */
    private View buildPinnedTile(final Item it, final int cellW) {
        final LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER_HORIZONTAL);
        box.setClipChildren(false);
        box.setClipToPadding(false);

        FrameLayout wrap = new FrameLayout(this);
        wrap.setClipChildren(false);
        wrap.setClipToPadding(false);

        final FrameLayout card = new FrameLayout(this);
        card.setClipToPadding(false);
        final GradientDrawable bg = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{colGlassTop, colGlass});
        bg.setCornerRadius(px(PINNED_R));
        bg.setStroke(px(1f), colGlassBorder);
        card.setBackground(bg);
        card.setElevation(px(2f));

        ImageView iconView = new ImageView(this);
        iconView.setScaleType(ImageView.ScaleType.FIT_CENTER);
        Drawable icon = loadIcon(it.pkg);
        if (icon != null) {
            iconView.setImageDrawable(icon);
        } else {
            iconView.setImageResource(R.drawable.ic_apps);
            iconView.setColorFilter(colTextDim);
        }
        card.addView(iconView, new FrameLayout.LayoutParams(px(PINNED_ICON), px(PINNED_ICON), Gravity.CENTER));
        wrap.addView(card, new FrameLayout.LayoutParams(cellW, px(PINNED_H), Gravity.CENTER));

        if (it.pkg.equals(movePkg)) {
            int a = px(ARROW);
            ImageView left = makeMoveArrow(R.drawable.ic_chevron_left);
            FrameLayout.LayoutParams llp = new FrameLayout.LayoutParams(a, a,
                    Gravity.START | Gravity.CENTER_VERTICAL);
            llp.leftMargin = -a / 2;
            wrap.addView(left, llp);
            ImageView right = makeMoveArrow(R.drawable.ic_chevron_right);
            FrameLayout.LayoutParams rlp = new FrameLayout.LayoutParams(a, a,
                    Gravity.END | Gravity.CENTER_VERTICAL);
            rlp.rightMargin = -a / 2;
            wrap.addView(right, rlp);
            animateArrowIn(left);
            animateArrowIn(right);
        }
        box.addView(wrap, new LinearLayout.LayoutParams(cellW, px(PINNED_H)));

        final TextView label = new TextView(this);
        label.setText(it.label);
        label.setTextSize(TypedValue.COMPLEX_UNIT_PX, px(15f));
        label.setTextColor(colTextSoft);
        label.setTypeface(MEDIUM);
        label.setSingleLine(true);
        label.setEllipsize(TextUtils.TruncateAt.END);
        label.setGravity(Gravity.CENTER);
        label.setIncludeFontPadding(false);
        label.setMaxWidth(cellW);
        final GradientDrawable labelBg = new GradientDrawable();
        labelBg.setCornerRadius(px(15f));
        labelBg.setColor(Color.TRANSPARENT);
        label.setBackground(labelBg);
        label.setPadding(px(14f), px(3.5f), px(14f), px(4.5f));
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tlp.topMargin = px(PINNED_LABEL_MT);
        tlp.gravity = Gravity.CENTER_HORIZONTAL;
        box.addView(label, tlp);

        final Tile tile = new Tile(box, card, bg, label, labelBg, null, null, true,
                it.pkg, it.label, TILE_PINNED);
        tiles.add(tile);

        box.setFocusable(true);
        box.setFocusableInTouchMode(false);
        box.setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);
        box.setContentDescription(it.label);
        box.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                launch(it.pkg);
            }
        });
        box.setOnLongClickListener(new View.OnLongClickListener() {
            @Override
            public boolean onLongClick(View v) {
                openTileMenu(it.pkg, it.label, card);
                return true;
            }
        });
        box.setOnFocusChangeListener(new View.OnFocusChangeListener() {
            @Override
            public void onFocusChange(View v, boolean hasFocus) {
                if (hasFocus) lastFocusedPkg = it.pkg;
                styleAppTile(tile, hasFocus, true);
                refreshHintDock();
            }
        });
        return box;
    }

    /**
     * Frameless cell for the 2x5 tray and the all-apps dock: icon + label are
     * painted straight on the glass tray; focus paints a tinted glass highlight.
     */
    private View buildGridCell(final String label, final String pkg, Drawable icon,
                               final boolean isDock, final int cellW,
                               final boolean register, final boolean allowMenu,
                               final Runnable action) {
        final FrameLayout box = new FrameLayout(this);
        box.setClipChildren(false);
        box.setClipToPadding(false);

        final FrameLayout card = new FrameLayout(this);
        card.setClipToPadding(false);
        final GradientDrawable bg = new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[]{
                isDock ? withAlpha(colAccent, .22f) : Color.TRANSPARENT,
                isDock ? withAlpha(colAccent, .08f) : Color.TRANSPARENT});
        bg.setCornerRadius(px(GRID_R));
        bg.setStroke(px(1f), isDock ? withAlpha(colAccent, .45f) : Color.TRANSPARENT);
        card.setBackground(bg);
        box.addView(card, new FrameLayout.LayoutParams(cellW, px(GRID_H)));

        ImageView iconView = new ImageView(this);
        iconView.setScaleType(ImageView.ScaleType.FIT_CENTER);
        if (isDock) {
            iconView.setImageResource(R.drawable.ic_apps);
            iconView.setColorFilter(colAccent);
        } else if (icon != null) {
            iconView.setImageDrawable(icon);
        } else {
            iconView.setImageResource(R.drawable.ic_apps);
            iconView.setColorFilter(colTextDim);
        }
        FrameLayout.LayoutParams ilp = new FrameLayout.LayoutParams(px(GRID_ICON), px(GRID_ICON),
                Gravity.TOP | Gravity.CENTER_HORIZONTAL);
        ilp.topMargin = px(GRID_ICON_TOP);
        card.addView(iconView, ilp);

        final TextView text = new TextView(this);
        text.setText(label);
        text.setTextSize(TypedValue.COMPLEX_UNIT_PX, px(13f));
        text.setTextColor(colTextSoft);
        text.setTypeface(MEDIUM);
        text.setSingleLine(true);
        text.setEllipsize(TextUtils.TruncateAt.END);
        text.setGravity(Gravity.CENTER);
        text.setIncludeFontPadding(false);
        FrameLayout.LayoutParams tlp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        tlp.leftMargin = px(10f);
        tlp.rightMargin = px(10f);
        tlp.bottomMargin = px(GRID_LABEL_BOTTOM);
        card.addView(text, tlp);

        final String tilePkg = isDock ? DOCK_PKG : pkg;
        final int kind = isDock ? TILE_DOCK : TILE_CELL;
        boolean moving = register && !isDock && pkg != null && pkg.equals(movePkg);
        if (moving) {
            int a = px(ARROW);
            ImageView left = makeMoveArrow(R.drawable.ic_chevron_left);
            FrameLayout.LayoutParams llp = new FrameLayout.LayoutParams(a, a,
                    Gravity.START | Gravity.CENTER_VERTICAL);
            llp.leftMargin = -a / 2;
            box.addView(left, llp);
            ImageView right = makeMoveArrow(R.drawable.ic_chevron_right);
            FrameLayout.LayoutParams rlp = new FrameLayout.LayoutParams(a, a,
                    Gravity.END | Gravity.CENTER_VERTICAL);
            rlp.rightMargin = -a / 2;
            box.addView(right, rlp);
            animateArrowIn(left);
            animateArrowIn(right);
        }

        final Tile tile = new Tile(box, card, bg, text, null, null, null, true, tilePkg, label, kind);
        if (register) tiles.add(tile);

        box.setFocusable(true);
        box.setFocusableInTouchMode(false);
        box.setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);
        box.setContentDescription(label);
        box.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                action.run();
            }
        });
        if (allowMenu && pkg != null) {
            box.setOnLongClickListener(new View.OnLongClickListener() {
                @Override
                public boolean onLongClick(View v) {
                    openTileMenu(pkg, label, card);
                    return true;
                }
            });
        }
        box.setOnFocusChangeListener(new View.OnFocusChangeListener() {
            @Override
            public void onFocusChange(View v, boolean hasFocus) {
                if (hasFocus && register) lastFocusedPkg = tilePkg;
                styleAppTile(tile, hasFocus, true);
                if (register) refreshHintDock();
            }
        });
        return box;
    }

    private void addPinnedCell(LinearLayout row, View cell, int col, int cellW) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(cellW,
                cell == null ? px(PINNED_TILE_H) : ViewGroup.LayoutParams.WRAP_CONTENT);
        if (col < PINNED_MAX - 1) lp.rightMargin = px(PINNED_GAP);
        row.addView(cell != null ? cell : new View(this), lp);
    }

    private void addGridCell(LinearLayout row, View cell, int col, int cellW) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(cellW, px(GRID_H));
        if (col < APP_COLS - 1) lp.rightMargin = px(GRID_GAP);
        row.addView(cell != null ? cell : new View(this), lp);
    }

    private void addSysTile(String label, int iconRes, final Runnable action) {
        final LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.HORIZONTAL);
        box.setGravity(Gravity.CENTER_VERTICAL);
        box.setFocusable(true);
        box.setFocusableInTouchMode(false);
        box.setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);
        box.setClipChildren(false);
        box.setPadding(px(8f), 0, px(18f), 0);

        final GradientDrawable bg = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{colGlassTop, colGlass});
        bg.setCornerRadius(px(SYS_R));
        bg.setStroke(px(1f), colGlassBorder);
        box.setBackground(bg);
        box.setElevation(px(3f));

        FrameLayout iconWrap = new FrameLayout(this);
        final GradientDrawable iconBg = new GradientDrawable();
        iconBg.setColor(colAccentSoft);
        iconBg.setCornerRadius(px(SYS_ICON_BOX_R));
        iconWrap.setBackground(iconBg);

        final ImageView icon = new ImageView(this);
        icon.setImageResource(iconRes);
        icon.setScaleType(ImageView.ScaleType.FIT_CENTER);
        int ip = Math.round((SYS_ICON_BOX - SYS_ICON) / 2f);
        icon.setPadding(px(ip), px(ip), px(ip), px(ip));
        icon.setColorFilter(colTextSoft);
        iconWrap.addView(icon, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        box.addView(iconWrap, new LinearLayout.LayoutParams(px(SYS_ICON_BOX), px(SYS_ICON_BOX)));

        final TextView text = new TextView(this);
        text.setText(label);
        text.setTextSize(TypedValue.COMPLEX_UNIT_PX, px(14.5f));
        text.setTextColor(colTextSoft);
        text.setTypeface(MEDIUM);
        text.setSingleLine(true);
        text.setEllipsize(TextUtils.TruncateAt.END);
        text.setIncludeFontPadding(false);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tlp.leftMargin = px(SYS_ICON_GAP);
        box.addView(text, tlp);

        final Tile tile = new Tile(box, box, bg, text, null, icon, iconBg, false, null, label, -1);
        tiles.add(tile);

        box.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                action.run();
            }
        });
        box.setOnFocusChangeListener(new View.OnFocusChangeListener() {
            @Override
            public void onFocusChange(View v, boolean hasFocus) {
                styleSysTile(tile, hasFocus, true);
                refreshHintDock();
            }
        });

        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, px(SYS_H));
        lp.rightMargin = px(SYS_GAP);
        sysRow.addView(box, lp);
    }

    private View findAppTileView(String pkg) {
        if (pkg == null) return null;
        for (Tile t : tiles) {
            if (t.app && pkg.equals(t.pkg)) return t.box;
        }
        return null;
    }

    private View firstAppTileView() {
        for (Tile t : tiles) {
            if (t.app) return t.box;
        }
        return null;
    }

    private String pkgOfFocusedView(View v) {
        if (v == null) return null;
        for (Tile t : tiles) {
            if (t.app && t.box == v) return t.pkg;
        }
        return null;
    }

    private void restoreFocus() {
        restoreFocusTo(lastFocusedPkg, 0);
    }

    private void restoreFocusTo(String pkg, int fallback) {
        View v = findAppTileView(pkg);
        if (v == null) v = firstAppTileView();
        if (v != null) {
            v.requestFocus();
        } else if (sysRow != null && sysRow.getChildCount() > 0) {
            sysRow.getChildAt(0).requestFocus();
        }
    }

    // ------------------------------------------------------------- all-apps dock

    /** Overlay with every installed app in a 5-column scrollable glass grid. */
    private void openDock() {
        if (rootView == null || dockOverlay != null) return;
        if (menuOverlay != null) closeMenuImmediate();
        if (notifOverlay != null) closeNotifications();
        if (movePkg != null) endMove(true);
        flushClosingOverlays();

        final FrameLayout overlay = new FrameLayout(this);
        overlay.setBackgroundColor(colScrim);
        overlay.setClickable(true);
        overlay.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                closeDockAnimated();
            }
        });
        dockOverlay = overlay;

        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setBackground(overlayPanelBg());
        panel.setElevation(px(18f));
        panel.setPadding(px(DOCK_PAD), px(14f), px(DOCK_PAD), px(DOCK_PAD));
        panel.setClickable(true);

        LinearLayout titleRow = new LinearLayout(this);
        titleRow.setOrientation(LinearLayout.HORIZONTAL);
        titleRow.setGravity(Gravity.CENTER_VERTICAL);
        titleRow.setPadding(px(8f), 0, px(8f), px(10f));
        ImageView titleIcon = new ImageView(this);
        titleIcon.setImageResource(R.drawable.ic_apps);
        titleIcon.setColorFilter(colAccent);
        LinearLayout.LayoutParams tilp = new LinearLayout.LayoutParams(px(22f), px(22f));
        tilp.rightMargin = px(9f);
        titleRow.addView(titleIcon, tilp);
        TextView title = new TextView(this);
        title.setText(R.string.dock_title);
        title.setTextSize(TypedValue.COMPLEX_UNIT_PX, px(17f));
        title.setTextColor(colText);
        title.setTypeface(BOLD);
        title.setIncludeFontPadding(false);
        title.setSingleLine(true);
        titleRow.addView(title, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView count = new TextView(this);
        count.setText(getString(R.string.dock_count, displayedItems.size()));
        count.setTextSize(TypedValue.COMPLEX_UNIT_PX, px(13.5f));
        count.setTextColor(colTextDim);
        count.setTypeface(MEDIUM);
        count.setIncludeFontPadding(false);
        titleRow.addView(count, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        panel.addView(titleRow, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        int cellW = dockCellWidth();
        dockTileViews.clear();
        LinearLayout rowsCol = new LinearLayout(this);
        rowsCol.setOrientation(LinearLayout.VERTICAL);
        // breathing room so the scaled focus highlight keeps all four borders
        rowsCol.setPadding(px(DOCK_CELL_PAD), px(DOCK_CELL_PAD), px(DOCK_CELL_PAD), px(DOCK_CELL_PAD));
        rowsCol.setClipChildren(false);
        rowsCol.setClipToPadding(false);
        final List<View> rows = new ArrayList<View>();
        int n = displayedItems.size();
        if (n == 0) {
            TextView empty = new TextView(this);
            empty.setText(R.string.dock_empty);
            empty.setTextSize(TypedValue.COMPLEX_UNIT_PX, px(15f));
            empty.setTextColor(colTextDim);
            empty.setGravity(Gravity.CENTER);
            empty.setPadding(px(8f), px(18f), px(8f), px(18f));
            rowsCol.addView(empty, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, px(GRID_H)));
        } else {
            int rowCount = (n + APP_COLS - 1) / APP_COLS;
            for (int r = 0; r < rowCount; r++) {
                LinearLayout row = new LinearLayout(this);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setClipChildren(false);
                row.setClipToPadding(false);
                row.setFocusable(false);
                for (int c = 0; c < APP_COLS; c++) {
                    int idx = r * APP_COLS + c;
                    View cell;
                    if (idx < n) {
                        final Item it = displayedItems.get(idx);
                        cell = buildGridCell(it.label, it.pkg, loadIcon(it.pkg), false, cellW,
                                false, false, new Runnable() {
                                    @Override
                                    public void run() {
                                        closeDockAnimated();
                                        launch(it.pkg);
                                    }
                                });
                        dockTileViews.add(cell);
                    } else {
                        cell = new View(this);
                    }
                    LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(cellW, px(GRID_H));
                    if (c < APP_COLS - 1) lp.rightMargin = px(GRID_GAP);
                    row.addView(cell, lp);
                }
                LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                if (r > 0) rlp.topMargin = px(GRID_GAP);
                rowsCol.addView(row, rlp);
                rows.add(row);
            }
        }

        ScrollView sv = new ScrollView(this);
        sv.setVerticalScrollBarEnabled(false);
        sv.setFillViewport(false);
        sv.setClipChildren(false);
        sv.setClipToPadding(false);
        sv.setFocusable(false);
        sv.addView(rowsCol, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        int rowCount = Math.max(1, (n + APP_COLS - 1) / APP_COLS);
        int estH = rowCount * px(GRID_H) + Math.max(0, rowCount - 1) * px(GRID_GAP)
                + 2 * px(DOCK_CELL_PAD);
        int svH = Math.min(estH, px(DOCK_MAX_SCROLL_H) + 2 * px(DOCK_CELL_PAD));
        panel.addView(sv, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, svH));

        dockPanel = panel;
        // centered both horizontally and vertically
        FrameLayout.LayoutParams plp = new FrameLayout.LayoutParams(px(DOCK_W),
                ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER);
        overlay.addView(panel, plp);
        rootView.addView(overlay, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        overlay.setAlpha(0f);
        overlay.animate().alpha(1f).setDuration(180).setInterpolator(new DecelerateInterpolator()).start();
        panel.setAlpha(0f);
        panel.setScaleX(0.94f);
        panel.setScaleY(0.94f);
        panel.setTranslationY(-px(16f));
        panel.animate().alpha(1f).scaleX(1f).scaleY(1f).translationY(0f)
                .setDuration(300).setInterpolator(new OvershootInterpolator(1.1f)).start();
        // Only translate the rows (the panel already fades in): alpha on a row
        // would render it through a layer clipped to the row bounds and eat the
        // border of the focused cell highlight while the dock is opening.
        for (int i = 0; i < rows.size(); i++) {
            View row = rows.get(i);
            row.setTranslationY(px(10f));
            row.animate().translationY(0f)
                    .setDuration(260).setStartDelay(70 + i * 40L)
                    .setInterpolator(new DecelerateInterpolator()).start();
        }

        if (!dockTileViews.isEmpty()) dockTileViews.get(0).requestFocus();
        refreshHintDock();
        updateDim();
    }

    private void moveDockFocus(int dx, int dy) {
        if (dockOverlay == null || dockTileViews.isEmpty()) return;
        View cur = getCurrentFocus();
        int idx = dockTileViews.indexOf(cur);
        if (idx < 0) idx = 0;
        int col = idx % APP_COLS;
        int target = idx;
        if (dx != 0) {
            int nc = Math.max(0, Math.min(APP_COLS - 1, col + dx));
            target = idx - col + nc;
        } else if (dy != 0) {
            target = idx + dy * APP_COLS;
        }
        if (target >= 0 && target < dockTileViews.size()) {
            dockTileViews.get(target).requestFocus();
        }
    }

    private void resetDockState() {
        dockOverlay = null;
        dockPanel = null;
        dockTileViews.clear();
    }

    private void closeDockAnimated() {
        final FrameLayout overlay = dockOverlay;
        if (overlay == null) return;
        final View panel = dockPanel;
        overlay.setClickable(false);
        resetDockState();
        closingDockOverlay = overlay;
        restoreFocus();
        if (panel != null) {
            panel.animate().alpha(0f).scaleX(0.95f).scaleY(0.95f).translationY(-px(12f))
                    .setDuration(150).setInterpolator(new DecelerateInterpolator()).start();
        }
        overlay.animate().alpha(0f).setDuration(170).setInterpolator(new DecelerateInterpolator())
                .withEndAction(new Runnable() {
                    @Override
                    public void run() {
                        if (rootView != null) rootView.removeView(overlay);
                        if (closingDockOverlay == overlay) closingDockOverlay = null;
                    }
                }).start();
        refreshHintDock();
        updateDim();
    }

    private void closeDockImmediate() {
        if (dockOverlay != null && rootView != null) {
            rootView.removeView(dockOverlay);
        }
        resetDockState();
        if (closingDockOverlay != null && rootView != null) {
            rootView.removeView(closingDockOverlay);
        }
        closingDockOverlay = null;
        restoreFocus();
        refreshHintDock();
        updateDim();
    }

    // -------------------------------------------------------- notifications

    private boolean hasNotificationAccess() {
        try {
            NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
            ComponentName cn = new ComponentName(this, TvHomeNotificationListener.class);
            return nm != null && nm.isNotificationListenerAccessGranted(cn);
        } catch (Exception e) {
            return false;
        }
    }

    private void requestNotificationRebindIfNeeded() {
        try {
            if (hasNotificationAccess() && !TvHomeNotificationListener.isConnected()) {
                NotificationListenerService.requestRebind(
                        new ComponentName(this, TvHomeNotificationListener.class));
            }
        } catch (Exception ignored) {
        }
    }

    private void openNotificationAccessSettings() {
        try {
            Intent i = new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS);
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(i);
        } catch (Exception e) {
            try {
                startActivity(new Intent(Settings.ACTION_SETTINGS));
            } catch (Exception ignored) {
            }
        }
    }

    /**
     * Google TV has no notification shade a third-party launcher can expand
     * (StatusBarManager.expandNotificationsPanel is a no-op there), so the bell
     * opens this glass panel backed by TvHomeNotificationListener.
     */
    private void openNotifications() {
        if (rootView == null || notifOverlay != null) return;
        if (menuOverlay != null) closeMenuImmediate();
        if (movePkg != null) endMove(true);
        flushClosingOverlays();

        boolean access = hasNotificationAccess();
        if (access) requestNotificationRebindIfNeeded();
        notifNeedsAccess = !access;
        notifItems.clear();
        notifHidden = 0;
        notifIndex = 0;
        cancelNotifHold();
        if (access) {
            List<TvHomeNotificationListener.Entry> all = TvHomeNotificationListener.snapshot();
            final int maxShown = 4;
            int shown = Math.min(all.size(), maxShown);
            for (int i = 0; i < shown; i++) notifItems.add(all.get(i));
            notifHidden = Math.max(0, all.size() - shown);
        }
        renderNotifOverlay(true);
    }

    private void flushClosingOverlays() {
        if (closingMenuOverlay != null && rootView != null) {
            rootView.removeView(closingMenuOverlay);
        }
        closingMenuOverlay = null;
        if (closingNotifOverlay != null && rootView != null) {
            rootView.removeView(closingNotifOverlay);
        }
        closingNotifOverlay = null;
        if (closingDockOverlay != null && rootView != null) {
            rootView.removeView(closingDockOverlay);
        }
        closingDockOverlay = null;
    }

    /** Draws (or redraws) the notification panel for the current notifItems. */
    private void renderNotifOverlay(boolean animateIn) {
        if (rootView == null) return;
        boolean freshOverlay = false;
        if (notifOverlay == null) {
            FrameLayout overlay = new FrameLayout(this);
            overlay.setBackgroundColor(colScrim);
            overlay.setClickable(true);
            overlay.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    closeNotificationsAnimated();
                }
            });
            notifOverlay = overlay;
            freshOverlay = true;
        } else {
            notifOverlay.removeAllViews();
        }
        notifRows.clear();
        notifRowBgs.clear();
        notifClearView = null;
        notifClearBg = null;
        notifClearIcon = null;
        notifClearText = null;
        notifPanel = null;

        LinearLayout panel = buildNotificationPanel();
        notifPanel = panel;
        FrameLayout.LayoutParams plp = new FrameLayout.LayoutParams(px(470f),
                ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.END | Gravity.TOP);
        plp.rightMargin = px(MARGIN);
        plp.topMargin = px(36f + 10f + SW_H + 14f);
        notifOverlay.addView(panel, plp);

        if (notifOverlay.getParent() == null) {
            rootView.addView(notifOverlay, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        } else if (freshOverlay) {
            rootView.bringChildToFront(notifOverlay);
        }
        applyNotifSelection();

        if (animateIn) {
            panel.setPivotX(px(470f) / 2f);
            panel.setPivotY(0f);
            panel.setAlpha(0f);
            panel.setScaleX(0.92f);
            panel.setScaleY(0.92f);
            panel.setTranslationY(-px(18f));
            panel.animate().alpha(1f).scaleX(1f).scaleY(1f).translationY(0f)
                    .setDuration(290).setInterpolator(new OvershootInterpolator(1.1f)).start();
            for (int i = 0; i < notifRows.size(); i++) {
                View row = notifRows.get(i);
                row.setAlpha(0f);
                row.setTranslationY(px(12f));
                row.animate().alpha(1f).translationY(0f)
                        .setDuration(240).setStartDelay(95 + i * 45L)
                        .setInterpolator(new DecelerateInterpolator()).start();
            }
        }
        refreshHintDock();
        updateDim();
    }

    private LinearLayout buildNotificationPanel() {
        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setBackground(overlayPanelBg());
        panel.setElevation(px(18f));
        panel.setPadding(px(14f), px(12f), px(14f), px(14f));
        panel.setClickable(true);

        // title row: bell + title + small "clear all" pill
        LinearLayout titleRow = new LinearLayout(this);
        titleRow.setOrientation(LinearLayout.HORIZONTAL);
        titleRow.setGravity(Gravity.CENTER_VERTICAL);
        titleRow.setPadding(px(6f), 0, px(6f), px(10f));
        ImageView titleIcon = new ImageView(this);
        titleIcon.setImageResource(R.drawable.ic_bell);
        titleIcon.setColorFilter(colAccent);
        LinearLayout.LayoutParams tilp = new LinearLayout.LayoutParams(px(22f), px(22f));
        tilp.rightMargin = px(9f);
        titleRow.addView(titleIcon, tilp);
        TextView title = new TextView(this);
        title.setText(R.string.notif_title);
        title.setTextSize(TypedValue.COMPLEX_UNIT_PX, px(17f));
        title.setTextColor(colText);
        title.setTypeface(BOLD);
        title.setIncludeFontPadding(false);
        title.setSingleLine(true);
        titleRow.addView(title, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        if (!notifNeedsAccess && !notifItems.isEmpty()) {
            LinearLayout clear = new LinearLayout(this);
            clear.setOrientation(LinearLayout.HORIZONTAL);
            clear.setGravity(Gravity.CENTER_VERTICAL);
            clear.setPadding(px(12f), 0, px(12f), 0);
            GradientDrawable cbg = new GradientDrawable();
            cbg.setCornerRadius(px(16f));
            clear.setBackground(cbg);
            ImageView clearIcon = new ImageView(this);
            clearIcon.setImageResource(R.drawable.ic_delete_sweep);
            clearIcon.setScaleType(ImageView.ScaleType.FIT_CENTER);
            LinearLayout.LayoutParams cilp = new LinearLayout.LayoutParams(px(16f), px(16f));
            cilp.rightMargin = px(6f);
            clear.addView(clearIcon, cilp);
            TextView clearText = new TextView(this);
            clearText.setText(R.string.notif_clear_all);
            clearText.setTextSize(TypedValue.COMPLEX_UNIT_PX, px(13f));
            clearText.setTypeface(MEDIUM);
            clearText.setIncludeFontPadding(false);
            clearText.setSingleLine(true);
            clear.addView(clearText, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            titleRow.addView(clear, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, px(32f)));
            notifClearView = clear;
            notifClearBg = cbg;
            notifClearIcon = clearIcon;
            notifClearText = clearText;
        }
        panel.addView(titleRow, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        if (notifNeedsAccess) {
            TextView msg = new TextView(this);
            msg.setText(R.string.notif_need_access);
            msg.setTextSize(TypedValue.COMPLEX_UNIT_PX, px(15f));
            msg.setTextColor(colTextSoft);
            msg.setLineSpacing(px(3f), 1f);
            msg.setPadding(px(6f), px(2f), px(6f), px(4f));
            panel.addView(msg, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

            TextView action = new TextView(this);
            action.setText(R.string.notif_access_action);
            action.setTextSize(TypedValue.COMPLEX_UNIT_PX, px(15f));
            action.setTextColor(colOnAccent);
            action.setTypeface(BOLD);
            action.setGravity(Gravity.CENTER);
            action.setIncludeFontPadding(false);
            action.setSingleLine(true);
            GradientDrawable abg = new GradientDrawable();
            abg.setColor(colAccent);
            abg.setCornerRadius(px(19f));
            action.setBackground(abg);
            action.setPadding(px(18f), px(10f), px(18f), px(10f));
            LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            alp.topMargin = px(12f);
            panel.addView(action, alp);
        } else if (notifItems.isEmpty()) {
            panel.addView(buildEmptyState(), new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        } else {
            for (int i = 0; i < notifItems.size(); i++) {
                LinearLayout row = buildNotificationRow(notifItems.get(i));
                LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                if (i > 0) rlp.topMargin = px(9f);
                panel.addView(row, rlp);
                notifRows.add(row);
                notifRowBgs.add((GradientDrawable) row.getBackground());
            }
            if (notifHidden > 0) {
                TextView more = new TextView(this);
                more.setText(getString(R.string.notif_more, notifHidden));
                more.setTextSize(TypedValue.COMPLEX_UNIT_PX, px(13.5f));
                more.setTextColor(colTextDim);
                more.setTypeface(MEDIUM);
                more.setIncludeFontPadding(false);
                more.setPadding(px(8f), px(9f), px(8f), 0);
                panel.addView(more, new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            }
        }
        return panel;
    }

    /** Friendly empty state: tonal bell with a check badge, title and subtitle. */
    private View buildEmptyState() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER_HORIZONTAL);
        box.setPadding(px(10f), px(14f), px(10f), px(14f));

        FrameLayout art = new FrameLayout(this);
        int circleSize = px(78f);
        View circle = new View(this);
        GradientDrawable cg = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{colAccentSoft, colTint});
        cg.setShape(GradientDrawable.OVAL);
        cg.setStroke(px(1f), colAccentBorder);
        circle.setBackground(cg);
        art.addView(circle, new FrameLayout.LayoutParams(circleSize, circleSize, Gravity.CENTER));

        ImageView bell = new ImageView(this);
        bell.setImageResource(R.drawable.ic_bell);
        bell.setScaleType(ImageView.ScaleType.FIT_CENTER);
        bell.setColorFilter(colAccent);
        int bellSize = px(36f);
        art.addView(bell, new FrameLayout.LayoutParams(bellSize, bellSize, Gravity.CENTER));

        int badge = px(28f);
        FrameLayout badgeWrap = new FrameLayout(this);
        GradientDrawable bbg = new GradientDrawable();
        bbg.setShape(GradientDrawable.OVAL);
        bbg.setColor(colAccent);
        bbg.setStroke(px(3f), colMenuBg);
        badgeWrap.setBackground(bbg);
        ImageView check = new ImageView(this);
        check.setImageResource(R.drawable.ic_check);
        check.setColorFilter(colOnAccent);
        int cs = px(15f);
        badgeWrap.addView(check, new FrameLayout.LayoutParams(cs, cs, Gravity.CENTER));
        FrameLayout.LayoutParams blp = new FrameLayout.LayoutParams(badge, badge, Gravity.END | Gravity.BOTTOM);
        blp.rightMargin = px(2f);
        art.addView(badgeWrap, blp);
        int artSize = px(88f);
        box.addView(art, new FrameLayout.LayoutParams(artSize, artSize));

        TextView title = new TextView(this);
        title.setText(R.string.notif_empty_title);
        title.setTextSize(TypedValue.COMPLEX_UNIT_PX, px(17f));
        title.setTextColor(colText);
        title.setTypeface(BOLD);
        title.setGravity(Gravity.CENTER);
        title.setIncludeFontPadding(false);
        title.setSingleLine(true);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tlp.topMargin = px(10f);
        box.addView(title, tlp);

        TextView body = new TextView(this);
        body.setText(R.string.notif_empty_body);
        body.setTextSize(TypedValue.COMPLEX_UNIT_PX, px(14f));
        body.setTextColor(colTextDim);
        body.setGravity(Gravity.CENTER);
        body.setIncludeFontPadding(false);
        body.setMaxLines(2);
        body.setLineSpacing(px(2f), 1f);
        LinearLayout.LayoutParams blp2 = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        blp2.topMargin = px(5f);
        box.addView(body, blp2);

        // soft pop-in every time the empty state appears
        box.setAlpha(0f);
        box.setScaleX(0.92f);
        box.setScaleY(0.92f);
        box.animate().alpha(1f).scaleX(1f).scaleY(1f)
                .setDuration(280).setStartDelay(60)
                .setInterpolator(new OvershootInterpolator(1.15f)).start();
        return box;
    }

    /** Applies the selected look to the focused notification row or the clear-all pill. */
    private void applyNotifSelection() {
        for (int i = 0; i < notifRows.size(); i++) {
            boolean selected = !notifNeedsAccess && i == notifIndex && i < notifItems.size();
            GradientDrawable bg = notifRowBgs.get(i);
            bg.setColors(selected ? new int[]{colTint, colGlassStrong} : new int[]{colGlassTop, colGlass});
            bg.setStroke(px(selected ? 1.5f : 1f), selected ? colAccentBorder : colGlassBorder);
        }
        if (notifClearView != null && notifClearBg != null) {
            boolean sel = !notifNeedsAccess && !notifItems.isEmpty() && notifIndex == notifItems.size();
            notifClearBg.setColor(sel ? colAccent : colGlassStrong);
            notifClearBg.setStroke(px(1f), sel ? colAccent : colGlassBorder);
            int tint = sel ? colOnAccent : colTextSoft;
            if (notifClearIcon != null) notifClearIcon.setColorFilter(tint);
            if (notifClearText != null) {
                notifClearText.setTextColor(tint);
                notifClearText.setTypeface(sel ? BOLD : MEDIUM);
            }
        }
    }

    /** OK on the access prompt, the clear-all pill, a notification or the empty state. */
    private void activateNotifSelection() {
        if (notifOverlay == null) return;
        if (notifNeedsAccess) {
            closeNotificationsAnimated();
            openNotificationAccessSettings();
            return;
        }
        if (notifItems.isEmpty()) {
            closeNotificationsAnimated();
            return;
        }
        if (notifIndex >= notifItems.size()) {
            clearAllNotifications();
            return;
        }
        openSelectedNotification();
    }

    private void openSelectedNotification() {
        if (notifIndex < 0 || notifIndex >= notifItems.size()) return;
        TvHomeNotificationListener.Entry e = notifItems.get(notifIndex);
        closeNotificationsAnimated();
        if (e.content != null) {
            try {
                e.content.send();
                return;
            } catch (Exception ignored) {
            }
        }
        // no content intent: open the app that posted it, if it has a launcher entry
        try {
            Intent i = getPackageManager().getLeanbackLaunchIntentForPackage(e.pkg);
            if (i == null) i = getPackageManager().getLaunchIntentForPackage(e.pkg);
            if (i != null) {
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                startActivity(i);
            }
        } catch (Exception ignored) {
        }
    }

    private void dismissSelectedNotification() {
        if (notifOverlay == null || notifNeedsAccess) return;
        if (notifIndex < 0 || notifIndex >= notifItems.size()) return;
        TvHomeNotificationListener.Entry e = notifItems.remove(notifIndex);
        TvHomeNotificationListener.dismiss(e.key);
        if (notifItems.isEmpty()) notifIndex = 0;
        else if (notifIndex >= notifItems.size()) notifIndex = notifItems.size() - 1;
        renderNotifOverlay(false);
    }

    private void clearAllNotifications() {
        cancelNotifHold();
        TvHomeNotificationListener.dismissAll();
        notifItems.clear();
        notifHidden = 0;
        notifIndex = 0;
        renderNotifOverlay(false);
    }

    private void cancelNotifHold() {
        handler.removeCallbacks(notifHoldRunnable);
        notifEnterDown = false;
        notifHoldFired = false;
    }

    private LinearLayout buildNotificationRow(TvHomeNotificationListener.Entry e) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(px(11f), px(11f), px(11f), px(11f));
        GradientDrawable rbg = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{colGlassTop, colGlass});
        rbg.setCornerRadius(px(20f));
        rbg.setStroke(px(1f), colGlassBorder);
        row.setBackground(rbg);

        ImageView icon = new ImageView(this);
        Drawable d = loadIcon(e.pkg);
        if (d != null) {
            icon.setImageDrawable(d);
        } else {
            icon.setImageResource(R.drawable.ic_bell);
            icon.setColorFilter(colTextSoft);
        }
        int iconSize = px(40f);
        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(iconSize, iconSize);
        ilp.rightMargin = px(12f);
        row.addView(icon, ilp);

        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);

        TextView title = new TextView(this);
        title.setText(e.title);
        title.setTextSize(TypedValue.COMPLEX_UNIT_PX, px(15.5f));
        title.setTextColor(colText);
        title.setTypeface(BOLD);
        title.setSingleLine(true);
        title.setEllipsize(TextUtils.TruncateAt.END);
        title.setIncludeFontPadding(false);
        texts.addView(title, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        if (e.text != null && e.text.length() > 0) {
            TextView body = new TextView(this);
            body.setText(e.text);
            body.setTextSize(TypedValue.COMPLEX_UNIT_PX, px(13.5f));
            body.setTextColor(colTextDim);
            body.setMaxLines(2);
            body.setEllipsize(TextUtils.TruncateAt.END);
            body.setIncludeFontPadding(false);
            LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            blp.topMargin = px(4f);
            texts.addView(body, blp);
        }
        row.addView(texts, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView time = new TextView(this);
        try {
            time.setText(new SimpleDateFormat("HH:mm", Locale.getDefault()).format(new Date(e.time)));
        } catch (Exception ex) {
            time.setText("");
        }
        time.setTextSize(TypedValue.COMPLEX_UNIT_PX, px(12.5f));
        time.setTextColor(colTextDim);
        time.setTypeface(MEDIUM);
        time.setIncludeFontPadding(false);
        time.setSingleLine(true);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tlp.leftMargin = px(8f);
        row.addView(time, tlp);

        return row;
    }

    private void resetNotifState() {
        notifOverlay = null;
        notifPanel = null;
        notifNeedsAccess = false;
        notifItems.clear();
        notifHidden = 0;
        notifIndex = 0;
        notifRows.clear();
        notifRowBgs.clear();
        notifClearView = null;
        notifClearBg = null;
        notifClearIcon = null;
        notifClearText = null;
    }

    /** Fades the panel out and removes it; state is already cleared so input works at once. */
    private void closeNotificationsAnimated() {
        final FrameLayout overlay = notifOverlay;
        if (overlay == null) return;
        final View panel = notifPanel;
        cancelNotifHold();
        overlay.setClickable(false);
        resetNotifState();
        closingNotifOverlay = overlay;
        if (panel != null) {
            panel.animate().alpha(0f).scaleX(0.95f).scaleY(0.95f).translationY(-px(12f))
                    .setDuration(150).setInterpolator(new DecelerateInterpolator()).start();
        }
        overlay.animate().alpha(0f).setDuration(170).setInterpolator(new DecelerateInterpolator())
                .withEndAction(new Runnable() {
                    @Override
                    public void run() {
                        if (rootView != null) rootView.removeView(overlay);
                        if (closingNotifOverlay == overlay) closingNotifOverlay = null;
                    }
                }).start();
        refreshHintDock();
        updateDim();
    }

    /** Immediate close, used when the activity goes away. */
    private void closeNotifications() {
        cancelNotifHold();
        flushClosingOverlays();
        if (notifOverlay != null && rootView != null) {
            rootView.removeView(notifOverlay);
        }
        resetNotifState();
        refreshHintDock();
        updateDim();
    }

    // ----------------------------------------- context menu (OK held down)

    @Override
    public boolean dispatchKeyEvent(KeyEvent event) {
        boolean down = event.getAction() == KeyEvent.ACTION_DOWN;
        int key = event.getKeyCode();

        if (!down && swallowEnterUp && (key == KeyEvent.KEYCODE_DPAD_CENTER || key == KeyEvent.KEYCODE_ENTER)) {
            swallowEnterUp = false;
            return true;
        }

        // all-apps dock open: D-pad moves inside the grid, OK opens the app
        if (dockOverlay != null) {
            boolean enterKey = key == KeyEvent.KEYCODE_DPAD_CENTER || key == KeyEvent.KEYCODE_ENTER;
            if (key == KeyEvent.KEYCODE_BACK) {
                if (down) closeDockAnimated();
                return true;
            }
            if (enterKey) {
                if (down) {
                    swallowEnterUp = true;
                    if (event.getRepeatCount() == 0) {
                        View f = getCurrentFocus();
                        if (f != null && dockTileViews.contains(f)) f.performClick();
                    }
                }
                return true;
            }
            if (down) {
                switch (key) {
                    case KeyEvent.KEYCODE_DPAD_LEFT:
                        if (event.getRepeatCount() == 0) moveDockFocus(-1, 0);
                        return true;
                    case KeyEvent.KEYCODE_DPAD_RIGHT:
                        if (event.getRepeatCount() == 0) moveDockFocus(1, 0);
                        return true;
                    case KeyEvent.KEYCODE_DPAD_UP:
                        if (event.getRepeatCount() == 0) moveDockFocus(0, -1);
                        return true;
                    case KeyEvent.KEYCODE_DPAD_DOWN:
                        if (event.getRepeatCount() == 0) moveDockFocus(0, 1);
                        return true;
                    default:
                        break;
                }
            }
            return super.dispatchKeyEvent(event);
        }

        // notifications panel open: handled here (focus stays on the bell button)
        if (notifOverlay != null) {
            boolean enterKey = key == KeyEvent.KEYCODE_DPAD_CENTER || key == KeyEvent.KEYCODE_ENTER;
            if (!down) {
                if (enterKey) {
                    if (notifEnterDown) {
                        boolean open = !notifHoldFired;
                        cancelNotifHold();
                        if (open && notifOverlay != null) activateNotifSelection();
                    }
                    return true;
                }
                return super.dispatchKeyEvent(event);
            }
            if (notifNeedsAccess || notifItems.isEmpty()) {
                switch (key) {
                    case KeyEvent.KEYCODE_BACK:
                        cancelNotifHold();
                        closeNotificationsAnimated();
                        return true;
                    case KeyEvent.KEYCODE_DPAD_CENTER:
                    case KeyEvent.KEYCODE_ENTER:
                        if (event.getRepeatCount() == 0) {
                            cancelNotifHold();
                            activateNotifSelection();
                        }
                        return true;
                    case KeyEvent.KEYCODE_DPAD_UP:
                    case KeyEvent.KEYCODE_DPAD_DOWN:
                    case KeyEvent.KEYCODE_DPAD_LEFT:
                    case KeyEvent.KEYCODE_DPAD_RIGHT:
                        return true;
                    default:
                        return super.dispatchKeyEvent(event);
                }
            }
            switch (key) {
                case KeyEvent.KEYCODE_DPAD_UP:
                    if (event.getRepeatCount() == 0) {
                        cancelNotifHold();
                        notifIndex = (notifIndex + notifItems.size()) % (notifItems.size() + 1);
                        applyNotifSelection();
                        refreshHintDock();
                    }
                    return true;
                case KeyEvent.KEYCODE_DPAD_DOWN:
                    if (event.getRepeatCount() == 0) {
                        cancelNotifHold();
                        notifIndex = (notifIndex + 1) % (notifItems.size() + 1);
                        applyNotifSelection();
                        refreshHintDock();
                    }
                    return true;
                case KeyEvent.KEYCODE_DPAD_LEFT:
                case KeyEvent.KEYCODE_DPAD_RIGHT:
                    return true;
                case KeyEvent.KEYCODE_DPAD_CENTER:
                case KeyEvent.KEYCODE_ENTER:
                    if (event.getRepeatCount() == 0) {
                        if (notifIndex >= notifItems.size()) {
                            clearAllNotifications();
                        } else {
                            notifEnterDown = true;
                            notifHoldFired = false;
                            handler.postDelayed(notifHoldRunnable, 500L);
                        }
                    }
                    return true;
                case KeyEvent.KEYCODE_BACK:
                    cancelNotifHold();
                    closeNotificationsAnimated();
                    return true;
                default:
                    return super.dispatchKeyEvent(event);
            }
        }

        // menu open: handled here (focus stays on the card)
        if (menuOverlay != null) {
            if (!down) return super.dispatchKeyEvent(event);
            switch (key) {
                case KeyEvent.KEYCODE_DPAD_UP:
                    moveMenu(-1);
                    return true;
                case KeyEvent.KEYCODE_DPAD_DOWN:
                    moveMenu(1);
                    return true;
                case KeyEvent.KEYCODE_DPAD_LEFT:
                case KeyEvent.KEYCODE_DPAD_RIGHT:
                    return true;
                case KeyEvent.KEYCODE_DPAD_CENTER:
                case KeyEvent.KEYCODE_ENTER:
                    if (event.getRepeatCount() == 0) {
                        Runnable action = menuIndex < menuActions.size()
                                ? menuActions.get(menuIndex) : null;
                        closeMenu();
                        if (action != null) action.run();
                    }
                    return true;
                case KeyEvent.KEYCODE_BACK:
                    closeMenu();
                    return true;
                default:
                    return super.dispatchKeyEvent(event);
            }
        }

        // move mode: left/right shift, OK drops, Back cancels
        if (movePkg != null) {
            if (!down) return super.dispatchKeyEvent(event);
            if (event.getRepeatCount() > 0) return true;
            switch (key) {
                case KeyEvent.KEYCODE_DPAD_LEFT:
                    moveTile(-1);
                    return true;
                case KeyEvent.KEYCODE_DPAD_RIGHT:
                    moveTile(1);
                    return true;
                case KeyEvent.KEYCODE_DPAD_CENTER:
                case KeyEvent.KEYCODE_ENTER:
                    endMove(true);
                    Toast.makeText(this, R.string.order_saved, Toast.LENGTH_SHORT).show();
                    return true;
                case KeyEvent.KEYCODE_BACK:
                    endMove(false);
                    return true;
                case KeyEvent.KEYCODE_DPAD_UP:
                case KeyEvent.KEYCODE_DPAD_DOWN:
                    return true;
                default:
                    return super.dispatchKeyEvent(event);
            }
        }

        return super.dispatchKeyEvent(event);
    }

    private void openTileMenu(final String pkg, final String label, View anchor) {
        if (rootView == null) return;
        closeMenuImmediate();

        menuIndex = 0;
        menuRows.clear();
        menuActions.clear();

        FrameLayout overlay = new FrameLayout(this);
        overlay.setBackgroundColor(colScrim);
        overlay.setClickable(true);
        menuOverlay = overlay;

        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setBackground(overlayPanelBg());
        panel.setElevation(px(18f));
        int pad = px(MENU_PAD);
        panel.setPadding(pad, pad, pad, pad);

        // title: app icon + name
        LinearLayout titleRow = new LinearLayout(this);
        titleRow.setOrientation(LinearLayout.HORIZONTAL);
        titleRow.setGravity(Gravity.CENTER_VERTICAL);
        titleRow.setPadding(px(14f), px(8f), px(14f), px(6f));
        ImageView mini = new ImageView(this);
        Drawable d = loadIcon(pkg);
        if (d != null) mini.setImageDrawable(d);
        titleRow.addView(mini, new LinearLayout.LayoutParams(px(22f), px(22f)));
        TextView title = new TextView(this);
        title.setText(label);
        title.setTextSize(TypedValue.COMPLEX_UNIT_PX, px(13.5f));
        title.setTextColor(colTextDim);
        title.setTypeface(MEDIUM);
        title.setSingleLine(true);
        title.setEllipsize(TextUtils.TruncateAt.END);
        title.setIncludeFontPadding(false);
        LinearLayout.LayoutParams ttlp = new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        ttlp.leftMargin = px(9f);
        titleRow.addView(title, ttlp);
        panel.addView(titleRow, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        final boolean isPinned = pinnedPkgs.contains(pkg);
        addMenuRow(panel, R.drawable.ic_pin,
                getString(isPinned ? R.string.menu_unpin : R.string.menu_pin),
                new Runnable() {
                    @Override
                    public void run() {
                        togglePin(pkg);
                    }
                });
        addMenuRow(panel, R.drawable.ic_move, getString(R.string.menu_move), new Runnable() {
            @Override
            public void run() {
                startMove(pkg);
            }
        });
        addMenuRow(panel, R.drawable.ic_info, getString(R.string.menu_info), new Runnable() {
            @Override
            public void run() {
                openAppInfo(pkg);
            }
        });

        int w = px(MENU_W);
        panel.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
        int h = panel.getMeasuredHeight();

        Rect r = new Rect(0, 0, anchor.getWidth(), anchor.getHeight());
        rootView.offsetDescendantRectToMyCoords(anchor, r);
        int rootW = rootView.getWidth();
        int rootH = rootView.getHeight();
        int gapM = px(18f);

        int x = r.right + gapM;
        if (x + w > rootW - px(40f)) x = r.left - w - gapM;
        x = Math.max(px(24f), Math.min(x, Math.max(px(24f), rootW - w - px(24f))));

        int cy = r.top + r.height() / 2;
        int y = cy - h / 2;
        y = Math.max(px(24f), Math.min(y, Math.max(px(24f), rootH - h - px(80f))));

        FrameLayout.LayoutParams plp = new FrameLayout.LayoutParams(w, h);
        plp.leftMargin = x;
        plp.topMargin = y;
        overlay.addView(panel, plp);

        rootView.addView(overlay, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        menuPanel = panel;
        boolean onLeftSide = x + w / 2 < r.centerX();
        overlay.setAlpha(0f);
        overlay.animate().alpha(1f).setDuration(160).setInterpolator(new DecelerateInterpolator()).start();
        panel.setPivotX(onLeftSide ? w : 0f);
        panel.setPivotY(h / 2f);
        panel.setScaleX(0.86f);
        panel.setScaleY(0.86f);
        panel.setAlpha(0f);
        panel.setTranslationX(px(onLeftSide ? 14f : -14f));
        panel.animate().alpha(1f).scaleX(1f).scaleY(1f).translationX(0f)
                .setDuration(260).setInterpolator(new OvershootInterpolator(1.15f)).start();

        applyMenuSelection();
        refreshHintDock();
        updateDim();
    }

    private void addMenuRow(LinearLayout panel, int iconRes, String title, final Runnable action) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(px(14f), 0, px(14f), 0);

        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Color.TRANSPARENT);
        bg.setCornerRadius(px(MENU_ITEM_R));
        row.setBackground(bg);

        ImageView icon = new ImageView(this);
        icon.setImageResource(iconRes);
        icon.setScaleType(ImageView.ScaleType.FIT_CENTER);
        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(px(22f), px(22f));
        ilp.rightMargin = px(12f);
        row.addView(icon, ilp);

        TextView text = new TextView(this);
        text.setText(title);
        text.setTextSize(TypedValue.COMPLEX_UNIT_PX, px(17f));
        text.setIncludeFontPadding(false);
        text.setSingleLine(true);
        row.addView(text, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        panel.addView(row, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, px(MENU_ITEM_H)));

        menuRows.add(row);
        menuActions.add(action);
    }

    private void applyMenuSelection() {
        for (int i = 0; i < menuRows.size(); i++) {
            LinearLayout row = menuRows.get(i);
            boolean selected = i == menuIndex;

            GradientDrawable bg = (GradientDrawable) row.getBackground();
            bg.setColor(selected ? colAccent : Color.TRANSPARENT);

            ImageView icon = (ImageView) row.getChildAt(0);
            TextView text = (TextView) row.getChildAt(1);
            int tint = selected ? colOnAccent : colTextSoft;
            icon.setColorFilter(tint);
            text.setTextColor(tint);
            text.setTypeface(selected ? BOLD : MEDIUM);
        }
    }

    private void moveMenu(int delta) {
        if (menuRows.isEmpty()) return;
        menuIndex = Math.max(0, Math.min(menuRows.size() - 1, menuIndex + delta));
        applyMenuSelection();
    }

    private void closeMenu() {
        if (menuOverlay == null) return;
        final FrameLayout overlay = menuOverlay;
        final View panel = menuPanel;
        menuOverlay = null;
        menuPanel = null;
        menuRows.clear();
        menuActions.clear();
        overlay.setClickable(false);
        closingMenuOverlay = overlay;
        if (panel != null) {
            panel.animate().alpha(0f).scaleX(0.9f).scaleY(0.9f)
                    .setDuration(120).setInterpolator(new DecelerateInterpolator()).start();
        }
        overlay.animate().alpha(0f).setDuration(150).setInterpolator(new DecelerateInterpolator())
                .withEndAction(new Runnable() {
                    @Override
                    public void run() {
                        if (rootView != null) rootView.removeView(overlay);
                        if (closingMenuOverlay == overlay) closingMenuOverlay = null;
                    }
                }).start();
        refreshHintDock();
        updateDim();
    }

    private void closeMenuImmediate() {
        if (menuOverlay != null && rootView != null) {
            rootView.removeView(menuOverlay);
        }
        menuOverlay = null;
        menuPanel = null;
        menuRows.clear();
        menuActions.clear();
        if (closingMenuOverlay != null && rootView != null) {
            rootView.removeView(closingMenuOverlay);
        }
        closingMenuOverlay = null;
        refreshHintDock();
        updateDim();
    }

    private void startMove(String pkg) {
        closeMenu();
        movePkg = pkg;
        moveBackup = new ArrayList<Item>(displayedItems);
        movePinnedBackup = new ArrayList<String>(pinnedPkgs);
        displayApps(displayedItems);
        restoreFocusTo(pkg, 0);
        refreshHintDock();
        updateDim();
    }

    private void moveTile(int delta) {
        if (movePkg == null) return;
        if (pinnedPkgs.contains(movePkg)) {
            int i = pinnedPkgs.indexOf(movePkg);
            int j = i + delta;
            if (i < 0 || j < 0 || j >= pinnedPkgs.size()) return;
            Collections.swap(pinnedPkgs, i, j);
            savePinned();
        } else {
            // unpinned apps move inside the visible 2x5 grid (row-major order)
            List<String> gridPkgs = new ArrayList<String>();
            for (Item it : displayedItems) {
                if (!pinnedPkgs.contains(it.pkg) && gridPkgs.size() < GRID_MAX) gridPkgs.add(it.pkg);
            }
            int i = gridPkgs.indexOf(movePkg);
            int j = i + delta;
            if (i < 0 || j < 0 || j >= gridPkgs.size()) return;
            int a = -1, b = -1;
            for (int k = 0; k < displayedItems.size(); k++) {
                String p = displayedItems.get(k).pkg;
                if (p.equals(gridPkgs.get(i))) a = k;
                if (p.equals(gridPkgs.get(j))) b = k;
            }
            if (a < 0 || b < 0) return;
            Collections.swap(displayedItems, a, b);
            saveOrder(displayedItems);
        }
        displayApps(displayedItems);
        restoreFocusTo(movePkg, 0);
        updateDim();
    }

    private void endMove(boolean keep) {
        if (movePkg == null) return;

        String pkg = movePkg;
        List<Item> order = keep ? new ArrayList<Item>(displayedItems) : moveBackup;
        List<String> pinned = keep ? new ArrayList<String>(pinnedPkgs) : movePinnedBackup;

        movePkg = null;
        moveBackup = null;
        movePinnedBackup = null;

        if (order != null) {
            if (pinned != null) {
                pinnedPkgs.clear();
                pinnedPkgs.addAll(pinned);
                savePinned();
            }
            displayApps(order);
            saveOrder(order);
            restoreFocusTo(pkg, 0);
        }
        refreshHintDock();
        updateDim();
    }

    private void togglePin(final String pkg) {
        if (pinnedPkgs.contains(pkg)) {
            pinnedPkgs.remove(pkg);
            savePinned();
            displayApps(displayedItems);
            restoreFocusTo(pkg, 0);
            Toast.makeText(this, R.string.pin_removed, Toast.LENGTH_SHORT).show();
        } else {
            if (pinnedPkgs.size() >= PINNED_MAX) {
                Toast.makeText(this, R.string.pin_full, Toast.LENGTH_SHORT).show();
                restoreFocusTo(pkg, 0);
                return;
            }
            pinnedPkgs.add(pkg);
            savePinned();
            displayApps(displayedItems);
            restoreFocusTo(pkg, 0);
            Toast.makeText(this, R.string.pin_added, Toast.LENGTH_SHORT).show();
        }
        refreshHintDock();
        updateDim();
    }

    private void openAppInfo(String pkg) {
        try {
            Intent i = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.parse("package:" + pkg));
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(i);
        } catch (Exception e) {
            Toast.makeText(this, R.string.error_open_info, Toast.LENGTH_SHORT).show();
        }
    }

    // ------------------------------------------------------------------- apps

    private void loadApps() {
        displayApps(queryApps());
    }

    /** Re-reads the app list and rebuilds the sections only if something changed. */
    private void refreshApps() {
        // do not rebuild while moving an icon or while an overlay is open
        if (pinnedRow == null || movePkg != null || menuOverlay != null || dockOverlay != null
                || notifOverlay != null) {
            return;
        }

        List<Item> items = queryApps();
        if (samePkgs(items)) return;

        View focused = getCurrentFocus();
        String focusedPkg = pkgOfFocusedView(focused);
        boolean focusInApps = focusedPkg != null;

        // forget the icons of apps that are gone
        for (String old : displayedPkgs) {
            boolean still = false;
            for (Item it : items) {
                if (it.pkg.equals(old)) {
                    still = true;
                    break;
                }
            }
            if (!still) icons.remove(old);
        }

        displayApps(items);

        if (focusInApps) {
            restoreFocusTo(focusedPkg, 0);
        } else if (getCurrentFocus() == null) {
            restoreFocus();
        }
    }

    private boolean samePkgs(List<Item> items) {
        if (items.size() != displayedPkgs.size()) return false;
        for (int i = 0; i < items.size(); i++) {
            if (!items.get(i).pkg.equals(displayedPkgs.get(i))) return false;
        }
        return true;
    }

    /** Rebuilds the pinned row and the 2x5 applications tray from displayedItems. */
    private void displayApps(List<Item> items) {
        List<Item> list = new ArrayList<Item>(items);

        // app cards are rebuilt; input pills stay
        for (Iterator<Tile> it = tiles.iterator(); it.hasNext(); ) {
            if (it.next().app) it.remove();
        }
        pinnedRow.removeAllViews();
        gridRow1.removeAllViews();
        gridRow2.removeAllViews();

        displayedPkgs.clear();
        displayedItems.clear();
        for (Item it : list) {
            displayedPkgs.add(it.pkg);
            displayedItems.add(it);
        }

        if (!pinnedPrefExists) {
            // first run (or upgrade from 2.1): pin the first up to 5 apps
            pinnedPkgs.clear();
            for (int i = 0; i < displayedItems.size() && i < PINNED_MAX; i++) {
                pinnedPkgs.add(displayedItems.get(i).pkg);
            }
            savePinned();
        }
        reconcilePinned();

        pinnedItems.clear();
        gridItems.clear();
        for (String p : pinnedPkgs) {
            Item it = findItem(p);
            if (it != null) pinnedItems.add(it);
        }
        for (Item it : displayedItems) {
            if (!pinnedPkgs.contains(it.pkg)) gridItems.add(it);
        }

        int pinW = pinnedCellWidth();
        for (int i = 0; i < PINNED_MAX; i++) {
            View cell = null;
            if (i < pinnedItems.size()) cell = buildPinnedTile(pinnedItems.get(i), pinW);
            addPinnedCell(pinnedRow, cell, i, pinW);
        }
        updatePinnedSection();

        int cellW = gridCellWidth();
        int appCount = Math.min(gridItems.size(), GRID_MAX);
        int totalCells = appCount + 1; // apps + the all-apps tile, in order
        int rows = totalCells > APP_COLS ? 2 : 1;
        for (int slot = 0; slot < rows * APP_COLS; slot++) {
            LinearLayout row = slot < APP_COLS ? gridRow1 : gridRow2;
            int col = slot % APP_COLS;
            View cell = null;
            if (slot < appCount) {
                final Item it = gridItems.get(slot);
                cell = buildGridCell(it.label, it.pkg, loadIcon(it.pkg), false, cellW,
                        true, true, new Launcher(it.pkg));
            } else if (slot == appCount) {
                // the all-apps tile follows the last app, with no gaps
                cell = buildGridCell(getString(R.string.dock_title), null, null, true, cellW,
                        true, false, new Runnable() {
                            @Override
                            public void run() {
                                openDock();
                            }
                        });
            }
            addGridCell(row, cell, col, cellW);
        }
        gridRow2.setVisibility(rows == 2 ? View.VISIBLE : View.GONE);
    }

    private Item findItem(String pkg) {
        for (Item it : displayedItems) {
            if (it.pkg.equals(pkg)) return it;
        }
        return null;
    }

    private void reconcilePinned() {
        boolean changed = false;
        for (Iterator<String> it = pinnedPkgs.iterator(); it.hasNext(); ) {
            if (!displayedPkgs.contains(it.next())) {
                it.remove();
                changed = true;
            }
        }
        while (pinnedPkgs.size() > PINNED_MAX) {
            pinnedPkgs.remove(pinnedPkgs.size() - 1);
            changed = true;
        }
        if (changed) savePinned();
    }

    private void updatePinnedSection() {
        if (pinnedSection == null) return;
        pinnedSection.setVisibility(pinnedItems.isEmpty() ? View.GONE : View.VISIBLE);
    }

    private void loadPinned() {
        pinnedPrefExists = prefs.contains("pinned");
        pinnedPkgs.clear();
        if (!pinnedPrefExists) return;
        String raw = prefs.getString("pinned", "");
        if (raw == null || raw.length() == 0) return;
        for (String p : raw.split(",")) {
            if (p.length() > 0 && pinnedPkgs.size() < PINNED_MAX && !pinnedPkgs.contains(p)) {
                pinnedPkgs.add(p);
            }
        }
    }

    private void savePinned() {
        StringBuilder sb = new StringBuilder();
        for (String p : pinnedPkgs) {
            if (sb.length() > 0) sb.append(',');
            sb.append(p);
        }
        prefs.edit().putString("pinned", sb.toString()).apply();
        pinnedPrefExists = true;
    }

    private List<Item> queryApps() {
        PackageManager pm = getPackageManager();

        Intent leanback = new Intent(Intent.ACTION_MAIN)
                .addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER);
        List<ResolveInfo> found = new ArrayList<ResolveInfo>(
                pm.queryIntentActivities(leanback, PackageManager.MATCH_ALL));

        Set<String> seen = new HashSet<String>();
        for (ResolveInfo ri : found) {
            if (ri.activityInfo != null) seen.add(ri.activityInfo.packageName);
        }

        Intent normal = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        for (ResolveInfo ri : pm.queryIntentActivities(normal, PackageManager.MATCH_ALL)) {
            if (ri.activityInfo == null) continue;
            // user apps only: avoids system screens
            int flags = ri.activityInfo.applicationInfo.flags;
            if ((flags & android.content.pm.ApplicationInfo.FLAG_SYSTEM) != 0) continue;
            if (seen.add(ri.activityInfo.packageName)) {
                found.add(ri);
            }
        }

        List<Item> items = new ArrayList<Item>();
        Set<String> dupes = new HashSet<String>();
        for (ResolveInfo ri : found) {
            if (ri.activityInfo == null) continue;
            String pkg = ri.activityInfo.packageName;
            if (getPackageName().equals(pkg)) continue;
            if (isHidden(pkg)) continue;
            if (!dupes.add(pkg)) continue;
            CharSequence label = ri.loadLabel(pm);
            items.add(new Item(pkg, label == null ? pkg : label.toString()));
        }

        Collections.sort(items, new Comparator<Item>() {
            @Override
            public int compare(Item a, Item b) {
                // the order saved by the user wins; the rest follows PINNED + alphabetical
                int oa = orderIndex(a.pkg);
                int ob = orderIndex(b.pkg);
                if (oa != ob) return oa < ob ? -1 : 1;
                int pa = pinnedIndex(a.pkg);
                int pb = pinnedIndex(b.pkg);
                if (pa != pb) return pa < pb ? -1 : 1;
                return a.label.compareToIgnoreCase(b.label);
            }
        });

        return items;
    }

    private int orderIndex(String pkg) {
        int i = savedOrder.indexOf(pkg);
        return i < 0 ? Integer.MAX_VALUE : i;
    }

    private void loadOrder() {
        savedOrder.clear();
        String raw = prefs.getString("order", "");
        if (raw == null || raw.length() == 0) return;
        for (String p : raw.split(",")) {
            if (p.length() > 0) savedOrder.add(p);
        }
    }

    private void saveOrder(List<Item> items) {
        StringBuilder sb = new StringBuilder();
        for (Item it : items) {
            if (sb.length() > 0) sb.append(',');
            sb.append(it.pkg);
        }
        prefs.edit().putString("order", sb.toString()).apply();
        loadOrder();
    }

    private boolean isHidden(String pkg) {
        for (String h : HIDDEN) {
            if (h.equals(pkg)) return true;
        }
        return false;
    }

    private int pinnedIndex(String pkg) {
        for (int i = 0; i < PINNED.length; i++) {
            if (PINNED[i].equals(pkg)) return i;
        }
        return PINNED.length + 1000;
    }

    private Drawable loadIcon(String pkg) {
        Bitmap cached = icons.get(pkg);
        if (cached != null) {
            return new BitmapDrawable(getResources(), cached);
        }
        try {
            Drawable d = getPackageManager().getApplicationIcon(pkg);
            int size = px(PINNED_ICON + 4f);
            Bitmap bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
            Canvas c = new Canvas(bmp);
            // crop to a rounded square (Android hands out adaptive icons unmasked)
            Path clip = new Path();
            float r = size * 0.275f;
            clip.addRoundRect(new RectF(0, 0, size, size), r, r, Path.Direction.CW);
            c.clipPath(clip);
            d.setBounds(0, 0, size, size);
            d.draw(c);
            icons.put(pkg, bmp);
            return new BitmapDrawable(getResources(), bmp);
        } catch (Exception e) {
            return null;
        }
    }

    private void launch(String pkg) {
        PackageManager pm = getPackageManager();
        Intent i = pm.getLeanbackLaunchIntentForPackage(pkg);
        if (i == null) i = pm.getLaunchIntentForPackage(pkg);
        if (i == null) {
            Toast.makeText(this, R.string.error_open_app, Toast.LENGTH_SHORT).show();
            return;
        }
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try {
            startActivity(i);
        } catch (Exception e) {
            Toast.makeText(this, R.string.error_open_app, Toast.LENGTH_SHORT).show();
        }
    }

    // ----------------------------------------------------------------- inputs

    private void loadInputs() {
        // Passthrough inputs (Composite, HDMI 1...) are scanned later: on slow
        // TVs the TV input module is still loading at boot and returns nothing.
        // Settings is a top-bar button now, not part of this row.
        handler.postDelayed(inputsRunnable, INPUTS_DELAY_MS);
    }

    /** Queries TV inputs; retries every INPUTS_DELAY_MS while the list is empty. */
    private void scanInputs() {
        inputAttempts++;
        int added = 0;
        try {
            TvInputManager tim = (TvInputManager) getSystemService(TV_INPUT_SERVICE);
            if (tim != null) {
                List<TvInputInfo> inputs = new ArrayList<>();
                for (TvInputInfo info : tim.getTvInputList()) {
                    if (info != null && info.isPassthroughInput()) inputs.add(info);
                }
                Collections.sort(inputs, new Comparator<TvInputInfo>() {
                    @Override
                    public int compare(TvInputInfo a, TvInputInfo b) {
                        return inputLabel(a).compareToIgnoreCase(inputLabel(b));
                    }
                });

                for (final TvInputInfo info : inputs) {
                    String label = inputLabel(info);

                    // Passthrough input icons are null, empty or blank depending on
                    // the firmware: always use the generic screen icon, which also
                    // looks the same in the light and dark themes.
                    addSysTile(label, R.drawable.ic_input, new Runnable() {
                        @Override
                        public void run() {
                            try {
                                Uri uri = TvContract.buildChannelUriForPassthroughInput(info.getId());
                                startActivity(new Intent(Intent.ACTION_VIEW, uri));
                            } catch (Exception e) {
                                Toast.makeText(MainActivity.this, R.string.error_input_unavailable,
                                        Toast.LENGTH_SHORT).show();
                            }
                        }
                    });
                    added++;
                }
            }
        } catch (Exception ignored) {
        }

        updateSystemSection();
        updateDim();
        if (added > 0) {
            inputsLoaded = true;
        } else if (inputAttempts < INPUTS_MAX_ATTEMPTS) {
            handler.postDelayed(inputsRunnable, INPUTS_DELAY_MS);
        }
    }

    private String inputLabel(TvInputInfo info) {
        try {
            return String.valueOf(info.loadLabel(this));
        } catch (Exception e) {
            return getString(R.string.input_fallback);
        }
    }

    // ------------------------------------------------------------------- misc

    private static class Item {
        final String pkg;
        final String label;

        Item(String pkg, String label) {
            this.pkg = pkg;
            this.label = label;
        }
    }

    private static class IconButton {
        final FrameLayout view;
        final GradientDrawable bg;
        final ImageView icon;

        IconButton(FrameLayout view, GradientDrawable bg, ImageView icon) {
            this.view = view;
            this.bg = bg;
            this.icon = icon;
        }
    }

    private static class Tile {
        final View box;
        final View card;
        final GradientDrawable bg;
        final TextView label;
        final GradientDrawable labelBg;
        final ImageView iconView;
        final GradientDrawable iconBg;
        final boolean app;
        final String pkg;
        final String labelText;
        final int kind;

        Tile(View box, View card, GradientDrawable bg, TextView label, GradientDrawable labelBg,
             ImageView iconView, GradientDrawable iconBg, boolean app, String pkg, String labelText,
             int kind) {
            this.box = box;
            this.card = card;
            this.bg = bg;
            this.label = label;
            this.labelBg = labelBg;
            this.iconView = iconView;
            this.iconBg = iconBg;
            this.app = app;
            this.pkg = pkg;
            this.labelText = labelText;
            this.kind = kind;
        }
    }

    private class Launcher implements Runnable {
        private final String pkg;

        Launcher(String pkg) {
            this.pkg = pkg;
        }

        @Override
        public void run() {
            launch(pkg);
        }
    }
}

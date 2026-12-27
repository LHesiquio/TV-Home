package com.bumbu.tvhome;

import android.app.Activity;
import android.content.BroadcastReceiver;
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
import android.media.tv.TvContract;
import android.media.tv.TvInputInfo;
import android.media.tv.TvInputManager;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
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
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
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
    private static final float CARD_W = 196f;
    private static final float CARD_H = 124f;
    private static final float CARD_R = 30f;
    private static final float ICON = 76f;
    private static final float GAP = 20f;
    private static final float FOCUS_SCALE = 1.06f;
    private static final float CARD_LIFT = 7f;
    private static final float ARROW = 44f;

    private static final float SYS_H = 70f;
    private static final float SYS_R = 26f;
    private static final float SYS_ICON_BOX = 46f;
    private static final float SYS_ICON_BOX_R = 17f;
    private static final float SYS_ICON = 25f;
    private static final float SYS_ICON_GAP = 14f;
    private static final float SYS_GAP = 18f;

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
    private static final float HINT_H = 48f;

    private static final int FOCUS_MS = 180;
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
    private int colMenuBg, colKeyBg, colKeyBorder, colScrim;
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

    private FrameLayout rootView;
    private HorizontalScrollView appScroll;
    private LinearLayout appRow, sysRow, hintDock;
    private LinearLayout overlineApps, overlineSys;
    private TextView overlineAppsText, overlineSysText;
    private GradientDrawable appDotBg, sysDotBg;

    private TextView clockView, dateView, greetView;
    private ImageView orbIcon;
    private GradientDrawable orbBg;
    private Bitmap aurora;

    private View switchView, knob;
    private ImageView sunIcon, moonIcon;
    private GradientDrawable trackBg, knobBg;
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

    // move mode
    private String movePkg;
    private List<Item> moveBackup;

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
    }

    @Override
    protected void onResume() {
        super.onResume();
        appResumed = true;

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
        if (menuOverlay != null) closeMenu();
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
        if (menuOverlay != null) closeMenu();
        if (movePkg != null) endMove(true);
        lastFocusedPkg = null;
        restoreFocus();
        if (appScroll != null) appScroll.smoothScrollTo(0, 0);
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
            colKeyBg = withAlpha(0xFFFFFFFF, .50f);
            colKeyBorder = withAlpha(0xFFFFFFFF, .74f);
            colScrim = Color.argb(Math.round(255 * .14f), 34, 20, 66);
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
            rootView.setBackground(bd);
        }

        if (greetView != null) greetView.setTextColor(colTextSoft);
        if (orbBg != null) orbBg.setColors(new int[]{colAccent, colAccent3, colAccent2});
        if (orbIcon != null) orbIcon.setColorFilter(colOnAccent);
        if (clockView != null) {
            clockView.setTextColor(colText);
            updateClock();
        }
        if (dateView != null) dateView.setTextColor(colTextDim);

        if (overlineAppsText != null) overlineAppsText.setTextColor(colTextDim);
        if (overlineSysText != null) overlineSysText.setTextColor(colTextDim);
        if (appDotBg != null) appDotBg.setColor(colAccent);
        if (sysDotBg != null) sysDotBg.setColor(colAccent);

        for (Tile t : tiles) applyTileTheme(t);

        if (trackBg != null && switchView != null) {
            trackBg.setColors(new int[]{colGlassTop, colGlass});
            trackBg.setStroke(px(switchView.isFocused() ? 1.5f : 1f),
                    switchView.isFocused() ? colAccentBorder : colGlassBorder);
        }
        if (knobBg != null) knobBg.setColor(colAccent);
        if (knob != null) {
            knob.animate().translationX(dark ? swTravel : 0)
                    .setDuration(220)
                    .setInterpolator(new DecelerateInterpolator())
                    .start();
        }
        if (sunIcon != null) sunIcon.setColorFilter(dark ? colTextDim : colOnAccent);
        if (moonIcon != null) moonIcon.setColorFilter(dark ? colOnAccent : colTextDim);

        refreshHintDock();
        updateDim();
    }

    private void applyTileTheme(Tile t) {
        if (t.app) styleAppTile(t, t.box.isFocused(), false);
        else styleSysTile(t, t.box.isFocused(), false);
    }

    private void styleAppTile(Tile t, boolean focused, boolean animate) {
        t.bg.setColors(focused ? new int[]{colTint, colGlassStrong} : new int[]{colGlassTop, colGlass});
        t.bg.setStroke(px(1f), focused ? colAccentBorder : colGlassBorder);
        t.labelBg.setColor(focused ? colAccent : Color.TRANSPARENT);
        t.label.setTextColor(focused ? colOnAccent : colTextSoft);
        t.label.setTypeface(focused ? BOLD : MEDIUM);
        t.card.setElevation(px(focused ? 10f : 3f));

        float scale = focused ? FOCUS_SCALE : 1f;
        float ty = focused ? -px(CARD_LIFT) : 0f;
        float ly = focused ? -px(4f) : 0f;
        if (animate) {
            t.card.animate().scaleX(scale).scaleY(scale).translationY(ty)
                    .setDuration(FOCUS_MS).setInterpolator(new DecelerateInterpolator()).start();
            t.label.animate().translationY(ly)
                    .setDuration(FOCUS_MS).setInterpolator(new DecelerateInterpolator()).start();
        } else {
            t.card.setScaleX(scale);
            t.card.setScaleY(scale);
            t.card.setTranslationY(ty);
            t.label.setTranslationY(ly);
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
                    .setDuration(FOCUS_MS).setInterpolator(new DecelerateInterpolator()).start();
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
        col.setPadding(0, px(36f), 0, px(22f));
        col.setClipChildren(false);
        col.setClipToPadding(false);
        root.addView(col, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        // ---- top area: greeting/clock/date on the left, theme switch on the right
        FrameLayout top = new FrameLayout(this);
        top.setClipChildren(false);

        LinearLayout hero = new LinearLayout(this);
        hero.setOrientation(LinearLayout.VERTICAL);
        hero.setClipChildren(false);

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
        orbIcon.setPadding(px(7f), px(7f), px(7f), px(7f));
        orbIcon.setColorFilter(colOnAccent);
        int orb = px(31f);
        greetRow.addView(orbIcon, new LinearLayout.LayoutParams(orb, orb));

        greetView = new TextView(this);
        greetView.setTextSize(TypedValue.COMPLEX_UNIT_PX, px(21f));
        greetView.setTextColor(colTextSoft);
        greetView.setTypeface(MEDIUM);
        greetView.setIncludeFontPadding(false);
        greetView.setSingleLine(true);
        LinearLayout.LayoutParams glp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        glp.leftMargin = px(11f);
        greetRow.addView(greetView, glp);
        hero.addView(greetRow, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        clockView = new TextView(this);
        clockView.setTextSize(TypedValue.COMPLEX_UNIT_PX, px(92f));
        clockView.setTextColor(colText);
        clockView.setTypeface(BOLD);
        clockView.setIncludeFontPadding(false);
        clockView.setSingleLine(true);
        clockView.setLetterSpacing(-0.035f);
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        clp.topMargin = px(2f);
        hero.addView(clockView, clp);

        dateView = new TextView(this);
        dateView.setTextSize(TypedValue.COMPLEX_UNIT_PX, px(20f));
        dateView.setTextColor(colTextDim);
        dateView.setTypeface(MEDIUM);
        dateView.setIncludeFontPadding(false);
        dateView.setSingleLine(true);
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        dlp.topMargin = px(8f);
        hero.addView(dateView, dlp);

        FrameLayout.LayoutParams hlp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.LEFT | Gravity.TOP);
        hlp.leftMargin = px(MARGIN);
        top.addView(hero, hlp);

        buildSwitch();
        FrameLayout.LayoutParams swlp = new FrameLayout.LayoutParams(swW, swH, Gravity.RIGHT | Gravity.TOP);
        swlp.rightMargin = px(MARGIN);
        swlp.topMargin = px(10f);
        top.addView(switchView, swlp);

        col.addView(top, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        col.addView(spacer(px(20f)));

        // ---- row 1: apps
        overlineApps = buildOverline(getString(R.string.section_apps), true);
        col.addView(overlineApps, overlineLp());

        appScroll = new HorizontalScrollView(this);
        appScroll.setHorizontalScrollBarEnabled(false);
        appScroll.setClipChildren(false);
        appScroll.setClipToPadding(false);
        appScroll.setFillViewport(false);
        appScroll.setFocusable(false);
        appScroll.setPadding(px(MARGIN), px(18f), 0, 0);

        appRow = new LinearLayout(this);
        appRow.setOrientation(LinearLayout.HORIZONTAL);
        appRow.setClipChildren(false);
        appRow.setClipToPadding(false);
        appRow.setFocusable(false);
        appRow.setPadding(0, 0, px(MARGIN), 0);
        appScroll.addView(appRow, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        col.addView(appScroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        col.addView(spacer(px(22f)));

        // ---- row 2: system / inputs
        overlineSys = buildOverline(getString(R.string.section_system), false);
        col.addView(overlineSys, overlineLp());

        sysRow = new LinearLayout(this);
        sysRow.setOrientation(LinearLayout.HORIZONTAL);
        sysRow.setClipChildren(false);
        sysRow.setClipToPadding(false);
        sysRow.setFocusable(false);
        sysRow.setPadding(px(MARGIN), 0, 0, 0);
        col.addView(sysRow, new LinearLayout.LayoutParams(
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

        refreshHintDock();
        return root;
    }

    private LinearLayout buildOverline(String text, boolean apps) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(px(MARGIN), 0, 0, 0);

        View dot = new View(this);
        GradientDrawable dbg = new GradientDrawable();
        dbg.setShape(GradientDrawable.OVAL);
        dbg.setColor(colAccent);
        dot.setBackground(dbg);
        row.addView(dot, new LinearLayout.LayoutParams(px(7f), px(7f)));

        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_PX, px(15f));
        tv.setTextColor(colTextDim);
        tv.setTypeface(MEDIUM);
        tv.setIncludeFontPadding(false);
        tv.setSingleLine(true);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tlp.leftMargin = px(9f);
        row.addView(tv, tlp);

        if (apps) {
            appDotBg = dbg;
            overlineAppsText = tv;
        } else {
            sysDotBg = dbg;
            overlineSysText = tv;
        }
        return row;
    }

    private LinearLayout.LayoutParams overlineLp() {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = px(12f);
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
        sw.setOnFocusChangeListener(new View.OnFocusChangeListener() {
            @Override
            public void onFocusChange(View v, boolean hasFocus) {
                trackBg.setStroke(px(hasFocus ? 1.5f : 1f), hasFocus ? colAccentBorder : colGlassBorder);
                refreshHintDock();
            }
        });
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

        if (menuOverlay != null) {
            addHint("\u25B2 \u25BC", R.string.hint_pick);
            addHint("OK", R.string.hint_accept);
            addHint(getString(R.string.hint_back_key), R.string.hint_close);
        } else if (movePkg != null) {
            addHint("\u25C0 \u25B6", R.string.hint_move_action);
            addHint("OK", R.string.hint_drop);
            addHint(getString(R.string.hint_back_key), R.string.hint_cancel);
        } else if (switchView != null && switchView.isFocused()) {
            addHint("OK", R.string.hint_theme);
            addHint("\u25C0 \u25B6", R.string.hint_palette);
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

    private void updateDim() {
        boolean menu = menuOverlay != null;
        boolean moving = movePkg != null;
        boolean dim = menu || moving;

        for (Tile t : tiles) {
            float a = 1f;
            if (dim) {
                if (t.app) {
                    boolean lit = menu ? t.box.isFocused()
                            : (t.pkg != null && t.pkg.equals(movePkg));
                    a = lit ? 1f : (menu ? .62f : .48f);
                } else {
                    a = .45f;
                }
            }
            t.box.setAlpha(a);
        }
        if (switchView != null) switchView.setAlpha(dim ? .45f : 1f);
        float oa = dim ? (menu ? .55f : .5f) : 1f;
        if (overlineApps != null) overlineApps.setAlpha(oa);
        if (overlineSys != null) overlineSys.setAlpha(oa);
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

    private void addAppTile(String pkg, String label, Drawable icon) {
        View tile = makeAppTile(label, icon, pkg, new Launcher(pkg));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                px(CARD_W), ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.rightMargin = px(GAP);
        appRow.addView(tile, lp);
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
        abg.setStroke(px(4f), colGlassBorder);
        v.setBackground(abg);
        int pad = px(11f);
        v.setPadding(pad, pad, pad, pad);
        v.setElevation(px(8f));
        return v;
    }

    private View makeAppTile(final String label, Drawable icon, final String pkg, final Runnable action) {
        final LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER_HORIZONTAL);
        box.setClipChildren(false);

        FrameLayout wrap = new FrameLayout(this);
        wrap.setClipChildren(false);

        final ImageView card = new ImageView(this);
        final GradientDrawable bg = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{colGlassTop, colGlass});
        bg.setCornerRadius(px(CARD_R));
        bg.setStroke(px(1f), colGlassBorder);
        card.setBackground(bg);
        card.setScaleType(ImageView.ScaleType.FIT_CENTER);
        card.setClipToOutline(true);
        int padH = Math.max(0, (px(CARD_W) - px(ICON)) / 2);
        int padV = Math.max(0, (px(CARD_H) - px(ICON)) / 2);
        card.setPadding(padH, padV, padH, padV);
        if (icon != null) card.setImageDrawable(icon);
        card.setElevation(px(3f));
        wrap.addView(card, new FrameLayout.LayoutParams(px(CARD_W), px(CARD_H), Gravity.CENTER));

        boolean moving = pkg != null && pkg.equals(movePkg);
        if (moving) {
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
        }
        box.addView(wrap, new LinearLayout.LayoutParams(px(CARD_W), px(CARD_H)));

        final TextView text = new TextView(this);
        text.setText(label);
        text.setTextSize(TypedValue.COMPLEX_UNIT_PX, px(16.5f));
        text.setTextColor(colTextSoft);
        text.setTypeface(MEDIUM);
        text.setSingleLine(true);
        text.setEllipsize(TextUtils.TruncateAt.END);
        text.setGravity(Gravity.CENTER);
        text.setIncludeFontPadding(false);
        text.setMaxWidth(px(CARD_W));
        final GradientDrawable lbg = new GradientDrawable();
        lbg.setCornerRadius(px(16f));
        lbg.setColor(Color.TRANSPARENT);
        text.setBackground(lbg);
        text.setPadding(px(16f), px(5f), px(16f), px(6f));
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tlp.topMargin = px(12f);
        tlp.gravity = Gravity.CENTER_HORIZONTAL;
        box.addView(text, tlp);

        final Tile tile = new Tile(box, card, bg, text, lbg, null, null, true, pkg, label);
        tiles.add(tile);

        box.setFocusable(true);
        box.setFocusableInTouchMode(false);
        box.setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);
        box.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                action.run();
            }
        });
        if (pkg != null) {
            box.setOnLongClickListener(new View.OnLongClickListener() {
                @Override
                public boolean onLongClick(View v) {
                    openTileMenu(pkg, label, box);
                    return true;
                }
            });
        }
        box.setOnFocusChangeListener(new View.OnFocusChangeListener() {
            @Override
            public void onFocusChange(View v, boolean hasFocus) {
                if (hasFocus) {
                    if (pkg != null) lastFocusedPkg = pkg;
                    scrollIntoView(box);
                }
                styleAppTile(tile, hasFocus, true);
                refreshHintDock();
            }
        });
        return box;
    }

    private void addSysTile(String label, int iconRes, final Runnable action) {
        final LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.HORIZONTAL);
        box.setGravity(Gravity.CENTER_VERTICAL);
        box.setFocusable(true);
        box.setFocusableInTouchMode(false);
        box.setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);
        box.setClipChildren(false);
        box.setPadding(px(10f), 0, px(26f), 0);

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
        text.setTextSize(TypedValue.COMPLEX_UNIT_PX, px(17f));
        text.setTextColor(colTextSoft);
        text.setTypeface(MEDIUM);
        text.setSingleLine(true);
        text.setEllipsize(TextUtils.TruncateAt.END);
        text.setIncludeFontPadding(false);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tlp.leftMargin = px(SYS_ICON_GAP);
        box.addView(text, tlp);

        final Tile tile = new Tile(box, box, bg, text, null, icon, iconBg, false, null, label);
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

    private void scrollIntoView(final View child) {
        if (appScroll == null || child.getParent() != appRow) return;
        int viewW = appScroll.getWidth();
        if (viewW <= 0 || child.getWidth() <= 0) {
            // not laid out yet (row was just rebuilt): try again after layout
            child.post(new Runnable() {
                @Override
                public void run() {
                    scrollIntoView(child);
                }
            });
            return;
        }

        // same as the mockup: only scroll as far as needed to reveal the whole card
        int right = appScroll.getPaddingLeft() + child.getRight();
        int target = Math.max(0, right - (viewW - px(MARGIN)));
        if (target != appScroll.getScrollX()) {
            appScroll.smoothScrollTo(target, 0);
        }
    }

    private void restoreFocus() {
        restoreFocusTo(lastFocusedPkg, 0);
    }

    private void restoreFocusTo(String pkg, int fallback) {
        if (appRow != null && appRow.getChildCount() > 0) {
            int i = indexOfPkg(pkg);
            if (i < 0) i = Math.max(0, Math.min(fallback, appRow.getChildCount() - 1));
            appRow.getChildAt(i).requestFocus();
        } else if (sysRow != null && sysRow.getChildCount() > 0) {
            sysRow.getChildAt(0).requestFocus();
        }
    }

    private int indexOfPkg(String pkg) {
        return pkg == null ? -1 : displayedPkgs.indexOf(pkg);
    }

    // ----------------------------------------- context menu (OK held down)

    @Override
    public boolean dispatchKeyEvent(KeyEvent event) {
        boolean down = event.getAction() == KeyEvent.ACTION_DOWN;
        int key = event.getKeyCode();

        // switch focused: left/right cycles the Material You palette
        if (menuOverlay == null && movePkg == null && switchView != null && switchView.isFocused()
                && down && (key == KeyEvent.KEYCODE_DPAD_LEFT || key == KeyEvent.KEYCODE_DPAD_RIGHT)) {
            if (event.getRepeatCount() == 0) {
                cyclePalette(key == KeyEvent.KEYCODE_DPAD_LEFT ? -1 : 1);
            }
            return true;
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
        closeMenu();

        menuIndex = 0;
        menuRows.clear();
        menuActions.clear();

        FrameLayout overlay = new FrameLayout(this);
        overlay.setBackgroundColor(colScrim);
        overlay.setClickable(true);
        menuOverlay = overlay;

        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable pbg = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{colGlassTop, colMenuBg});
        pbg.setCornerRadius(px(MENU_R));
        pbg.setStroke(px(1f), colGlassBorderStrong);
        panel.setBackground(pbg);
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

        int cy = r.top + px(CARD_H) / 2;
        int y = cy - h / 2;
        y = Math.max(px(24f), Math.min(y, Math.max(px(24f), rootH - h - px(80f))));

        FrameLayout.LayoutParams plp = new FrameLayout.LayoutParams(w, h);
        plp.leftMargin = x;
        plp.topMargin = y;
        overlay.addView(panel, plp);

        rootView.addView(overlay, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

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
        if (menuOverlay != null && rootView != null) {
            rootView.removeView(menuOverlay);
        }
        menuOverlay = null;
        menuRows.clear();
        menuActions.clear();
        refreshHintDock();
        updateDim();
    }

    private void startMove(String pkg) {
        closeMenu();
        movePkg = pkg;
        moveBackup = new ArrayList<Item>(displayedItems);
        displayApps(displayedItems);
        restoreFocusTo(pkg, 0);
        refreshHintDock();
        updateDim();
    }

    private void moveTile(int delta) {
        int i = indexOfPkg(movePkg);
        if (i < 0) return;
        int j = i + delta;
        if (j < 0 || j >= displayedItems.size()) return;

        Collections.swap(displayedItems, i, j);
        String keep = displayedItems.get(j).pkg;

        displayApps(displayedItems);
        saveOrder(displayedItems);
        restoreFocusTo(keep, j);
        updateDim();
    }

    private void endMove(boolean keep) {
        if (movePkg == null) return;

        String pkg = movePkg;
        List<Item> order = keep ? new ArrayList<Item>(displayedItems) : moveBackup;

        movePkg = null;
        moveBackup = null;

        if (order != null) {
            displayApps(order);
            saveOrder(order);
            restoreFocusTo(pkg, 0);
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

    /** Re-reads the app list and rebuilds the row only if something changed. */
    private void refreshApps() {
        // do not rebuild while the user is moving an icon or the menu is open
        if (appRow == null || movePkg != null || menuOverlay != null) return;

        List<Item> items = queryApps();
        if (samePkgs(items)) return;

        View focused = getCurrentFocus();
        boolean focusInApps = focused != null && focused.getParent() == appRow;
        int oldIndex = focusInApps ? appRow.indexOfChild(focused) : indexOfPkg(lastFocusedPkg);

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

        int idx = indexOfPkg(lastFocusedPkg);
        if (idx < 0) idx = Math.max(0, Math.min(oldIndex, appRow.getChildCount() - 1));
        if (idx >= 0 && idx < displayedPkgs.size()) lastFocusedPkg = displayedPkgs.get(idx);

        if ((focusInApps || getCurrentFocus() == null) && appRow.getChildCount() > 0) {
            View tile = appRow.getChildAt(Math.max(0, Math.min(idx, appRow.getChildCount() - 1)));
            tile.requestFocus();
            scrollIntoView(tile);
        }
    }

    private boolean samePkgs(List<Item> items) {
        if (items.size() != displayedPkgs.size()) return false;
        for (int i = 0; i < items.size(); i++) {
            if (!items.get(i).pkg.equals(displayedPkgs.get(i))) return false;
        }
        return true;
    }

    private void displayApps(List<Item> items) {
        // defensive copy: the caller may pass the list we are about to clear
        List<Item> list = new ArrayList<Item>(items);

        // app cards are rebuilt; system cards (Settings/HDMI) stay
        for (Iterator<Tile> it = tiles.iterator(); it.hasNext(); ) {
            if (it.next().app) it.remove();
        }
        appRow.removeAllViews();

        displayedPkgs.clear();
        displayedItems.clear();
        for (Item it : list) {
            displayedPkgs.add(it.pkg);
            displayedItems.add(it);
            addAppTile(it.pkg, it.label, loadIcon(it.pkg));
        }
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
            int size = px(ICON + 4f);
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
        addSysTile(getString(R.string.settings), R.drawable.ic_gear, new Runnable() {
            @Override
            public void run() {
                try {
                    startActivity(new Intent(Settings.ACTION_SETTINGS));
                } catch (Exception ignored) {
                }
            }
        });

        // Passthrough inputs (Composite, HDMI 1...) are scanned later: on slow
        // TVs the TV input module is still loading at boot and returns nothing.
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

        Tile(View box, View card, GradientDrawable bg, TextView label, GradientDrawable labelBg,
             ImageView iconView, GradientDrawable iconBg, boolean app, String pkg, String labelText) {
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

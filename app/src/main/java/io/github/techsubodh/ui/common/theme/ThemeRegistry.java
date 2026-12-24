package io.github.techsubodh.ui.common.theme;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.content.res.Resources;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.ContextThemeWrapper;
import android.view.View;

import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.app.AppCompatDelegate;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsControllerCompat;
import androidx.preference.PreferenceManager;

import com.google.android.material.color.MaterialColors;
import com.honey.product.R;

import io.github.techsubodh.plugins.ipc.PluginTheme;
import io.github.techsubodh.plugins.themes.ThemePackContracts;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Central manager for the two built-in themes: Default Light and Default Dark.
 * Activities call {@link #applySaved(Activity)} before inflation and observe
 * {@link #currentEpoch()} for live updates when toggled from the drawer header.
 */
public final class ThemeRegistry {

    public static final String PREF_KEY = "theme_plugin_id";

    /** Shared theme revision bumped whenever the active Light/Dark mode changes. */
    private static volatile int sEpoch;

    /** Single parent-attached listener (e.g. PluginEvents); null when unset. */
    private static volatile Runnable sParentListener;

    /** Weakly held per-activity listeners; unregistered in onDestroy. */
    private static final List<WeakReference<Runnable>> ACTIVITY_LISTENERS =
            new ArrayList<>();
    private static final Handler MAIN_HANDLER = new Handler(Looper.getMainLooper());

    private static volatile String sLastSeenId;
    private static volatile Context sAppContext;

    private ThemeRegistry() {
    }

    // ---------- live revision ----------

    /** Returns the monotonic revision of the applied theme state. */
    public static int currentEpoch() {
        return sEpoch;
    }

    private static synchronized void bumpEpoch() {
        sEpoch++;
    }

    private static void applyThemeIdState(String normalizedId) {
        synchronized (ThemeRegistry.class) {
            if (normalizedId != null && normalizedId.equals(sLastSeenId)) return;
            sLastSeenId = normalizedId;
            bumpEpoch();
        }
        notifyThemeChanged();
    }

    /** Re-reads the saved theme state and notifies listeners only if it changed. */
    public static void reload(Context context) {
        try {
            if (context == null) {
                bumpEpoch();
                notifyThemeChanged();
                return;
            }
            if (sAppContext == null) sAppContext = context.getApplicationContext();
            applyThemeIdState(getCurrentId(sAppContext));
        } catch (Exception ignored) {
        }
    }

    /** Forces an epoch bump and listener notification. */
    public static void invalidate() {
        bumpEpoch();
        notifyThemeChanged();
        Context context = sAppContext;
        if (context != null) sLastSeenId = getCurrentId(context);
    }

    public static void setOnThemeChangedListener(Runnable listener) {
        sParentListener = listener;
    }

    public static void clearOnThemeChangedListener() {
        sParentListener = null;
    }

    /** Registers a weakly held per-activity theme change listener. */
    public static Runnable addActivityListener(Runnable listener) {
        if (listener != null) {
            synchronized (ACTIVITY_LISTENERS) {
                purgeActivityListeners();
                ACTIVITY_LISTENERS.add(new WeakReference<>(listener));
            }
        }
        return listener;
    }

    public static void removeActivityListener(Runnable listener) {
        if (listener == null) return;
        synchronized (ACTIVITY_LISTENERS) {
            for (int i = ACTIVITY_LISTENERS.size() - 1; i >= 0; i--) {
                Runnable r = ACTIVITY_LISTENERS.get(i).get();
                if (r == null || r == listener) ACTIVITY_LISTENERS.remove(i);
            }
        }
    }

    private static void purgeActivityListeners() {
        ACTIVITY_LISTENERS.removeIf(ref -> ref.get() == null);
    }

    private static void notifyThemeChanged() {
        Runnable post = () -> {
            Runnable parent = sParentListener;
            if (parent != null) {
                try {
                    parent.run();
                } catch (Exception ignored) {
                }
            }
            List<Runnable> targets = new ArrayList<>();
            synchronized (ACTIVITY_LISTENERS) {
                purgeActivityListeners();
                for (WeakReference<Runnable> ref : ACTIVITY_LISTENERS) {
                    Runnable r = ref.get();
                    if (r != null) targets.add(r);
                }
            }
            for (Runnable target : targets) {
                try {
                    target.run();
                } catch (Exception ignored) {
                }
            }
        };
        MAIN_HANDLER.post(post);
    }

    // ---------- selection & fallback ----------

    /**
     * Returns the active theme ID, guaranteed to be either
     * {@link BuiltInThemes#LIGHT_ID} or {@link BuiltInThemes#DARK_ID}.
     * Unknown or removed theme IDs fall back cleanly to the current device mode.
     */
    public static String getCurrentId(Context context) {
        if (context == null) return BuiltInThemes.LIGHT_ID;
        try {
            SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(context);
            if (prefs.contains(PREF_KEY)) {
                String saved = prefs.getString(PREF_KEY, null);
                return BuiltInThemes.normalize(context, saved);
            }
            if (prefs.contains("theme")) {
                try {
                    int legacy = prefs.getInt("theme", 0);
                    if (legacy == R.style.Theme_MyApp_Light) return BuiltInThemes.LIGHT_ID;
                    if (legacy == R.style.Theme_MyApp_Dark) return BuiltInThemes.DARK_ID;
                } catch (Exception ignored) {
                }
            }
            return BuiltInThemes.normalize(context, null);
        } catch (Exception e) {
            return BuiltInThemes.normalize(context, null);
        }
    }

    /** Persists a supported Light or Dark theme ID and notifies listeners. */
    public static void setCurrentId(Context context, String id) {
        String normalized = BuiltInThemes.normalize(context, id);
        try {
            if (context != null) {
                PreferenceManager.getDefaultSharedPreferences(context)
                        .edit()
                        .putString(PREF_KEY, normalized)
                        .apply();
            }
        } catch (Exception ignored) {
        }
        try {
            if (sAppContext == null && context != null) {
                sAppContext = context.getApplicationContext();
            }
            applyThemeIdState(normalized);
        } catch (Exception e) {
            bumpEpoch();
            notifyThemeChanged();
        }
    }

    /** Toggles between Default Light and Default Dark and returns the new dark state. */
    public static boolean toggleTheme(Context context) {
        boolean nextDark = !isDarkTheme(context);
        setCurrentId(context, nextDark ? BuiltInThemes.DARK_ID : BuiltInThemes.LIGHT_ID);
        return nextDark;
    }

    /** Alias kept for callers that read the active built-in base ID. */
    public static String appliedBaseId(Context context) {
        return getCurrentId(context);
    }

    /** Returns {@link AppCompatDelegate#MODE_NIGHT_YES} or {@link AppCompatDelegate#MODE_NIGHT_NO}. */
    public static int modeFor(Context context, String id) {
        return BuiltInThemes.nightMode(BuiltInThemes.normalize(context, id));
    }

    /** Returns the style resource of the active Light or Dark theme. */
    public static int currentStyleRes(Context context) {
        return BuiltInThemes.styleRes(getCurrentId(context));
    }

    /** Returns true when Default Dark is active. */
    public static boolean isDarkTheme(Context context) {
        if (context == null) return true;
        return BuiltInThemes.DARK_ID.equals(getCurrentId(context));
    }

    /** Returns true when the context configuration is in UI night mode. */
    public static boolean isSystemNightMode(Context context) {
        if (context == null) return false;
        try {
            int uiMode = context.getResources().getConfiguration().uiMode;
            return (uiMode & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
        } catch (Exception ignored) {
            return false;
        }
    }

    // ---------- activity application ----------

    /**
     * Applies the saved Light or Dark theme before {@code super.onCreate()}.
     * Do not call on an already-created activity; use {@link #applyInPlace(Activity)}.
     */
    public static void applySaved(Activity activity) {
        if (activity == null) return;
        if (sAppContext == null) {
            try {
                sAppContext = activity.getApplicationContext();
            } catch (Exception ignored) {
            }
        }
        String themeId = getCurrentId(activity);
        if (sLastSeenId == null) sLastSeenId = themeId;
        int styleRes = BuiltInThemes.styleRes(themeId);
        int nightMode = BuiltInThemes.nightMode(themeId);
        try {
            activity.setTheme(styleRes);
        } catch (Exception ignored) {
        }
        try {
            if (activity instanceof AppCompatActivity) {
                ((AppCompatActivity) activity).getDelegate().setLocalNightMode(nightMode);
            }
        } catch (Exception ignored) {
        }
        try {
            activity.getTheme().applyStyle(R.style.ThemeOverlay_MPManager_Defaults, false);
        } catch (Exception ignored) {
        }
        if (BuiltInThemes.DARK_ID.equals(themeId)) {
            applyMatteDarkPalette(activity);
        }
    }

    /** Restyles a live activity without asking AppCompat to recreate it. */
    public static void applyInPlace(Activity activity) {
        if (activity == null) return;
        try {
            if (sAppContext == null) sAppContext = activity.getApplicationContext();
        } catch (Exception ignored) {
        }
        String themeId = getCurrentId(activity);
        applyNightModeInPlace(activity, BuiltInThemes.nightMode(themeId));
        try {
            Resources.Theme base = activity.getResources().newTheme();
            base.applyStyle(BuiltInThemes.styleRes(themeId), true);
            activity.getTheme().setTo(base);
        } catch (Exception ignored) {
        }
        try {
            activity.getTheme().applyStyle(R.style.ThemeOverlay_MPManager_Defaults, false);
        } catch (Exception ignored) {
        }
        if (BuiltInThemes.DARK_ID.equals(themeId)) {
            applyMatteDarkPalette(activity);
        }
        try {
            applySystemBars(activity);
        } catch (Exception ignored) {
        }
    }

    private static void applyMatteDarkPalette(Context context) {
        if (context == null) return;
        try {
            context.getTheme().applyStyle(R.style.ThemeOverlay_MPManager_DarkPalette, true);
        } catch (Exception ignored) {
        }
    }

    /** Updates this activity's configuration night mode without recreating it. */
    @SuppressWarnings("deprecation")
    private static void applyNightModeInPlace(Activity activity, int mode) {
        try {
            Resources res = activity.getResources();
            Configuration current = res.getConfiguration();
            int target = mode == AppCompatDelegate.MODE_NIGHT_YES
                    ? Configuration.UI_MODE_NIGHT_YES
                    : Configuration.UI_MODE_NIGHT_NO;
            if ((current.uiMode & Configuration.UI_MODE_NIGHT_MASK) == target) return;
            Configuration configuration = new Configuration(current);
            configuration.uiMode = (configuration.uiMode & ~Configuration.UI_MODE_NIGHT_MASK)
                    | target;
            res.updateConfiguration(configuration, res.getDisplayMetrics());
        } catch (Exception ignored) {
        }
    }

    // ---------- chrome helpers ----------

    private static final int MAX_CHROME_VIEWS = 4096;

    /**
     * Re-applies system bars and restyles host Toolbars and Material TabLayouts
     * in place for activities that override {@code onThemeChanged()}.
     */
    public static boolean applyEditorChrome(Activity activity) {
        boolean any = false;
        try {
            applySystemBars(activity);
        } catch (Exception ignored) {
        }
        try {
            View content = activity.findViewById(android.R.id.content);
            if (content instanceof android.view.ViewGroup) {
                int[] visited = {0};
                any = applyChromeToChildren((android.view.ViewGroup) content, activity, visited);
            }
        } catch (Exception ignored) {
        }
        return any;
    }

    private static boolean applyChromeToChildren(android.view.ViewGroup parent,
                                                 Activity activity, int[] visited) {
        boolean any = false;
        for (int i = 0; i < parent.getChildCount(); i++) {
            if (visited[0] >= MAX_CHROME_VIEWS) return any;
            visited[0]++;
            View child = parent.getChildAt(i);
            if (child instanceof android.view.ViewGroup) {
                any |= applyChromeToChildren((android.view.ViewGroup) child, activity, visited);
            }
            if (child instanceof androidx.appcompat.widget.Toolbar toolbar) {
                try {
                    if (io.github.techsubodh.ui.editor.EditorChromeHelper.isDarkHeaderEditor(activity)) {
                        io.github.techsubodh.ui.editor.EditorChromeHelper.styleDarkToolbar(toolbar);
                        any = true;
                        continue;
                    }
                    toolbar.setBackground(new ColorDrawable(attrColor(activity, R.attr.mpTopBarSurface)));
                    int topBarContent = attrColor(activity, R.attr.mpTopBarContentColor);
                    int topBarSubtitle = attrColor(activity, R.attr.mpTopBarSubtitleColor);
                    toolbar.setTitleTextColor(topBarContent);
                    toolbar.setSubtitleTextColor(topBarSubtitle);
                    tintIcon(toolbar.getNavigationIcon(), topBarContent);
                    tintIcon(toolbar.getOverflowIcon(), topBarContent);
                    android.view.Menu menu = toolbar.getMenu();
                    if (menu != null) {
                        for (int m = 0; m < menu.size() && m < MAX_CHROME_VIEWS; m++) {
                            tintIcon(menu.getItem(m).getIcon(), topBarContent);
                        }
                    }
                    any = true;
                } catch (Throwable ignored) {
                }
            } else if (child instanceof android.widget.Toolbar toolbar) {
                try {
                    toolbar.setBackground(new ColorDrawable(attrColor(activity, R.attr.mpTopBarSurface)));
                    toolbar.setTitleTextColor(attrColor(activity, R.attr.mpTopBarContentColor));
                    toolbar.setSubtitleTextColor(attrColor(activity, R.attr.mpTopBarSubtitleColor));
                    any = true;
                } catch (Throwable ignored) {
                }
            } else if (child instanceof com.google.android.material.tabs.TabLayout tabs) {
                try {
                    tabs.setBackground(new ColorDrawable(attrColor(activity,
                            com.google.android.material.R.attr.colorSurface)));
                    int normal = attrColor(activity,
                            com.google.android.material.R.attr.colorOnSurfaceVariant);
                    int selected = attrColor(activity,
                            com.google.android.material.R.attr.colorPrimary);
                    tabs.setTabTextColors(normal, selected);
                    tabs.setSelectedTabIndicatorColor(selected);
                    any = true;
                } catch (Throwable ignored) {
                }
            }
        }
        return any;
    }

    /** Returns the highest elevated surface color available, falling back cleanly for night/day. */
    public static int elevatedSurfaceColor(Context context) {
        int color = attrColor(context, com.google.android.material.R.attr.colorSurfaceContainerHigh);
        if (color != Color.TRANSPARENT) return color;
        color = attrColor(context, com.google.android.material.R.attr.colorSurfaceContainer);
        if (color != Color.TRANSPARENT) return color;
        color = attrColor(context, com.google.android.material.R.attr.colorSurface);
        if (color != Color.TRANSPARENT) return color;
        return isSystemNightMode(context) ? 0xFF2B2930 : 0xFFFFFBFE;
    }

    /** Returns {@code colorOnSurface} with contrast fallback. */
    public static int onSurfaceColor(Context context, int surfaceColor) {
        int color = attrColor(context, com.google.android.material.R.attr.colorOnSurface);
        if (color != Color.TRANSPARENT
                && ThemePackEditorColors.isColorDark(color) != ThemePackEditorColors.isColorDark(surfaceColor)) {
            return color;
        }
        return ThemePackEditorColors.isColorDark(surfaceColor) ? 0xFFE6E1E5 : 0xFF1C1B1F;
    }

    /** Tints every menu and submenu icon in {@code menu} using {@code colorOnSurface}. */
    public static void tintMenuIcons(Context context, android.view.Menu menu) {
        if (context == null || menu == null) return;
        int color = attrColor(context, com.google.android.material.R.attr.colorOnSurface);
        if (color == Color.TRANSPARENT) return;
        tintMenuRecursive(menu, color);
    }

    private static void tintMenuRecursive(android.view.Menu menu, int color) {
        for (int i = 0; i < menu.size(); i++) {
            android.view.MenuItem item = menu.getItem(i);
            if (item == null) continue;
            tintIcon(item.getIcon(), color);
            if (item.hasSubMenu()) {
                tintMenuRecursive(item.getSubMenu(), color);
            }
        }
    }

    private static void tintIcon(android.graphics.drawable.Drawable icon, int color) {
        if (icon == null) return;
        try {
            icon.mutate().setColorFilter(color, android.graphics.PorterDuff.Mode.SRC_IN);
        } catch (Exception ignored) {
        }
    }

    // ---------- system bars ----------

    /** Applies status and navigation bar colors and icon contrast for Light or Dark mode. */
    public static void applySystemBars(Activity activity) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.LOLLIPOP) return;
        try {
            boolean lightBars = !isDarkTheme(activity);
            int surfaceColor = MaterialColors.getColor(activity,
                    com.google.android.material.R.attr.colorSurface, Color.TRANSPARENT);
            int statusBarColor = io.github.techsubodh.ui.editor.EditorChromeHelper.isDarkHeaderEditor(activity)
                    ? io.github.techsubodh.ui.editor.EditorChromeHelper.DARK_TOOLBAR_COLOR
                    : attrColor(activity, android.R.attr.statusBarColor);
            if (statusBarColor == Color.TRANSPARENT) statusBarColor = surfaceColor;
            int navigationBarColor = attrColor(activity, android.R.attr.navigationBarColor);
            if (navigationBarColor == Color.TRANSPARENT) navigationBarColor = surfaceColor;
            android.view.Window window = activity.getWindow();
            window.setStatusBarColor(statusBarColor);
            boolean lightNavSupported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1;
            if (lightBars && !lightNavSupported) {
                window.setNavigationBarColor(MaterialColors.getColor(activity,
                        com.google.android.material.R.attr.colorOnSurface, Color.BLACK));
            } else {
                window.setNavigationBarColor(navigationBarColor);
            }
            WindowInsetsControllerCompat controller =
                    WindowCompat.getInsetsController(window, window.getDecorView());
            // The MT Manager light top bar is dark blue, so status bar icons stay white.
            controller.setAppearanceLightStatusBars(false);
            controller.setAppearanceLightNavigationBars(lightBars && lightNavSupported);
        } catch (Exception ignored) {
        }
    }

    // ---------- plugin theme extras & overlay context ----------

    private static final Map<String, Integer> M3_ATTRS = m3Attrs();

    private static Map<String, Integer> m3Attrs() {
        Map<String, Integer> attrs = new LinkedHashMap<>();
        attrs.put("colorPrimary", com.google.android.material.R.attr.colorPrimary);
        attrs.put("colorOnPrimary", com.google.android.material.R.attr.colorOnPrimary);
        attrs.put("colorPrimaryContainer", com.google.android.material.R.attr.colorPrimaryContainer);
        attrs.put("colorOnPrimaryContainer", com.google.android.material.R.attr.colorOnPrimaryContainer);
        attrs.put("colorSecondary", com.google.android.material.R.attr.colorSecondary);
        attrs.put("colorOnSecondary", com.google.android.material.R.attr.colorOnSecondary);
        attrs.put("colorSecondaryContainer", com.google.android.material.R.attr.colorSecondaryContainer);
        attrs.put("colorOnSecondaryContainer", com.google.android.material.R.attr.colorOnSecondaryContainer);
        attrs.put("colorTertiary", com.google.android.material.R.attr.colorTertiary);
        attrs.put("colorOnTertiary", com.google.android.material.R.attr.colorOnTertiary);
        attrs.put("colorTertiaryContainer", com.google.android.material.R.attr.colorTertiaryContainer);
        attrs.put("colorOnTertiaryContainer", com.google.android.material.R.attr.colorOnTertiaryContainer);
        attrs.put("colorErrorContainer", com.google.android.material.R.attr.colorErrorContainer);
        attrs.put("colorOnErrorContainer", com.google.android.material.R.attr.colorOnErrorContainer);
        attrs.put("colorSurfaceInverse", com.google.android.material.R.attr.colorSurfaceInverse);
        attrs.put("colorOnSurfaceInverse", com.google.android.material.R.attr.colorOnSurfaceInverse);
        attrs.put("colorPrimaryInverse", com.google.android.material.R.attr.colorPrimaryInverse);
        attrs.put("colorSurfaceDim", com.google.android.material.R.attr.colorSurfaceDim);
        attrs.put("colorSurfaceBright", com.google.android.material.R.attr.colorSurfaceBright);
        attrs.put("colorError", com.google.android.material.R.attr.colorError);
        attrs.put("colorOnError", com.google.android.material.R.attr.colorOnError);
        attrs.put("colorOutline", com.google.android.material.R.attr.colorOutline);
        attrs.put("colorOutlineVariant", com.google.android.material.R.attr.colorOutlineVariant);
        attrs.put("colorSurface", com.google.android.material.R.attr.colorSurface);
        attrs.put("colorOnSurface", com.google.android.material.R.attr.colorOnSurface);
        attrs.put("colorSurfaceVariant", com.google.android.material.R.attr.colorSurfaceVariant);
        attrs.put("colorOnSurfaceVariant", com.google.android.material.R.attr.colorOnSurfaceVariant);
        attrs.put("colorSurfaceContainerLowest", com.google.android.material.R.attr.colorSurfaceContainerLowest);
        attrs.put("colorSurfaceContainerLow", com.google.android.material.R.attr.colorSurfaceContainerLow);
        attrs.put("colorSurfaceContainer", com.google.android.material.R.attr.colorSurfaceContainer);
        attrs.put("colorSurfaceContainerHigh", com.google.android.material.R.attr.colorSurfaceContainerHigh);
        attrs.put("colorSurfaceContainerHighest", com.google.android.material.R.attr.colorSurfaceContainerHighest);
        return attrs;
    }

    private static Integer appTokenFallback(Context themed, String token) {
        return switch (token) {
            case "wallpaper_scrim" -> 0x66000000;
            case "folder_icon_bg", "file_icon_bg" ->
                    attrColor(themed, com.google.android.material.R.attr.colorSecondaryContainer);
            case "list_highlight" ->
                    attrColor(themed, com.google.android.material.R.attr.colorSurfaceContainerHigh);
            case "nav_bar", "status_bar", "editor_background", "editor_gutter" ->
                    attrColor(themed, com.google.android.material.R.attr.colorSurface);
            case "editor_text" ->
                    attrColor(themed, com.google.android.material.R.attr.colorOnSurface);
            case "editor_line_number", "editor_line_number_current" ->
                    attrColor(themed, com.google.android.material.R.attr.colorOnSurfaceVariant);
            case "editor_selection" ->
                    attrColor(themed, com.google.android.material.R.attr.colorSecondaryContainer);
            case "editor_current_line" ->
                    attrColor(themed, com.google.android.material.R.attr.colorSurfaceContainerHigh);
            case "editor_match_highlight" ->
                    attrColor(themed, com.google.android.material.R.attr.colorPrimaryContainer);
            default -> null;
        };
    }

    private static int attrColor(Context context, int attr) {
        try {
            return MaterialColors.getColor(context, attr, Color.TRANSPARENT);
        } catch (Exception e) {
            return Color.TRANSPARENT;
        }
    }

    /** Publishes the active built-in Light or Dark palette to plugin activities. */
    public static void applyPluginThemeExtras(Context context, Intent intent) {
        if (intent == null) return;
        try {
            Context app = context == null ? null : context.getApplicationContext();
            if (app == null) return;
            if (sAppContext == null) sAppContext = app;
            String baseId = getCurrentId(app);
            boolean dark = BuiltInThemes.DARK_ID.equals(baseId);
            Context themed = resolveThemedContext(app, context);
            int accent = attrColor(themed, com.google.android.material.R.attr.colorPrimary);
            Bundle palette = new Bundle();
            for (String token : ThemePackContracts.COLOR_TOKENS) {
                Integer attr = M3_ATTRS.get(token);
                Integer color = attr != null ? attrColor(themed, attr) : appTokenFallback(themed, token);
                if (color != null) palette.putInt(token, color);
            }
            PluginTheme.putThemeExtras(intent, baseId, dark, accent != 0, accent, palette);
        } catch (Exception ignored) {
        }
    }

    /** Returns a context themed with the active Light or Dark style for overlay windows. */
    public static Context overlayContext(Context caller) {
        if (caller == null) return null;
        Context app = caller.getApplicationContext();
        if (app == null) app = caller;
        return resolveThemedContext(app, caller);
    }

    private static Context resolveThemedContext(Context app, Context caller) {
        if (caller instanceof Activity) return caller;
        try {
            ContextThemeWrapper wrapper = new ContextThemeWrapper(app, currentStyleRes(app));
            if (isDarkTheme(app)) {
                applyMatteDarkPalette(wrapper);
            }
            return wrapper;
        } catch (Exception e) {
            return app;
        }
    }
}

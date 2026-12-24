package io.github.techsubodh.ui.editor;

import android.app.Activity;
import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.os.Build;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.widget.Toolbar;
import androidx.core.graphics.drawable.DrawableCompat;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;
import androidx.drawerlayout.widget.DrawerLayout;

import com.honey.product.R;

/**
 * Shared chrome and transition helper for all SB-Manager editor activities.
 *
 * <p>Uses the exact status-bar inset backdrop approach proven in {@code MainActivity}:
 * <ul>
 *     <li>{@code BaseActivity}'s single {@code android.R.id.content} top inset remains
 *         untouched so editor toolbars stay at slim standard height ({@code 56dp}) with
 *         zero double-padding.</li>
 *     <li>A dedicated {@code #333333} backdrop {@link View} inside {@code decorView}
 *         paints behind the transparent status bar on edge-to-edge Android 15+/16+/17+.</li>
 *     <li>Status bar icons are forced crisp white ({@code setAppearanceLightStatusBars(false)}).</li>
 *     <li>Smooth slide-in-from-right / slide-out-to-right transitions on API 23–37.</li>
 * </ul>
 */
public final class EditorChromeHelper {

    public static final int DARK_TOOLBAR_COLOR = 0xFF333333;
    public static final int DARK_SUBHEADER_COLOR = 0xFF424242;
    public static final int DARK_TOOLBAR_CONTENT = Color.WHITE;
    public static final int DARK_TOOLBAR_SUBTITLE = 0xFFE0E0E0;

    private static final String BACKDROP_TAG = "sb_editor_status_backdrop";

    private EditorChromeHelper() {
    }

    /**
     * Paints the status bar area {@code #333333} behind white icons using the exact
     * {@code MainActivity} decor backdrop pattern, keeping the toolbar at slim 56dp height.
     */
    public static void applySeamlessDarkStatusBar(@NonNull Activity activity,
                                                  @Nullable View topBarContainer) {
        applySeamlessDarkStatusBar(activity, topBarContainer, null);
    }

    /**
     * Same as {@link #applySeamlessDarkStatusBar(Activity, View)} with an optional secondary
     * drawer header styled in the same {@code #333333} dark tone (no extra top padding).
     */
    public static void applySeamlessDarkStatusBar(@NonNull Activity activity,
                                                  @Nullable View topBarContainer,
                                                  @Nullable View drawerTopBar) {
        Window window = activity.getWindow();
        if (window == null) return;

        try {
            WindowCompat.setDecorFitsSystemWindows(window, false);
            window.clearFlags(WindowManager.LayoutParams.FLAG_TRANSLUCENT_STATUS);
            window.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS);
            window.setStatusBarColor(DARK_TOOLBAR_COLOR);

            WindowInsetsControllerCompat controller =
                    WindowCompat.getInsetsController(window, window.getDecorView());
            if (controller != null) {
                // Always keep status bar icons white over the #333333 dark band.
                controller.setAppearanceLightStatusBars(false);
            }
        } catch (Throwable ignored) {
        }

        // Exact MainActivity pattern: paint the status bar inset directly in decorView,
        // leaving BaseActivity's single android.R.id.content padding intact so the
        // toolbar stays slim (56dp) with zero double top gap.
        updateStatusBarInsetBackdrop(activity, DARK_TOOLBAR_COLOR);

        if (topBarContainer != null) {
            topBarContainer.setBackgroundColor(DARK_TOOLBAR_COLOR);
            if (topBarContainer instanceof Toolbar toolbar) {
                styleDarkToolbar(toolbar);
            }
        }
        if (drawerTopBar != null) {
            drawerTopBar.setBackgroundColor(DARK_TOOLBAR_COLOR);
            if (drawerTopBar instanceof Toolbar toolbar) {
                styleDarkToolbar(toolbar);
            }
        }

        View maybeDrawer = activity.findViewById(R.id.drawer_layout);
        if (maybeDrawer instanceof DrawerLayout drawerLayout) {
            drawerLayout.setStatusBarBackgroundColor(DARK_TOOLBAR_COLOR);
        }
    }

    private static void updateStatusBarInsetBackdrop(@NonNull Activity activity, int color) {
        View decorView = activity.getWindow().getDecorView();
        if (!(decorView instanceof ViewGroup decorGroup)) return;
        View backdrop = decorGroup.findViewWithTag(BACKDROP_TAG);
        if (backdrop == null) {
            backdrop = new View(activity);
            backdrop.setTag(BACKDROP_TAG);
            backdrop.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            decorGroup.addView(backdrop,
                    new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0));
            final View backdropRef = backdrop;
            ViewCompat.setOnApplyWindowInsetsListener(decorView, (view, insets) -> {
                int insetHeight = insets.getInsets(WindowInsetsCompat.Type.statusBars()).top;
                ViewGroup.LayoutParams lp = backdropRef.getLayoutParams();
                if (lp != null && lp.height != insetHeight) {
                    lp.height = insetHeight;
                    backdropRef.setLayoutParams(lp);
                }
                // Return insets unconsumed so BaseActivity's content listener still applies
                // the single top/bottom/IME inset once.
                return insets;
            });
        }
        backdrop.setBackgroundColor(color);
        ViewCompat.requestApplyInsets(decorView);
    }

    /** Applies consistent dark {@code #333333} background and white icons/text to a toolbar. */
    public static void styleDarkToolbar(@Nullable Toolbar toolbar) {
        if (toolbar == null) return;
        toolbar.setBackgroundColor(DARK_TOOLBAR_COLOR);
        toolbar.setTitleTextColor(DARK_TOOLBAR_CONTENT);
        toolbar.setSubtitleTextColor(DARK_TOOLBAR_SUBTITLE);
        tintDrawableWhite(toolbar.getNavigationIcon());
        tintDrawableWhite(toolbar.getOverflowIcon());
        tintDrawableWhite(toolbar.getCollapseIcon());
        tintMenuIconsWhite(toolbar.getMenu());
    }

    /** Tints all icons in a toolbar menu to crisp white. */
    public static void tintMenuIconsWhite(@Nullable Menu menu) {
        if (menu == null) return;
        for (int i = 0; i < menu.size(); i++) {
            MenuItem item = menu.getItem(i);
            if (item == null) continue;
            tintDrawableWhite(item.getIcon());
            if (item.hasSubMenu()) {
                tintMenuIconsWhite(item.getSubMenu());
            }
        }
    }

    private static void tintDrawableWhite(@Nullable Drawable drawable) {
        if (drawable == null) return;
        try {
            Drawable wrapped = DrawableCompat.wrap(drawable.mutate());
            DrawableCompat.setTint(wrapped, DARK_TOOLBAR_CONTENT);
        } catch (Throwable ignored) {
        }
    }

    /**
     * Installs smooth slide-in-from-right open and slide-out-to-right close transitions
     * on the entering editor activity. Safe to call in {@code onCreate()}.
     */
    public static void installTransitions(@NonNull Activity activity) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            try {
                activity.overrideActivityTransition(
                        Activity.OVERRIDE_TRANSITION_OPEN,
                        R.anim.mp_slide_in_right,
                        R.anim.mp_slide_out_left);
                activity.overrideActivityTransition(
                        Activity.OVERRIDE_TRANSITION_CLOSE,
                        android.R.anim.slide_in_left,
                        R.anim.mp_slide_out_right);
                return;
            } catch (Throwable ignored) {
            }
        }
        try {
            activity.overridePendingTransition(R.anim.mp_slide_in_right, R.anim.mp_slide_out_left);
        } catch (Throwable ignored) {
        }
    }

    /** Plays the smooth slide-in-from-right transition on the launching caller activity. */
    public static void applyOpenTransition(@Nullable Activity caller) {
        if (caller == null) return;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            return;
        }
        try {
            caller.overridePendingTransition(R.anim.mp_slide_in_right, R.anim.mp_slide_out_left);
        } catch (Throwable ignored) {
        }
    }

    /** Plays the smooth slide-out-to-right transition when closing an editor activity. */
    public static void applyCloseTransition(@NonNull Activity activity) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            try {
                activity.overrideActivityTransition(
                        Activity.OVERRIDE_TRANSITION_CLOSE,
                        android.R.anim.slide_in_left,
                        R.anim.mp_slide_out_right);
                return;
            } catch (Throwable ignored) {
            }
        }
        try {
            activity.overridePendingTransition(android.R.anim.slide_in_left, R.anim.mp_slide_out_right);
        } catch (Throwable ignored) {
        }
    }

    /** Returns true for editor activities that own the fixed dark {@code #333333} header band. */
    public static boolean isDarkHeaderEditor(@Nullable Activity activity) {
        if (activity == null) return false;
        String name = activity.getClass().getSimpleName();
        return "TextEditorActivity".equals(name)
                || "DexEditorActivity".equals(name)
                || "HexEditorActivity".equals(name)
                || "ArscTextActivity".equals(name)
                || "PagedTextEditorActivity".equals(name)
                || "AxmlStringPoolActivity".equals(name);
    }
}

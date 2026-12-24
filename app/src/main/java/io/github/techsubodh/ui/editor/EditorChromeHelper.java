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
import androidx.core.graphics.Insets;
import androidx.core.graphics.drawable.DrawableCompat;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;

import com.honey.product.R;

import java.util.WeakHashMap;

/**
 * Shared chrome and transition helper for all SB-Manager editor activities.
 *
 * <p>Provides:
 * <ul>
 *     <li>A seamless continuous {@code #333333} dark status bar + toolbar band across
 *         all Android versions, including edge-to-edge Android 15+/16+/17+.</li>
 *     <li>Consistent white status bar icons and crisp white toolbar chrome icons.</li>
 *     <li>Smooth slide-in-from-right / slide-out-to-right activity transitions using
 *         {@code overrideActivityTransition} on API 34+ and {@code overridePendingTransition}
 *         on older releases.</li>
 * </ul>
 */
public final class EditorChromeHelper {

    public static final int DARK_TOOLBAR_COLOR = 0xFF333333;
    public static final int DARK_SUBHEADER_COLOR = 0xFF424242;
    public static final int DARK_TOOLBAR_CONTENT = Color.WHITE;
    public static final int DARK_TOOLBAR_SUBTITLE = 0xFFE0E0E0;

    private static final WeakHashMap<View, int[]> BASE_PADDING = new WeakHashMap<>();

    private EditorChromeHelper() {
    }

    /**
     * Extends the dark {@code #333333} toolbar background seamlessly behind the status bar,
     * forces white status bar icons, and handles bottom navigation/IME insets safely.
     */
    public static void applySeamlessDarkStatusBar(@NonNull Activity activity,
                                                  @Nullable View topBarContainer) {
        applySeamlessDarkStatusBar(activity, topBarContainer, null);
    }

    /**
     * Same as {@link #applySeamlessDarkStatusBar(Activity, View)} with an optional secondary
     * drawer header view that should also receive top status bar padding.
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
                // Force white status bar icons on the dark #333333 band in BOTH Light and Dark themes.
                controller.setAppearanceLightStatusBars(false);
            }
        } catch (Throwable ignored) {
        }

        if (topBarContainer != null) {
            topBarContainer.setBackgroundColor(DARK_TOOLBAR_COLOR);
            applyTopInsetPadding(topBarContainer);
            if (topBarContainer instanceof Toolbar toolbar) {
                styleDarkToolbar(toolbar);
            }
        }
        if (drawerTopBar != null) {
            drawerTopBar.setBackgroundColor(DARK_TOOLBAR_COLOR);
            applyTopInsetPadding(drawerTopBar);
        }

        // Override BaseActivity's android.R.id.content listener which otherwise adds
        // sys.top padding above the dark toolbar, exposing the light window background
        // behind the status bar on edge-to-edge Android 15+/16+/17+.
        View content = activity.findViewById(android.R.id.content);
        if (content != null) {
            content.setPadding(content.getPaddingLeft(), 0, content.getPaddingRight(), content.getPaddingBottom());
            ViewCompat.setOnApplyWindowInsetsListener(content, (v, insets) -> {
                Insets sys = insets.getInsets(WindowInsetsCompat.Type.systemBars()
                        | WindowInsetsCompat.Type.displayCutout());
                Insets ime = insets.getInsets(WindowInsetsCompat.Type.ime());
                int top = topBarContainer == null ? sys.top : 0;
                int bottom = Math.max(sys.bottom, ime.bottom);
                v.setPadding(sys.left, top, sys.right, bottom);
                return insets;
            });
            ViewCompat.requestApplyInsets(content);
        }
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

    private static void applyTopInsetPadding(@NonNull View view) {
        int[] base = recordBasePadding(view);
        ViewCompat.setOnApplyWindowInsetsListener(view, (v, insets) -> {
            Insets topInsets = insets.getInsets(
                    WindowInsetsCompat.Type.statusBars() | WindowInsetsCompat.Type.displayCutout());
            Insets barInsets = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(
                    base[0] + barInsets.left,
                    base[1] + topInsets.top,
                    base[2] + barInsets.right,
                    base[3]);
            return insets;
        });
        ViewCompat.requestApplyInsets(view);
    }

    private static void applyBottomAndHorizontalInsets(@NonNull View root, boolean includeTop) {
        int[] base = recordBasePadding(root);
        ViewCompat.setOnApplyWindowInsetsListener(root, (v, insets) -> {
            Insets sys = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            Insets ime = insets.getInsets(WindowInsetsCompat.Type.ime());
            int top = includeTop ? insets.getInsets(
                    WindowInsetsCompat.Type.statusBars() | WindowInsetsCompat.Type.displayCutout()).top : 0;
            int bottom = Math.max(sys.bottom, ime.bottom);
            v.setPadding(base[0], base[1] + top, base[2], base[3] + bottom);
            return insets;
        });
        ViewCompat.requestApplyInsets(root);
    }

    private static int[] recordBasePadding(@NonNull View view) {
        int[] existing = BASE_PADDING.get(view);
        if (existing != null) return existing;
        int[] base = new int[]{
                view.getPaddingLeft(),
                view.getPaddingTop(),
                view.getPaddingRight(),
                view.getPaddingBottom()
        };
        BASE_PADDING.put(view, base);
        return base;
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
            // API 34+ uses the entering activity's OVERRIDE_TRANSITION_OPEN registered in onCreate().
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

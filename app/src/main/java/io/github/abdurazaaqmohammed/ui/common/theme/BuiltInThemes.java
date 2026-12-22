package io.github.abdurazaaqmohammed.ui.common.theme;

import android.content.Context;
import android.content.res.Configuration;

import androidx.appcompat.app.AppCompatDelegate;

import com.honey.product.R;

/**
 * Defines the two built-in themes backed by styles.xml: Default Light and Default Dark.
 */
public final class BuiltInThemes {

    public static final String LIGHT_ID = "myapp_light";
    public static final String DARK_ID = "myapp_dark";

    private BuiltInThemes() {
    }

    /** Returns true only for the two supported built-in theme IDs. */
    public static boolean isSupported(String id) {
        return LIGHT_ID.equals(id) || DARK_ID.equals(id);
    }

    /**
     * Maps any saved or legacy theme ID to one of the two supported modes.
     * Removed black theme falls back to Dark; unknown or removed IDs fall back
     * to the current device night mode without crashing.
     */
    public static String normalize(Context context, String id) {
        if (LIGHT_ID.equals(id)) return LIGHT_ID;
        if (DARK_ID.equals(id)) return DARK_ID;
        if ("myapp_black".equals(id)) return DARK_ID;
        return isDeviceNight(context) ? DARK_ID : LIGHT_ID;
    }

    /** Returns the style resource for a supported theme ID. */
    public static int styleRes(String id) {
        return DARK_ID.equals(id) ? R.style.Theme_MyApp_Dark : R.style.Theme_MyApp_Light;
    }

    /** Returns the AppCompat night mode for a supported theme ID. */
    public static int nightMode(String id) {
        return DARK_ID.equals(id)
                ? AppCompatDelegate.MODE_NIGHT_YES
                : AppCompatDelegate.MODE_NIGHT_NO;
    }

    private static boolean isDeviceNight(Context context) {
        if (context == null) return false;
        try {
            int uiMode = context.getResources().getConfiguration().uiMode;
            return (uiMode & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
        } catch (Exception ignored) {
            return false;
        }
    }
}

package io.github.techsubodh.ui.common.util;

import android.widget.EditText;

import androidx.annotation.NonNull;

/**
 * Delegates to {@link FloatingTextActionMenu} so all {@link EditText} dialogs share
 * one customizable MT Manager-style floating text action toolbar.
 */
public final class MtSelectionBarHelper {

    private MtSelectionBarHelper() {
    }

    public static void attach(@NonNull EditText editText) {
        FloatingTextActionMenu.attach(editText);
    }
}

package io.github.techsubodh.ui.editor;

import android.graphics.drawable.Drawable;
import android.view.MenuItem;
import android.view.View;

import androidx.annotation.Nullable;

/**
 * Shared reactive toolbar state controller for Undo, Redo, and Save controls
 * across all editors in SB Manager (Text/XML/AXML, Smali/DEX, Hex, ARSC,
 * Paged Text, and AXML String Pool).
 *
 * <p>Disabled controls are made non-enabled, non-clickable, and visually dimmed
 * to {@link #ALPHA_DISABLED} (~0.35f / 90 out of 255) so toolbar icons never
 * appear active on a clean document or empty undo/redo stack.</p>
 */
public final class EditorToolbarState {

    public static final float ALPHA_ENABLED = 1.0f;
    public static final float ALPHA_DISABLED = 0.35f;
    public static final int ICON_ALPHA_ENABLED = 255;
    public static final int ICON_ALPHA_DISABLED = 90;

    private EditorToolbarState() {
    }

    /** Updates an ImageButton / View control with enabled, clickable, and dimmed alpha state. */
    public static void applyButton(@Nullable View button, boolean enabled) {
        if (button == null) return;
        button.setEnabled(enabled);
        button.setClickable(enabled);
        button.setAlpha(enabled ? ALPHA_ENABLED : ALPHA_DISABLED);
    }

    /** Updates a toolbar MenuItem and dims its icon alpha cleanly when disabled. */
    public static void applyMenuItem(@Nullable MenuItem item, boolean enabled) {
        if (item == null) return;
        item.setEnabled(enabled);
        Drawable icon = item.getIcon();
        if (icon != null) {
            Drawable mutated = icon.mutate();
            mutated.setAlpha(enabled ? ICON_ALPHA_ENABLED : ICON_ALPHA_DISABLED);
            item.setIcon(mutated);
        }
    }

    /** Convenience helper applying reactive state to Undo, Redo, and Save toolbar Views. */
    public static void applyAll(@Nullable View undo, @Nullable View redo, @Nullable View save,
                                boolean canUndo, boolean canRedo, boolean isDirty) {
        applyButton(undo, canUndo);
        applyButton(redo, canRedo);
        applyButton(save, isDirty);
    }

    /** Convenience helper applying reactive state to Undo, Redo, and Save MenuItems. */
    public static void applyAllMenu(@Nullable MenuItem undo, @Nullable MenuItem redo, @Nullable MenuItem save,
                                    boolean canUndo, boolean canRedo, boolean isDirty) {
        applyMenuItem(undo, canUndo);
        applyMenuItem(redo, canRedo);
        applyMenuItem(save, isDirty);
    }
}

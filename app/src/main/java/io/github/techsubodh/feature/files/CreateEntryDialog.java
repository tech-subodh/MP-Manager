package io.github.techsubodh.feature.files;

import android.app.Activity;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.os.Build;
import android.text.InputType;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.view.inputmethod.InputMethodManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;

import com.honey.product.R;

import java.util.Locale;

import io.github.techsubodh.ui.common.base.BaseDialog;
import io.github.techsubodh.ui.common.theme.ThemeRegistry;
import io.github.techsubodh.ui.common.util.AppFont;
import io.github.techsubodh.ui.common.util.FloatingTextActionMenu;

/**
 * Compact MT Manager-style "Create" dialog:
 * minimal corner radius (3dp), top-left title, single-line accent-underlined EditText
 * with custom floating text action menu, and exact [CANCEL]      [FILE]  [FOLDER] buttons.
 */
public final class CreateEntryDialog {

    private static final int ACCENT_BLUE = 0xFF2196F3;

    public interface Callback {
        void onCreate(@NonNull String rawName, boolean directory);
    }

    private CreateEntryDialog() {
    }

    public static AlertDialog show(@NonNull Activity activity, @NonNull Callback callback) {
        var builder = BaseDialog.builder(activity);
        Context dialogCtx = builder.getContext();
        float d = dialogCtx.getResources().getDisplayMetrics().density;
        boolean dark = ThemeRegistry.isDarkTheme(dialogCtx);

        int surfaceColor = dark ? 0xFF2B2B2B : 0xFFFFFFFF;
        int titleColor = dark ? 0xFFEFEFEF : 0xFF212121;
        int textColor = dark ? 0xFFEEEEEE : 0xFF212121;
        int hintColor = dark ? 0x80EEEEEE : 0x80212121;
        int rippleColor = dark ? 0x262196F3 : 0x1F2196F3;

        LinearLayout root = new LinearLayout(dialogCtx);
        root.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(surfaceColor);
        bg.setCornerRadius(3f * d);
        root.setBackground(bg);

        // Top-left title "Create"
        TextView title = new TextView(dialogCtx);
        title.setText(R.string.create);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f);
        title.setTextColor(titleColor);
        title.setTypeface(title.getTypeface(), android.graphics.Typeface.BOLD);
        title.setPaddingRelative(Math.round(24 * d), Math.round(20 * d),
                Math.round(24 * d), Math.round(6 * d));
        AppFont.applyTo(title);
        root.addView(title, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // Clean single-line underlined EditText (accent blue underline)
        LinearLayout inputWrap = new LinearLayout(dialogCtx);
        inputWrap.setOrientation(LinearLayout.VERTICAL);
        inputWrap.setPaddingRelative(Math.round(22 * d), Math.round(8 * d),
                Math.round(22 * d), Math.round(14 * d));

        EditText input = new EditText(dialogCtx);
        input.setId(R.id.m_et_edittext);
        input.setSingleLine(true);
        input.setMaxLines(1);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        input.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f);
        input.setTextColor(textColor);
        input.setHintTextColor(hintColor);
        input.setBackgroundTintList(ColorStateList.valueOf(ACCENT_BLUE));
        input.setHighlightColor(0x4D2196F3);
        input.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
        input.setPaddingRelative(Math.round(2 * d), Math.round(8 * d),
                Math.round(2 * d), Math.round(10 * d));
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            input.setTextCursorDrawable(null);
        }
        AppFont.applyTo(input);
        FloatingTextActionMenu.attach(input);
        inputWrap.addView(input, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        root.addView(inputWrap, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // Exact button bar: [CANCEL]          [FILE]  [FOLDER]
        LinearLayout btnBar = new LinearLayout(dialogCtx);
        btnBar.setOrientation(LinearLayout.HORIZONTAL);
        btnBar.setGravity(Gravity.CENTER_VERTICAL);
        btnBar.setPaddingRelative(Math.round(12 * d), Math.round(4 * d),
                Math.round(12 * d), Math.round(8 * d));

        Button cancelBtn = makeDialogButton(dialogCtx,
                dialogCtx.getString(android.R.string.cancel).toUpperCase(Locale.ROOT),
                rippleColor, d);
        Button fileBtn = makeDialogButton(dialogCtx,
                dialogCtx.getString(R.string.file).toUpperCase(Locale.ROOT),
                rippleColor, d);
        Button folderBtn = makeDialogButton(dialogCtx,
                dialogCtx.getString(R.string.folder).toUpperCase(Locale.ROOT),
                rippleColor, d);

        btnBar.addView(cancelBtn, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        View spacer = new View(dialogCtx);
        btnBar.addView(spacer, new LinearLayout.LayoutParams(0, 1, 1f));

        LinearLayout.LayoutParams fileLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        fileLp.setMarginEnd(Math.round(6 * d));
        btnBar.addView(fileBtn, fileLp);

        btnBar.addView(folderBtn, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        root.addView(btnBar, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        AlertDialog dialog = builder.setView(root).create();
        cancelBtn.setOnClickListener(v -> dialog.dismiss());
        fileBtn.setOnClickListener(v -> {
            String raw = input.getText() != null ? input.getText().toString().trim() : "";
            dialog.dismiss();
            callback.onCreate(raw, false);
        });
        folderBtn.setOnClickListener(v -> {
            String raw = input.getText() != null ? input.getText().toString().trim() : "";
            dialog.dismiss();
            callback.onCreate(raw, true);
        });

        Window window = dialog.getWindow();
        if (window != null) {
            window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            window.setWindowAnimations(R.style.Animation_MPManager_Dialog);
            window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            WindowManager.LayoutParams lp = window.getAttributes();
            lp.dimAmount = 0.50f;
            window.setAttributes(lp);
            window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE
                    | WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        }

        dialog.setOnShowListener(dIf -> {
            input.requestFocus();
            input.post(() -> {
                try {
                    InputMethodManager imm = (InputMethodManager) dialogCtx
                            .getSystemService(Context.INPUT_METHOD_SERVICE);
                    if (imm != null) imm.showSoftInput(input, InputMethodManager.SHOW_IMPLICIT);
                } catch (Exception ignored) {
                }
            });
        });

        dialog.show();
        if (window != null) {
            int maxW = Math.round(activity.getResources().getDisplayMetrics().widthPixels * 0.88f);
            window.setLayout(maxW, ViewGroup.LayoutParams.WRAP_CONTENT);
        }
        return dialog;
    }

    private static Button makeDialogButton(Context ctx, String label, int rippleColor, float d) {
        Button btn = new Button(ctx);
        btn.setText(label);
        btn.setAllCaps(true);
        btn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
        btn.setTextColor(ACCENT_BLUE);
        btn.setMinHeight(Math.round(48 * d));
        btn.setMinimumHeight(Math.round(48 * d));
        btn.setMinWidth(Math.round(48 * d));
        btn.setMinimumWidth(Math.round(48 * d));
        int padH = Math.round(12 * d);
        btn.setPaddingRelative(padH, 0, padH, 0);
        btn.setStateListAnimator(null);
        btn.setBackground(new RippleDrawable(ColorStateList.valueOf(rippleColor), null,
                new ColorDrawable(Color.WHITE)));
        AppFont.applyTo(btn);
        return btn;
    }
}

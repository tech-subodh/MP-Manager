package io.github.techsubodh.ui.common.util;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.os.Build;
import android.text.Editable;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.ActionMode;
import android.view.Gravity;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.PopupWindow;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.DrawableRes;
import androidx.annotation.NonNull;

import com.honey.product.R;

import java.util.Locale;

import io.github.techsubodh.ui.common.theme.ThemeRegistry;

/**
 * Installs an MT Manager-style compact floating icon selection bar on an EditText:
 * Select All, Cut, Copy, Paste, Translate, and More (overflow with Text transfer, case tools, share).
 */
public final class MtSelectionBarHelper {

    private MtSelectionBarHelper() {
    }

    public static void attach(@NonNull EditText editText) {
        final PopupWindow[] barHolder = {null};
        final Runnable dismissBar = () -> {
            if (barHolder[0] != null) {
                try {
                    if (barHolder[0].isShowing()) barHolder[0].dismiss();
                } catch (Exception ignored) {
                }
                barHolder[0] = null;
            }
        };

        editText.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
            @Override public void onViewAttachedToWindow(@NonNull View v) {}
            @Override public void onViewDetachedFromWindow(@NonNull View v) {
                dismissBar.run();
            }
        });

        editText.setCustomSelectionActionModeCallback(new ActionMode.Callback() {
            @Override
            public boolean onCreateActionMode(ActionMode mode, Menu menu) {
                menu.clear();
                editText.post(() -> showBar(editText, mode, barHolder, dismissBar));
                return true;
            }

            @Override
            public boolean onPrepareActionMode(ActionMode mode, Menu menu) {
                menu.clear();
                return false;
            }

            @Override
            public boolean onActionItemClicked(ActionMode mode, MenuItem item) {
                return false;
            }

            @Override
            public void onDestroyActionMode(ActionMode mode) {
                dismissBar.run();
            }
        });
    }

    private static void showBar(EditText editText, ActionMode mode, PopupWindow[] barHolder, Runnable dismissBar) {
        if (!editText.isAttachedToWindow()) return;
        dismissBar.run();
        Context ctx = editText.getContext();
        float d = ctx.getResources().getDisplayMetrics().density;
        boolean dark = ThemeRegistry.isDarkTheme(ctx);
        int bgColor = dark ? 0xFF333333 : 0xFFFFFFFF;
        int iconColor = dark ? 0xFFE6E6E6 : 0xFF424242;
        int rippleColor = dark ? 0x26FFFFFF : 0x1A000000;

        LinearLayout row = new LinearLayout(ctx);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        int padH = Math.round(4 * d);
        int padV = Math.round(2 * d);
        row.setPadding(padH, padV, padH, padV);

        GradientDrawable card = new GradientDrawable();
        card.setColor(bgColor);
        card.setCornerRadius(6f * d);
        if (dark) {
            card.setStroke(Math.max(1, Math.round(0.5f * d)), 0x22FFFFFF);
        }
        row.setBackground(card);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            row.setElevation(10f * d);
        }

        PopupWindow popup = new PopupWindow(row,
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, false);
        popup.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        popup.setOutsideTouchable(false);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            popup.setElevation(10f * d);
        }
        barHolder[0] = popup;

        int btnSize = Math.round(40 * d);
        // 1. Select All
        row.addView(iconBtn(ctx, R.drawable.baseline_select_all_24, "Select all", iconColor, rippleColor, btnSize, d, () -> {
            editText.selectAll();
        }));
        // 2. Cut
        row.addView(iconBtn(ctx, R.drawable.baseline_content_cut_24, "Cut", iconColor, rippleColor, btnSize, d, () -> {
            copySelected(editText, true);
            mode.finish();
        }));
        // 3. Copy
        row.addView(iconBtn(ctx, R.drawable.baseline_content_copy_24, "Copy", iconColor, rippleColor, btnSize, d, () -> {
            copySelected(editText, false);
            mode.finish();
        }));
        // 4. Paste
        row.addView(iconBtn(ctx, R.drawable.ic_paste_mt, "Paste", iconColor, rippleColor, btnSize, d, () -> {
            pasteInto(editText);
            mode.finish();
        }));
        // 5. Translate
        row.addView(iconBtn(ctx, R.drawable.ic_translate_mt, "Translate", iconColor, rippleColor, btnSize, d, () -> {
            CharSequence sel = selectedText(editText);
            if (!TextUtils.isEmpty(sel)) {
                try {
                    Intent intent = new Intent("android.intent.action.TRANSLATE");
                    intent.putExtra(Intent.EXTRA_TEXT, sel.toString());
                    ctx.startActivity(intent);
                } catch (Exception e) {
                    Toast.makeText(ctx, "No offline translator installed", Toast.LENGTH_SHORT).show();
                }
            }
            mode.finish();
        }));
        // 6. More (overflow)
        row.addView(iconBtn(ctx, R.drawable.ic_more_vert_24, "More", iconColor, rippleColor, btnSize, d, () -> {
            showOverflowItems(row, editText, mode, bgColor, iconColor, rippleColor, d);
        }));

        row.measure(View.MeasureSpec.UNSPECIFIED, View.MeasureSpec.UNSPECIFIED);
        int barW = row.getMeasuredWidth();
        int barH = row.getMeasuredHeight();

        int[] loc = new int[2];
        editText.getLocationInWindow(loc);
        int screenW = ctx.getResources().getDisplayMetrics().widthPixels;
        int x = Math.max(Math.round(8 * d), Math.min(loc[0], screenW - barW - Math.round(8 * d)));
        int y = loc[1] - barH - Math.round(6 * d);
        if (y < Math.round(24 * d)) {
            y = loc[1] + editText.getHeight() + Math.round(6 * d);
        }

        row.setAlpha(0f);
        row.setScaleX(0.94f);
        row.setScaleY(0.94f);
        try {
            popup.showAtLocation(editText, Gravity.NO_GRAVITY, x, y);
            row.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(120).start();
        } catch (Exception ignored) {
        }
    }

    private static void showOverflowItems(View anchor, EditText editText, ActionMode mode,
                                          int bgColor, int fgColor, int rippleColor, float d) {
        Context ctx = editText.getContext();
        MtPopupMenu.show(anchor, MtPopupMenu.list(
                MtPopupMenu.Item.action("Text transfer", R.drawable.baseline_swap_horiz_24, () -> {
                    CharSequence sel = selectedText(editText);
                    if (!TextUtils.isEmpty(sel)) {
                        try {
                            Intent share = new Intent(Intent.ACTION_SEND);
                            share.setType("text/plain");
                            share.putExtra(Intent.EXTRA_TEXT, sel.toString());
                            ctx.startActivity(Intent.createChooser(share, "Text transfer"));
                        } catch (Exception ignored) {
                        }
                    }
                    mode.finish();
                }),
                MtPopupMenu.Item.action("UPPERCASE", 0, () -> transformSelected(editText, true, mode)),
                MtPopupMenu.Item.action("lowercase", 0, () -> transformSelected(editText, false, mode)),
                MtPopupMenu.Item.action("Close", R.drawable.ic_close_mt, mode::finish)
        ), 180, Gravity.END);
    }

    private static void transformSelected(EditText editText, boolean upper, ActionMode mode) {
        Editable ed = editText.getText();
        if (ed == null) return;
        int start = Math.max(0, Math.min(editText.getSelectionStart(), editText.getSelectionEnd()));
        int end = Math.max(0, Math.max(editText.getSelectionStart(), editText.getSelectionEnd()));
        if (end <= start) return;
        String orig = ed.subSequence(start, end).toString();
        String next = upper ? orig.toUpperCase(Locale.ROOT) : orig.toLowerCase(Locale.ROOT);
        ed.replace(start, end, next);
        mode.finish();
    }

    private static ImageButton iconBtn(Context ctx, @DrawableRes int iconRes, String desc,
                                       int tint, int rippleColor, int size, float d, Runnable onClick) {
        ImageButton btn = new ImageButton(ctx);
        btn.setImageResource(iconRes);
        btn.setImageTintList(ColorStateList.valueOf(tint));
        btn.setContentDescription(desc);
        int pad = Math.round(9 * d);
        btn.setPadding(pad, pad, pad, pad);
        btn.setScaleType(ImageView.ScaleType.FIT_CENTER);
        btn.setBackground(new RippleDrawable(ColorStateList.valueOf(rippleColor), null,
                new ColorDrawable(Color.WHITE)));
        btn.setOnClickListener(v -> onClick.run());
        btn.setLayoutParams(new LinearLayout.LayoutParams(size, size));
        return btn;
    }

    private static CharSequence selectedText(EditText editText) {
        Editable ed = editText.getText();
        if (ed == null) return "";
        int start = Math.max(0, Math.min(editText.getSelectionStart(), editText.getSelectionEnd()));
        int end = Math.max(0, Math.max(editText.getSelectionStart(), editText.getSelectionEnd()));
        return end > start ? ed.subSequence(start, end) : "";
    }

    private static void copySelected(EditText editText, boolean cut) {
        Editable ed = editText.getText();
        if (ed == null) return;
        int start = Math.max(0, Math.min(editText.getSelectionStart(), editText.getSelectionEnd()));
        int end = Math.max(0, Math.max(editText.getSelectionStart(), editText.getSelectionEnd()));
        if (end <= start) return;
        CharSequence sel = ed.subSequence(start, end);
        ClipboardManager cm = (ClipboardManager) editText.getContext().getSystemService(Context.CLIPBOARD_SERVICE);
        if (cm != null) {
            cm.setPrimaryClip(ClipData.newPlainText("rename", sel));
        }
        if (cut) ed.delete(start, end);
    }

    private static void pasteInto(EditText editText) {
        Editable ed = editText.getText();
        if (ed == null) return;
        ClipboardManager cm = (ClipboardManager) editText.getContext().getSystemService(Context.CLIPBOARD_SERVICE);
        CharSequence clip = cm != null && cm.hasPrimaryClip() && cm.getPrimaryClip() != null
                && cm.getPrimaryClip().getItemCount() > 0
                ? cm.getPrimaryClip().getItemAt(0).coerceToText(editText.getContext())
                : null;
        if (TextUtils.isEmpty(clip)) return;
        int start = Math.max(0, Math.min(editText.getSelectionStart(), editText.getSelectionEnd()));
        int end = Math.max(0, Math.max(editText.getSelectionStart(), editText.getSelectionEnd()));
        ed.replace(start, end, clip);
    }
}

package io.github.techsubodh.ui.common.util;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.graphics.drawable.StateListDrawable;
import android.os.Build;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CheckBox;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.PopupWindow;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.annotation.DrawableRes;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;

import com.honey.product.R;

import java.util.ArrayList;
import java.util.List;

import io.github.techsubodh.ui.common.theme.ThemeRegistry;

/**
 * Compact MT Manager-style elevated popup menu with monochrome icons,
 * crisp checkboxes, subtle touch ripples, and optional in-place submenus.
 */
public final class MtPopupMenu {

    public static final class Item {
        public final String title;
        @DrawableRes
        public final int iconRes;
        public final boolean enabled;
        public final boolean checkable;
        public final boolean checked;
        public final boolean hasSubmenu;
        @Nullable
        public final Runnable onClick;
        @Nullable
        public final List<Item> submenu;

        private Item(String title, int iconRes, boolean enabled, boolean checkable,
                     boolean checked, boolean hasSubmenu, @Nullable Runnable onClick,
                     @Nullable List<Item> submenu) {
            this.title = title;
            this.iconRes = iconRes;
            this.enabled = enabled;
            this.checkable = checkable;
            this.checked = checked;
            this.hasSubmenu = hasSubmenu;
            this.onClick = onClick;
            this.submenu = submenu;
        }

        public static Item action(String title, @DrawableRes int iconRes, @NonNull Runnable onClick) {
            return new Item(title, iconRes, true, false, false, false, onClick, null);
        }

        public static Item action(String title, @DrawableRes int iconRes, boolean enabled, @Nullable Runnable onClick) {
            return new Item(title, iconRes, enabled, false, false, false, onClick, null);
        }

        public static Item checkbox(String title, boolean checked, @NonNull Runnable onToggle) {
            return new Item(title, 0, true, true, checked, false, onToggle, null);
        }

        public static Item checkbox(String title, @DrawableRes int iconRes, boolean checked, @NonNull Runnable onToggle) {
            return new Item(title, iconRes, true, true, checked, false, onToggle, null);
        }

        public static Item submenu(String title, @DrawableRes int iconRes, @NonNull List<Item> children) {
            return new Item(title, iconRes, true, false, false, true, null, children);
        }
    }

    private MtPopupMenu() {
    }

    public static PopupWindow show(@NonNull View anchor, @NonNull List<Item> items) {
        return show(anchor, items, 218, Gravity.END);
    }

    public static PopupWindow show(@NonNull View anchor, @NonNull List<Item> items, int widthDp, int gravity) {
        Context context = anchor.getContext();
        float density = context.getResources().getDisplayMetrics().density;
        boolean dark = ThemeRegistry.isDarkTheme(context);

        int bgColor = dark ? 0xFF2D2D2D : 0xFFFFFFFF;
        int fgColor = dark ? 0xFFE6E6E6 : 0xFF212121;
        int fgDisabled = dark ? 0x66E6E6E6 : 0x66212121;
        int iconColor = dark ? 0xFFCCCCCC : 0xFF616161;
        int rippleColor = dark ? 0x26FFFFFF : 0x1A000000;
        int accentBlue = 0xFF2196F3;

        int widthPx = Math.round(widthDp * density);
        int maxHeightPx = Math.round(context.getResources().getDisplayMetrics().heightPixels * 0.78f);

        LinearLayout container = new LinearLayout(context);
        container.setOrientation(LinearLayout.VERTICAL);
        int padV = Math.round(6 * density);
        container.setPadding(0, padV, 0, padV);

        GradientDrawable cardBg = new GradientDrawable();
        cardBg.setColor(bgColor);
        cardBg.setCornerRadius(5f * density);
        if (dark) {
            cardBg.setStroke(Math.max(1, Math.round(0.5f * density)), 0x22FFFFFF);
        }

        ScrollView scroll = new ScrollView(context);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.addView(container, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        scroll.setBackground(cardBg);
        scroll.setClipToOutline(true);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            scroll.setElevation(12f * density);
        }

        PopupWindow popup = new PopupWindow(scroll, widthPx, ViewGroup.LayoutParams.WRAP_CONTENT, true);
        popup.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        popup.setOutsideTouchable(true);
        popup.setFocusable(true);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            popup.setElevation(12f * density);
        }

        populateItems(context, popup, container, items, density,
                fgColor, fgDisabled, iconColor, rippleColor, accentBlue, false);

        // Measure to clamp height neatly on compact screens
        scroll.measure(
                View.MeasureSpec.makeMeasureSpec(widthPx, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(maxHeightPx, View.MeasureSpec.AT_MOST));
        int measuredW = Math.max(widthPx, scroll.getMeasuredWidth());
        int measuredH = Math.min(maxHeightPx, scroll.getMeasuredHeight());
        popup.setWidth(measuredW);
        popup.setHeight(measuredH);

        // Smart positioning aligned neatly under anchor edge
        int[] loc = new int[2];
        anchor.getLocationOnScreen(loc);
        int screenW = context.getResources().getDisplayMetrics().widthPixels;
        int screenH = context.getResources().getDisplayMetrics().heightPixels;
        int xOff = gravity == Gravity.END
                ? Math.min(anchor.getWidth() - measuredW, screenW - loc[0] - measuredW - Math.round(6 * density))
                : 0;
        if (loc[0] + xOff < Math.round(6 * density)) {
            xOff = Math.round(6 * density) - loc[0];
        }
        int spaceBelow = screenH - (loc[1] + anchor.getHeight());
        int yOff = spaceBelow >= measuredH + Math.round(12 * density)
                ? -Math.round(4 * density)
                : -(anchor.getHeight() + measuredH + Math.round(4 * density));
        if (loc[1] + anchor.getHeight() + yOff < Math.round(24 * density)) {
            yOff = 0;
        }

        scroll.setAlpha(0f);
        scroll.setScaleX(0.94f);
        scroll.setScaleY(0.94f);
        scroll.setPivotX(gravity == Gravity.END ? measuredW : 0f);
        scroll.setPivotY(yOff < 0 ? measuredH : 0f);

        popup.showAsDropDown(anchor, xOff, yOff);
        scroll.animate()
                .alpha(1f)
                .scaleX(1f)
                .scaleY(1f)
                .setDuration(150)
                .setInterpolator(new android.view.animation.DecelerateInterpolator())
                .start();
        return popup;
    }

    private static void populateItems(
            Context context, PopupWindow popup, LinearLayout container, List<Item> items,
            float density, int fgColor, int fgDisabled, int iconColor, int rippleColor,
            int accentBlue, boolean isSubmenu) {
        container.removeAllViews();
        int rowHeight = Math.round(46 * density);
        int padH = Math.round(16 * density);
        int iconSize = Math.round(22 * density);
        int iconGap = Math.round(16 * density);

        for (Item item : items) {
            LinearLayout row = new LinearLayout(context);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setMinimumHeight(rowHeight);
            row.setPadding(padH, 0, padH, 0);
            row.setEnabled(item.enabled);
            row.setClickable(item.enabled);
            row.setBackground(makeRipple(rippleColor));

            if (item.iconRes != 0) {
                ImageView iv = new ImageView(context);
                iv.setImageResource(item.iconRes);
                iv.setImageTintList(ColorStateList.valueOf(item.enabled ? iconColor : fgDisabled));
                LinearLayout.LayoutParams ip = new LinearLayout.LayoutParams(iconSize, iconSize);
                ip.setMarginEnd(iconGap);
                row.addView(iv, ip);
            } else if (item.checkable) {
                // Keep clean horizontal alignment with icon rows if mixed
                View spacer = new View(context);
                LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(iconSize, iconSize);
                sp.setMarginEnd(iconGap);
                row.addView(spacer, sp);
            }

            TextView tv = new TextView(context);
            tv.setText(item.title);
            tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f);
            tv.setTextColor(item.enabled ? fgColor : fgDisabled);
            tv.setSingleLine(true);
            tv.setEllipsize(TextUtils.TruncateAt.END);
            AppFont.applyTo(tv);
            LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            row.addView(tv, tp);

            if (item.checkable) {
                CheckBox cb = new CheckBox(context);
                cb.setChecked(item.checked);
                cb.setClickable(false);
                cb.setFocusable(false);
                cb.setBackground(null);
                int[][] states = {{android.R.attr.state_checked}, {}};
                int[] colors = {accentBlue, iconColor};
                cb.setButtonTintList(new ColorStateList(states, colors));
                row.addView(cb, new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            } else if (item.hasSubmenu) {
                ImageView arrow = new ImageView(context);
                arrow.setImageResource(R.drawable.ic_chevron_right);
                arrow.setImageTintList(ColorStateList.valueOf(item.enabled ? iconColor : fgDisabled));
                row.addView(arrow, new LinearLayout.LayoutParams(
                        Math.round(18 * density), Math.round(18 * density)));
            }

            if (item.enabled) {
                row.setOnClickListener(v -> {
                    if (item.hasSubmenu && item.submenu != null && !item.submenu.isEmpty()) {
                        populateItems(context, popup, container, item.submenu, density,
                                fgColor, fgDisabled, iconColor, rippleColor, accentBlue, true);
                        container.setAlpha(0f);
                        container.animate().alpha(1f).setDuration(140).start();
                    } else {
                        popup.dismiss();
                        if (item.onClick != null) item.onClick.run();
                    }
                });
            }

            container.addView(row, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, rowHeight));
        }
        // Keep reference clean so unused param warning doesn't distract
        if (isSubmenu) {
            container.requestLayout();
        }
    }

    private static RippleDrawable makeRipple(int rippleColor) {
        return new RippleDrawable(ColorStateList.valueOf(rippleColor), null,
                new ColorDrawable(Color.WHITE));
    }

    public static List<Item> list(Item... items) {
        List<Item> result = new ArrayList<>(items.length);
        for (Item item : items) {
            if (item != null) result.add(item);
        }
        return result;
    }

    @Nullable
    public static android.graphics.drawable.Drawable tintedIcon(Context ctx, @DrawableRes int resId, int color) {
        android.graphics.drawable.Drawable d = ContextCompat.getDrawable(ctx, resId);
        if (d != null) {
            d = d.mutate();
            d.setTint(color);
        }
        return d;
    }
}

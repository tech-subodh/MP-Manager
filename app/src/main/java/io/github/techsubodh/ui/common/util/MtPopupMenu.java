package io.github.techsubodh.ui.common.util;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.os.Build;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.AccelerateInterpolator;
import android.view.animation.DecelerateInterpolator;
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
 * crisp checkboxes, subtle touch ripples, top-right pivot scale animations,
 * and optional in-place submenus.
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
        return showInternal(anchor, items, widthDp, gravity, false);
    }

    /**
     * Shows an MT Manager-style top-right overflow popup strictly flush against
     * the right edge ({@code marginEnd = 0dp}), overlapping the toolbar 3-dot icon,
     * with minimal corners (0dp right / 2dp left) and a top-right pivot scale animation
     * ({@code 0.65 -> 1.0} over 180ms decelerate; reverses on dismiss).
     */
    public static PopupWindow showTopRight(@NonNull View anchor, @NonNull List<Item> items, int widthDp) {
        return showInternal(anchor, items, widthDp, Gravity.END, true);
    }

    private static PopupWindow showInternal(@NonNull View anchor, @NonNull List<Item> items,
                                            int widthDp, int gravity, boolean flushTopRight) {
        Context context = anchor.getContext();
        float density = context.getResources().getDisplayMetrics().density;
        boolean dark = ThemeRegistry.isDarkTheme(context);

        int bgColor = dark ? 0xFF2B2B2B : 0xFFFFFFFF;
        int fgColor = dark ? 0xFFEAEAEA : 0xFF1F1F1F;
        int fgDisabled = dark ? 0x66EAEAEA : 0x661F1F1F;
        int iconColor = dark ? 0xFFE0E0E0 : 0xFF1F1F1F;
        int arrowColor = dark ? 0xFFCCCCCC : 0xFF424242;
        int rippleColor = dark ? 0x26FFFFFF : 0x1A000000;
        int accentBlue = 0xFF2196F3;

        int widthPx = Math.round(widthDp * density);
        int maxHeightPx = Math.round(context.getResources().getDisplayMetrics().heightPixels * 0.85f);

        LinearLayout container = new LinearLayout(context);
        container.setOrientation(LinearLayout.VERTICAL);
        int padV = Math.round((flushTopRight ? 4 : 6) * density);
        container.setPadding(0, padV, 0, padV);

        GradientDrawable cardBg = new GradientDrawable();
        cardBg.setColor(bgColor);
        if (flushTopRight) {
            float leftR = 2f * density;
            cardBg.setCornerRadii(new float[]{leftR, leftR, 0f, 0f, 0f, 0f, leftR, leftR});
        } else {
            cardBg.setCornerRadius(5f * density);
        }
        if (dark) {
            cardBg.setStroke(Math.max(1, Math.round(0.5f * density)), 0x22FFFFFF);
        }

        ScrollView scroll = new ScrollView(context);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.addView(container, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        scroll.setBackground(cardBg);
        scroll.setClipToOutline(true);
        scroll.setFocusableInTouchMode(true);
        float elev = (flushTopRight ? 16f : 12f) * density;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            scroll.setElevation(elev);
        }

        final boolean[] dismissing = {false};
        final PopupWindow[] holder = {null};
        final Runnable dismissAnimated = () -> {
            PopupWindow pw = holder[0];
            if (pw == null || !pw.isShowing() || dismissing[0]) return;
            dismissing[0] = true;
            float fromScale = 1f;
            float toScale = flushTopRight ? 0.65f : 0.94f;
            scroll.animate().cancel();
            scroll.setScaleX(fromScale);
            scroll.setScaleY(fromScale);
            scroll.animate()
                    .alpha(0f)
                    .scaleX(toScale)
                    .scaleY(toScale)
                    .setDuration(flushTopRight ? 140 : 120)
                    .setInterpolator(new AccelerateInterpolator())
                    .withEndAction(() -> {
                        try {
                            if (pw.isShowing()) pw.dismiss();
                        } catch (Exception ignored) {
                        }
                    })
                    .start();
        };

        PopupWindow popup = new PopupWindow(scroll, widthPx, ViewGroup.LayoutParams.WRAP_CONTENT, true) {
            @Override
            public void dismiss() {
                if (flushTopRight && !dismissing[0] && isShowing()) {
                    dismissAnimated.run();
                    return;
                }
                super.dismiss();
            }
        };
        holder[0] = popup;
        popup.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        popup.setOutsideTouchable(true);
        popup.setFocusable(true);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            popup.setElevation(elev);
        }

        // Back key triggers smooth reverse exit animation.
        scroll.setOnKeyListener((v, keyCode, event) -> {
            if (keyCode == KeyEvent.KEYCODE_BACK && event.getAction() == KeyEvent.ACTION_UP) {
                dismissAnimated.run();
                return true;
            }
            return false;
        });

        populateItems(context, popup, dismissAnimated, container, items, density,
                fgColor, fgDisabled, iconColor, arrowColor, rippleColor, accentBlue,
                flushTopRight, false);

        scroll.measure(
                View.MeasureSpec.makeMeasureSpec(widthPx, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(maxHeightPx, View.MeasureSpec.AT_MOST));
        int measuredW = Math.max(widthPx, scroll.getMeasuredWidth());
        int measuredH = Math.min(maxHeightPx, scroll.getMeasuredHeight());
        popup.setWidth(measuredW);
        popup.setHeight(measuredH);

        if (flushTopRight) {
            // Anchor right at the top of the toolbar overlapping the 3-dot icon,
            // strictly flush against the right edge of the screen (marginEnd = 0dp).
            int topY = resolveToolbarTopY(anchor);
            scroll.setAlpha(0f);
            scroll.setScaleX(0.65f);
            scroll.setScaleY(0.65f);
            scroll.setPivotX(measuredW);
            scroll.setPivotY(0f);

            popup.showAtLocation(anchor, Gravity.TOP | Gravity.END, 0, topY);
            scroll.animate()
                    .alpha(1f)
                    .scaleX(1f)
                    .scaleY(1f)
                    .setDuration(180)
                    .setInterpolator(new DecelerateInterpolator())
                    .start();
            return popup;
        }

        // Standard dropdown positioning aligned neatly under anchor edge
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
                .setInterpolator(new DecelerateInterpolator())
                .start();
        return popup;
    }

    private static int resolveToolbarTopY(@NonNull View anchor) {
        int[] loc = new int[2];
        if (anchor.getParent() instanceof View parent) {
            parent.getLocationInWindow(loc);
            return Math.max(0, loc[1]);
        }
        anchor.getLocationInWindow(loc);
        return Math.max(0, loc[1]);
    }

    private static void populateItems(
            Context context, PopupWindow popup, Runnable dismissAnimated,
            LinearLayout container, List<Item> items, float density,
            int fgColor, int fgDisabled, int iconColor, int arrowColor,
            int rippleColor, int accentBlue, boolean flushTopRight, boolean isSubmenu) {
        container.removeAllViews();
        int rowHeight = Math.round((flushTopRight ? 48 : 46) * density);
        int padH = Math.round(16 * density);
        int iconSize = Math.round(22 * density);
        int iconGap = Math.round(16 * density);

        for (Item item : items) {
            LinearLayout row = new LinearLayout(context);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setMinimumHeight(rowHeight);
            row.setPaddingRelative(padH, 0, padH, 0);
            row.setEnabled(item.enabled);
            row.setClickable(item.enabled);
            row.setBackground(makeRipple(rippleColor));

            if (item.iconRes != 0) {
                ImageView iv = new ImageView(context);
                iv.setImageResource(item.iconRes);
                iv.setImageTintList(ColorStateList.valueOf(item.enabled ? iconColor : fgDisabled));
                iv.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
                LinearLayout.LayoutParams ip = new LinearLayout.LayoutParams(iconSize, iconSize);
                ip.setMarginEnd(iconGap);
                row.addView(iv, ip);
            } else if (item.checkable) {
                View spacer = new View(context);
                LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(iconSize, iconSize);
                sp.setMarginEnd(iconGap);
                row.addView(spacer, sp);
            }

            TextView tv = new TextView(context);
            tv.setText(item.title);
            tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, flushTopRight ? 15f : 14.5f);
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
                arrow.setImageResource(flushTopRight ? R.drawable.ic_mt_submenu_arrow : R.drawable.ic_chevron_right);
                arrow.setImageTintList(ColorStateList.valueOf(item.enabled ? arrowColor : fgDisabled));
                arrow.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
                row.addView(arrow, new LinearLayout.LayoutParams(
                        Math.round(18 * density), Math.round(18 * density)));
            }

            if (item.enabled) {
                row.setOnClickListener(v -> {
                    if (item.hasSubmenu && item.submenu != null && !item.submenu.isEmpty()) {
                        populateItems(context, popup, dismissAnimated, container, item.submenu, density,
                                fgColor, fgDisabled, iconColor, arrowColor, rippleColor, accentBlue,
                                flushTopRight, true);
                        container.setAlpha(0f);
                        container.animate().alpha(1f).setDuration(140).start();
                    } else {
                        if (flushTopRight) {
                            dismissAnimated.run();
                        } else {
                            popup.dismiss();
                        }
                        if (item.onClick != null) item.onClick.run();
                    }
                });
            }

            container.addView(row, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, rowHeight));
        }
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

package io.github.techsubodh.ui.common.util;

import android.app.Activity;
import android.app.SearchManager;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.ContextWrapper;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.net.Uri;
import android.os.Build;
import android.text.Editable;
import android.text.Layout;
import android.text.Selection;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.ActionMode;
import android.view.GestureDetector;
import android.view.Gravity;
import android.view.Menu;
import android.view.MenuItem;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.AccelerateInterpolator;
import android.view.animation.DecelerateInterpolator;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.PopupWindow;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.DrawableRes;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.honey.product.R;

import java.util.ArrayList;
import java.util.List;

import io.github.techsubodh.feature.files.EditFloatingMenusActivity;
import io.github.techsubodh.ui.common.components.MpFeedback;
import io.github.techsubodh.ui.common.theme.ThemeRegistry;

/**
 * Reusable MT Manager-style floating text action menu for {@link EditText} widgets.
 *
 * <ul>
 *   <li>Empty {@link EditText}: both single tap (when focused) and long press show a compact
 *       popup above the cursor handle with Paste and the overflow ({@code ⋮}) button.</li>
 *   <li>Non-empty / selected text: long press or selection shows context-aware first-level
 *       actions honoring the saved style from {@link FloatingMenuPrefs}.</li>
 *   <li>Overflow ({@code ⋮}): smoothly transitions in-place to the second-level menu displaying
 *       icon + label rows (including Customize and a back arrow {@code ←}).</li>
 * </ul>
 */
public final class FloatingTextActionMenu {

    /** Optional hook for editors that natively implement editor-only actions. */
    public interface ActionHandler {
        /** Return true if the host handled the action. */
        boolean onAction(@NonNull String actionId, @NonNull EditText editText, @NonNull String selectedOrAll);
    }

    private FloatingTextActionMenu() {
    }

    public static void attach(@NonNull EditText editText) {
        attach(editText, null);
    }

    public static void attach(@NonNull EditText editText, @Nullable ActionHandler handler) {
        Controller controller = new Controller(editText, handler);
        controller.install();
    }

    private static final class Controller {
        private final EditText editText;
        @Nullable private final ActionHandler hostHandler;
        @Nullable private PopupWindow popup;
        @Nullable private FrameLayout rootFrame;
        @Nullable private ActionMode activeMode;
        private boolean dismissing;
        private boolean wasFocusedBeforeDown;

        Controller(@NonNull EditText editText, @Nullable ActionHandler hostHandler) {
            this.editText = editText;
            this.hostHandler = hostHandler;
        }

        void install() {
            // Suppress system floating action bar on empty insertion handles so our custom
            // Paste + overflow menu is shown instead without duplicate popups.
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                editText.setCustomInsertionActionModeCallback(new ActionMode.Callback() {
                    @Override
                    public boolean onCreateActionMode(ActionMode mode, Menu menu) {
                        menu.clear();
                        activeMode = mode;
                        editText.post(() -> show(false));
                        return false;
                    }

                    @Override public boolean onPrepareActionMode(ActionMode mode, Menu menu) { menu.clear(); return false; }
                    @Override public boolean onActionItemClicked(ActionMode mode, MenuItem item) { return false; }
                    @Override public void onDestroyActionMode(ActionMode mode) {}
                });
            }

            editText.setCustomSelectionActionModeCallback(new ActionMode.Callback() {
                @Override
                public boolean onCreateActionMode(ActionMode mode, Menu menu) {
                    menu.clear();
                    activeMode = mode;
                    editText.post(() -> show(false));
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
                    if (activeMode == mode) activeMode = null;
                    dismissNow();
                }
            });

            GestureDetector tapDetector = new GestureDetector(editText.getContext(),
                    new GestureDetector.SimpleOnGestureListener() {
                        @Override
                        public boolean onDown(@NonNull MotionEvent e) {
                            wasFocusedBeforeDown = editText.hasFocus();
                            return false;
                        }

                        @Override
                        public boolean onSingleTapUp(@NonNull MotionEvent e) {
                            // Single tap inside a focused empty EditText shows Paste + overflow.
                            if (wasFocusedBeforeDown && isEmpty()) {
                                editText.postDelayed(() -> {
                                    if (editText.isAttachedToWindow() && editText.hasFocus() && isEmpty()) {
                                        show(false);
                                    }
                                }, 60);
                            }
                            return false;
                        }

                        @Override
                        public void onLongPress(@NonNull MotionEvent e) {
                            if (editText.isAttachedToWindow()) {
                                editText.requestFocus();
                                editText.post(() -> show(false));
                            }
                        }
                    });

            editText.setOnTouchListener((v, event) -> {
                tapDetector.onTouchEvent(event);
                return false;
            });

            editText.setOnLongClickListener(v -> {
                editText.requestFocus();
                editText.post(() -> show(false));
                return true;
            });

            editText.setOnFocusChangeListener((v, hasFocus) -> {
                if (!hasFocus) dismissNow();
            });

            editText.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
                @Override public void onViewAttachedToWindow(@NonNull View v) {}
                @Override public void onViewDetachedFromWindow(@NonNull View v) {
                    dismissNow();
                }
            });
        }

        private boolean isEmpty() {
            Editable ed = editText.getText();
            return ed == null || ed.length() == 0;
        }

        private boolean hasSelection() {
            int s = editText.getSelectionStart();
            int e = editText.getSelectionEnd();
            return s >= 0 && e >= 0 && s != e;
        }

        private void finishActionMode() {
            if (activeMode != null) {
                try {
                    activeMode.finish();
                } catch (Exception ignored) {
                }
                activeMode = null;
            }
        }

        private void dismissNow() {
            dismissing = false;
            PopupWindow pw = popup;
            popup = null;
            rootFrame = null;
            if (pw != null) {
                try {
                    if (pw.isShowing()) pw.dismiss();
                } catch (Exception ignored) {
                }
            }
        }

        private void dismissAnimated() {
            PopupWindow pw = popup;
            FrameLayout rf = rootFrame;
            if (pw == null || !pw.isShowing() || dismissing) {
                dismissNow();
                return;
            }
            if (rf == null) {
                dismissNow();
                return;
            }
            dismissing = true;
            rf.animate()
                    .alpha(0f)
                    .scaleX(0.9f)
                    .scaleY(0.9f)
                    .setDuration(110)
                    .setInterpolator(new AccelerateInterpolator())
                    .withEndAction(this::dismissNow)
                    .start();
        }

        private void show(boolean startOnSecondLevel) {
            if (!editText.isAttachedToWindow()) return;
            dismissNow();

            Context ctx = editText.getContext();
            float d = ctx.getResources().getDisplayMetrics().density;
            boolean dark = ThemeRegistry.isDarkTheme(ctx);
            int bgColor = dark ? 0xFF2E2E2E : 0xFFFFFFFF;
            int fgColor = dark ? 0xFFEAEAEA : 0xFF212121;
            int iconColor = dark ? 0xFFE0E0E0 : 0xFF333333;
            int rippleColor = dark ? 0x26FFFFFF : 0x1A000000;
            int borderColor = dark ? 0x22FFFFFF : 0x18000000;

            FrameLayout frame = new FrameLayout(ctx);
            GradientDrawable card = new GradientDrawable();
            card.setColor(bgColor);
            card.setCornerRadius(4f * d);
            card.setStroke(Math.max(1, Math.round(0.5f * d)), borderColor);
            frame.setBackground(card);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                frame.setElevation(12f * d);
                frame.setClipToOutline(true);
            }
            rootFrame = frame;

            PopupWindow pw = new PopupWindow(frame,
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, false);
            pw.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            pw.setOutsideTouchable(true);
            pw.setTouchable(true);
            pw.setClippingEnabled(true);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                pw.setElevation(12f * d);
            }
            pw.setOnDismissListener(() -> {
                if (popup == pw) {
                    popup = null;
                    rootFrame = null;
                    dismissing = false;
                }
            });
            popup = pw;

            FloatingMenuPrefs.Config config = FloatingMenuPrefs.load(ctx);
            View content = startOnSecondLevel
                    ? buildSecondLevelView(ctx, config, fgColor, iconColor, rippleColor, d)
                    : buildFirstLevelView(ctx, config, fgColor, iconColor, rippleColor, d);
            frame.addView(content, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));

            int[] xy = computeAnchorPosition(frame, ctx, d);
            frame.setAlpha(0f);
            frame.setScaleX(0.92f);
            frame.setScaleY(0.92f);
            frame.setPivotX(frame.getMeasuredWidth() * 0.5f);
            frame.setPivotY(frame.getMeasuredHeight());

            try {
                pw.showAtLocation(editText, Gravity.NO_GRAVITY, xy[0], xy[1]);
                frame.animate()
                        .alpha(1f)
                        .scaleX(1f)
                        .scaleY(1f)
                        .setDuration(140)
                        .setInterpolator(new DecelerateInterpolator())
                        .start();
            } catch (Exception ignored) {
                dismissNow();
            }
        }

        private void switchLevel(boolean toSecondLevel) {
            if (popup == null || rootFrame == null || !popup.isShowing()) return;
            Context ctx = editText.getContext();
            float d = ctx.getResources().getDisplayMetrics().density;
            boolean dark = ThemeRegistry.isDarkTheme(ctx);
            int fgColor = dark ? 0xFFEAEAEA : 0xFF212121;
            int iconColor = dark ? 0xFFE0E0E0 : 0xFF333333;
            int rippleColor = dark ? 0x26FFFFFF : 0x1A000000;

            FloatingMenuPrefs.Config config = FloatingMenuPrefs.load(ctx);
            View next = toSecondLevel
                    ? buildSecondLevelView(ctx, config, fgColor, iconColor, rippleColor, d)
                    : buildFirstLevelView(ctx, config, fgColor, iconColor, rippleColor, d);

            FrameLayout frame = rootFrame;
            frame.removeAllViews();
            frame.addView(next, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));

            int[] xy = computeAnchorPosition(frame, ctx, d);
            int w = frame.getMeasuredWidth();
            int h = frame.getMeasuredHeight();
            try {
                popup.update(xy[0], xy[1], w, h);
            } catch (Exception ignored) {
            }
            next.setAlpha(0f);
            next.setTranslationX(toSecondLevel ? 14f * d : -14f * d);
            next.animate()
                    .alpha(1f)
                    .translationX(0f)
                    .setDuration(150)
                    .setInterpolator(new DecelerateInterpolator())
                    .start();
        }

        private View buildFirstLevelView(Context ctx, FloatingMenuPrefs.Config config,
                                         int fgColor, int iconColor, int rippleColor, float d) {
            boolean empty = isEmpty();
            boolean selected = hasSelection();
            String style = config.style;

            List<String> visibleIds = new ArrayList<>();
            if (empty) {
                // Empty EditText: clean MT-style Paste + overflow button
                visibleIds.add(FloatingMenuPrefs.ID_PASTE);
            } else {
                for (String id : config.firstLevel) {
                    if (shouldShowInFirstLevel(id, selected)) {
                        visibleIds.add(id);
                    }
                }
                if (visibleIds.isEmpty()) {
                    visibleIds.add(FloatingMenuPrefs.ID_SELECT_ALL);
                    visibleIds.add(FloatingMenuPrefs.ID_PASTE);
                }
            }

            LinearLayout row = new LinearLayout(ctx);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            int padH = Math.round(4 * d);
            int padV = Math.round(2 * d);
            row.setPadding(padH, padV, padH, padV);

            for (String id : visibleIds) {
                String label = FloatingMenuPrefs.labelFor(ctx, id);
                int iconRes = FloatingMenuPrefs.iconFor(id);
                // Keep empty EditText Paste clearly readable with icon + text unless icon-only chosen
                String effectiveStyle = empty && FloatingMenuPrefs.STYLE_ICON_AND_TEXT.equals(style)
                        ? FloatingMenuPrefs.STYLE_ICON_AND_TEXT : style;
                row.addView(buildActionChip(ctx, label, iconRes, effectiveStyle,
                        fgColor, iconColor, rippleColor, d, () -> executeAction(id)));
            }

            // Always show the 3-dot overflow button at the end
            ImageButton moreBtn = new ImageButton(ctx);
            moreBtn.setImageResource(R.drawable.ic_more_vert_24);
            moreBtn.setImageTintList(ColorStateList.valueOf(iconColor));
            moreBtn.setContentDescription(ctx.getString(R.string.floating_menu_more));
            moreBtn.setScaleType(ImageView.ScaleType.FIT_CENTER);
            int btnSize = Math.round(40 * d);
            int iconPad = Math.round(10 * d);
            moreBtn.setPadding(iconPad, iconPad, iconPad, iconPad);
            moreBtn.setBackground(makeRipple(rippleColor));
            moreBtn.setOnClickListener(v -> switchLevel(true));
            row.addView(moreBtn, new LinearLayout.LayoutParams(btnSize, btnSize));

            int maxRowW = ctx.getResources().getDisplayMetrics().widthPixels - Math.round(24 * d);
            row.measure(View.MeasureSpec.UNSPECIFIED, View.MeasureSpec.UNSPECIFIED);
            if (row.getMeasuredWidth() > maxRowW) {
                HorizontalScrollView hScroll = new HorizontalScrollView(ctx);
                hScroll.setHorizontalScrollBarEnabled(false);
                hScroll.addView(row, new ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
                return hScroll;
            }
            return row;
        }

        private boolean shouldShowInFirstLevel(String id, boolean selected) {
            if (FloatingMenuPrefs.ID_CUT.equals(id) || FloatingMenuPrefs.ID_COPY.equals(id)) {
                return selected;
            }
            if (FloatingMenuPrefs.ID_DELETE.equals(id)) {
                return selected;
            }
            if (FloatingMenuPrefs.ID_SELECT.equals(id)) {
                return !selected;
            }
            return true;
        }

        private View buildActionChip(Context ctx, String label, @DrawableRes int iconRes,
                                     String style, int fgColor, int iconColor, int rippleColor,
                                     float d, Runnable onClick) {
            boolean showIcon = !FloatingMenuPrefs.STYLE_TEXT_ONLY.equals(style) && iconRes != 0;
            boolean showText = !FloatingMenuPrefs.STYLE_ICON_ONLY.equals(style);

            LinearLayout chip = new LinearLayout(ctx);
            chip.setOrientation(LinearLayout.HORIZONTAL);
            chip.setGravity(Gravity.CENTER);
            chip.setMinimumHeight(Math.round(40 * d));
            chip.setMinimumWidth(Math.round(showText ? 48 * d : 40 * d));
            int padH = Math.round((showIcon && showText ? 10 : 12) * d);
            chip.setPadding(padH, 0, padH, 0);
            chip.setBackground(makeRipple(rippleColor));
            chip.setClickable(true);
            chip.setFocusable(true);
            chip.setContentDescription(label);
            chip.setOnClickListener(v -> onClick.run());

            if (showIcon) {
                ImageView iv = new ImageView(ctx);
                iv.setImageResource(iconRes);
                iv.setImageTintList(ColorStateList.valueOf(iconColor));
                iv.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
                int iconSize = Math.round(18 * d);
                LinearLayout.LayoutParams ip = new LinearLayout.LayoutParams(iconSize, iconSize);
                if (showText) ip.setMarginEnd(Math.round(6 * d));
                chip.addView(iv, ip);
            }
            if (showText) {
                TextView tv = new TextView(ctx);
                tv.setText(label);
                tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
                tv.setTextColor(fgColor);
                tv.setSingleLine(true);
                tv.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
                AppFont.applyTo(tv);
                chip.addView(tv, new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            }
            return chip;
        }

        private View buildSecondLevelView(Context ctx, FloatingMenuPrefs.Config config,
                                          int fgColor, int iconColor, int rippleColor, float d) {
            LinearLayout col = new LinearLayout(ctx);
            col.setOrientation(LinearLayout.VERTICAL);
            int padV = Math.round(4 * d);
            col.setPadding(0, padV, 0, padV);
            int minW = Math.round(196 * d);
            col.setMinimumWidth(minW);

            // Header row with back arrow to return smoothly to first-level toolbar
            LinearLayout backRow = new LinearLayout(ctx);
            backRow.setOrientation(LinearLayout.HORIZONTAL);
            backRow.setGravity(Gravity.CENTER_VERTICAL);
            backRow.setMinimumHeight(Math.round(42 * d));
            backRow.setPadding(Math.round(12 * d), 0, Math.round(14 * d), 0);
            backRow.setBackground(makeRipple(rippleColor));
            backRow.setClickable(true);
            backRow.setFocusable(true);
            backRow.setContentDescription(ctx.getString(R.string.floating_menu_back));
            backRow.setOnClickListener(v -> switchLevel(false));

            ImageView backIcon = new ImageView(ctx);
            backIcon.setImageResource(R.drawable.ic_arrow_back_24);
            backIcon.setImageTintList(ColorStateList.valueOf(iconColor));
            backIcon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            LinearLayout.LayoutParams bip = new LinearLayout.LayoutParams(
                    Math.round(20 * d), Math.round(20 * d));
            bip.setMarginEnd(Math.round(12 * d));
            backRow.addView(backIcon, bip);

            TextView backLabel = new TextView(ctx);
            backLabel.setText(R.string.floating_menu_back);
            backLabel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
            backLabel.setTextColor(fgColor);
            backLabel.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            AppFont.applyTo(backLabel);
            backRow.addView(backLabel, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            col.addView(backRow, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

            // Always show BOTH icon and label in the expanded second-level menu
            for (String id : config.secondLevel) {
                col.addView(buildSecondLevelRow(ctx, id, fgColor, iconColor, rippleColor, d),
                        new LinearLayout.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            }
            // Guarantee Customize stays reachable even if the user dragged it elsewhere
            if (!config.secondLevel.contains(FloatingMenuPrefs.ID_CUSTOMIZE)) {
                col.addView(buildSecondLevelRow(ctx, FloatingMenuPrefs.ID_CUSTOMIZE,
                                fgColor, iconColor, rippleColor, d),
                        new LinearLayout.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            }

            ScrollView scroll = new ScrollView(ctx);
            scroll.setVerticalScrollBarEnabled(false);
            scroll.addView(col, new ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            return scroll;
        }

        private View buildSecondLevelRow(Context ctx, String id, int fgColor,
                                         int iconColor, int rippleColor, float d) {
            String label = FloatingMenuPrefs.labelFor(ctx, id);
            int iconRes = FloatingMenuPrefs.iconFor(id);

            LinearLayout row = new LinearLayout(ctx);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setMinimumHeight(Math.round(44 * d));
            row.setPadding(Math.round(14 * d), 0, Math.round(16 * d), 0);
            row.setBackground(makeRipple(rippleColor));
            row.setClickable(true);
            row.setFocusable(true);
            row.setContentDescription(label);
            row.setOnClickListener(v -> executeAction(id));

            if (iconRes != 0) {
                ImageView iv = new ImageView(ctx);
                iv.setImageResource(iconRes);
                iv.setImageTintList(ColorStateList.valueOf(iconColor));
                iv.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
                LinearLayout.LayoutParams ip = new LinearLayout.LayoutParams(
                        Math.round(20 * d), Math.round(20 * d));
                ip.setMarginEnd(Math.round(14 * d));
                row.addView(iv, ip);
            }

            TextView tv = new TextView(ctx);
            tv.setText(label);
            tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
            tv.setTextColor(fgColor);
            tv.setSingleLine(true);
            tv.setEllipsize(TextUtils.TruncateAt.END);
            tv.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            AppFont.applyTo(tv);
            row.addView(tv, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            return row;
        }

        private int[] computeAnchorPosition(View content, Context ctx, float d) {
            int maxW = ctx.getResources().getDisplayMetrics().widthPixels - Math.round(16 * d);
            int maxH = Math.round(ctx.getResources().getDisplayMetrics().heightPixels * 0.55f);
            content.measure(
                    View.MeasureSpec.makeMeasureSpec(maxW, View.MeasureSpec.AT_MOST),
                    View.MeasureSpec.makeMeasureSpec(maxH, View.MeasureSpec.AT_MOST));
            int popW = content.getMeasuredWidth();
            int popH = content.getMeasuredHeight();

            int[] loc = new int[2];
            editText.getLocationInWindow(loc);
            int cursorX = loc[0] + editText.getPaddingStart();
            int cursorTopY = loc[1];

            Layout layout = editText.getLayout();
            int selStart = Math.max(0, editText.getSelectionStart());
            if (layout != null && editText.length() >= 0) {
                try {
                    int clamped = Math.min(selStart, editText.length());
                    int line = layout.getLineForOffset(clamped);
                    cursorX = loc[0] + editText.getPaddingStart()
                            + Math.round(layout.getPrimaryHorizontal(clamped)) - editText.getScrollX();
                    cursorTopY = loc[1] + editText.getPaddingTop()
                            + layout.getLineTop(line) - editText.getScrollY();
                } catch (Exception ignored) {
                }
            }

            int screenW = ctx.getResources().getDisplayMetrics().widthPixels;
            int margin = Math.round(8 * d);
            int x = Math.max(margin, Math.min(cursorX - popW / 2, screenW - popW - margin));
            int y = cursorTopY - popH - Math.round(10 * d);
            int minTop = Math.round(28 * d);
            if (y < minTop) {
                y = loc[1] + editText.getHeight() + Math.round(8 * d);
            }
            return new int[]{x, y};
        }

        private void executeAction(@NonNull String id) {
            Context ctx = editText.getContext();
            String selectedOrAll = selectedTextOrAll();
            if (FloatingMenuPrefs.ID_CUSTOMIZE.equals(id)) {
                dismissAnimated();
                finishActionMode();
                try {
                    Intent intent = new Intent(ctx, EditFloatingMenusActivity.class);
                    if (!(findActivity(ctx) != null)) {
                        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                    }
                    ctx.startActivity(intent);
                } catch (Exception ignored) {
                }
                return;
            }

            if (hostHandler != null && hostHandler.onAction(id, editText, selectedOrAll)) {
                dismissAnimated();
                finishActionMode();
                return;
            }

            switch (id) {
                case FloatingMenuPrefs.ID_PASTE:
                    pasteInto(ctx);
                    dismissAnimated();
                    finishActionMode();
                    break;
                case FloatingMenuPrefs.ID_COPY:
                    copyOrCut(ctx, false);
                    dismissAnimated();
                    finishActionMode();
                    break;
                case FloatingMenuPrefs.ID_CUT:
                    copyOrCut(ctx, true);
                    dismissAnimated();
                    finishActionMode();
                    break;
                case FloatingMenuPrefs.ID_SELECT_ALL:
                    if (!isEmpty()) {
                        editText.selectAll();
                        switchLevel(false);
                    } else {
                        dismissAnimated();
                    }
                    break;
                case FloatingMenuPrefs.ID_SELECT:
                    selectWordAtCursor();
                    switchLevel(false);
                    break;
                case FloatingMenuPrefs.ID_DELETE:
                    deleteSelection(ctx);
                    dismissAnimated();
                    finishActionMode();
                    break;
                case FloatingMenuPrefs.ID_SHARE:
                case FloatingMenuPrefs.ID_TEXT_TRANSFER:
                    shareText(ctx, selectedOrAll, FloatingMenuPrefs.ID_TEXT_TRANSFER.equals(id)
                            ? ctx.getString(R.string.floating_menu_text_transfer)
                            : ctx.getString(R.string.share));
                    dismissAnimated();
                    finishActionMode();
                    break;
                case FloatingMenuPrefs.ID_TRANSLATE:
                    translateText(ctx, selectedOrAll);
                    dismissAnimated();
                    finishActionMode();
                    break;
                case FloatingMenuPrefs.ID_SEARCH:
                    searchText(ctx, selectedOrAll);
                    dismissAnimated();
                    finishActionMode();
                    break;
                case FloatingMenuPrefs.ID_OPEN:
                    openTextTarget(ctx, selectedOrAll);
                    dismissAnimated();
                    finishActionMode();
                    break;
                case FloatingMenuPrefs.ID_FUNCTION_MENUS:
                    switchLevel(true);
                    break;
                case FloatingMenuPrefs.ID_RANGE_SEARCH:
                case FloatingMenuPrefs.ID_TOGGLE_COMMENT:
                    notifyUser(ctx, ctx.getString(R.string.floating_menu_editor_only));
                    dismissAnimated();
                    finishActionMode();
                    break;
                default:
                    dismissAnimated();
                    finishActionMode();
                    break;
            }
        }

        private String selectedTextOrAll() {
            Editable ed = editText.getText();
            if (ed == null || ed.length() == 0) return "";
            int s = Math.max(0, Math.min(editText.getSelectionStart(), editText.getSelectionEnd()));
            int e = Math.max(0, Math.max(editText.getSelectionStart(), editText.getSelectionEnd()));
            return e > s ? ed.subSequence(s, e).toString() : ed.toString();
        }

        private void selectWordAtCursor() {
            Editable ed = editText.getText();
            if (ed == null || ed.length() == 0) return;
            int len = ed.length();
            int pos = Math.max(0, Math.min(editText.getSelectionStart(), len));
            int start = pos;
            int end = pos;
            while (start > 0 && !Character.isWhitespace(ed.charAt(start - 1))) start--;
            while (end < len && !Character.isWhitespace(ed.charAt(end))) end++;
            if (end <= start) {
                start = 0;
                end = len;
            }
            Selection.setSelection(ed, start, end);
        }

        private void copyOrCut(Context ctx, boolean cut) {
            Editable ed = editText.getText();
            if (ed == null) return;
            int s = Math.max(0, Math.min(editText.getSelectionStart(), editText.getSelectionEnd()));
            int e = Math.max(0, Math.max(editText.getSelectionStart(), editText.getSelectionEnd()));
            if (e <= s) {
                notifyUser(ctx, ctx.getString(R.string.floating_menu_no_selection));
                return;
            }
            CharSequence sel = ed.subSequence(s, e);
            ClipboardManager cm = (ClipboardManager) ctx.getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm != null) {
                cm.setPrimaryClip(ClipData.newPlainText("text", sel));
            }
            if (cut) ed.delete(s, e);
        }

        private void pasteInto(Context ctx) {
            Editable ed = editText.getText();
            if (ed == null) return;
            ClipboardManager cm = (ClipboardManager) ctx.getSystemService(Context.CLIPBOARD_SERVICE);
            CharSequence clip = cm != null && cm.hasPrimaryClip() && cm.getPrimaryClip() != null
                    && cm.getPrimaryClip().getItemCount() > 0
                    ? cm.getPrimaryClip().getItemAt(0).coerceToText(ctx)
                    : null;
            if (TextUtils.isEmpty(clip)) {
                notifyUser(ctx, ctx.getString(R.string.floating_menu_paste_empty));
                return;
            }
            int s = Math.max(0, Math.min(editText.getSelectionStart(), editText.getSelectionEnd()));
            int e = Math.max(0, Math.max(editText.getSelectionStart(), editText.getSelectionEnd()));
            if (s < 0) s = 0;
            if (e < 0) e = 0;
            ed.replace(s, e, clip);
            editText.setSelection(Math.min(s + clip.length(), ed.length()));
        }

        private void deleteSelection(Context ctx) {
            Editable ed = editText.getText();
            if (ed == null) return;
            int s = Math.max(0, Math.min(editText.getSelectionStart(), editText.getSelectionEnd()));
            int e = Math.max(0, Math.max(editText.getSelectionStart(), editText.getSelectionEnd()));
            if (e <= s) {
                notifyUser(ctx, ctx.getString(R.string.floating_menu_no_selection));
                return;
            }
            ed.delete(s, e);
        }

        private void shareText(Context ctx, String text, String title) {
            if (TextUtils.isEmpty(text)) {
                notifyUser(ctx, ctx.getString(R.string.floating_menu_share_no_text));
                return;
            }
            try {
                Intent share = new Intent(Intent.ACTION_SEND);
                share.setType("text/plain");
                share.putExtra(Intent.EXTRA_TEXT, text);
                ctx.startActivity(Intent.createChooser(share, title));
            } catch (Exception ignored) {
            }
        }

        private void translateText(Context ctx, String text) {
            if (TextUtils.isEmpty(text)) {
                notifyUser(ctx, ctx.getString(R.string.floating_menu_no_selection));
                return;
            }
            try {
                Intent intent = new Intent("android.intent.action.TRANSLATE");
                intent.putExtra(Intent.EXTRA_TEXT, text);
                ctx.startActivity(intent);
            } catch (Exception e) {
                notifyUser(ctx, ctx.getString(R.string.floating_menu_no_translator));
            }
        }

        private void searchText(Context ctx, String text) {
            if (TextUtils.isEmpty(text)) {
                notifyUser(ctx, ctx.getString(R.string.floating_menu_search_no_text));
                return;
            }
            try {
                Intent intent = new Intent(Intent.ACTION_WEB_SEARCH);
                intent.putExtra(SearchManager.QUERY, text.trim());
                ctx.startActivity(intent);
            } catch (Exception e) {
                shareText(ctx, text, ctx.getString(R.string.search));
            }
        }

        private void openTextTarget(Context ctx, String text) {
            String trimmed = text == null ? "" : text.trim();
            if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
                try {
                    ctx.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(trimmed)));
                    return;
                } catch (Exception ignored) {
                }
            }
            notifyUser(ctx, ctx.getString(R.string.floating_menu_open_no_target));
        }

        private static void notifyUser(Context ctx, String message) {
            Activity act = findActivity(ctx);
            if (act != null && !act.isFinishing() && !act.isDestroyed()) {
                MpFeedback.show(act, message, act.findViewById(R.id.bottomBar));
            } else {
                // Dialog context with no resolved live activity fallback.
                Toast.makeText(ctx, message, Toast.LENGTH_SHORT).show();
            }
        }

        @Nullable
        private static Activity findActivity(Context context) {
            Context c = context;
            while (c instanceof ContextWrapper) {
                if (c instanceof Activity a) return a;
                c = ((ContextWrapper) c).getBaseContext();
            }
            return null;
        }

        private static RippleDrawable makeRipple(int rippleColor) {
            return new RippleDrawable(ColorStateList.valueOf(rippleColor), null,
                    new ColorDrawable(Color.WHITE));
        }
    }
}

package io.github.techsubodh.ui.main;

import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.transition.AutoTransition;
import android.transition.TransitionManager;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

import com.honey.product.R;
import io.github.techsubodh.ui.common.base.BaseDialog;
import io.github.techsubodh.ui.common.theme.ThemeRegistry;
import io.github.techsubodh.ui.common.util.AppFont;
import io.github.techsubodh.ui.common.util.DialogUtil;
import io.github.techsubodh.util.misc.AppExecutors;

/** Shared file-menu presentation: compact MT Manager 2-column grid with expandable extras. */
public final class FileMenuDialog {

    /** Exact 10 core actions shown by default in compact MT Manager 2-column mode. */
    private static final List<String> CORE_GRID_ORDER = Arrays.asList(
            FileMenuOrder.COPY,
            FileMenuOrder.MOVE,
            FileMenuOrder.DELETE,
            FileMenuOrder.RENAME,
            FileMenuOrder.TOOLS,
            FileMenuOrder.COMPRESS,
            FileMenuOrder.PROPERTIES,
            FileMenuOrder.SHARE,
            FileMenuOrder.OPEN_WITH,
            FileMenuOrder.BOOKMARK
    );

    private static void promoteLocateItems(List<FileMenuOrder.MenuItem> items) {
        FileMenuOrder.MenuItem locateOther = null;
        FileMenuOrder.MenuItem locateSame = null;
        for (int i = items.size() - 1; i >= 0; i--) {
            String id = items.get(i).id();
            if (FileMenuOrder.LOCATE_OTHER_PANE.equals(id)) {
                locateOther = items.remove(i);
            } else if (FileMenuOrder.LOCATE.equals(id)) {
                locateSame = items.remove(i);
            }
        }
        if (locateOther == null && locateSame == null) return;
        int insert = 0;
        for (int i = 0; i < items.size(); i++) {
            String id = items.get(i).id();
            if (FileMenuOrder.COPY.equals(id)
                    || FileMenuOrder.MOVE.equals(id)
                    || FileMenuOrder.DELETE.equals(id)) {
                insert = i + 1;
            }
        }
        if (locateOther != null) items.add(insert++, locateOther);
        if (locateSame != null) items.add(insert, locateSame);
    }

    private FileMenuDialog() {}

    public static void show(MainActivity activity, String title, List<FileMenuOrder.MenuItem> visible,
                            boolean inArchive, Set<String> disabled, Consumer<String> action) {
        show(activity, title, visible, inArchive, disabled, action, null);
    }

    public static void show(MainActivity activity, String title, List<FileMenuOrder.MenuItem> visible,
                            boolean inArchive, Set<String> disabled, Consumer<String> action,
                            Consumer<String> longPressAction) {
        Set<String> markers = new java.util.HashSet<>();
        if (longPressAction != null) {
            markers.add(FileMenuOrder.COPY);
            markers.add(FileMenuOrder.MOVE);
        }
        show(activity, title, visible, inArchive, disabled, action, longPressAction, markers);
    }

    public static void show(MainActivity activity, String title, List<FileMenuOrder.MenuItem> visible,
                            boolean inArchive, Set<String> disabled, Consumer<String> action,
                            Consumer<String> longPressAction, Set<String> longPressIds) {
        List<FileMenuOrder.MenuItem> items = FileMenuOrder.sortItems(activity, visible);
        if (!FileMenuOrder.hasExplicitLocateSlot(activity)) {
            promoteLocateItems(items);
        }
        AppExecutors.runOnUiIfAlive(activity, () -> {
            if (activity.isFinishing() || activity.isDestroyed()) return;
            boolean grid = FileMenuOrder.isTwoColumn(activity);
            MaterialAlertDialogBuilder builder = grid ? BaseDialog.builder(activity) : null;
            BottomSheetDialog sheet = grid ? null : new BottomSheetDialog(activity);
            Context dialogContext = grid ? builder.getContext() : sheet.getContext();
            View view = grid
                    ? BaseDialog.inflate(dialogContext, R.layout.dialog_file_menu)
                    : LayoutInflater.from(dialogContext).inflate(R.layout.dialog_file_menu, null);
            applyBodyChrome(view);

            ViewGroup root = view.findViewById(R.id.fileMenuRoot);
            View headerRow = view.findViewById(R.id.fileMenuHeaderRow);
            ((TextView) view.findViewById(R.id.fileMenuTitle)).setText(title);
            RecyclerView list = view.findViewById(R.id.fileMenuList);
            RecyclerView extrasList = view.findViewById(R.id.fileMenuExtrasList);
            View expandBar = view.findViewById(R.id.fileMenuExpandBar);
            View expandDivider = view.findViewById(R.id.fileMenuExpandDivider);
            ImageView expandIcon = view.findViewById(R.id.fileMenuExpandIcon);
            View hint = view.findViewById(R.id.fileMenuLongPressHint);
            View hintDivider = view.findViewById(R.id.fileMenuHintDivider);

            boolean hasLongPress = longPressAction != null && longPressIds != null && !longPressIds.isEmpty();
            if (hint != null) {
                if (hasLongPress && FileMenuOrder.showLongPressHint(activity)) {
                    hint.setVisibility(View.VISIBLE);
                    if (hintDivider != null) hintDivider.setVisibility(View.VISIBLE);
                    TextView hintText = hint.findViewById(R.id.fileMenuLongPressHintText);
                    if (hintText != null) {
                        String raw = activity.getString(R.string.long_press_menu_hint);
                        int dotIdx = raw.indexOf('•');
                        if (dotIdx >= 0) {
                            android.text.SpannableString sp = new android.text.SpannableString(raw);
                            sp.setSpan(new android.text.style.ForegroundColorSpan(0xFF2196F3),
                                    dotIdx, dotIdx + 1, android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                            hintText.setText(sp);
                        }
                    }
                    hint.findViewById(R.id.fileMenuLongPressHintClose).setOnClickListener(v -> {
                        hint.setVisibility(View.GONE);
                        if (hintDivider != null) hintDivider.setVisibility(View.GONE);
                        FileMenuOrder.dismissLongPressHint(activity);
                    });
                } else {
                    hint.setVisibility(View.GONE);
                    if (hintDivider != null) hintDivider.setVisibility(View.GONE);
                }
            }

            Runnable[] dismiss = {() -> {}};
            view.findViewById(R.id.fileMenuEditButton).setOnClickListener(v -> {
                dismiss[0].run();
                FileMenuCustomizer.show(activity);
            });

            if (grid) {
                view.findViewById(R.id.fileMenuHandle).setVisibility(View.GONE);
                if (headerRow != null) headerRow.setVisibility(View.GONE);

                // Partition into exact 10 core MT actions + collapsible extras
                Map<String, FileMenuOrder.MenuItem> byId = new HashMap<>();
                for (FileMenuOrder.MenuItem item : items) {
                    byId.putIfAbsent(item.id(), item);
                }
                List<FileMenuOrder.MenuItem> coreItems = new ArrayList<>();
                for (String coreId : CORE_GRID_ORDER) {
                    FileMenuOrder.MenuItem hit = byId.remove(coreId);
                    if (hit != null) coreItems.add(hit);
                }
                List<FileMenuOrder.MenuItem> extraItems = new ArrayList<>();
                for (FileMenuOrder.MenuItem item : items) {
                    if (byId.containsKey(item.id())) {
                        extraItems.add(item);
                    }
                }
                if (coreItems.isEmpty()) {
                    coreItems.addAll(extraItems);
                    extraItems.clear();
                }

                list.setLayoutManager(new GridLayoutManager(activity, 2));
                DialogAdapter coreAdapter = new DialogAdapter(activity, coreItems, inArchive, true, disabled, position -> {
                    dismiss[0].run();
                    action.accept(coreItems.get(position).id());
                }, longPressIds);
                if (hasLongPress) {
                    coreAdapter.setOnItemLongClickListener(position -> {
                        dismiss[0].run();
                        longPressAction.accept(coreItems.get(position).id());
                    });
                }
                list.setAdapter(coreAdapter);

                if (!extraItems.isEmpty() && extrasList != null && expandBar != null) {
                    extrasList.setLayoutManager(new GridLayoutManager(activity, 2));
                    DialogAdapter extraAdapter = new DialogAdapter(activity, extraItems, inArchive, true, disabled, position -> {
                        dismiss[0].run();
                        action.accept(extraItems.get(position).id());
                    }, longPressIds);
                    if (hasLongPress) {
                        extraAdapter.setOnItemLongClickListener(position -> {
                            dismiss[0].run();
                            longPressAction.accept(extraItems.get(position).id());
                        });
                    }
                    extrasList.setAdapter(extraAdapter);
                    if (expandDivider != null) expandDivider.setVisibility(View.VISIBLE);
                    expandBar.setVisibility(View.VISIBLE);
                    boolean[] expanded = {false};
                    expandBar.setOnClickListener(v -> {
                        expanded[0] = !expanded[0];
                        if (root != null) {
                            AutoTransition t = new AutoTransition();
                            t.setDuration(180);
                            TransitionManager.beginDelayedTransition(root, t);
                        }
                        extrasList.setVisibility(expanded[0] ? View.VISIBLE : View.GONE);
                        if (expandIcon != null) {
                            expandIcon.animate().rotation(expanded[0] ? 180f : 0f).setDuration(180).start();
                        }
                    });
                }

                AlertDialog dialog = builder.setView(view).create();
                io.github.techsubodh.feature.apk.ApkInstallDialogHelper.applyMtDialogWindow(dialog);
                Window win = dialog.getWindow();
                if (win != null) {
                    float density = activity.getResources().getDisplayMetrics().density;
                    boolean dark = ThemeRegistry.isDarkTheme(activity);
                    GradientDrawable bg = new GradientDrawable();
                    bg.setColor(dark ? 0xFF2C2C2C : 0xFFFFFFFF);
                    bg.setCornerRadius(5f * density);
                    win.setBackgroundDrawable(bg);
                    win.setDimAmount(0.45f);
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                        win.getDecorView().setElevation(16f * density);
                    }
                }
                if (!activity.isFinishing() && !activity.isDestroyed()) {
                    dialog.show();
                    DialogUtil.keepButtonsHorizontal(dialog);
                }
                dismiss[0] = () -> {
                    try {
                        if (dialog.isShowing()) dialog.dismiss();
                    } catch (IllegalArgumentException | IllegalStateException ignored) {
                    }
                };
                applyChrome(dialog);
            } else {
                list.setLayoutManager(new LinearLayoutManager(activity));
                DialogAdapter adapter = new DialogAdapter(activity, items, inArchive, false, disabled, position -> {
                    dismiss[0].run();
                    action.accept(items.get(position).id());
                }, longPressIds);
                if (hasLongPress) {
                    adapter.setOnItemLongClickListener(position -> {
                        dismiss[0].run();
                        longPressAction.accept(items.get(position).id());
                    });
                }
                list.setAdapter(adapter);
                sheet.setContentView(view);
                dismiss[0] = sheet::dismiss;
                sheet.show();
            }
        });
    }

    private static void applyBodyChrome(View root) {
        if (root instanceof TextView text) AppFont.applyTo(text);
        if (root instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                applyBodyChrome(group.getChildAt(i));
            }
        }
    }

    private static void applyChrome(AlertDialog dialog) {
        if (dialog == null) return;
        AppFont.applyTo(dialog.findViewById(androidx.appcompat.R.id.alertTitle));
        AppFont.applyTo(dialog.findViewById(android.R.id.message));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_POSITIVE));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_NEGATIVE));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_NEUTRAL));
    }
}

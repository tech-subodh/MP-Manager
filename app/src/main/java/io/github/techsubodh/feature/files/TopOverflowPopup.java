package io.github.techsubodh.feature.files;

import android.content.Intent;
import android.content.SharedPreferences;
import android.view.Gravity;
import android.view.View;

import androidx.preference.PreferenceManager;
import androidx.recyclerview.widget.RecyclerView;

import com.honey.product.R;

import java.io.File;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import io.github.techsubodh.feature.system.shell.CommandShellActivity;
import io.github.techsubodh.ui.common.util.MtPopupMenu;
import io.github.techsubodh.ui.main.MainActivity;
import io.github.techsubodh.ui.main.MainFilesArrayAdapter;
import io.github.techsubodh.domain.files.ZipEntryInfo;

/**
 * Standardized 12-item MT Manager-style compact top-right 3-dot overflow menu,
 * consistent across Home and every subfolder.
 */
public final class TopOverflowPopup {

    private TopOverflowPopup() {
    }

    public static void show(MainActivity activity, View anchor) {
        if (activity == null || anchor == null) return;
        RightMenuController rightMenu = activity.getRightMenu();
        SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(activity);
        boolean showSystemHidden = prefs.getBoolean("show_hidden", true);
        boolean showManualHidden = prefs.getBoolean("show_manually_hidden", false);

        RecyclerView.Adapter<?> rawAdapter = activity.getCurrentPane().getAdapter();
        MainFilesArrayAdapter adapter = rawAdapter instanceof MainFilesArrayAdapter a ? a : null;
        boolean hasSelection = adapter != null && adapter.isMultiSelectMode()
                && !adapter.getSelectedFiles().isEmpty();

        List<MtPopupMenu.Item> hiddenSubmenu = MtPopupMenu.list(
                MtPopupMenu.Item.checkbox("Show system hidden", showSystemHidden, () -> {
                    prefs.edit().putBoolean("show_hidden", !showSystemHidden).apply();
                    activity.reloadCurrentFolder();
                }),
                MtPopupMenu.Item.checkbox("Show manually hidden", showManualHidden, () -> {
                    prefs.edit().putBoolean("show_manually_hidden", !showManualHidden).apply();
                    activity.reloadCurrentFolder();
                    if (activity.isSameLocationInPanes()) {
                        activity.reloadPane(activity.lastPaneSelected != 1, true);
                    }
                }),
                MtPopupMenu.Item.action("Hide selected files", 0, hasSelection, () -> {
                    if (adapter == null) return;
                    Set<String> manualHidden = new HashSet<>(
                            prefs.getStringSet("manually_hidden_files", new HashSet<>()));
                    for (Object obj : adapter.getSelectedFiles()) {
                        if (obj instanceof File f) manualHidden.add(f.getPath());
                        else if (obj instanceof ZipEntryInfo z) manualHidden.add(z.getFullPath());
                    }
                    prefs.edit().putStringSet("manually_hidden_files", manualHidden).apply();
                    adapter.clearSelection();
                    activity.reloadCurrentFolder();
                }),
                MtPopupMenu.Item.action(activity.getString(R.string.edit_hidden_files),
                        R.drawable.baseline_drive_file_rename_outline_24, () -> {
                            try {
                                activity.getSortFilter().showEditHiddenFilesDialog();
                            } catch (Exception ignored) {
                            }
                        })
        );

        List<MtPopupMenu.Item> items = MtPopupMenu.list(
                MtPopupMenu.Item.action("Refresh",
                        R.drawable.baseline_refresh_24, activity::reloadCurrentFolder),
                MtPopupMenu.Item.action(activity.getString(R.string.search),
                        R.drawable.baseline_search_24, activity::showSearchDialog),
                MtPopupMenu.Item.action("Select all",
                        R.drawable.baseline_select_all_24, () -> {
                            if (rightMenu != null) rightMenu.executeAction(RightMenuOrder.SELECT_ALL);
                        }),
                MtPopupMenu.Item.action(activity.getString(R.string.filter),
                        R.drawable.baseline_filter_list_24, () -> {
                            if (rightMenu != null) rightMenu.executeAction(RightMenuOrder.FILTER);
                        }),
                MtPopupMenu.Item.action(activity.getString(R.string.sort),
                        R.drawable.baseline_sort_24, activity::showSortDialog),
                MtPopupMenu.Item.action("Open terminal",
                        R.drawable.terminal_24px, () -> openTerminal(activity)),
                MtPopupMenu.Item.submenu("Hidden files",
                        R.drawable.visibility_off_24px, hiddenSubmenu),
                MtPopupMenu.Item.action(activity.getString(R.string.menu_add_bookmark),
                        R.drawable.baseline_bookmark_24, () -> {
                            if (rightMenu != null) rightMenu.executeAction(RightMenuOrder.ADD_BOOKMARK);
                        }),
                MtPopupMenu.Item.action(activity.getString(R.string.set_as_home),
                        R.drawable.baseline_home_24, () -> {
                            if (rightMenu != null) rightMenu.executeAction(RightMenuOrder.SET_AS_HOME);
                        }),
                MtPopupMenu.Item.action("Swap windows",
                        R.drawable.baseline_swap_horiz_24, () -> {
                            if (rightMenu != null) rightMenu.executeAction(RightMenuOrder.SWAP_PANES);
                        }),
                MtPopupMenu.Item.action("Preferences",
                        R.drawable.baseline_settings_24, activity::showSettingsDialog),
                MtPopupMenu.Item.action(activity.getString(R.string.exit),
                        R.drawable.baseline_exit_to_app_24, activity::exitApp)
        );

        MtPopupMenu.show(anchor, items, 220, Gravity.END);
    }

    private static void openTerminal(MainActivity activity) {
        try {
            File currentDir = activity.lastPaneSelected == 1
                    ? activity.pane1Folder : activity.pane2Folder;
            Intent intent = new Intent(activity, CommandShellActivity.class);
            if (currentDir != null && currentDir.isDirectory()) {
                intent.putExtra("cwd", currentDir.getAbsolutePath());
            }
            activity.startActivity(intent);
        } catch (Exception ignored) {
        }
    }
}

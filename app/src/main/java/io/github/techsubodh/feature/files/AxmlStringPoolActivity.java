package io.github.techsubodh.feature.files;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.PopupMenu;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.honey.product.R;

import org.json.JSONArray;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import io.github.techsubodh.feature.apk.ApkInstallDialogHelper;
import io.github.techsubodh.privilege.api.PrivilegeManager;
import io.github.techsubodh.ui.common.base.BaseActivity;
import io.github.techsubodh.ui.common.base.BaseDialog;
import io.github.techsubodh.ui.common.util.PopupMenus;
import io.github.techsubodh.ui.editor.TextEditorActivity;
import io.github.techsubodh.util.misc.AppExecutors;

/**
 * Dedicated MT Manager-style RES_STRING_POOL viewer and editor for compiled
 * Android binary XML (AXML) files.
 */
public class AxmlStringPoolActivity extends BaseActivity {

    public static final String EXTRA_PATH = "path";
    public static final String EXTRA_ORIGINAL_PATH = "original_path";

    private static final String PREFS_POOL = "axml_pool_prefs";
    private static final String KEY_RECENT_FILTERS = "recent_filters";
    private static final int MAX_RECENT_FILTERS = 10;

    private static final int MENU_SAVE = 1;
    private static final int MENU_FILTER = 2;
    private static final int MENU_REPLACE = 3;
    private static final int MENU_SOURCE = 4;
    private static final int MENU_EXIT = 5;

    private String filePath;
    private String originalPath;
    private byte[] rawDoc;
    private final List<String> allStrings = new ArrayList<>();
    private final List<Integer> visibleIndices = new ArrayList<>();
    private boolean dirty = false;

    private String filterQuery = "";
    private boolean filterMatchCase = false;
    private boolean filterRegex = false;
    private boolean filterExact = false;

    private TextView tvSubtitle;
    private TextView tvEmpty;
    private ProgressBar progressPool;
    private RecyclerView recyclerPool;
    private PoolAdapter adapter;

    public static void open(@NonNull Context context, @NonNull File readable,
                            @Nullable File original) {
        Intent intent = new Intent(context, AxmlStringPoolActivity.class);
        intent.putExtra(EXTRA_PATH, readable.getAbsolutePath());
        if (original != null) {
            intent.putExtra(EXTRA_ORIGINAL_PATH, original.getAbsolutePath());
        }
        context.startActivity(intent);
        if (context instanceof android.app.Activity act) {
            io.github.techsubodh.ui.editor.EditorChromeHelper.applyOpenTransition(act);
        }
    }

    @Override
    public void finish() {
        super.finish();
        io.github.techsubodh.ui.editor.EditorChromeHelper.applyCloseTransition(this);
    }

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        io.github.techsubodh.ui.editor.EditorChromeHelper.installTransitions(this);
        setContentView(R.layout.activity_axml_string_pool);
        io.github.techsubodh.ui.editor.EditorChromeHelper.applySeamlessDarkStatusBar(
                this, findViewById(R.id.toolbar));

        filePath = getIntent().getStringExtra(EXTRA_PATH);
        originalPath = getIntent().getStringExtra(EXTRA_ORIGINAL_PATH);
        if (filePath == null || filePath.isEmpty()) {
            finish();
            return;
        }

        ImageButton btnBack = findViewById(R.id.btnBack);
        ImageButton btnMore = findViewById(R.id.btnMore);
        tvSubtitle = findViewById(R.id.tvSubtitle);
        tvEmpty = findViewById(R.id.tvEmpty);
        progressPool = findViewById(R.id.progressPool);
        recyclerPool = findViewById(R.id.recyclerPool);

        btnBack.setOnClickListener(v -> confirmExit());
        btnMore.setOnClickListener(this::showOverflowMenu);

        recyclerPool.setLayoutManager(new LinearLayoutManager(this));
        adapter = new PoolAdapter();
        recyclerPool.setAdapter(adapter);

        loadPoolAsync();
    }

    @Override
    public void onBackPressed() {
        confirmExit();
    }

    private void loadPoolAsync() {
        progressPool.setVisibility(View.VISIBLE);
        tvEmpty.setVisibility(View.GONE);
        AppExecutors.io().execute(() -> {
            byte[] bytes = null;
            AxmlStringPoolPatcher.ParsedPool parsed = null;
            try (FileInputStream fis = new FileInputStream(filePath);
                 ByteArrayOutputStream out = new ByteArrayOutputStream()) {
                byte[] buf = new byte[8192];
                int n;
                while ((n = fis.read(buf)) >= 0) {
                    out.write(buf, 0, n);
                }
                bytes = out.toByteArray();
                parsed = AxmlStringPoolPatcher.parsePool(bytes);
            } catch (Throwable ignored) {
            }
            final byte[] finalBytes = bytes;
            final AxmlStringPoolPatcher.ParsedPool finalParsed = parsed;
            AppExecutors.runOnUiIfAlive(this, () -> {
                progressPool.setVisibility(View.GONE);
                if (finalBytes == null || finalParsed == null) {
                    Toast.makeText(this, "Unable to parse AXML string pool", Toast.LENGTH_SHORT).show();
                    tvEmpty.setVisibility(View.VISIBLE);
                    return;
                }
                rawDoc = finalBytes;
                allStrings.clear();
                allStrings.addAll(finalParsed.strings());
                applyFilter();
                updateSubtitle();
            });
        });
    }

    private void updateSubtitle() {
        String name = new File(originalPath != null ? originalPath : filePath).getName();
        String dirtyMark = dirty ? " *" : "";
        if (!filterQuery.isEmpty()) {
            tvSubtitle.setText(String.format(Locale.US, "%s%s  (%d/%d)",
                    name, dirtyMark, visibleIndices.size(), allStrings.size()));
        } else {
            tvSubtitle.setText(String.format(Locale.US, "%s%s  (%d)",
                    name, dirtyMark, allStrings.size()));
        }
        tvSubtitle.setVisibility(View.VISIBLE);
    }

    private void applyFilter() {
        visibleIndices.clear();
        if (filterQuery == null || filterQuery.isEmpty()) {
            for (int i = 0; i < allStrings.size(); i++) {
                visibleIndices.add(i);
            }
        } else {
            Pattern regex = null;
            if (filterRegex) {
                try {
                    int flags = filterMatchCase ? 0 : Pattern.CASE_INSENSITIVE;
                    regex = Pattern.compile(filterQuery, flags);
                } catch (Exception e) {
                    Toast.makeText(this, "Invalid regex: " + e.getMessage(), Toast.LENGTH_SHORT).show();
                    return;
                }
            }
            String needleLower = filterQuery.toLowerCase(Locale.ROOT);
            for (int i = 0; i < allStrings.size(); i++) {
                String s = allStrings.get(i);
                if (s == null) s = "";
                boolean match;
                if (regex != null) {
                    Matcher m = regex.matcher(s);
                    match = filterExact ? m.matches() : m.find();
                } else if (filterExact) {
                    match = filterMatchCase ? s.equals(filterQuery) : s.equalsIgnoreCase(filterQuery);
                } else {
                    match = filterMatchCase ? s.contains(filterQuery)
                            : s.toLowerCase(Locale.ROOT).contains(needleLower);
                }
                if (match) visibleIndices.add(i);
            }
        }
        adapter.notifyDataSetChanged();
        tvEmpty.setVisibility(visibleIndices.isEmpty() ? View.VISIBLE : View.GONE);
        updateSubtitle();
    }

    private void showOverflowMenu(View anchor) {
        PopupMenus.show(anchor, menu -> {
            android.view.MenuItem saveItem = menu.add(0, MENU_SAVE, 0, "Save").setIcon(R.drawable.save_24px);
            io.github.techsubodh.ui.editor.EditorToolbarState.applyMenuItem(saveItem, dirty);
            menu.add(0, MENU_FILTER, 1, "Filter").setIcon(R.drawable.baseline_filter_list_24);
            menu.add(0, MENU_REPLACE, 2, "Replace").setIcon(R.drawable.find_replace_24px);
            menu.add(0, MENU_SOURCE, 3, "Source").setIcon(R.drawable.code_24px);
            menu.add(0, MENU_EXIT, 4, "Exit").setIcon(R.drawable.baseline_exit_to_app_24);
        }, item -> {
            switch (item.getItemId()) {
                case MENU_SAVE -> savePoolAsync(false);
                case MENU_FILTER -> showFilterDialog();
                case MENU_REPLACE -> showReplaceDialog();
                case MENU_SOURCE -> openSourceInEditor();
                case MENU_EXIT -> confirmExit();
                default -> {
                    return false;
                }
            }
            return true;
        });
    }

    private void showEditStringDialog(int poolIndex) {
        String current = allStrings.get(poolIndex);
        EditText input = new EditText(this);
        input.setText(current);
        input.setSelection(current.length());
        int pad = Math.round(20 * getResources().getDisplayMetrics().density);
        android.widget.FrameLayout container = new android.widget.FrameLayout(this);
        container.setPadding(pad, pad / 2, pad, 0);
        container.addView(input);

        AlertDialog dialog = BaseDialog.builder(this)
                .setTitle("Edit string")
                .setView(container)
                .setNegativeButton("CANCEL", null)
                .setPositiveButton("OK", (d, w) -> {
                    String next = input.getText().toString();
                    if (!next.equals(current)) {
                        allStrings.set(poolIndex, next);
                        dirty = true;
                        applyFilter();
                    }
                })
                .create();
        ApkInstallDialogHelper.applyMtDialogWindow(dialog);
        dialog.show();
        styleDialogButtons(dialog);
    }

    private List<String> loadRecentFilters() {
        List<String> list = new ArrayList<>();
        try {
            SharedPreferences prefs = getSharedPreferences(PREFS_POOL, MODE_PRIVATE);
            String raw = prefs.getString(KEY_RECENT_FILTERS, "[]");
            JSONArray arr = new JSONArray(raw);
            for (int i = 0; i < arr.length(); i++) {
                String v = arr.optString(i, "");
                if (!v.isEmpty() && !list.contains(v)) list.add(v);
            }
        } catch (Throwable ignored) {
        }
        return list;
    }

    private void saveRecentFilter(String query) {
        if (query == null || query.isEmpty()) return;
        List<String> list = loadRecentFilters();
        list.remove(query);
        list.add(0, query);
        while (list.size() > MAX_RECENT_FILTERS) list.remove(list.size() - 1);
        JSONArray arr = new JSONArray();
        for (String s : list) arr.put(s);
        getSharedPreferences(PREFS_POOL, MODE_PRIVATE)
                .edit()
                .putString(KEY_RECENT_FILTERS, arr.toString())
                .apply();
    }

    private void showFilterDialog() {
        View view = LayoutInflater.from(this).inflate(R.layout.dialog_string_pool_filter, null);
        EditText etQuery = view.findViewById(R.id.etFilterQuery);
        ImageButton btnRecent = view.findViewById(R.id.btnRecentFilters);
        CheckBox cbMatchCase = view.findViewById(R.id.cbMatchCase);
        CheckBox cbRegex = view.findViewById(R.id.cbRegex);
        CheckBox cbExact = view.findViewById(R.id.cbExactMatch);

        etQuery.setText(filterQuery);
        etQuery.setSelection(etQuery.getText().length());
        cbMatchCase.setChecked(filterMatchCase);
        cbRegex.setChecked(filterRegex);
        cbExact.setChecked(filterExact);

        if (btnRecent != null) {
            btnRecent.setOnClickListener(v -> {
                List<String> recents = loadRecentFilters();
                if (recents.isEmpty()) {
                    Toast.makeText(this, "No recent filters", Toast.LENGTH_SHORT).show();
                    return;
                }
                PopupMenu popup = new PopupMenu(this, v);
                for (int i = 0; i < recents.size(); i++) {
                    popup.getMenu().add(0, i, i, recents.get(i));
                }
                popup.setOnMenuItemClickListener(item -> {
                    CharSequence t = item.getTitle();
                    if (t != null) {
                        etQuery.setText(t);
                        etQuery.setSelection(t.length());
                    }
                    return true;
                });
                popup.show();
            });
        }

        AlertDialog dialog = BaseDialog.builder(this)
                .setTitle("Filter")
                .setView(view)
                .setNegativeButton("CANCEL", null)
                .setPositiveButton("OK", (d, w) -> {
                    filterQuery = etQuery.getText().toString();
                    saveRecentFilter(filterQuery);
                    filterMatchCase = cbMatchCase.isChecked();
                    filterRegex = cbRegex.isChecked();
                    filterExact = cbExact.isChecked();
                    applyFilter();
                })
                .create();
        ApkInstallDialogHelper.applyMtDialogWindow(dialog);
        dialog.show();
        styleDialogButtons(dialog);
    }

    private void showReplaceDialog() {
        View view = LayoutInflater.from(this).inflate(R.layout.dialog_string_pool_replace, null);
        EditText etFind = view.findViewById(R.id.etFind);
        EditText etReplace = view.findViewById(R.id.etReplace);
        CheckBox cbMatchCase = view.findViewById(R.id.cbMatchCase);
        CheckBox cbRegex = view.findViewById(R.id.cbRegex);
        CheckBox cbExact = view.findViewById(R.id.cbExactMatch);

        AlertDialog dialog = BaseDialog.builder(this)
                .setTitle("Replace")
                .setView(view)
                .setNegativeButton("CANCEL", null)
                .setPositiveButton("OK", (d, w) -> {
                    String find = etFind.getText().toString();
                    String repl = etReplace.getText().toString();
                    if (find.isEmpty()) return;
                    applyReplace(find, repl, cbMatchCase.isChecked(),
                            cbRegex.isChecked(), cbExact.isChecked());
                })
                .create();
        ApkInstallDialogHelper.applyMtDialogWindow(dialog);
        dialog.show();
        styleDialogButtons(dialog);
    }

    private void applyReplace(String find, String repl, boolean matchCase,
                              boolean useRegex, boolean exact) {
        Pattern pattern = null;
        if (useRegex) {
            try {
                int flags = matchCase ? 0 : Pattern.CASE_INSENSITIVE;
                pattern = Pattern.compile(find, flags);
            } catch (Exception e) {
                Toast.makeText(this, "Invalid regex: " + e.getMessage(), Toast.LENGTH_SHORT).show();
                return;
            }
        }
        int changed = 0;
        String lowerFind = find.toLowerCase(Locale.ROOT);
        for (int i = 0; i < allStrings.size(); i++) {
            String s = allStrings.get(i);
            if (s == null) s = "";
            String next = s;
            if (pattern != null) {
                Matcher m = pattern.matcher(s);
                if (exact) {
                    if (m.matches()) next = m.replaceAll(repl);
                } else if (m.find()) {
                    next = pattern.matcher(s).replaceAll(repl);
                }
            } else if (exact) {
                boolean match = matchCase ? s.equals(find) : s.equalsIgnoreCase(find);
                if (match) next = repl;
            } else if (matchCase) {
                if (s.contains(find)) next = s.replace(find, repl);
            } else {
                String lower = s.toLowerCase(Locale.ROOT);
                int at = lower.indexOf(lowerFind);
                if (at >= 0) {
                    StringBuilder sb = new StringBuilder(s.length());
                    int cursor = 0;
                    while (at >= 0) {
                        sb.append(s, cursor, at).append(repl);
                        cursor = at + find.length();
                        at = lower.indexOf(lowerFind, cursor);
                    }
                    sb.append(s, cursor, s.length());
                    next = sb.toString();
                }
            }
            if (!next.equals(s)) {
                allStrings.set(i, next);
                changed++;
            }
        }
        if (changed > 0) {
            dirty = true;
            applyFilter();
        }
        Toast.makeText(this, "Replaced " + changed + " string(s)", Toast.LENGTH_SHORT).show();
    }

    private void savePoolAsync(boolean exitAfter) {
        if (rawDoc == null) return;
        final List<String> snapshot = new ArrayList<>(allStrings);
        progressPool.setVisibility(View.VISIBLE);
        AppExecutors.io().execute(() -> {
            Exception err = null;
            byte[] rebuilt = null;
            try {
                rebuilt = AxmlStringPoolPatcher.rebuildPool(rawDoc, snapshot);
                if (rebuilt == null) {
                    throw new IllegalStateException("Failed to rebuild RES_STRING_POOL");
                }
                File target = new File(filePath);
                try (FileOutputStream fos = new FileOutputStream(target)) {
                    fos.write(rebuilt);
                }
                if (originalPath != null && !originalPath.equals(filePath)) {
                    PrivilegeManager.Files.copyFile(this, filePath, originalPath, true);
                }
            } catch (Exception e) {
                err = e;
            }
            final byte[] finalRebuilt = rebuilt;
            final Exception finalErr = err;
            AppExecutors.runOnUiIfAlive(this, () -> {
                progressPool.setVisibility(View.GONE);
                if (finalErr != null) {
                    Toast.makeText(this, "Save failed: " + finalErr.getMessage(), Toast.LENGTH_LONG).show();
                    return;
                }
                rawDoc = finalRebuilt;
                dirty = false;
                updateSubtitle();
                Toast.makeText(this, "Saved", Toast.LENGTH_SHORT).show();
                if (exitAfter) finish();
            });
        });
    }

    private void openSourceInEditor() {
        Intent intent = new Intent(this, TextEditorActivity.class);
        intent.putExtra("axml", true);
        intent.putExtra("path", filePath);
        if (originalPath != null && !originalPath.equals(filePath)) {
            intent.putExtra("rootOriginalPath", originalPath);
        }
        startActivity(intent);
    }

    private void confirmExit() {
        if (!dirty) {
            finish();
            return;
        }
        String fileTitle = (originalPath != null && !originalPath.isEmpty())
                ? new File(originalPath).getName()
                : (filePath != null ? new File(filePath).getName() : "String pool");
        AlertDialog dialog = BaseDialog.builder(this)
                .setTitle(fileTitle)
                .setMessage("Do you want to save the file?")
                .setNegativeButton("DON'T SAVE", (d, w) -> finish())
                .setPositiveButton("SAVE AND EXIT", (d, w) -> savePoolAsync(true))
                .create();
        ApkInstallDialogHelper.applyMtDialogWindow(dialog);
        dialog.show();
        styleDialogButtons(dialog);
    }

    private static void styleDialogButtons(AlertDialog dialog) {
        int blue = 0xFF2196F3;
        if (dialog.getButton(AlertDialog.BUTTON_POSITIVE) != null) {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setTextColor(blue);
        }
        if (dialog.getButton(AlertDialog.BUTTON_NEGATIVE) != null) {
            dialog.getButton(AlertDialog.BUTTON_NEGATIVE).setTextColor(blue);
        }
        if (dialog.getButton(AlertDialog.BUTTON_NEUTRAL) != null) {
            dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setTextColor(blue);
        }
    }

    private final class PoolAdapter extends RecyclerView.Adapter<PoolAdapter.Holder> {

        final class Holder extends RecyclerView.ViewHolder {
            final TextView tv;

            Holder(@NonNull View itemView) {
                super(itemView);
                tv = itemView.findViewById(R.id.tvStringValue);
            }
        }

        @NonNull
        @Override
        public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View view = LayoutInflater.from(parent.getContext())
                    .inflate(R.layout.item_axml_string_pool, parent, false);
            return new Holder(view);
        }

        @Override
        public void onBindViewHolder(@NonNull Holder holder, int position) {
            int realIndex = visibleIndices.get(position);
            String value = allStrings.get(realIndex);
            holder.tv.setText(value.isEmpty() ? "(empty)" : value);
            holder.itemView.setOnClickListener(v -> showEditStringDialog(realIndex));
        }

        @Override
        public int getItemCount() {
            return visibleIndices.size();
        }
    }
}

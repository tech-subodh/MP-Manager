package io.github.techsubodh.feature.files;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.text.Editable;
import android.text.TextWatcher;
import android.util.DisplayMetrics;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.core.content.FileProvider;
import androidx.core.graphics.drawable.DrawableCompat;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.color.MaterialColors;
import com.honey.product.R;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import io.github.techsubodh.ui.common.base.BaseDialog;
import io.github.techsubodh.ui.common.util.AppFont;
import io.github.techsubodh.util.misc.AppExecutors;

/**
 * MT Manager-style tall modal "Open with..." dialog featuring a 3-column
 * rounded-square Built-in tools grid and lazily loaded external app tabs
 * (Text, Image, Video, Audio, All) with inline search filtering.
 */
public final class OpenWithDialog {

    public static final String ID_TEXT = "text";
    public static final String ID_ARCHIVE = "archive";
    public static final String ID_IMAGE = "image";
    public static final String ID_HEX = "hex";
    public static final String ID_MUSIC = "music";
    public static final String ID_VIDEO = "video";
    public static final String ID_XML = "xml";
    public static final String ID_DEX = "dex";
    public static final String ID_ARSC = "arsc";
    public static final String ID_APK = "apk";
    public static final String ID_APKS = "apks";
    public static final String ID_SO = "so";
    public static final String ID_WEB = "web";
    public static final String ID_SQLITE = "sqlite";
    public static final String ID_SCRIPT = "script";
    public static final String ID_JAR = "jar";
    public static final String ID_CLASS = "class";
    public static final String ID_9PATCH = "9patch";

    private static final int ACCENT_BLUE = 0xFF2196F3;
    private static final int IO_BUFFER_SIZE = 8192;

    public interface ActionHandler {
        void onBuiltinSelected(@NonNull String toolId);
    }

    private static final class BuiltinTile {
        final String id;
        final String label;
        final int color;
        final int iconRes;

        BuiltinTile(String id, String label, int color, int iconRes) {
            this.id = id;
            this.label = label;
            this.color = color;
            this.iconRes = iconRes;
        }
    }

    private static final class AppEntry {
        final String label;
        final String packageName;
        final String activityName;
        final ResolveInfo resolveInfo;
        Drawable cachedIcon;

        AppEntry(String label, String packageName, String activityName, ResolveInfo resolveInfo) {
            this.label = label;
            this.packageName = packageName;
            this.activityName = activityName;
            this.resolveInfo = resolveInfo;
        }
    }

    private static final String[] TAB_TITLES = {"Built-in", "Text", "Image", "Video", "Audio", "All"};
    private static final String[] TAB_MIMES = {null, "text/plain", "image/*", "video/*", "audio/*", "*/*"};

    private static final List<BuiltinTile> BUILTIN_TILES = createTiles();

    private static List<BuiltinTile> createTiles() {
        List<BuiltinTile> list = new ArrayList<>(18);
        list.add(new BuiltinTile(ID_TEXT, "Text editor", 0xFF3B6CC2, R.drawable.baseline_text_snippet_24));
        list.add(new BuiltinTile(ID_ARCHIVE, "Archive viewer", 0xFF7A5140, R.drawable.ic_ow_archive));
        list.add(new BuiltinTile(ID_IMAGE, "Image viewer", 0xFF2B9B94, R.drawable.image_24px));
        list.add(new BuiltinTile(ID_HEX, "Hex editor", 0xFF607D8B, R.drawable.ic_ow_file_01));
        list.add(new BuiltinTile(ID_MUSIC, "Music player", 0xFFD93831, R.drawable.music_24px));
        list.add(new BuiltinTile(ID_VIDEO, "Video player", 0xFFF5820D, R.drawable.video_24px));
        list.add(new BuiltinTile(ID_XML, "Xml functions", 0xFF3B6CC2, R.drawable.ic_ow_file_xml));
        list.add(new BuiltinTile(ID_DEX, "Dex functions", 0xFF5E9599, R.drawable.ic_ow_file_01));
        list.add(new BuiltinTile(ID_ARSC, "Arsc functions", 0xFFDAA138, R.drawable.ic_ow_layers));
        list.add(new BuiltinTile(ID_APK, "Apk viewer", 0xFF43A047, R.drawable.ic_android_24));
        list.add(new BuiltinTile(ID_APKS, "Apks functions", 0xFF795548, R.drawable.ic_android_24));
        list.add(new BuiltinTile(ID_SO, "SO editor", 0xFF5B7FA0, R.drawable.ic_ow_file_01));
        list.add(new BuiltinTile(ID_WEB, "Web functions", 0xFF1D85B8, R.drawable.ic_globe_24));
        list.add(new BuiltinTile(ID_SQLITE, "SQLite editor", 0xFF9456A6, R.drawable.ic_database_24px));
        list.add(new BuiltinTile(ID_SCRIPT, "Script executor", 0xFF3F62A8, R.drawable.ic_ow_script));
        list.add(new BuiltinTile(ID_JAR, "Jar functions", 0xFF7A5140, R.drawable.ic_ow_coffee));
        list.add(new BuiltinTile(ID_CLASS, "Class functions", 0xFF5B7FA0, R.drawable.ic_ow_coffee));
        list.add(new BuiltinTile(ID_9PATCH, "9-patch editor", 0xFF2B9B94, R.drawable.ic_ow_9patch));
        return list;
    }

    private OpenWithDialog() {
    }

    public static void show(@NonNull Activity activity,
                            @NonNull File file,
                            @Nullable String fileName,
                            @NonNull ActionHandler handler) {
        if (activity.isFinishing() || activity.isDestroyed()) return;

        final Context dialogCtx = BaseDialog.builder(activity).getContext();
        final View root = LayoutInflater.from(dialogCtx).inflate(R.layout.dialog_open_with, null);
        final float density = activity.getResources().getDisplayMetrics().density;

        final AlertDialog dialog = BaseDialog.builder(activity)
                .setView(root)
                .create();

        Window window = dialog.getWindow();
        if (window != null) {
            window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            window.setDimAmount(0.55f);
            window.setWindowAnimations(R.style.Animation_MPManager_Dialog);
        }

        final TextView titleView = root.findViewById(R.id.openWithTitle);
        final ImageButton searchBtn = root.findViewById(R.id.openWithSearchBtn);
        final ImageButton helpBtn = root.findViewById(R.id.openWithHelpBtn);
        final View searchBar = root.findViewById(R.id.openWithSearchBar);
        final EditText searchInput = root.findViewById(R.id.openWithSearchInput);
        final ImageButton searchClear = root.findViewById(R.id.openWithSearchClear);
        final LinearLayout tabStrip = root.findViewById(R.id.openWithTabStrip);
        final RecyclerView recycler = root.findViewById(R.id.openWithRecycler);
        final ProgressBar loading = root.findViewById(R.id.openWithLoading);
        final TextView emptyView = root.findViewById(R.id.openWithEmpty);
        final View closeBtn = root.findViewById(R.id.openWithCloseBtn);

        AppFont.applyTo(titleView);
        AppFont.applyTo(emptyView);

        final int onSurface = MaterialColors.getColor(dialogCtx,
                com.google.android.material.R.attr.colorOnSurface, Color.BLACK);
        final int onSurfaceVariant = MaterialColors.getColor(dialogCtx,
                com.google.android.material.R.attr.colorOnSurfaceVariant, Color.GRAY);

        final int[] activeTab = {0};
        final String[] currentFilter = {""};
        final Map<Integer, List<AppEntry>> appsCache = new HashMap<>();
        final Set<Integer> loadingTabs = new HashSet<>();
        final PackageManager pm = activity.getPackageManager();
        final String displayFileName = (fileName != null && !fileName.isEmpty()) ? fileName : file.getName();

        final List<BuiltinTile> filteredTiles = new ArrayList<>(BUILTIN_TILES);
        final List<AppEntry> filteredApps = new ArrayList<>();

        final GridLayoutManager gridLm = new GridLayoutManager(dialogCtx, 3);
        final LinearLayoutManager listLm = new LinearLayoutManager(dialogCtx);

        final RecyclerView.Adapter<RecyclerView.ViewHolder> gridAdapter = new RecyclerView.Adapter<>() {
            @NonNull
            @Override
            public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
                View v = LayoutInflater.from(dialogCtx).inflate(R.layout.item_open_with_grid, parent, false);
                return new RecyclerView.ViewHolder(v) {};
            }

            @Override
            public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {
                BuiltinTile tile = filteredTiles.get(position);
                View bg = holder.itemView.findViewById(R.id.owTileBg);
                ImageView icon = holder.itemView.findViewById(R.id.owTileIcon);
                TextView label = holder.itemView.findViewById(R.id.owTileLabel);

                GradientDrawable shape = new GradientDrawable();
                shape.setShape(GradientDrawable.RECTANGLE);
                shape.setCornerRadius(12f * density);
                shape.setColor(tile.color);
                bg.setBackground(shape);

                icon.setImageResource(tile.iconRes);
                if (icon.getDrawable() != null) {
                    Drawable wrapped = DrawableCompat.wrap(icon.getDrawable().mutate());
                    DrawableCompat.setTint(wrapped, Color.WHITE);
                    icon.setImageDrawable(wrapped);
                }

                label.setText(tile.label);
                AppFont.applyTo(label);
                holder.itemView.setOnClickListener(v -> {
                    safeDismiss(dialog);
                    handler.onBuiltinSelected(tile.id);
                });
            }

            @Override
            public int getItemCount() {
                return filteredTiles.size();
            }
        };

        final RecyclerView.Adapter<RecyclerView.ViewHolder> appsAdapter = new RecyclerView.Adapter<>() {
            @NonNull
            @Override
            public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
                View v = LayoutInflater.from(dialogCtx).inflate(R.layout.item_open_with_app, parent, false);
                return new RecyclerView.ViewHolder(v) {};
            }

            @Override
            public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {
                AppEntry entry = filteredApps.get(position);
                ImageView icon = holder.itemView.findViewById(R.id.owAppIcon);
                TextView name = holder.itemView.findViewById(R.id.owAppName);
                TextView pkg = holder.itemView.findViewById(R.id.owAppPkg);

                name.setText(entry.label);
                pkg.setText(entry.packageName);
                AppFont.applyTo(name);
                AppFont.applyTo(pkg);

                icon.setTag(entry.activityName);
                if (entry.cachedIcon != null) {
                    icon.setImageDrawable(entry.cachedIcon);
                } else {
                    icon.setImageDrawable(null);
                    final String tag = entry.activityName;
                    AppExecutors.io().execute(() -> {
                        Drawable d = null;
                        try {
                            d = entry.resolveInfo.loadIcon(pm);
                        } catch (Throwable ignored) {
                        }
                        if (d != null) entry.cachedIcon = d;
                        final Drawable result = d;
                        AppExecutors.runOnUiIfAlive(activity, () -> {
                            if (result != null && tag.equals(icon.getTag())) {
                                icon.setImageDrawable(result);
                            }
                        });
                    });
                }

                holder.itemView.setOnClickListener(v -> {
                    safeDismiss(dialog);
                    launchExternalApp(activity, file, displayFileName, TAB_MIMES[activeTab[0]], entry);
                });
            }

            @Override
            public int getItemCount() {
                return filteredApps.size();
            }
        };

        final Runnable refreshContent = () -> {
            String q = currentFilter[0].trim().toLowerCase(Locale.ROOT);
            int tab = activeTab[0];
            if (tab == 0) {
                loading.setVisibility(View.GONE);
                filteredTiles.clear();
                for (BuiltinTile t : BUILTIN_TILES) {
                    if (q.isEmpty() || t.label.toLowerCase(Locale.ROOT).contains(q)) {
                        filteredTiles.add(t);
                    }
                }
                recycler.setLayoutManager(gridLm);
                recycler.setAdapter(gridAdapter);
                emptyView.setVisibility(filteredTiles.isEmpty() ? View.VISIBLE : View.GONE);
                recycler.setVisibility(filteredTiles.isEmpty() ? View.GONE : View.VISIBLE);
            } else {
                List<AppEntry> cached = appsCache.get(tab);
                if (cached == null) {
                    recycler.setVisibility(View.GONE);
                    emptyView.setVisibility(View.GONE);
                    loading.setVisibility(View.VISIBLE);
                    if (loadingTabs.add(tab)) {
                        final String mime = TAB_MIMES[tab];
                        AppExecutors.io().execute(() -> {
                            List<AppEntry> loaded = queryAppsForMime(pm, mime);
                            AppExecutors.runOnUiIfAlive(activity, () -> {
                                loadingTabs.remove(tab);
                                appsCache.put(tab, loaded);
                                if (activeTab[0] == tab && dialog.isShowing()) {
                                    loading.setVisibility(View.GONE);
                                    filteredApps.clear();
                                    String fq = currentFilter[0].trim().toLowerCase(Locale.ROOT);
                                    for (AppEntry e : loaded) {
                                        if (fq.isEmpty()
                                                || e.label.toLowerCase(Locale.ROOT).contains(fq)
                                                || e.packageName.toLowerCase(Locale.ROOT).contains(fq)) {
                                            filteredApps.add(e);
                                        }
                                    }
                                    recycler.setLayoutManager(listLm);
                                    recycler.setAdapter(appsAdapter);
                                    boolean none = filteredApps.isEmpty();
                                    emptyView.setVisibility(none ? View.VISIBLE : View.GONE);
                                    recycler.setVisibility(none ? View.GONE : View.VISIBLE);
                                }
                            });
                        });
                    }
                } else {
                    loading.setVisibility(View.GONE);
                    filteredApps.clear();
                    for (AppEntry e : cached) {
                        if (q.isEmpty()
                                || e.label.toLowerCase(Locale.ROOT).contains(q)
                                || e.packageName.toLowerCase(Locale.ROOT).contains(q)) {
                            filteredApps.add(e);
                        }
                    }
                    recycler.setLayoutManager(listLm);
                    recycler.setAdapter(appsAdapter);
                    boolean none = filteredApps.isEmpty();
                    emptyView.setVisibility(none ? View.VISIBLE : View.GONE);
                    recycler.setVisibility(none ? View.GONE : View.VISIBLE);
                }
            }
        };

        // Build horizontally scrollable tab strip with #2196F3 active underline indicator.
        final List<TextView> tabLabels = new ArrayList<>(TAB_TITLES.length);
        final List<View> tabIndicators = new ArrayList<>(TAB_TITLES.length);

        final Runnable updateTabStyles = () -> {
            for (int i = 0; i < tabLabels.size(); i++) {
                boolean selected = (i == activeTab[0]);
                TextView tv = tabLabels.get(i);
                tv.setTextColor(selected ? onSurface : onSurfaceVariant);
                tv.setTypeface(null, selected ? Typeface.BOLD : Typeface.NORMAL);
                tabIndicators.get(i).setVisibility(selected ? View.VISIBLE : View.INVISIBLE);
            }
        };

        for (int i = 0; i < TAB_TITLES.length; i++) {
            final int index = i;
            LinearLayout tabItem = new LinearLayout(dialogCtx);
            tabItem.setOrientation(LinearLayout.VERTICAL);
            tabItem.setGravity(Gravity.CENTER_HORIZONTAL);
            tabItem.setClickable(true);
            tabItem.setFocusable(true);
            int minW = Math.round(68f * density);
            tabItem.setMinimumWidth(minW);

            android.util.TypedValue ripple = new android.util.TypedValue();
            if (dialogCtx.getTheme().resolveAttribute(android.R.attr.selectableItemBackground, ripple, true)) {
                tabItem.setBackgroundResource(ripple.resourceId);
            }

            TextView tv = new TextView(dialogCtx);
            tv.setText(TAB_TITLES[i]);
            tv.setTextSize(14f);
            tv.setSingleLine(true);
            tv.setGravity(Gravity.CENTER);
            int hPad = Math.round(14f * density);
            int vPad = Math.round(10f * density);
            tv.setPadding(hPad, vPad, hPad, vPad);
            AppFont.applyTo(tv);
            tabItem.addView(tv, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));

            View indicator = new View(dialogCtx);
            indicator.setBackgroundColor(ACCENT_BLUE);
            int indH = Math.max(2, Math.round(2.5f * density));
            tabItem.addView(indicator, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, indH));

            tabItem.setOnClickListener(v -> {
                if (activeTab[0] == index) return;
                activeTab[0] = index;
                updateTabStyles.run();
                refreshContent.run();
            });

            tabLabels.add(tv);
            tabIndicators.add(indicator);
            tabStrip.addView(tabItem);
        }

        // Inline search toggle & filter
        searchBtn.setOnClickListener(v -> {
            if (searchBar.getVisibility() == View.VISIBLE) {
                searchBar.setVisibility(View.GONE);
                searchInput.setText("");
                currentFilter[0] = "";
                hideKeyboard(activity, searchInput);
                refreshContent.run();
            } else {
                searchBar.setVisibility(View.VISIBLE);
                searchInput.requestFocus();
                showKeyboard(activity, searchInput);
            }
        });
        searchClear.setOnClickListener(v -> {
            if (searchInput.getText().length() > 0) {
                searchInput.setText("");
            } else {
                searchBar.setVisibility(View.GONE);
                hideKeyboard(activity, searchInput);
            }
        });
        searchInput.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                currentFilter[0] = s == null ? "" : s.toString();
                refreshContent.run();
            }
            @Override public void afterTextChanged(Editable s) {}
        });

        helpBtn.setOnClickListener(v -> showHelpDialog(activity));
        closeBtn.setOnClickListener(v -> safeDismiss(dialog));

        updateTabStyles.run();
        refreshContent.run();

        dialog.show();
        if (window != null) {
            DisplayMetrics dm = activity.getResources().getDisplayMetrics();
            int targetW = Math.round(dm.widthPixels * 0.90f);
            int targetH = Math.round(dm.heightPixels * 0.86f);
            window.setLayout(targetW, targetH);
            window.setGravity(Gravity.CENTER);
        }
    }

    private static void showHelpDialog(Activity activity) {
        if (activity.isFinishing() || activity.isDestroyed()) return;
        AlertDialog help = BaseDialog.builder(activity)
                .setTitle(R.string.open_with_help_title)
                .setMessage(R.string.open_with_help_message)
                .setPositiveButton(R.string.close_upper, null)
                .create();
        Window w = help.getWindow();
        if (w != null) {
            w.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            w.setDimAmount(0.55f);
            w.setWindowAnimations(R.style.Animation_MPManager_Dialog);
        }
        help.show();
    }

    private static List<AppEntry> queryAppsForMime(PackageManager pm, String mime) {
        List<AppEntry> result = new ArrayList<>();
        if (pm == null || mime == null) return result;
        Intent intent = new Intent(Intent.ACTION_VIEW);
        intent.setDataAndType(Uri.parse("content://sb.manager.placeholder/file"), mime);
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        List<ResolveInfo> infos;
        try {
            infos = pm.queryIntentActivities(intent, PackageManager.MATCH_DEFAULT_ONLY);
        } catch (Throwable ignored) {
            return result;
        }
        if (infos == null || infos.isEmpty()) return result;
        Set<String> seen = new HashSet<>();
        for (ResolveInfo ri : infos) {
            if (ri == null || ri.activityInfo == null) continue;
            String pkg = ri.activityInfo.packageName;
            String cls = ri.activityInfo.name;
            if (pkg == null || cls == null) continue;
            String key = pkg + "/" + cls;
            if (!seen.add(key)) continue;
            String label;
            try {
                CharSequence cs = ri.loadLabel(pm);
                label = cs != null && cs.length() > 0 ? cs.toString() : pkg;
            } catch (Throwable ignored) {
                label = pkg;
            }
            result.add(new AppEntry(label, pkg, cls, ri));
        }
        result.sort((a, b) -> a.label.compareToIgnoreCase(b.label));
        return result;
    }

    private static void launchExternalApp(Activity activity, File source, String displayName,
                                          @Nullable String mime, AppEntry app) {
        final String effectiveMime = (mime != null && !mime.isEmpty()) ? mime : "*/*";
        AppExecutors.io().execute(() -> {
            File target = source;
            Uri uri = null;
            try {
                boolean isCacheableSystem = isSystemReadOnlyPath(source.getAbsolutePath());
                if (isCacheableSystem || !source.canRead()) {
                    target = copyToOpenWithCache(activity, source, displayName);
                }
                uri = FileProvider.getUriForFile(activity, activity.getPackageName() + ".provider", target);
            } catch (Throwable firstErr) {
                try {
                    target = copyToOpenWithCache(activity, source, displayName);
                    uri = FileProvider.getUriForFile(activity, activity.getPackageName() + ".provider", target);
                } catch (Throwable ignored) {
                    uri = null;
                }
            }
            if (uri == null) {
                AppExecutors.runOnUiIfAlive(activity, () ->
                        Toast.makeText(activity, R.string.failed_to_open, Toast.LENGTH_SHORT).show());
                return;
            }
            final Uri finalUri = uri;
            AppExecutors.runOnUiIfAlive(activity, () -> {
                try {
                    Intent launch = new Intent(Intent.ACTION_VIEW);
                    launch.setDataAndType(finalUri, effectiveMime);
                    launch.setComponent(new ComponentName(app.packageName, app.activityName));
                    launch.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
                    activity.startActivity(launch);
                } catch (ActivityNotFoundException | SecurityException | IllegalArgumentException e) {
                    Toast.makeText(activity, R.string.failed_to_open, Toast.LENGTH_SHORT).show();
                }
            });
        });
    }

    private static boolean isSystemReadOnlyPath(String path) {
        if (path == null) return false;
        return !path.startsWith("/storage/")
                && !path.startsWith("/sdcard")
                && !path.contains("/cache/")
                && !path.contains("/files/");
    }

    private static File copyToOpenWithCache(Context context, File source, String displayName)
            throws IOException, SecurityException {
        File dir = new File(context.getCacheDir(), "open_with_tmp");
        if (!dir.exists() && !dir.mkdirs()) {
            throw new IOException("Cannot create cache dir");
        }
        String safeName = (displayName == null || displayName.isEmpty()) ? "file"
                : displayName.replace('/', '_').replace('\\', '_');
        File out = new File(dir, safeName);
        byte[] buf = new byte[IO_BUFFER_SIZE];
        try (InputStream in = new FileInputStream(source);
             OutputStream os = new FileOutputStream(out)) {
            int n;
            while ((n = in.read(buf)) != -1) {
                os.write(buf, 0, n);
            }
            os.flush();
        }
        return out;
    }

    private static void safeDismiss(@Nullable AlertDialog dialog) {
        if (dialog == null) return;
        try {
            if (dialog.isShowing()) dialog.dismiss();
        } catch (IllegalArgumentException | IllegalStateException ignored) {
        }
    }

    private static void showKeyboard(Activity activity, View view) {
        try {
            InputMethodManager imm = (InputMethodManager) activity.getSystemService(Context.INPUT_METHOD_SERVICE);
            if (imm != null) imm.showSoftInput(view, InputMethodManager.SHOW_IMPLICIT);
        } catch (Throwable ignored) {
        }
    }

    private static void hideKeyboard(Activity activity, View view) {
        try {
            InputMethodManager imm = (InputMethodManager) activity.getSystemService(Context.INPUT_METHOD_SERVICE);
            if (imm != null) imm.hideSoftInputFromWindow(view.getWindowToken(), 0);
        } catch (Throwable ignored) {
        }
    }
}

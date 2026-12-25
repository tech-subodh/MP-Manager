package io.github.techsubodh.ui.common.util;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.annotation.DrawableRes;
import androidx.annotation.NonNull;
import androidx.annotation.StringRes;

import com.honey.product.R;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Persistence and catalog for the reusable MT-style floating text action menu.
 * Stores display style and ordered item IDs across three sections:
 * first-level toolbar, second-level overflow, and hidden items.
 */
public final class FloatingMenuPrefs {

    public static final String PREFS_NAME = "mp_floating_menu_prefs";
    public static final String KEY_STYLE = "floating_menu_style";
    public static final String KEY_FIRST_LEVEL = "floating_menu_first_level";
    public static final String KEY_SECOND_LEVEL = "floating_menu_second_level";
    public static final String KEY_HIDDEN = "floating_menu_hidden";

    public static final String STYLE_ICON_AND_TEXT = "icon_and_text";
    public static final String STYLE_ICON_ONLY = "icon_only";
    public static final String STYLE_TEXT_ONLY = "text_only";

    public static final String ID_SEARCH = "search";
    public static final String ID_OPEN = "open";
    public static final String ID_SELECT = "select";
    public static final String ID_SELECT_ALL = "select_all";
    public static final String ID_CUT = "cut";
    public static final String ID_COPY = "copy";
    public static final String ID_PASTE = "paste";
    public static final String ID_FUNCTION_MENUS = "function_menus";
    public static final String ID_RANGE_SEARCH = "range_search";
    public static final String ID_TRANSLATE = "translate";
    public static final String ID_TEXT_TRANSFER = "text_transfer";
    public static final String ID_CUSTOMIZE = "customize";
    public static final String ID_TOGGLE_COMMENT = "toggle_comment";
    public static final String ID_SHARE = "share";
    public static final String ID_DELETE = "delete";

    public static final List<String> DEFAULT_FIRST_LEVEL = Collections.unmodifiableList(Arrays.asList(
            ID_SEARCH,
            ID_OPEN,
            ID_SELECT,
            ID_SELECT_ALL,
            ID_CUT,
            ID_COPY,
            ID_PASTE,
            ID_FUNCTION_MENUS,
            ID_RANGE_SEARCH,
            ID_TRANSLATE
    ));

    public static final List<String> DEFAULT_SECOND_LEVEL = Collections.unmodifiableList(Arrays.asList(
            ID_TEXT_TRANSFER,
            ID_CUSTOMIZE
    ));

    public static final List<String> DEFAULT_HIDDEN = Collections.unmodifiableList(Arrays.asList(
            ID_TOGGLE_COMMENT,
            ID_SHARE,
            ID_DELETE
    ));

    public static final class MenuSpec {
        @NonNull public final String id;
        @StringRes public final int labelRes;
        @DrawableRes public final int iconRes;

        public MenuSpec(@NonNull String id, @StringRes int labelRes, @DrawableRes int iconRes) {
            this.id = id;
            this.labelRes = labelRes;
            this.iconRes = iconRes;
        }
    }

    public static final class Config {
        @NonNull public final String style;
        @NonNull public final List<String> firstLevel;
        @NonNull public final List<String> secondLevel;
        @NonNull public final List<String> hidden;

        public Config(@NonNull String style,
                      @NonNull List<String> firstLevel,
                      @NonNull List<String> secondLevel,
                      @NonNull List<String> hidden) {
            this.style = style;
            this.firstLevel = firstLevel;
            this.secondLevel = secondLevel;
            this.hidden = hidden;
        }
    }

    private static final List<MenuSpec> CATALOG = Collections.unmodifiableList(Arrays.asList(
            new MenuSpec(ID_SEARCH, R.string.search, R.drawable.baseline_search_24),
            new MenuSpec(ID_OPEN, R.string.floating_menu_open, R.drawable.baseline_open_in_new_24),
            new MenuSpec(ID_SELECT, R.string.select, R.drawable.ic_text_select_start_mt),
            new MenuSpec(ID_SELECT_ALL, R.string.mt_menu_select_all, R.drawable.ic_selectall_mt),
            new MenuSpec(ID_CUT, R.string.floating_menu_cut, R.drawable.baseline_content_cut_24),
            new MenuSpec(ID_COPY, R.string.copy, R.drawable.baseline_content_copy_24),
            new MenuSpec(ID_PASTE, R.string.floating_menu_paste, R.drawable.ic_paste_mt),
            new MenuSpec(ID_FUNCTION_MENUS, R.string.floating_menu_function_menus, R.drawable.baseline_menu_24),
            new MenuSpec(ID_RANGE_SEARCH, R.string.floating_menu_range_search, R.drawable.baseline_manage_search_24),
            new MenuSpec(ID_TRANSLATE, R.string.translate, R.drawable.ic_translate_mt),
            new MenuSpec(ID_TEXT_TRANSFER, R.string.floating_menu_text_transfer, R.drawable.baseline_swap_horiz_24),
            new MenuSpec(ID_CUSTOMIZE, R.string.customize, R.drawable.baseline_settings_24),
            new MenuSpec(ID_TOGGLE_COMMENT, R.string.toggle_comment, R.drawable.ic_mt_comment),
            new MenuSpec(ID_SHARE, R.string.share, R.drawable.ic_share_mt),
            new MenuSpec(ID_DELETE, R.string.delete, R.drawable.ic_delete_mt)
    ));

    private FloatingMenuPrefs() {
    }

    @NonNull
    public static List<MenuSpec> catalog() {
        return CATALOG;
    }

    public static MenuSpec specFor(@NonNull String id) {
        for (MenuSpec spec : CATALOG) {
            if (spec.id.equals(id)) return spec;
        }
        return null;
    }

    @NonNull
    public static String labelFor(@NonNull Context context, @NonNull String id) {
        MenuSpec spec = specFor(id);
        return spec != null ? context.getString(spec.labelRes) : id;
    }

    @DrawableRes
    public static int iconFor(@NonNull String id) {
        MenuSpec spec = specFor(id);
        return spec != null ? spec.iconRes : 0;
    }

    @NonNull
    public static String normalizeStyle(String raw) {
        if (STYLE_ICON_ONLY.equals(raw)) return STYLE_ICON_ONLY;
        if (STYLE_TEXT_ONLY.equals(raw)) return STYLE_TEXT_ONLY;
        return STYLE_ICON_AND_TEXT;
    }

    @NonNull
    public static String styleLabel(@NonNull Context context, @NonNull String style) {
        switch (normalizeStyle(style)) {
            case STYLE_ICON_ONLY:
                return context.getString(R.string.floating_menu_style_icon_only);
            case STYLE_TEXT_ONLY:
                return context.getString(R.string.floating_menu_style_text_only);
            default:
                return context.getString(R.string.floating_menu_style_icon_text);
        }
    }

    @NonNull
    public static Config load(@NonNull Context context) {
        SharedPreferences prefs = prefs(context);
        String style = normalizeStyle(prefs.getString(KEY_STYLE, STYLE_ICON_AND_TEXT));
        List<String> first = parseCsv(prefs.getString(KEY_FIRST_LEVEL, null));
        List<String> second = parseCsv(prefs.getString(KEY_SECOND_LEVEL, null));
        List<String> hidden = parseCsv(prefs.getString(KEY_HIDDEN, null));
        if (first == null && second == null && hidden == null) {
            return defaultConfig(style);
        }
        return reconcile(style,
                first != null ? first : Collections.emptyList(),
                second != null ? second : Collections.emptyList(),
                hidden != null ? hidden : Collections.emptyList());
    }

    @NonNull
    public static Config defaultConfig(@NonNull String style) {
        return new Config(normalizeStyle(style),
                new ArrayList<>(DEFAULT_FIRST_LEVEL),
                new ArrayList<>(DEFAULT_SECOND_LEVEL),
                new ArrayList<>(DEFAULT_HIDDEN));
    }

    public static void saveStyle(@NonNull Context context, @NonNull String style) {
        prefs(context).edit().putString(KEY_STYLE, normalizeStyle(style)).apply();
    }

    public static void saveSections(@NonNull Context context,
                                    @NonNull List<String> firstLevel,
                                    @NonNull List<String> secondLevel,
                                    @NonNull List<String> hidden) {
        Config clean = reconcile(loadStyle(context), firstLevel, secondLevel, hidden);
        prefs(context).edit()
                .putString(KEY_FIRST_LEVEL, joinCsv(clean.firstLevel))
                .putString(KEY_SECOND_LEVEL, joinCsv(clean.secondLevel))
                .putString(KEY_HIDDEN, joinCsv(clean.hidden))
                .apply();
    }

    @NonNull
    public static String loadStyle(@NonNull Context context) {
        return normalizeStyle(prefs(context).getString(KEY_STYLE, STYLE_ICON_AND_TEXT));
    }

    public static void reset(@NonNull Context context) {
        prefs(context).edit()
                .putString(KEY_STYLE, STYLE_ICON_AND_TEXT)
                .putString(KEY_FIRST_LEVEL, joinCsv(DEFAULT_FIRST_LEVEL))
                .putString(KEY_SECOND_LEVEL, joinCsv(DEFAULT_SECOND_LEVEL))
                .putString(KEY_HIDDEN, joinCsv(DEFAULT_HIDDEN))
                .apply();
    }

    /**
     * Pure reconciliation helper: keeps known IDs in order, removes duplicates
     * across sections, and restores any missing default IDs into their default section.
     */
    @NonNull
    public static Config reconcile(@NonNull String style,
                                   @NonNull List<String> firstIn,
                                   @NonNull List<String> secondIn,
                                   @NonNull List<String> hiddenIn) {
        Set<String> valid = new LinkedHashSet<>();
        for (MenuSpec spec : CATALOG) valid.add(spec.id);

        Set<String> seen = new LinkedHashSet<>();
        List<String> first = new ArrayList<>();
        List<String> second = new ArrayList<>();
        List<String> hidden = new ArrayList<>();

        appendUniqueValid(firstIn, valid, seen, first);
        appendUniqueValid(secondIn, valid, seen, second);
        appendUniqueValid(hiddenIn, valid, seen, hidden);

        for (String id : DEFAULT_FIRST_LEVEL) {
            if (seen.add(id)) first.add(id);
        }
        for (String id : DEFAULT_SECOND_LEVEL) {
            if (seen.add(id)) second.add(id);
        }
        for (String id : DEFAULT_HIDDEN) {
            if (seen.add(id)) hidden.add(id);
        }
        return new Config(normalizeStyle(style), first, second, hidden);
    }

    private static void appendUniqueValid(List<String> source, Set<String> valid,
                                          Set<String> seen, List<String> dest) {
        for (String raw : source) {
            if (raw == null) continue;
            String id = raw.trim();
            if (!id.isEmpty() && valid.contains(id) && seen.add(id)) {
                dest.add(id);
            }
        }
    }

    static List<String> parseCsv(String raw) {
        if (raw == null) return null;
        String trimmed = raw.trim();
        if (trimmed.isEmpty()) return new ArrayList<>();
        List<String> out = new ArrayList<>();
        for (String part : trimmed.split(",")) {
            String id = part.trim();
            if (!id.isEmpty()) out.add(id);
        }
        return out;
    }

    static String joinCsv(List<String> ids) {
        if (ids == null || ids.isEmpty()) return "";
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < ids.size(); i++) {
            if (i > 0) sb.append(',');
            sb.append(ids.get(i));
        }
        return sb.toString();
    }

    /** Utility used by tests and non-Android callers safely without TextUtils. */
    public static boolean isKnownId(String id) {
        return id != null && !id.isEmpty() && specFor(id) != null;
    }

    private static SharedPreferences prefs(@NonNull Context context) {
        return context.getApplicationContext().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }
}

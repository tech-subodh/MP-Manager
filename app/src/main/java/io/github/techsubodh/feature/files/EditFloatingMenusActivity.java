package io.github.techsubodh.feature.files;

import android.annotation.SuppressLint;
import android.content.res.ColorStateList;
import android.os.Bundle;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.Menu;
import android.view.MenuItem;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.ItemTouchHelper;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.color.MaterialColors;
import com.honey.product.R;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import io.github.techsubodh.ui.common.base.BaseActivity;
import io.github.techsubodh.ui.common.base.BaseDialog;
import io.github.techsubodh.ui.common.components.MpFeedback;
import io.github.techsubodh.ui.common.components.PageFrame;
import io.github.techsubodh.ui.common.util.AppFont;
import io.github.techsubodh.ui.common.util.DialogUtil;
import io.github.techsubodh.ui.common.util.FloatingMenuPrefs;
import io.github.techsubodh.ui.common.util.ProgressiveEdgeScroller;
import io.github.techsubodh.ui.common.util.UiButtons;

/**
 * First-party MT Manager-style "Edit floating menus" screen.
 * Allows selecting display style (icon+text / icon only / text only) and
 * dragging items to reorder within or across First-level, Second-level, and Hidden sections.
 */
public class EditFloatingMenusActivity extends BaseActivity {

    private static final int TYPE_HEADER = 0;
    private static final int TYPE_ITEM = 1;
    private static final int MENU_RESET_ID = 1001;

    private static final class Entry {
        final int type;
        final String key; // section key for header, action id for item
        final int headerRes;

        static Entry header(String sectionKey, int labelRes) {
            return new Entry(TYPE_HEADER, sectionKey, labelRes);
        }

        static Entry item(String id) {
            return new Entry(TYPE_ITEM, id, 0);
        }

        private Entry(int type, String key, int headerRes) {
            this.type = type;
            this.key = key;
            this.headerRes = headerRes;
        }
    }

    private final List<Entry> entries = new ArrayList<>();
    private String currentStyle = FloatingMenuPrefs.STYLE_ICON_AND_TEXT;
    private TextView styleValueView;
    private RecyclerView recyclerView;
    private MenuAdapter adapter;
    private ItemTouchHelper touchHelper;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        PageFrame frame = PageFrame.create(this, getString(R.string.edit_floating_menus));
        MaterialToolbar toolbar = frame.toolbar();
        toolbar.setNavigationIcon(R.drawable.ic_arrow_back_24);
        toolbar.setNavigationContentDescription(getString(R.string.floating_menu_back));
        toolbar.setNavigationOnClickListener(v -> finish());
        Menu menu = toolbar.getMenu();
        MenuItem reset = menu.add(0, MENU_RESET_ID, 0, R.string.floating_menu_reset);
        reset.setShowAsAction(MenuItem.SHOW_AS_ACTION_NEVER);
        toolbar.setOnMenuItemClickListener(item -> {
            if (item.getItemId() == MENU_RESET_ID) {
                FloatingMenuPrefs.reset(this);
                reloadFromPrefs();
                MpFeedback.show(this, getString(R.string.floating_menu_reset_done), null);
                return true;
            }
            return false;
        });

        int onSurface = MaterialColors.getColor(this,
                com.google.android.material.R.attr.colorOnSurface, 0xFF212121);
        int onSurfaceVariant = MaterialColors.getColor(this,
                com.google.android.material.R.attr.colorOnSurfaceVariant, 0xFF616161);
        int dividerColor = MaterialColors.getColor(this,
                com.google.android.material.R.attr.colorOutlineVariant, 0x1F000000);

        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);

        // Menu style selector row
        int padH = UiButtons.dp(this, 16);
        int padV = UiButtons.dp(this, 12);
        LinearLayout styleRow = new LinearLayout(this);
        styleRow.setOrientation(LinearLayout.VERTICAL);
        styleRow.setMinimumHeight(UiButtons.dp(this, 56));
        styleRow.setPaddingRelative(padH, padV, padH, padV);
        TypedValue tv = new TypedValue();
        if (getTheme().resolveAttribute(android.R.attr.selectableItemBackground, tv, true)) {
            styleRow.setBackgroundResource(tv.resourceId);
        }
        styleRow.setClickable(true);
        styleRow.setFocusable(true);
        styleRow.setOnClickListener(v -> showStylePicker());

        TextView styleTitle = new TextView(this);
        styleTitle.setText(R.string.floating_menu_style);
        styleTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f);
        styleTitle.setTextColor(onSurface);
        AppFont.applyTo(styleTitle);
        styleRow.addView(styleTitle);

        styleValueView = new TextView(this);
        styleValueView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
        styleValueView.setTextColor(onSurfaceVariant);
        LinearLayout.LayoutParams svp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        svp.topMargin = UiButtons.dp(this, 2);
        AppFont.applyTo(styleValueView);
        styleRow.addView(styleValueView, svp);

        body.addView(styleRow, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        TextView hint = new TextView(this);
        hint.setText(R.string.floating_menu_drag_hint);
        hint.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        hint.setTextColor(onSurfaceVariant);
        hint.setPaddingRelative(padH, 0, padH, UiButtons.dp(this, 8));
        AppFont.applyTo(hint);
        body.addView(hint);

        View divider = new View(this);
        divider.setBackgroundColor(dividerColor);
        body.addView(divider, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, UiButtons.dp(this, 1))));

        recyclerView = new RecyclerView(this);
        recyclerView.setLayoutManager(new LinearLayoutManager(this));
        recyclerView.setHasFixedSize(false);
        recyclerView.setItemViewCacheSize(24);
        recyclerView.setClipToPadding(false);
        adapter = new MenuAdapter(onSurface, onSurfaceVariant);
        recyclerView.setAdapter(adapter);

        touchHelper = new ItemTouchHelper(new ItemTouchHelper.Callback() {
            @Override
            public int getMovementFlags(@NonNull RecyclerView rv,
                                        @NonNull RecyclerView.ViewHolder vh) {
                if (vh.getItemViewType() != TYPE_ITEM) return 0;
                return makeMovementFlags(ItemTouchHelper.UP | ItemTouchHelper.DOWN, 0);
            }

            @Override
            public boolean onMove(@NonNull RecyclerView rv,
                                  @NonNull RecyclerView.ViewHolder from,
                                  @NonNull RecyclerView.ViewHolder to) {
                int a = from.getBindingAdapterPosition();
                int b = to.getBindingAdapterPosition();
                if (a < 0 || b < 0 || a >= entries.size() || b >= entries.size()) return false;
                if (entries.get(a).type != TYPE_ITEM) return false;
                // Do not drag above the first section header
                if (b == 0) return false;
                Collections.swap(entries, a, b);
                adapter.notifyItemMoved(a, b);
                return true;
            }

            @Override
            public void onSwiped(@NonNull RecyclerView.ViewHolder vh, int direction) {
            }

            @Override
            public boolean isLongPressDragEnabled() {
                return true;
            }

            @Override
            public void clearView(@NonNull RecyclerView rv, @NonNull RecyclerView.ViewHolder vh) {
                super.clearView(rv, vh);
                persistSections();
            }

            @Override
            public int interpolateOutOfBoundsScroll(@NonNull RecyclerView rv, int viewSize,
                                                    int viewSizeOutOfBounds, int totalSize,
                                                    long msSinceStartScroll) {
                return ProgressiveEdgeScroller.interpolateOutOfBoundsScroll(
                        viewSize, viewSizeOutOfBounds, totalSize, msSinceStartScroll);
            }
        });
        touchHelper.attachToRecyclerView(recyclerView);

        body.addView(recyclerView, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        frame.addBody(body);
        frame.finish(null, getString(R.string.edit_floating_menus));

        reloadFromPrefs();
    }

    @Override
    protected void onPause() {
        super.onPause();
        persistSections();
    }

    private void reloadFromPrefs() {
        FloatingMenuPrefs.Config config = FloatingMenuPrefs.load(this);
        currentStyle = config.style;
        styleValueView.setText(FloatingMenuPrefs.styleLabel(this, currentStyle));

        entries.clear();
        entries.add(Entry.header("first", R.string.floating_menu_section_first));
        for (String id : config.firstLevel) entries.add(Entry.item(id));
        entries.add(Entry.header("second", R.string.floating_menu_section_second));
        for (String id : config.secondLevel) entries.add(Entry.item(id));
        entries.add(Entry.header("hidden", R.string.floating_menu_section_hidden));
        for (String id : config.hidden) entries.add(Entry.item(id));
        adapter.notifyDataSetChanged();
    }

    private void persistSections() {
        List<String> first = new ArrayList<>();
        List<String> second = new ArrayList<>();
        List<String> hidden = new ArrayList<>();
        String section = "first";
        for (Entry e : entries) {
            if (e.type == TYPE_HEADER) {
                section = e.key;
                continue;
            }
            if ("second".equals(section)) second.add(e.key);
            else if ("hidden".equals(section)) hidden.add(e.key);
            else first.add(e.key);
        }
        FloatingMenuPrefs.saveSections(this, first, second, hidden);
    }

    private void showStylePicker() {
        String[] values = {
                FloatingMenuPrefs.STYLE_ICON_AND_TEXT,
                FloatingMenuPrefs.STYLE_ICON_ONLY,
                FloatingMenuPrefs.STYLE_TEXT_ONLY
        };
        String[] labels = {
                getString(R.string.floating_menu_style_icon_text),
                getString(R.string.floating_menu_style_icon_only),
                getString(R.string.floating_menu_style_text_only)
        };
        int checked = 0;
        for (int i = 0; i < values.length; i++) {
            if (values[i].equals(currentStyle)) {
                checked = i;
                break;
            }
        }
        var builder = BaseDialog.builder(this)
                .setTitle(R.string.floating_menu_style)
                .setSingleChoiceItems(labels, checked, (dialog, which) -> {
                    currentStyle = values[which];
                    FloatingMenuPrefs.saveStyle(this, currentStyle);
                    styleValueView.setText(FloatingMenuPrefs.styleLabel(this, currentStyle));
                    dialog.dismiss();
                })
                .setNegativeButton(android.R.string.cancel, null);
        DialogUtil.showHorizontal(builder);
    }

    private final class MenuAdapter extends RecyclerView.Adapter<RecyclerView.ViewHolder> {
        private final int fgColor;
        private final int mutedColor;
        private final int primaryColor;

        MenuAdapter(int fgColor, int mutedColor) {
            this.fgColor = fgColor;
            this.mutedColor = mutedColor;
            this.primaryColor = MaterialColors.getColor(EditFloatingMenusActivity.this,
                    com.google.android.material.R.attr.colorPrimary, fgColor);
            setHasStableIds(true);
        }

        @Override
        public long getItemId(int position) {
            Entry e = entries.get(position);
            return (e.type == TYPE_HEADER ? "h:" : "i:").concat(e.key).hashCode();
        }

        @Override
        public int getItemViewType(int position) {
            return entries.get(position).type;
        }

        @Override
        public int getItemCount() {
            return entries.size();
        }

        @NonNull
        @Override
        public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            int padH = UiButtons.dp(parent.getContext(), 16);
            if (viewType == TYPE_HEADER) {
                TextView tv = new TextView(parent.getContext());
                tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
                tv.setTextColor(primaryColor);
                tv.setPaddingRelative(padH, UiButtons.dp(parent.getContext(), 16),
                        padH, UiButtons.dp(parent.getContext(), 6));
                tv.setLayoutParams(new RecyclerView.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
                AppFont.applyTo(tv);
                return new HeaderVH(tv);
            }
            LinearLayout row = new LinearLayout(parent.getContext());
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setMinimumHeight(UiButtons.dp(parent.getContext(), 52));
            row.setPaddingRelative(padH, 0, UiButtons.dp(parent.getContext(), 4), 0);
            row.setLayoutParams(new RecyclerView.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

            ImageView icon = new ImageView(parent.getContext());
            icon.setImageTintList(ColorStateList.valueOf(mutedColor));
            icon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            LinearLayout.LayoutParams ip = new LinearLayout.LayoutParams(
                    UiButtons.dp(parent.getContext(), 22), UiButtons.dp(parent.getContext(), 22));
            ip.setMarginEnd(UiButtons.dp(parent.getContext(), 16));
            row.addView(icon, ip);

            TextView title = new TextView(parent.getContext());
            title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f);
            title.setTextColor(fgColor);
            title.setSingleLine(true);
            title.setEllipsize(TextUtils.TruncateAt.END);
            AppFont.applyTo(title);
            row.addView(title, new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            ImageView handle = new ImageView(parent.getContext());
            handle.setImageResource(R.drawable.drag_handle_24px);
            handle.setImageTintList(ColorStateList.valueOf(mutedColor));
            int handleSize = UiButtons.dp(parent.getContext(), 48);
            int handlePad = UiButtons.dp(parent.getContext(), 12);
            handle.setPadding(handlePad, handlePad, handlePad, handlePad);
            row.addView(handle, new LinearLayout.LayoutParams(handleSize, handleSize));

            return new ItemVH(row, icon, title, handle);
        }

        @SuppressLint("ClickableViewAccessibility")
        @Override
        public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {
            Entry e = entries.get(position);
            if (holder instanceof HeaderVH hv) {
                hv.label.setText(e.headerRes);
                return;
            }
            ItemVH iv = (ItemVH) holder;
            String label = FloatingMenuPrefs.labelFor(EditFloatingMenusActivity.this, e.key);
            int iconRes = FloatingMenuPrefs.iconFor(e.key);
            iv.title.setText(label);
            if (iconRes != 0) {
                iv.icon.setImageResource(iconRes);
                iv.icon.setVisibility(View.VISIBLE);
            } else {
                iv.icon.setVisibility(View.INVISIBLE);
            }
            iv.handle.setContentDescription(getString(R.string.floating_menu_drag_handle, label));
            iv.handle.setOnTouchListener((v, event) -> {
                if (event.getActionMasked() == MotionEvent.ACTION_DOWN) {
                    touchHelper.startDrag(holder);
                    return true;
                }
                return false;
            });
        }
    }

    private static final class HeaderVH extends RecyclerView.ViewHolder {
        final TextView label;
        HeaderVH(@NonNull TextView tv) {
            super(tv);
            this.label = tv;
        }
    }

    private static final class ItemVH extends RecyclerView.ViewHolder {
        final ImageView icon;
        final TextView title;
        final ImageView handle;

        ItemVH(@NonNull View root, ImageView icon, TextView title, ImageView handle) {
            super(root);
            this.icon = icon;
            this.title = title;
            this.handle = handle;
        }
    }
}

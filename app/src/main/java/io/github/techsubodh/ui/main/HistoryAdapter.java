package io.github.techsubodh.ui.main;

import io.github.techsubodh.feature.files.network.RemoteFile;

import io.github.techsubodh.util.io.SafFile;

import android.graphics.Color;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;

import android.text.TextUtils;

import com.google.android.material.color.MaterialColors;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import com.honey.product.R;
import io.github.techsubodh.feature.files.NavigationHistoryEntry;

public class HistoryAdapter extends ArrayAdapter<NavigationHistoryEntry> {
    private final MainActivity context;
    private boolean batchMode;
    private Set<Integer> selectedPositions = Collections.emptySet();
    private final List<NavigationHistoryEntry> allItems = new ArrayList<>();
    private String filterQuery = "";

    public HistoryAdapter(MainActivity context, List<NavigationHistoryEntry> values) {
        super(context, android.R.layout.simple_list_item_1, new ArrayList<>());
        this.context = context;
        if (values != null) {
            for (int i = values.size() - 1; i >= 0; i--) {
                allItems.add(values.get(i));
            }
        }
        rebuildFiltered();
    }

    /** Sets the batch selection state. The adapter copies the position set. */
    public void setBatchSelection(boolean batchMode, Set<Integer> selected) {
        this.batchMode = batchMode;
        this.selectedPositions = selected == null || selected.isEmpty()
                ? Collections.emptySet() : new HashSet<>(selected);
    }

    public void setData(List<NavigationHistoryEntry> values) {
        allItems.clear();
        if (values != null) {
            for (int i = values.size() - 1; i >= 0; i--) {
                allItems.add(values.get(i));
            }
        }
        rebuildFiltered();
    }

    public void setFilter(String query) {
        String normalized = query == null ? "" : query.trim().toLowerCase(java.util.Locale.ROOT);
        if (normalized.equals(this.filterQuery)) return;
        this.filterQuery = normalized;
        rebuildFiltered();
    }

    private void rebuildFiltered() {
        setNotifyOnChange(false);
        clear();
        if (filterQuery.isEmpty()) {
            addAll(allItems);
        } else {
            for (NavigationHistoryEntry entry : allItems) {
                File f = entry.file();
                String name = f != null ? f.getName() : "";
                String path = f != null ? SafFile.displayPathOf(f) : "";
                if (f instanceof RemoteFile remote) path = remote.displayPath();
                String zipPath = entry.zipPath() != null ? entry.zipPath() : "";
                if (name.toLowerCase(java.util.Locale.ROOT).contains(filterQuery)
                        || path.toLowerCase(java.util.Locale.ROOT).contains(filterQuery)
                        || zipPath.toLowerCase(java.util.Locale.ROOT).contains(filterQuery)) {
                    add(entry);
                }
            }
        }
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public View getView(int position, View convertView, @NonNull ViewGroup parent) {
        if (convertView == null) {
            convertView = LayoutInflater.from(context).inflate(R.layout.list_file, parent, false);
        }
        boolean selected = batchMode && selectedPositions.contains(position);
        convertView.setBackgroundColor(selected
                ? MaterialColors.getColor(convertView,
                        com.google.android.material.R.attr.colorPrimaryContainer, Color.LTGRAY)
                : Color.TRANSPARENT);
        NavigationHistoryEntry entry = getItem(position);
        if (entry == null) return convertView;
        TextView fileNameView = convertView.findViewById(R.id.fileName);
        ImageView fileIconView = convertView.findViewById(R.id.fileIcon);
        TextView fileDateView = convertView.findViewById(R.id.fileDate);

        File file = entry.file();
        String fileName = file.getName();
        String path = SafFile.displayPathOf(file);
        if (file instanceof RemoteFile remote) path = remote.displayPath();
        if (entry.isZip() && !TextUtils.isEmpty(entry.zipPath())) {
            fileName = new File(entry.zipPath()).getName() + " (" + fileName + ")";
            path = path + "!/" + entry.zipPath();
        }
        fileNameView.setText(fileName);
        fileDateView.setText(path);
        fileDateView.setContentDescription(context.rss.getString(R.string.filepath));

        if (entry.isOpenedFile()) {
            File iconTarget = (entry.isZip() && !TextUtils.isEmpty(entry.zipPath()))
                    ? new File(entry.zipPath()) : file;
            FileIconLoader.bindUnifiedIcon(context, iconTarget, false, fileIconView);
        } else if (entry.isZip()) {
            FileIconLoader.bindUnifiedIcon(context, file, false, fileIconView);
        } else {
            FileIconLoader.bindUnifiedIcon(context, file, true, fileIconView);
        }
        return convertView;
    }
}

package io.github.techsubodh.ui.viewer;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.recyclerview.widget.RecyclerView;
import androidx.viewpager2.widget.ViewPager2;

import com.honey.product.R;

import java.io.File;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import io.github.techsubodh.ui.common.base.BaseActivity;
import io.github.techsubodh.util.misc.AppExecutors;

/**
 * Full-screen MT Manager-style viewer for Android Vector Drawable XMLs
 * (plain or compiled binary AXML), SVGs/SVGZs, and optional sibling images.
 */
public class VectorImageViewerActivity extends BaseActivity {

    public static final String EXTRA_PATH = "path";
    public static final String EXTRA_DISPLAY_NAME = "display_name";
    public static final String EXTRA_SCAN_SIBLINGS = "scan_siblings";

    private static final int MAX_VECTOR_PX = 1024;
    private static final int MAX_BITMAP_PX = 2048;

    // Cycles: Pure Black -> Pure White -> Neutral Grey
    private static final int[] BG_COLORS = {0xFF000000, 0xFFFFFFFF, 0xFF808080};
    private int bgIndex = 0;

    private FrameLayout viewerRoot;
    private LinearLayout topBar;
    private ImageButton btnBack;
    private ImageButton btnToggleBg;
    private TextView tvFilename;
    private TextView tvMeta;
    private TextView tvPagerCounter;
    private ProgressBar progressViewer;
    private ViewPager2 imagePager;

    private final List<String> paths = new ArrayList<>();
    private final Map<String, MetaInfo> metaCache = new ConcurrentHashMap<>();
    private String overrideDisplayName;
    private PagerAdapter adapter;

    private static final class MetaInfo {
        final int width;
        final int height;
        final long sizeBytes;
        final long lastModified;

        MetaInfo(int width, int height, long sizeBytes, long lastModified) {
            this.width = width;
            this.height = height;
            this.sizeBytes = sizeBytes;
            this.lastModified = lastModified;
        }
    }

    public static void open(@NonNull Context context, @NonNull String path,
                            @Nullable String displayName, boolean scanSiblings) {
        Intent intent = new Intent(context, VectorImageViewerActivity.class);
        intent.putExtra(EXTRA_PATH, path);
        if (displayName != null && !displayName.isEmpty()) {
            intent.putExtra(EXTRA_DISPLAY_NAME, displayName);
        }
        intent.putExtra(EXTRA_SCAN_SIBLINGS, scanSiblings);
        if (!(context instanceof Activity)) {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        }
        context.startActivity(intent);
        if (context instanceof Activity activity) {
            activity.overridePendingTransition(R.anim.mp_slide_in_right, R.anim.mp_slide_out_left);
        }
    }

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_vector_image_viewer);

        viewerRoot = findViewById(R.id.viewerRoot);
        topBar = findViewById(R.id.topBar);
        btnBack = findViewById(R.id.btnBack);
        btnToggleBg = findViewById(R.id.btnToggleBg);
        tvFilename = findViewById(R.id.tvFilename);
        tvMeta = findViewById(R.id.tvMeta);
        tvPagerCounter = findViewById(R.id.tvPagerCounter);
        progressViewer = findViewById(R.id.progressViewer);
        imagePager = findViewById(R.id.imagePager);

        String startPath = getIntent().getStringExtra(EXTRA_PATH);
        overrideDisplayName = getIntent().getStringExtra(EXTRA_DISPLAY_NAME);
        boolean scanSiblings = getIntent().getBooleanExtra(EXTRA_SCAN_SIBLINGS, false);

        if (startPath == null || startPath.isEmpty() || !new File(startPath).exists()) {
            Toast.makeText(this, "File not found", Toast.LENGTH_SHORT).show();
            finish();
            return;
        }

        btnBack.setOnClickListener(v -> finishWithSlide());
        btnToggleBg.setOnClickListener(v -> {
            bgIndex = (bgIndex + 1) % BG_COLORS.length;
            applyBackgroundTheme();
        });

        paths.add(startPath);
        adapter = new PagerAdapter();
        imagePager.setAdapter(adapter);
        imagePager.registerOnPageChangeCallback(new ViewPager2.OnPageChangeCallback() {
            @Override
            public void onPageSelected(int position) {
                updateHeaderForPosition(position);
            }
        });

        applyBackgroundTheme();
        updateHeaderForPosition(0);

        if (scanSiblings && isRasterImage(startPath)) {
            scanSiblingImagesAsync(startPath);
        }
    }

    @Override
    public void onBackPressed() {
        finishWithSlide();
    }

    private void finishWithSlide() {
        finish();
        overridePendingTransition(android.R.anim.slide_in_left, android.R.anim.slide_out_right);
    }

    private void applyBackgroundTheme() {
        int bg = BG_COLORS[bgIndex];
        viewerRoot.setBackgroundColor(bg);
        boolean lightBg = bg == 0xFFFFFFFF;
        // On White background, use a clean neutral grey strip so white header icons & text remain 100% legible.
        int fg = 0xFFFFFFFF;
        int subFg = 0xE6F5F5F5;
        int barBg = lightBg ? 0xD9616161 : (bg == 0xFF808080 ? 0x66000000 : 0x88000000);
        topBar.setBackgroundColor(barBg);
        tvFilename.setTextColor(fg);
        tvMeta.setTextColor(subFg);
        btnBack.setColorFilter(fg);
        btnToggleBg.setColorFilter(fg);
        tvPagerCounter.setBackgroundColor(lightBg ? 0xD9616161 : 0x66000000);
        tvPagerCounter.setTextColor(fg);
    }

    private void scanSiblingImagesAsync(String startPath) {
        AppExecutors.io().execute(() -> {
            File target = new File(startPath);
            File parent = target.getParentFile();
            if (parent == null || !parent.isDirectory()) return;
            File[] children = parent.listFiles();
            if (children == null || children.length == 0) return;
            Arrays.sort(children, (a, b) -> a.getName().compareToIgnoreCase(b.getName()));
            List<String> siblings = new ArrayList<>();
            int selected = 0;
            for (File child : children) {
                if (!child.isFile()) continue;
                String p = child.getAbsolutePath();
                if (isRasterImage(p) || SvgRenderer.isSvgName(p)) {
                    if (p.equals(startPath)) selected = siblings.size();
                    siblings.add(p);
                }
            }
            if (siblings.size() <= 1) return;
            final int targetPos = selected;
            AppExecutors.runOnUiIfAlive(this, () -> {
                paths.clear();
                paths.addAll(siblings);
                adapter.notifyDataSetChanged();
                imagePager.setCurrentItem(targetPos, false);
                updateHeaderForPosition(targetPos);
            });
        });
    }

    private void updateHeaderForPosition(int position) {
        if (position < 0 || position >= paths.size()) return;
        String path = paths.get(position);
        File file = new File(path);
        String name = (position == 0 && overrideDisplayName != null && paths.size() == 1)
                ? overrideDisplayName : file.getName();
        tvFilename.setText(name);
        if (paths.size() > 1) {
            tvPagerCounter.setVisibility(View.VISIBLE);
            tvPagerCounter.setText(String.format(Locale.US, "%d/%d", position + 1, paths.size()));
        } else {
            tvPagerCounter.setVisibility(View.GONE);
        }
        MetaInfo cached = metaCache.get(path);
        if (cached != null) {
            tvMeta.setText(formatMeta(cached));
        } else {
            tvMeta.setText(formatBasicMeta(file));
        }
    }

    private static String formatBasicMeta(File file) {
        SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US);
        String date = file.lastModified() > 0 ? sdf.format(new Date(file.lastModified())) : "";
        String size = formatByteSize(Math.max(0L, file.length()));
        return date.isEmpty() ? size : (date + "  " + size);
    }

    private static String formatMeta(MetaInfo m) {
        SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US);
        String date = m.lastModified > 0 ? sdf.format(new Date(m.lastModified)) : "";
        String size = formatByteSize(Math.max(0L, m.sizeBytes));
        String dims = (m.width > 0 && m.height > 0) ? String.format(Locale.US, " (%dx%d)", m.width, m.height) : "";
        return (date.isEmpty() ? "" : date + "  ") + size + dims;
    }

    private static String formatByteSize(long bytes) {
        if (bytes < 1024L) return bytes + "B";
        double kb = bytes / 1024.0;
        if (kb < 1024.0) return String.format(Locale.US, "%.2f KB", kb);
        double mb = kb / 1024.0;
        if (mb < 1024.0) return String.format(Locale.US, "%.2f MB", mb);
        return String.format(Locale.US, "%.2f GB", mb / 1024.0);
    }

    private static boolean isRasterImage(String path) {
        if (path == null) return false;
        String lower = path.toLowerCase(Locale.ROOT);
        return lower.endsWith(".png") || lower.endsWith(".jpg") || lower.endsWith(".jpeg")
                || lower.endsWith(".webp") || lower.endsWith(".gif") || lower.endsWith(".bmp");
    }

    private static boolean isXmlGraphic(String path) {
        if (path == null) return false;
        String lower = path.toLowerCase(Locale.ROOT);
        return lower.endsWith(".xml") || lower.endsWith(".axml");
    }

    private final class PagerAdapter extends RecyclerView.Adapter<PagerAdapter.Holder> {

        final class Holder extends RecyclerView.ViewHolder {
            final ZoomableImageView imageView;
            String boundPath;

            Holder(@NonNull ZoomableImageView imageView) {
                super(imageView);
                this.imageView = imageView;
            }
        }

        @NonNull
        @Override
        public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            ZoomableImageView iv = new ZoomableImageView(parent.getContext());
            iv.setLayoutParams(new ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT));
            return new Holder(iv);
        }

        @Override
        public void onBindViewHolder(@NonNull Holder holder, int position) {
            String path = paths.get(position);
            holder.boundPath = path;
            holder.imageView.setImageBitmap(null);
            if (position == imagePager.getCurrentItem()) {
                progressViewer.setVisibility(View.VISIBLE);
            }
            AppExecutors.io().execute(() -> {
                Bitmap bm = null;
                int iw = 0;
                int ih = 0;
                File file = new File(path);
                try {
                    if (SvgRenderer.isSvgName(path)) {
                        int[] dims = SvgRenderer.measureFile(path);
                        if (dims != null && dims.length >= 2) {
                            iw = dims[0];
                            ih = dims[1];
                        }
                        bm = SvgRenderer.decodeViewerBitmap(path, MAX_VECTOR_PX);
                    } else if (isXmlGraphic(path)) {
                        XmlDrawable.setFallbackVectorColor(Color.WHITE);
                        ApkDrawableRenderer.Result res = ApkDrawableRenderer.renderFile(
                                getApplicationContext(), file, MAX_VECTOR_PX);
                        if (res != null && res.ok()) {
                            iw = res.intrinsicWidth > 0 ? res.intrinsicWidth : 0;
                            ih = res.intrinsicHeight > 0 ? res.intrinsicHeight : 0;
                            bm = ApkDrawableRenderer.rasterize(res, null, 0, MAX_VECTOR_PX);
                        }
                    } else {
                        BitmapFactory.Options opts = new BitmapFactory.Options();
                        opts.inJustDecodeBounds = true;
                        BitmapFactory.decodeFile(path, opts);
                        iw = Math.max(0, opts.outWidth);
                        ih = Math.max(0, opts.outHeight);
                        int sample = 1;
                        while (Math.max(iw, ih) / sample > MAX_BITMAP_PX) {
                            sample *= 2;
                        }
                        opts.inJustDecodeBounds = false;
                        opts.inSampleSize = sample;
                        bm = BitmapFactory.decodeFile(path, opts);
                    }
                } catch (Throwable ignored) {
                }
                if (bm != null && (iw <= 0 || ih <= 0)) {
                    iw = bm.getWidth();
                    ih = bm.getHeight();
                }
                MetaInfo meta = new MetaInfo(iw, ih, file.length(), file.lastModified());
                metaCache.put(path, meta);
                final Bitmap finalBm = bm;
                AppExecutors.runOnUiIfAlive(VectorImageViewerActivity.this, () -> {
                    if (progressViewer != null) progressViewer.setVisibility(View.GONE);
                    if (!path.equals(holder.boundPath)) {
                        if (finalBm != null && !finalBm.isRecycled()) finalBm.recycle();
                        return;
                    }
                    if (finalBm != null) {
                        holder.imageView.setImageBitmap(finalBm);
                    } else {
                        Toast.makeText(VectorImageViewerActivity.this,
                                "Unable to preview image", Toast.LENGTH_SHORT).show();
                    }
                    int cur = imagePager.getCurrentItem();
                    if (cur >= 0 && cur < paths.size() && path.equals(paths.get(cur))) {
                        tvMeta.setText(formatMeta(meta));
                    }
                });
            });
        }

        @Override
        public int getItemCount() {
            return paths.size();
        }
    }
}

package io.github.techsubodh.ui.viewer;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.util.LruCache;

import androidx.annotation.Nullable;

import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

/**
 * Fast, bounded thumbnail sniffing and rendering for loose Android graphic XMLs
 * ({@code <vector>}, {@code <animated-vector>}, {@code <shape>}, {@code <svg>})
 * and theme-aware contrast enhancement for monochrome light/dark icons.
 */
public final class GraphicXmlThumbRenderer {

    public static final long MAX_XML_BYTES = 2L * 1024L * 1024L;
    private static final int SNIFF_BYTES = 512;
    private static final int MAX_CACHE_BYTES = (int) Math.min(
            8L * 1024L * 1024L,
            Math.max(2L * 1024L * 1024L, Runtime.getRuntime().maxMemory() / 16L));

    private static final LruCache<String, Bitmap> THUMB_CACHE = new LruCache<>(MAX_CACHE_BYTES) {
        @Override
        protected int sizeOf(String key, Bitmap value) {
            return value == null ? 0 : value.getByteCount();
        }
    };

    /** Maps "path:mtime" to detected root tag name, or "" when non-graphic. */
    private static final LruCache<String, String> SNIFF_CACHE = new LruCache<>(2000);

    private GraphicXmlThumbRenderer() {
    }

    /** Clears both rendered bitmap and header-sniff caches on memory pressure. */
    public static void trimCache() {
        synchronized (THUMB_CACHE) {
            THUMB_CACHE.evictAll();
        }
        synchronized (SNIFF_CACHE) {
            SNIFF_CACHE.evictAll();
        }
    }

    public static String cacheKey(String path, long lastModified, boolean isDarkTheme) {
        return path + ":" + lastModified + ":" + (isDarkTheme ? "d" : "l");
    }

    @Nullable
    public static Bitmap getCachedThumbnail(String path, long lastModified, boolean isDarkTheme) {
        String key = cacheKey(path, lastModified, isDarkTheme);
        synchronized (THUMB_CACHE) {
            Bitmap bm = THUMB_CACHE.get(key);
            return (bm != null && !bm.isRecycled()) ? bm : null;
        }
    }

    /**
     * Returns the cached sniff result without doing disk I/O:
     * {@code null} if unknown, {@code ""} if non-graphic, or the graphic root tag name.
     */
    @Nullable
    public static String peekSniffedRoot(String path, long lastModified) {
        String key = path + ":" + lastModified;
        synchronized (SNIFF_CACHE) {
            return SNIFF_CACHE.get(key);
        }
    }

    /**
     * Reads at most {@value #SNIFF_BYTES} bytes to test whether {@code file}
     * starts with {@code <vector}, {@code <animated-vector}, {@code <shape},
     * or {@code <svg}. Returns {@code null} for ordinary XMLs or oversized files.
     */
    @Nullable
    public static String sniffRootTag(File file) {
        if (file == null || !file.isFile() || !file.canRead()) return null;
        long len = file.length();
        long mtime = file.lastModified();
        String sniffKey = file.getAbsolutePath() + ":" + mtime;
        synchronized (SNIFF_CACHE) {
            String cached = SNIFF_CACHE.get(sniffKey);
            if (cached != null) return cached.isEmpty() ? null : cached;
        }
        String detected = "";
        if (len > 0L && len <= MAX_XML_BYTES) {
            detected = readAndMatchRootTag(file);
        }
        synchronized (SNIFF_CACHE) {
            SNIFF_CACHE.put(sniffKey, detected);
        }
        return detected.isEmpty() ? null : detected;
    }

    public static boolean isGraphicXmlFile(File file) {
        return sniffRootTag(file) != null;
    }

    private static String readAndMatchRootTag(File file) {
        byte[] buf = new byte[SNIFF_BYTES];
        int total = 0;
        try (InputStream in = new FileInputStream(file)) {
            while (total < buf.length) {
                int r = in.read(buf, total, buf.length - total);
                if (r <= 0) break;
                total += r;
            }
        } catch (Throwable ignored) {
            return "";
        }
        if (total <= 0) return "";
        String head = new String(buf, 0, total, StandardCharsets.UTF_8);
        int i = 0;
        int n = head.length();
        // Skip UTF-8 BOM.
        if (n > 0 && head.charAt(0) == '\uFEFF') i++;
        while (i < n) {
            while (i < n && Character.isWhitespace(head.charAt(i))) i++;
            if (i >= n || head.charAt(i) != '<') return "";
            if (head.startsWith("<?", i)) {
                int end = head.indexOf("?>", i + 2);
                if (end < 0) return "";
                i = end + 2;
                continue;
            }
            if (head.startsWith("<!--", i)) {
                int end = head.indexOf("-->", i + 4);
                if (end < 0) return "";
                i = end + 3;
                continue;
            }
            if (head.startsWith("<!", i)) {
                int end = head.indexOf('>', i + 2);
                if (end < 0) return "";
                i = end + 1;
                continue;
            }
            break;
        }
        if (i >= n || head.charAt(i) != '<') return "";
        int start = i + 1;
        int end = start;
        while (end < n) {
            char c = head.charAt(end);
            if (Character.isWhitespace(c) || c == '>' || c == '/') break;
            end++;
        }
        if (end <= start) return "";
        String tag = head.substring(start, end).toLowerCase(Locale.ROOT);
        switch (tag) {
            case "vector":
            case "animated-vector":
            case "shape":
            case "svg":
                return tag;
            default:
                return "";
        }
    }

    /**
     * Renders a graphic XML or embedded SVG to a compact cached thumbnail bitmap,
     * applying a subtle one-time contrast halo when the asset blends into the
     * active theme surface.
     */
    @Nullable
    public static Bitmap renderThumbnail(Context context, File file, int targetPx, boolean isDarkTheme) {
        if (context == null || file == null || targetPx <= 0) return null;
        String path = file.getAbsolutePath();
        long mtime = file.lastModified();
        Bitmap cached = getCachedThumbnail(path, mtime, isDarkTheme);
        if (cached != null) return cached;

        String root = sniffRootTag(file);
        if (root == null) return null;

        Bitmap raw = null;
        try {
            if ("svg".equals(root)) {
                try (InputStream in = new FileInputStream(file)) {
                    raw = SvgRenderer.decodeStream(in, targetPx, targetPx, false);
                }
            } else {
                ApkDrawableRenderer.Result res = ApkDrawableRenderer.renderFile(context, file, targetPx);
                if (res != null && res.ok()) {
                    raw = ApkDrawableRenderer.rasterize(res, null, 0, targetPx);
                }
            }
        } catch (Throwable ignored) {
            return null;
        }
        if (raw == null || raw.isRecycled()) return null;

        Bitmap finalBm = applyContrastHaloIfNeeded(raw, isDarkTheme);
        if (finalBm != raw) {
            raw.recycle();
        }
        String key = cacheKey(path, mtime, isDarkTheme);
        synchronized (THUMB_CACHE) {
            THUMB_CACHE.put(key, finalBm);
        }
        return finalBm;
    }

    /**
     * Samples non-transparent pixels off the UI thread and bakes a crisp thin
     * outline halo once into the cached bitmap when a monochrome light icon
     * sits on a light theme or a monochrome dark icon sits on a dark theme.
     */
    public static Bitmap applyContrastHaloIfNeeded(Bitmap src, boolean isDarkTheme) {
        if (src == null || src.isRecycled()) return src;
        int w = src.getWidth();
        int h = src.getHeight();
        if (w <= 0 || h <= 0) return src;

        int step = Math.max(1, Math.min(w, h) / 28);
        double lumSum = 0.0;
        int count = 0;
        for (int y = 0; y < h; y += step) {
            for (int x = 0; x < w; x += step) {
                int px = src.getPixel(x, y);
                int a = Color.alpha(px);
                if (a < 64) continue;
                int r = Color.red(px);
                int g = Color.green(px);
                int b = Color.blue(px);
                lumSum += 0.299 * r + 0.587 * g + 0.114 * b;
                count++;
            }
        }
        if (count == 0) return src;
        double avgLum = lumSum / count;

        boolean needsDarkHalo = !isDarkTheme && avgLum > 205.0;
        boolean needsLightHalo = isDarkTheme && avgLum < 52.0;
        if (!needsDarkHalo && !needsLightHalo) {
            return src;
        }

        try {
            Bitmap alpha = src.extractAlpha();
            Bitmap out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
            Canvas canvas = new Canvas(out);
            Paint haloPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
            int haloColor = needsDarkHalo ? 0x52000000 : 0x58FFFFFF;
            haloPaint.setColorFilter(new PorterDuffColorFilter(haloColor, PorterDuff.Mode.SRC_IN));

            float pad = Math.max(1.2f, Math.min(w, h) * 0.022f);
            canvas.drawBitmap(alpha, -pad, 0f, haloPaint);
            canvas.drawBitmap(alpha, pad, 0f, haloPaint);
            canvas.drawBitmap(alpha, 0f, -pad, haloPaint);
            canvas.drawBitmap(alpha, 0f, pad, haloPaint);
            alpha.recycle();

            Paint origPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
            canvas.drawBitmap(src, 0f, 0f, origPaint);
            return out;
        } catch (Throwable ignored) {
            return src;
        }
    }
}

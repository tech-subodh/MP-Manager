package io.github.techsubodh.ui.main;

import android.content.ContentResolver;
import android.content.Intent;
import android.database.Cursor;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.OpenableColumns;
import android.text.TextUtils;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.honey.product.R;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.Locale;

import io.github.techsubodh.ui.common.components.MpFeedback;
import io.github.techsubodh.ui.viewer.SharedPathResolver;
import io.github.techsubodh.util.archive.ArchiveBrowseUtil;
import io.github.techsubodh.util.archive.ArchiveUtil;
import io.github.techsubodh.util.io.ProgressManager;
import io.github.techsubodh.util.misc.AppExecutors;

/**
 * Handles external {@code ACTION_VIEW} intents ({@code content://} and
 * {@code file://}) coming through the {@code Locate its location} alias from
 * Chrome Downloads, Telegram, Files, etc. Resolves real paths or copies to
 * {@code getCacheDir()/external_open/} strictly off the UI thread.
 */
final class ExternalUriRouter {

    private static final int IO_BUFFER_SIZE = 8192;

    private ExternalUriRouter() {
    }

    static boolean handleIfViewIntent(@NonNull MainActivity activity, @Nullable Intent intent) {
        if (intent == null) return false;
        String action = intent.getAction();
        Uri uri = intent.getData();
        if (!Intent.ACTION_VIEW.equals(action) || uri == null) return false;
        String scheme = uri.getScheme();
        if (!ContentResolver.SCHEME_CONTENT.equalsIgnoreCase(scheme)
                && !ContentResolver.SCHEME_FILE.equalsIgnoreCase(scheme)) {
            return false;
        }

        // Consume immediately so configuration changes or resumes never re-trigger.
        final String mime = intent.getType();
        final String sourcePkg = detectReferrerPackage(activity);
        intent.setAction(null);
        intent.setData(null);

        final ProgressManager[] pmRef = new ProgressManager[1];
        final boolean[] finished = {false};
        final Runnable showSpinner = () -> {
            if (!finished[0] && !activity.isFinishing() && !activity.isDestroyed()) {
                ProgressManager pm = new ProgressManager(activity, true)
                        .setOperation(activity.getString(R.string.loading))
                        .setText(activity.getString(R.string.loading))
                        .setCancellable(false);
                pmRef[0] = pm;
                pm.show();
            }
        };
        activity.handler.postDelayed(showSpinner, 120);

        final Runnable dismissSpinner = () -> {
            finished[0] = true;
            activity.handler.removeCallbacks(showSpinner);
            if (pmRef[0] != null) {
                try {
                    pmRef[0].dismiss();
                } catch (Exception ignored) {
                }
                pmRef[0] = null;
            }
        };

        AppExecutors.io().execute(() -> {
            ResolvedTarget resolved = resolveOrStage(activity, uri, sourcePkg, mime);
            AppExecutors.runOnUiIfAlive(activity, () -> {
                dismissSpinner.run();
                if (resolved == null || resolved.file == null || !resolved.file.exists()) {
                    Toast.makeText(activity, R.string.failed_to_open, Toast.LENGTH_SHORT).show();
                    return;
                }
                routeResolvedFile(activity, resolved.file, resolved.displayName, resolved.isTempCopy);
            });
        });
        return true;
    }

    private static final class ResolvedTarget {
        final File file;
        final String displayName;
        final boolean isTempCopy;

        ResolvedTarget(File file, String displayName, boolean isTempCopy) {
            this.file = file;
            this.displayName = displayName;
            this.isTempCopy = isTempCopy;
        }
    }

    @Nullable
    private static ResolvedTarget resolveOrStage(MainActivity activity, Uri uri,
                                                 @Nullable String sourcePkg,
                                                 @Nullable String intentMime) {
        String displayName = queryDisplayName(activity, uri);
        long displaySize = queryDisplaySize(activity, uri);

        // 1. Direct file:// URI.
        if (ContentResolver.SCHEME_FILE.equalsIgnoreCase(uri.getScheme())) {
            String path = uri.getPath();
            if (!TextUtils.isEmpty(path)) {
                File f = new File(path);
                if (f.exists() && f.canRead()) {
                    return new ResolvedTarget(f, !TextUtils.isEmpty(displayName) ? displayName : f.getName(), false);
                }
            }
        }

        // 2. Existing multi-strategy resolver (MediaStore, DocumentsContract, FileProvider, etc.).
        try {
            SharedPathResolver.Result r = SharedPathResolver.resolve(activity, uri, sourcePkg, () -> false);
            if (r != null && !r.inaccessible && !TextUtils.isEmpty(r.path)) {
                File f = new File(r.path);
                if (f.exists() && f.canRead()) {
                    return new ResolvedTarget(f, !TextUtils.isEmpty(displayName) ? displayName : f.getName(), false);
                }
            }
        } catch (Throwable ignored) {
        }

        // 3. Smart Chrome DownloadProvider fallback: match display name + size in Download/.
        if (!TextUtils.isEmpty(displayName)) {
            File dlDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS);
            File candidate = new File(dlDir, displayName);
            if (candidate.isFile() && candidate.canRead()
                    && (displaySize <= 0 || candidate.length() == displaySize)) {
                return new ResolvedTarget(candidate, displayName, false);
            }
            // Also try /storage/emulated/0/Download/<name> directly.
            File alt = new File("/storage/emulated/0/Download", displayName);
            if (alt.isFile() && alt.canRead()
                    && (displaySize <= 0 || alt.length() == displaySize)) {
                return new ResolvedTarget(alt, displayName, false);
            }
        }

        // 4. Stream-copy content:// URI into getCacheDir()/external_open/ using original display name.
        String safeName = sanitizeName(displayName, intentMime);
        File outDir = new File(activity.getCacheDir(), "external_open");
        if (!outDir.exists() && !outDir.mkdirs()) {
            return null;
        }
        File outFile = new File(outDir, safeName);
        byte[] buf = new byte[IO_BUFFER_SIZE];
        try (InputStream in = activity.getContentResolver().openInputStream(uri)) {
            if (in == null) return null;
            try (OutputStream out = new FileOutputStream(outFile)) {
                int n;
                while ((n = in.read(buf)) != -1) {
                    out.write(buf, 0, n);
                }
                out.flush();
            }
            return new ResolvedTarget(outFile, safeName, true);
        } catch (IOException | SecurityException | IllegalArgumentException e) {
            //noinspection ResultOfMethodCallIgnored
            outFile.delete();
            return null;
        } catch (Throwable t) {
            //noinspection ResultOfMethodCallIgnored
            outFile.delete();
            return null;
        }
    }

    private static void routeResolvedFile(MainActivity activity, File file,
                                          @Nullable String displayName, boolean isTempCopy) {
        String name = !TextUtils.isEmpty(displayName) ? displayName : file.getName();
        String lower = name.toLowerCase(Locale.ROOT);
        boolean isApk = lower.endsWith(".apk");
        boolean isArchive = !isApk && (ArchiveUtil.isSupportedArchive(name)
                || ArchiveBrowseUtil.isBrowsable(file));

        activity.setSelectedPane(1);

        if (isArchive) {
            activity.loadZipFolderInPane(file, "", true, false,
                    () -> MpFeedback.show(activity,
                            activity.rss.getString(R.string.loaded_X, name),
                            activity.findViewById(R.id.bottomBar)));
            return;
        }

        File parent = file.getParentFile();
        if (parent != null && parent.exists() && !isTempCopy) {
            final String highlightName = file.getName();
            activity.loadFolderInPaneAsync(parent, true, true, () -> {
                activity.highlightAndFocusItem(true, highlightName);
                activity.handler.postDelayed(() -> activity.highlightAndFocusItem(true, highlightName), 300);
                if (isApk) {
                    activity.openApkInfoFromExternal(file, name);
                }
            });
            MpFeedback.show(activity,
                    activity.rss.getString(R.string.loaded_X, file.getAbsolutePath()),
                    activity.findViewById(R.id.bottomBar));
            return;
        }

        if (isApk) {
            activity.openApkInfoFromExternal(file, name);
            return;
        }

        if (parent != null && parent.exists()) {
            final String highlightName = file.getName();
            activity.loadFolderInPaneAsync(parent, true, true, () -> {
                activity.highlightAndFocusItem(true, highlightName);
                activity.handler.postDelayed(() -> activity.highlightAndFocusItem(true, highlightName), 300);
            });
        } else {
            Toast.makeText(activity, R.string.failed_to_open, Toast.LENGTH_SHORT).show();
        }
    }

    @Nullable
    private static String queryDisplayName(MainActivity activity, Uri uri) {
        if (ContentResolver.SCHEME_FILE.equalsIgnoreCase(uri.getScheme())) {
            String last = uri.getLastPathSegment();
            return TextUtils.isEmpty(last) ? null : last;
        }
        try (Cursor c = activity.getContentResolver().query(
                uri, new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null)) {
            if (c != null && c.moveToFirst()) {
                int idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                if (idx >= 0) {
                    String n = c.getString(idx);
                    if (!TextUtils.isEmpty(n)) return n;
                }
            }
        } catch (Throwable ignored) {
        }
        String last = uri.getLastPathSegment();
        if (!TextUtils.isEmpty(last)) {
            int slash = last.lastIndexOf('/');
            return slash >= 0 ? last.substring(slash + 1) : last;
        }
        return null;
    }

    private static long queryDisplaySize(MainActivity activity, Uri uri) {
        if (!ContentResolver.SCHEME_CONTENT.equalsIgnoreCase(uri.getScheme())) return -1L;
        try (Cursor c = activity.getContentResolver().query(
                uri, new String[]{OpenableColumns.SIZE}, null, null, null)) {
            if (c != null && c.moveToFirst()) {
                int idx = c.getColumnIndex(OpenableColumns.SIZE);
                if (idx >= 0 && !c.isNull(idx)) {
                    return c.getLong(idx);
                }
            }
        } catch (Throwable ignored) {
        }
        return -1L;
    }

    private static String sanitizeName(@Nullable String name, @Nullable String mime) {
        String base = TextUtils.isEmpty(name) ? "external_file" : name.replace('/', '_').replace('\\', '_');
        if (!base.contains(".") && mime != null) {
            String m = mime.toLowerCase(Locale.ROOT);
            if (m.contains("zip")) base += ".zip";
            else if (m.contains("package-archive")) base += ".apk";
            else if (m.contains("gzip")) base += ".gz";
        }
        return base;
    }

    @Nullable
    private static String detectReferrerPackage(MainActivity activity) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP_MR1) {
            try {
                Uri ref = activity.getReferrer();
                if (ref != null && "android-app".equals(ref.getScheme())) {
                    return ref.getHost();
                }
            } catch (Throwable ignored) {
            }
        }
        return null;
    }
}

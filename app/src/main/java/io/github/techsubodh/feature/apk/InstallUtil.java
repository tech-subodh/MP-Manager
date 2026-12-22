package io.github.techsubodh.feature.apk;

import io.github.techsubodh.feature.apk.ApkInstallDialogHelper;


import android.app.Activity;
import android.content.ClipData;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;

import androidx.core.content.FileProvider;
import java.io.File;
import java.util.List;

public class InstallUtil {
    public static void installApk(Context context, File file) {
        if (context == null || file == null) return;
        String authority = context.getPackageName() + ".provider";
        Uri uri = Build.VERSION.SDK_INT < 24
                ? Uri.fromFile(file)
                : FileProvider.getUriForFile(context, authority, file);
        Intent intent = new Intent(Intent.ACTION_VIEW)
                .setDataAndType(uri, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
        try {
            context.startActivity(intent);
        } catch (Exception e) {
            if (Build.VERSION.SDK_INT < 24) {
                Uri contentUri = FileProvider.getUriForFile(context, authority, file);
                Intent contentIntent = new Intent(Intent.ACTION_VIEW)
                        .setDataAndType(contentUri, "application/vnd.android.package-archive")
                        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
                context.startActivity(contentIntent);
                return;
            }
            throw e;
        }
    }

    /**
     * Opens the system "Open with" installer chooser using a FileProvider URI so
     * every compatible installer app appears without skipping to a default.
     */
    public static void openInstallerChooser(Context context, File file) {
        if (context == null || file == null) return;
        String authority = context.getPackageName() + ".provider";
        Uri uri = Build.VERSION.SDK_INT < 24
                ? Uri.fromFile(file)
                : FileProvider.getUriForFile(context, authority, file);
        int flags = Intent.FLAG_GRANT_READ_URI_PERMISSION;
        if (!(context instanceof Activity)) {
            flags |= Intent.FLAG_ACTIVITY_NEW_TASK;
        }
        Intent baseIntent = new Intent(Intent.ACTION_VIEW)
                .setDataAndType(uri, "application/vnd.android.package-archive")
                .addFlags(flags);
        baseIntent.setClipData(ClipData.newRawUri("apk", uri));
        Intent chooser = Intent.createChooser(baseIntent, null);
        chooser.addFlags(flags);
        try {
            context.startActivity(chooser);
        } catch (Exception ignored) {
            try {
                installApk(context, file);
            } catch (Exception ignored2) {
            }
        }
    }

    public static void installApkWithDialog(Activity activity, File file) {
        if (activity.isFinishing() || activity.isDestroyed()) return;
        new ApkInstallDialogHelper(activity).installSingleApk(file);
    }

    public static void installSplitApksWithDialog(Activity activity, List<File> apkFiles, String archiveName) {
        if (activity.isFinishing() || activity.isDestroyed()) return;
        new ApkInstallDialogHelper(activity).installSplitApks(apkFiles, archiveName);
    }

    public static void installBatchApksWithDialog(Activity activity, List<File> apkFiles) {
        if (activity == null || activity.isFinishing() || activity.isDestroyed() || apkFiles == null || apkFiles.isEmpty()) {
            return;
        }
        new ApkInstallDialogHelper(activity).installBatchApks(apkFiles);
    }
}

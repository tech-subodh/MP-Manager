package io.github.abdurazaaqmohammed.feature.apk;

import io.github.abdurazaaqmohammed.feature.apk.ApkInstallDialogHelper;


import android.app.Activity;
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

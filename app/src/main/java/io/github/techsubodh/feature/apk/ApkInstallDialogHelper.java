package io.github.techsubodh.feature.apk;

import com.honey.product.R;
import io.github.techsubodh.feature.apk.ApkInstallAnalysis;
import io.github.techsubodh.feature.apk.InstallInfoDialog;
import io.github.techsubodh.feature.apk.InstallUtil;
import io.github.techsubodh.feature.apk.InstallerConfig;
import io.github.techsubodh.privilege.api.PrivilegeManager;
import io.github.techsubodh.privilege.internal.PrivilegedInstaller;
import io.github.techsubodh.privilege.internal.ShizukuManager;
import io.github.techsubodh.ui.common.base.BaseDialog;
import io.github.techsubodh.ui.common.components.MpFeedback;
import io.github.techsubodh.ui.common.util.AppFont;
import io.github.techsubodh.ui.common.util.DialogUtil;
import io.github.techsubodh.util.io.CopyUtil;
import io.github.techsubodh.util.io.ProgressManager;
import io.github.techsubodh.util.io.TransferCancelledException;
import io.github.techsubodh.util.io.TransferControl;
import io.github.techsubodh.util.misc.AppExecutors;
import io.github.techsubodh.util.misc.ErrorUtil;
import io.github.techsubodh.util.text.FileSize;


import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.Application;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageInfo;
import android.content.pm.PackageInstaller;
import android.content.pm.PackageManager;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.widget.Toast;
import android.provider.Settings;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.TextPaint;
import android.text.method.LinkMovementMethod;
import android.text.style.ClickableSpan;
import android.view.LayoutInflater;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.annotation.Nullable;
import androidx.annotation.RequiresApi;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;

import com.faith.apkinstaller.APKInstallService;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Future;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

import rikka.shizuku.Shizuku;

public class ApkInstallDialogHelper {

    public static final String ACTION_INSTALL_RESULT = "io.github.techsubodh.APK_INSTALL_RESULT";
    public static final String EXTRA_INSTALL_SUCCESS = "extra_install_success";
    public static final String EXTRA_INSTALL_STATUS = "extra_install_status";
    public static final String EXTRA_INSTALL_MESSAGE = "extra_install_message";
    public static final String EXTRA_INSTALL_SESSION_ID = "extra_install_session_id";

    private static final int SHIZUKU_INSTALL_PERMISSION_CODE = 5207;
    private static final float MT_DIALOG_DIM_AMOUNT = 0.54f;

    private final Activity activity;

    public ApkInstallDialogHelper(Activity activity) {
        this.activity = activity;
    }

    /**
     * Applies MT Manager-style rounded card background, smooth center-zoom
     * window animations, and layered dim scrim to a dialog before show().
     */
    public static void applyMtDialogWindow(@Nullable AlertDialog dialog) {
        if (dialog == null) return;
        Window window = dialog.getWindow();
        if (window == null) return;
        window.setBackgroundDrawableResource(R.drawable.bg_mt_dialog_inset);
        window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
        window.setDimAmount(MT_DIALOG_DIM_AMOUNT);
        window.setWindowAnimations(R.style.Animation_MPManager_Dialog);
    }

    public void installSingleApk(File apkFile) {
        List<File> single = new ArrayList<>();
        single.add(apkFile);
        confirmThenInstall(single, getAppNameForApk(apkFile).toString(), apkFile);
    }

    /**
     * Shizuku-aware single APK install flow triggered from the APK Info dialog.
     * Verifies signing certificate consistency against any installed copy first
     * (when enabled in preferences), and keeps the APK Info dialog open
     * underneath so progressive dark dimming layers cleanly across Warning,
     * Shizuku permission, progress, and result popups.
     */
    public void installSingleApkStacked(File apkFile, @Nullable Runnable onInstalledSuccess) {
        installSingleApkStacked(apkFile, null, onInstalledSuccess, null);
    }

    /**
     * Shizuku-aware single APK install flow triggered from the APK Info dialog.
     * Verifies signing certificate consistency against any installed copy first
     * (when enabled in preferences), and keeps the APK Info dialog open
     * underneath so progressive dark dimming layers cleanly across Warning,
     * Shizuku permission, progress, and result popups.
     *
     * @param onUninstalled         optional callback invoked on UI thread once a
     *                              conflicting installed app has been uninstalled,
     *                              so the open APK Info dialog can immediately
     *                              hide stale installed-app metadata rows.
     * @param onInstalledSuccess    optional callback invoked once install succeeds.
     * @param uninstallCleanupOut   optional 1-slot array populated with a cleanup
     *                              runnable to unregister the temporary uninstall
     *                              receiver if the APK Info dialog is dismissed.
     */
    public void installSingleApkStacked(File apkFile,
                                        @Nullable Runnable onUninstalled,
                                        @Nullable Runnable onInstalledSuccess,
                                        @Nullable Runnable[] uninstallCleanupOut) {
        if (activity == null || activity.isFinishing() || activity.isDestroyed() || apkFile == null) {
            return;
        }
        if (!InstallerConfig.isApkInstallVerificationEnabled(activity)) {
            proceedWithShizukuOrSystemInstall(apkFile, onInstalledSuccess);
            return;
        }
        final Context appCtx = activity.getApplicationContext();
        AppExecutors.io().execute(() -> {
            String mismatchPkg = findSignatureMismatchPackage(appCtx, apkFile);
            AppExecutors.runOnUiIfAlive(activity, () -> {
                if (mismatchPkg != null) {
                    showSignatureMismatchWarningDialog(apkFile, mismatchPkg,
                            onUninstalled, onInstalledSuccess, uninstallCleanupOut);
                } else {
                    proceedWithShizukuOrSystemInstall(apkFile, onInstalledSuccess);
                }
            });
        });
    }

    private void proceedWithShizukuOrSystemInstall(File apkFile, @Nullable Runnable onInstalledSuccess) {
        if (activity == null || activity.isFinishing() || activity.isDestroyed() || apkFile == null) {
            return;
        }
        if (!isShizukuRunning()) {
            // Case C: Shizuku is not running -> open system installer chooser directly.
            InstallUtil.openInstallerChooser(activity, apkFile);
            return;
        }
        if (isShizukuGranted()) {
            // Case B: Shizuku is running and already permitted -> silent install immediately.
            runShizukuSilentInstall(apkFile, onInstalledSuccess);
            return;
        }
        // Case A: Shizuku is running, permission not granted yet -> prompt on top of APK Info.
        requestShizukuPermissionThenInstall(apkFile, onInstalledSuccess);
    }

    private static boolean isPackageInstalled(Context context, String packageName) {
        if (context == null || packageName == null || packageName.isEmpty()) return false;
        try {
            context.getPackageManager().getPackageInfo(packageName, 0);
            return true;
        } catch (PackageManager.NameNotFoundException ignored) {
            return false;
        } catch (Throwable ignored) {
            return false;
        }
    }

    @Nullable
    private static String findSignatureMismatchPackage(Context context, File apkFile) {
        if (context == null || apkFile == null || !apkFile.isFile()) return null;
        try {
            PackageManager pm = context.getPackageManager();
            int flags = Build.VERSION.SDK_INT >= Build.VERSION_CODES.P
                    ? PackageManager.GET_SIGNING_CERTIFICATES
                    : PackageManager.GET_SIGNATURES;
            PackageInfo archiveInfo = pm.getPackageArchiveInfo(apkFile.getAbsolutePath(), flags);
            if (archiveInfo == null || archiveInfo.packageName == null || archiveInfo.packageName.isEmpty()) {
                return null;
            }
            PackageInfo installedInfo;
            try {
                installedInfo = pm.getPackageInfo(archiveInfo.packageName, flags);
            } catch (PackageManager.NameNotFoundException notInstalled) {
                return null;
            }
            Set<String> archiveHashes = extractCertSha256Set(archiveInfo);
            Set<String> installedHashes = extractCertSha256Set(installedInfo);
            if (archiveHashes.isEmpty() || installedHashes.isEmpty()) {
                return null;
            }
            for (String h : archiveHashes) {
                if (installedHashes.contains(h)) {
                    return null;
                }
            }
            return archiveInfo.packageName;
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static Set<String> extractCertSha256Set(PackageInfo info) {
        Set<String> hashes = new HashSet<>();
        if (info == null) return hashes;
        android.content.pm.Signature[] sigs = null;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && info.signingInfo != null) {
            sigs = info.signingInfo.hasMultipleSigners()
                    ? info.signingInfo.getApkContentsSigners()
                    : info.signingInfo.getSigningCertificateHistory();
        } else {
            sigs = info.signatures;
        }
        if (sigs == null) return hashes;
        try {
            java.security.MessageDigest md = java.security.MessageDigest.getInstance("SHA-256");
            for (android.content.pm.Signature sig : sigs) {
                if (sig == null) continue;
                byte[] digest = md.digest(sig.toByteArray());
                md.reset();
                StringBuilder sb = new StringBuilder(digest.length * 2);
                for (byte b : digest) {
                    sb.append(Character.forDigit((b >> 4) & 0xF, 16));
                    sb.append(Character.forDigit(b & 0xF, 16));
                }
                hashes.add(sb.toString());
            }
        } catch (Throwable ignored) {
        }
        return hashes;
    }

    private void showSignatureMismatchWarningDialog(File apkFile,
                                                    String packageName,
                                                    @Nullable Runnable onUninstalled,
                                                    @Nullable Runnable onInstalledSuccess,
                                                    @Nullable Runnable[] uninstallCleanupOut) {
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) return;
        MaterialAlertDialogBuilder builder = BaseDialog.builder(activity);
        View view = LayoutInflater.from(builder.getContext())
                .inflate(R.layout.dialog_apk_signature_warning, null, false);
        TextView titleTv = view.findViewById(R.id.apkSigWarningTitle);
        TextView msgTv = view.findViewById(R.id.apkSigWarningMessage);
        MaterialButton okBtn = view.findViewById(R.id.apkSigWarningOkButton);
        MaterialButton cancelBtn = view.findViewById(R.id.apkSigWarningCancelButton);
        MaterialButton directBtn = view.findViewById(R.id.apkSigWarningDirectButton);
        AppFont.applyTo(titleTv);
        AppFont.applyTo(msgTv);
        AppFont.applyTo(okBtn);
        AppFont.applyTo(cancelBtn);
        AppFont.applyTo(directBtn);

        AlertDialog warningDialog = builder.setView(view).create();
        applyMtDialogWindow(warningDialog);

        okBtn.setOnClickListener(v -> {
            dismissDialogSafely(warningDialog);
            uninstallThenInstall(apkFile, packageName, onUninstalled, onInstalledSuccess, uninstallCleanupOut);
        });
        cancelBtn.setOnClickListener(v -> dismissDialogSafely(warningDialog));
        directBtn.setOnClickListener(v -> {
            dismissDialogSafely(warningDialog);
            proceedWithShizukuOrSystemInstall(apkFile, onInstalledSuccess);
        });

        if (!activity.isFinishing() && !activity.isDestroyed()) {
            warningDialog.show();
        }
    }

    private void uninstallThenInstall(File apkFile,
                                      String packageName,
                                      @Nullable Runnable onUninstalled,
                                      @Nullable Runnable onInstalledSuccess,
                                      @Nullable Runnable[] uninstallCleanupOut) {
        final File pendingInstallApkFile = apkFile;
        final String pendingInstallPackageName = packageName;
        final Context appCtx = activity.getApplicationContext();

        AppExecutors.io().execute(() -> {
            boolean removed = false;
            if (isShizukuRunning() && isShizukuGranted()) {
                try {
                    String cmd = "pm uninstall " + io.github.techsubodh.util.text.ShellQuote.escapeShellArg(pendingInstallPackageName);
                    io.github.techsubodh.privilege.internal.ShizukuShell.Result res =
                            io.github.techsubodh.privilege.internal.ShizukuShell.exec(cmd, 60);
                    if (res != null && res.success && res.stdout != null
                            && res.stdout.toLowerCase(Locale.ROOT).contains("success")) {
                        removed = !isPackageInstalled(appCtx, pendingInstallPackageName);
                    }
                } catch (Throwable ignored) {
                }
            }
            final boolean silentDone = removed;
            AppExecutors.runOnUiIfAlive(activity, () -> {
                if (silentDone) {
                    if (onUninstalled != null) onUninstalled.run();
                    proceedWithShizukuOrSystemInstall(pendingInstallApkFile, onInstalledSuccess);
                } else {
                    startSystemUninstallWatcher(pendingInstallApkFile, pendingInstallPackageName,
                            onUninstalled, onInstalledSuccess, uninstallCleanupOut);
                }
            });
        });
    }

    /**
     * Launches Android's standard uninstall dialog and tracks completion via a
     * temporary {@link BroadcastReceiver} for {@link Intent#ACTION_PACKAGE_REMOVED}
     * combined with an {@code onResume} check so cancelling leaves APK Info intact
     * while confirming refreshes APK Info and auto-starts installation.
     */
    private void startSystemUninstallWatcher(File pendingInstallApkFile,
                                             String pendingInstallPackageName,
                                             @Nullable Runnable onUninstalled,
                                             @Nullable Runnable onInstalledSuccess,
                                             @Nullable Runnable[] uninstallCleanupOut) {
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) return;

        final Application app = activity.getApplication();
        final Context appCtx = activity.getApplicationContext();
        final AtomicBoolean resolved = new AtomicBoolean(false);
        final AtomicBoolean leftForUninstall = new AtomicBoolean(false);
        final BroadcastReceiver[] receiverRef = new BroadcastReceiver[1];
        final Application.ActivityLifecycleCallbacks[] lifeRef = new Application.ActivityLifecycleCallbacks[1];

        final Runnable cleanup = () -> {
            BroadcastReceiver r = receiverRef[0];
            receiverRef[0] = null;
            if (r != null) {
                try {
                    activity.unregisterReceiver(r);
                } catch (Throwable ignored) {
                }
            }
            Application.ActivityLifecycleCallbacks lc = lifeRef[0];
            lifeRef[0] = null;
            if (app != null && lc != null) {
                try {
                    app.unregisterActivityLifecycleCallbacks(lc);
                } catch (Throwable ignored) {
                }
            }
            if (uninstallCleanupOut != null && uninstallCleanupOut.length > 0) {
                uninstallCleanupOut[0] = null;
            }
        };

        final Runnable onConfirmedUninstalled = () -> {
            if (!resolved.compareAndSet(false, true)) return;
            cleanup.run();
            AppExecutors.runOnUiIfAlive(activity, () -> {
                if (onUninstalled != null) onUninstalled.run();
                proceedWithShizukuOrSystemInstall(pendingInstallApkFile, onInstalledSuccess);
            });
        };

        if (uninstallCleanupOut != null && uninstallCleanupOut.length > 0) {
            if (uninstallCleanupOut[0] != null) {
                uninstallCleanupOut[0].run();
            }
            uninstallCleanupOut[0] = () -> {
                resolved.set(true);
                cleanup.run();
            };
        }

        BroadcastReceiver receiver = new BroadcastReceiver() {
            @Override
            public void onReceive(Context context, Intent intent) {
                if (intent == null || !Intent.ACTION_PACKAGE_REMOVED.equals(intent.getAction())) return;
                if (intent.getBooleanExtra(Intent.EXTRA_REPLACING, false)) return;
                Uri data = intent.getData();
                String removedPkg = data != null ? data.getSchemeSpecificPart() : null;
                if (!pendingInstallPackageName.equals(removedPkg)) return;
                if (!isPackageInstalled(appCtx, pendingInstallPackageName)) {
                    onConfirmedUninstalled.run();
                }
            }
        };
        receiverRef[0] = receiver;
        IntentFilter filter = new IntentFilter(Intent.ACTION_PACKAGE_REMOVED);
        filter.addDataScheme("package");
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                activity.registerReceiver(receiver, filter, Context.RECEIVER_EXPORTED);
            } else {
                activity.registerReceiver(receiver, filter);
            }
        } catch (Throwable ignored) {
            receiverRef[0] = null;
        }

        Application.ActivityLifecycleCallbacks lifecycle = new Application.ActivityLifecycleCallbacks() {
            @Override public void onActivityCreated(Activity a, Bundle b) {}
            @Override public void onActivityStarted(Activity a) {}
            @Override public void onActivityPaused(Activity a) {
                if (a == activity) leftForUninstall.set(true);
            }
            @Override public void onActivityResumed(Activity a) {
                if (a != activity || !leftForUninstall.get() || resolved.get()) return;
                // Wait briefly so ACTION_PACKAGE_REMOVED and PackageManager settle.
                a.getWindow().getDecorView().postDelayed(() -> {
                    if (resolved.get() || activity.isFinishing() || activity.isDestroyed()) return;
                    if (!isPackageInstalled(appCtx, pendingInstallPackageName)) {
                        onConfirmedUninstalled.run();
                    } else {
                        // User cancelled uninstall: clear pending state and leave APK Info untouched.
                        if (resolved.compareAndSet(false, true)) {
                            cleanup.run();
                        }
                    }
                }, 200);
            }
            @Override public void onActivityStopped(Activity a) {}
            @Override public void onActivitySaveInstanceState(Activity a, Bundle outState) {}
            @Override public void onActivityDestroyed(Activity a) {
                if (a == activity) {
                    resolved.set(true);
                    cleanup.run();
                }
            }
        };
        lifeRef[0] = lifecycle;
        if (app != null) {
            app.registerActivityLifecycleCallbacks(lifecycle);
        }

        try {
            Intent deleteIntent = new Intent(Intent.ACTION_DELETE,
                    Uri.parse("package:" + pendingInstallPackageName));
            activity.startActivity(deleteIntent);
        } catch (Throwable t) {
            resolved.set(true);
            cleanup.run();
            Toast.makeText(activity, R.string.failed_to_open, Toast.LENGTH_SHORT).show();
        }
    }

    private static boolean isShizukuRunning() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return false;
        try {
            return !Shizuku.isPreV11() && Shizuku.pingBinder();
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static boolean isShizukuGranted() {
        try {
            return Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private void requestShizukuPermissionThenInstall(File apkFile, @Nullable Runnable onInstalledSuccess) {
        final AtomicBoolean handled = new AtomicBoolean(false);
        final Application app = activity.getApplication();
        final Shizuku.OnRequestPermissionResultListener[] permHolder = new Shizuku.OnRequestPermissionResultListener[1];
        final Application.ActivityLifecycleCallbacks[] lifeHolder = new Application.ActivityLifecycleCallbacks[1];

        final Runnable cleanup = () -> {
            if (permHolder[0] != null) {
                try {
                    Shizuku.removeRequestPermissionResultListener(permHolder[0]);
                } catch (Throwable ignored) {
                }
            }
            if (app != null && lifeHolder[0] != null) {
                try {
                    app.unregisterActivityLifecycleCallbacks(lifeHolder[0]);
                } catch (Throwable ignored) {
                }
            }
        };

        permHolder[0] = (requestCode, grantResult) -> {
            if (requestCode != SHIZUKU_INSTALL_PERMISSION_CODE) return;
            if (!handled.compareAndSet(false, true)) return;
            cleanup.run();
            ShizukuManager.cachePermissionResult(grantResult);
            AppExecutors.runOnUiIfAlive(activity, () -> {
                if (grantResult == PackageManager.PERMISSION_GRANTED) {
                    runShizukuSilentInstall(apkFile, onInstalledSuccess);
                } else {
                    InstallUtil.openInstallerChooser(activity, apkFile);
                }
            });
        };

        if (app != null) {
            lifeHolder[0] = new Application.ActivityLifecycleCallbacks() {
                @Override public void onActivityCreated(Activity a, Bundle savedInstanceState) {}
                @Override public void onActivityStarted(Activity a) {}
                @Override public void onActivityResumed(Activity a) {}
                @Override public void onActivityPaused(Activity a) {}
                @Override public void onActivityStopped(Activity a) {}
                @Override public void onActivitySaveInstanceState(Activity a, Bundle outState) {}
                @Override
                public void onActivityDestroyed(Activity a) {
                    if (a == activity && handled.compareAndSet(false, true)) {
                        cleanup.run();
                    }
                }
            };
            app.registerActivityLifecycleCallbacks(lifeHolder[0]);
        }

        try {
            Shizuku.addRequestPermissionResultListener(permHolder[0]);
            Shizuku.requestPermission(SHIZUKU_INSTALL_PERMISSION_CODE);
        } catch (Throwable ignored) {
            if (handled.compareAndSet(false, true)) {
                cleanup.run();
            }
            InstallUtil.openInstallerChooser(activity, apkFile);
        }
    }

    private void runShizukuSilentInstall(File apkFile, @Nullable Runnable onInstalledSuccess) {
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) return;

        final String fileName = apkFile.getName();
        final String packageName = getPackageNameForApk(apkFile);
        final AtomicBoolean hidden = new AtomicBoolean(false);
        final AtomicBoolean finished = new AtomicBoolean(false);

        MaterialAlertDialogBuilder builder = BaseDialog.builder(activity);
        Context dlgCtx = builder.getContext();
        View view = LayoutInflater.from(dlgCtx).inflate(R.layout.dialog_apk_install_progress, null, false);
        TextView titleView = view.findViewById(R.id.apkInstallProgressTitle);
        TextView msgView = view.findViewById(R.id.apkInstallProgressMessage);
        MaterialButton hideBtn = view.findViewById(R.id.apkInstallHideButton);
        titleView.setText(R.string.apk_preparing_install);
        msgView.setText(fileName);
        AppFont.applyTo(titleView);
        AppFont.applyTo(msgView);
        AppFont.applyTo(hideBtn);

        AlertDialog progressDialog = builder.setView(view).setCancelable(false).create();
        applyMtDialogWindow(progressDialog);

        hideBtn.setOnClickListener(v -> {
            hidden.set(true);
            dismissDialogSafely(progressDialog);
        });

        final Application app = activity.getApplication();
        final Application.ActivityLifecycleCallbacks[] destroyWatcher = new Application.ActivityLifecycleCallbacks[1];
        if (app != null) {
            destroyWatcher[0] = new Application.ActivityLifecycleCallbacks() {
                @Override public void onActivityCreated(Activity a, Bundle savedInstanceState) {}
                @Override public void onActivityStarted(Activity a) {}
                @Override public void onActivityResumed(Activity a) {}
                @Override public void onActivityPaused(Activity a) {}
                @Override public void onActivityStopped(Activity a) {}
                @Override public void onActivitySaveInstanceState(Activity a, Bundle outState) {}
                @Override
                public void onActivityDestroyed(Activity a) {
                    if (a == activity) {
                        dismissDialogSafely(progressDialog);
                        try {
                            app.unregisterActivityLifecycleCallbacks(this);
                        } catch (Throwable ignored) {
                        }
                    }
                }
            };
            app.registerActivityLifecycleCallbacks(destroyWatcher[0]);
        }
        progressDialog.setOnDismissListener(d -> {
            if (finished.get() && app != null && destroyWatcher[0] != null) {
                try {
                    app.unregisterActivityLifecycleCallbacks(destroyWatcher[0]);
                } catch (Throwable ignored) {
                }
            }
        });

        if (!activity.isFinishing() && !activity.isDestroyed()) {
            progressDialog.show();
        }

        final Runnable onInstalling = () -> AppExecutors.runOnUiIfAlive(activity, () -> {
            if (!hidden.get() && progressDialog.isShowing()) {
                titleView.setText(R.string.apk_installing);
            }
        });

        AppExecutors.io().execute(() -> {
            try {
                PrivilegedInstaller.installViaShizukuDirect(
                        activity.getApplicationContext(),
                        Collections.singletonList(apkFile),
                        onInstalling);
                String warning = PrivilegedInstaller.lastWarning();
                finished.set(true);
                AppExecutors.runOnUiIfAlive(activity, () -> {
                    if (app != null && destroyWatcher[0] != null) {
                        try {
                            app.unregisterActivityLifecycleCallbacks(destroyWatcher[0]);
                        } catch (Throwable ignored) {
                        }
                    }
                    dismissDialogSafely(progressDialog);
                    if (onInstalledSuccess != null) {
                        try {
                            onInstalledSuccess.run();
                        } catch (Throwable ignored) {
                        }
                    }
                    if (hidden.get()) {
                        feedback(activity.getString(R.string.installed_successfully, fileName));
                    } else {
                        showMtInstallSuccessDialog(apkFile, packageName, warning);
                    }
                });
            } catch (Exception e) {
                finished.set(true);
                String msg = extractRealErrorMessage(e);
                AppExecutors.runOnUiIfAlive(activity, () -> {
                    if (app != null && destroyWatcher[0] != null) {
                        try {
                            app.unregisterActivityLifecycleCallbacks(destroyWatcher[0]);
                        } catch (Throwable ignored) {
                        }
                    }
                    dismissDialogSafely(progressDialog);
                    if (hidden.get()) {
                        feedback(activity.getString(R.string.installation_failed) + ": " + msg);
                    } else {
                        showMtInstallErrorDialog(msg);
                    }
                });
            }
        });
    }

    private void showMtInstallSuccessDialog(File apkFile, @Nullable String packageName, @Nullable String warning) {
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) return;

        MaterialAlertDialogBuilder builder = BaseDialog.builder(activity);
        Context dlgCtx = builder.getContext();
        View view = LayoutInflater.from(dlgCtx).inflate(R.layout.dialog_apk_install_success, null, false);
        TextView titleView = view.findViewById(R.id.apkInstallSuccessTitle);
        TextView msgView = view.findViewById(R.id.apkInstallSuccessMessage);
        MaterialButton detailsBtn = view.findViewById(R.id.apkInstallDetailsButton);
        MaterialButton closeBtn = view.findViewById(R.id.apkInstallCloseButton);
        MaterialButton launchBtn = view.findViewById(R.id.apkInstallLaunchButton);

        String fileName = apkFile != null ? apkFile.getName() : "APK";
        boolean hasWarning = warning != null && !warning.trim().isEmpty();
        if (hasWarning) {
            String suffix = activity.getString(R.string.with_warning_suffix);
            String word = activity.getString(R.string.warning_word);
            SpannableStringBuilder ssb = new SpannableStringBuilder(fileName).append(suffix);
            int wordOffset = suffix.indexOf(word);
            if (wordOffset >= 0) {
                int start = fileName.length() + wordOffset;
                int end = start + word.length();
                ssb.setSpan(new ClickableSpan() {
                    @Override
                    public void onClick(View widget) {
                        showMtInstallErrorDialog(warning);
                    }

                    @Override
                    public void updateDrawState(TextPaint ds) {
                        ds.setColor(0xFFE53935);
                        ds.setUnderlineText(true);
                    }
                }, start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            }
            msgView.setText(ssb);
            msgView.setMovementMethod(LinkMovementMethod.getInstance());
        } else {
            msgView.setText(fileName);
        }

        AppFont.applyTo(titleView);
        AppFont.applyTo(msgView);
        AppFont.applyTo(detailsBtn);
        AppFont.applyTo(closeBtn);
        AppFont.applyTo(launchBtn);

        AlertDialog dialog = builder.setView(view).create();
        applyMtDialogWindow(dialog);

        if (packageName == null || packageName.trim().isEmpty()) {
            detailsBtn.setEnabled(false);
            detailsBtn.setAlpha(0.4f);
            launchBtn.setEnabled(false);
            launchBtn.setAlpha(0.4f);
        } else {
            detailsBtn.setOnClickListener(v -> {
                try {
                    Intent detailsIntent = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                            Uri.parse("package:" + packageName));
                    activity.startActivity(detailsIntent);
                } catch (Exception ignored) {
                    feedback(activity.getString(R.string.install_cannot_launch));
                }
            });
            launchBtn.setOnClickListener(v -> {
                dismissDialogSafely(dialog);
                try {
                    Intent launchIntent = activity.getPackageManager().getLaunchIntentForPackage(packageName);
                    if (launchIntent != null) {
                        activity.startActivity(launchIntent);
                    } else {
                        feedback(activity.getString(R.string.install_cannot_launch));
                    }
                } catch (Exception ignored) {
                    feedback(activity.getString(R.string.install_cannot_launch));
                }
            });
        }
        closeBtn.setOnClickListener(v -> dismissDialogSafely(dialog));

        if (!activity.isFinishing() && !activity.isDestroyed()) {
            dialog.show();
        }
    }

    private void showMtInstallErrorDialog(String errorMessage) {
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) return;
        String shown = (errorMessage == null || errorMessage.trim().isEmpty())
                ? activity.getString(R.string.installation_failed)
                : errorMessage.trim();

        MaterialAlertDialogBuilder builder = BaseDialog.builder(activity);
        Context dlgCtx = builder.getContext();
        View view = LayoutInflater.from(dlgCtx).inflate(R.layout.dialog_apk_install_error, null, false);
        TextView titleView = view.findViewById(R.id.apkInstallErrorTitle);
        TextView msgView = view.findViewById(R.id.apkInstallErrorMessage);
        MaterialButton copyBtn = view.findViewById(R.id.apkInstallErrorCopyButton);
        MaterialButton closeBtn = view.findViewById(R.id.apkInstallErrorCloseButton);
        msgView.setText(shown);
        AppFont.applyTo(titleView);
        AppFont.applyTo(msgView);
        AppFont.applyTo(copyBtn);
        AppFont.applyTo(closeBtn);

        AlertDialog dialog = builder.setView(view).create();
        applyMtDialogWindow(dialog);

        copyBtn.setOnClickListener(v -> {
            ClipboardManager cm = (ClipboardManager) activity.getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm != null) {
                cm.setPrimaryClip(ClipData.newPlainText("install_error", shown));
                feedback(activity.getString(R.string.copied));
            }
        });
        closeBtn.setOnClickListener(v -> dismissDialogSafely(dialog));

        if (!activity.isFinishing() && !activity.isDestroyed()) {
            dialog.show();
        }
    }

    private static String extractRealErrorMessage(Exception e) {
        if (e == null) return "Installation failed";
        String msg = e.getMessage();
        if (msg != null && !msg.trim().isEmpty()) return msg.trim();
        return e.getClass().getSimpleName();
    }

    private void dismissDialogSafely(@Nullable AlertDialog dialog) {
        if (dialog == null) return;
        try {
            if (dialog.isShowing()) {
                dialog.dismiss();
            }
        } catch (IllegalArgumentException | IllegalStateException ignored) {
            // Activity window was already torn down.
        }
    }

    public void installSplitApks(List<File> apkFiles, String archiveName) {
        String appName = archiveName != null ? archiveName : "Split APK";
        File firstApk = baseSplitApk(apkFiles);
        confirmThenInstall(new ArrayList<>(apkFiles), appName, firstApk);
    }

    /** Installs a selection of APKs one by one with upfront confirmation and a final summary. */
    public void installBatchApks(List<File> apkFiles) {
        if (apkFiles == null || activity.isFinishing() || activity.isDestroyed()) return;
        List<File> valid = new ArrayList<>();
        for (File f : apkFiles) {
            if (f != null && f.isFile()) valid.add(f);
        }
        if (valid.isEmpty()) return;
        if (valid.size() == 1) {
            installSingleApk(valid.get(0));
            return;
        }

        MaterialAlertDialogBuilder builder = BaseDialog.builder(activity);
        Context dlgCtx = builder.getContext();
        int pad = dp(16);

        LinearLayout root = new LinearLayout(dlgCtx);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(pad, dp(10), pad, dp(10));

        TextView intro = new TextView(dlgCtx);
        intro.setText(activity.getString(R.string.batch_install_confirm_msg, valid.size()));
        intro.setTypeface(null, Typeface.BOLD);
        intro.setPadding(0, 0, 0, dp(8));
        AppFont.applyTo(intro);
        root.addView(intro);

        StringBuilder listText = new StringBuilder();
        for (int i = 0; i < valid.size(); i++) {
            File apk = valid.get(i);
            if (i > 0) listText.append('\n');
            listText.append(i + 1).append(". ").append(apk.getName())
                    .append(" (").append(FileSize.getHumanReadableFileSize(apk.length())).append(')');
        }
        TextView listView = new TextView(dlgCtx);
        listView.setText(listText.toString());
        listView.setTextSize(13f);
        AppFont.applyTo(listView);
        root.addView(boundedScroll(dlgCtx, listView));

        DialogUtil.showHorizontal(builder
                .setTitle(R.string.batch_install)
                .setView(root)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.install, (d, w) -> new BatchInstallRunner(valid).start()));
    }

    /**
     * Picks the split that carries the full install manifest for the comparison.
     * Split bundles are walked in zip order, which is not guaranteed to list the
     * base APK first, and a {@code config.*} split has no installable base for
     * {@link PackageManager#getPackageArchiveInfo}. Favour an explicit base name,
     * then the first entry whose archive info yields a package.
     */
    private static File baseSplitApk(List<File> apkFiles) {
        if (apkFiles == null || apkFiles.isEmpty()) return null;
        for (File f : apkFiles) {
            if (f == null) continue;
            String name = f.getName().toLowerCase(Locale.ROOT);
            if (name.equals("base.apk") || name.equals("master.apk") || name.equals("main.apk")
                    || name.startsWith("base-master") || name.startsWith("base_master")
                    || name.startsWith("base.") || name.equals("standalone.apk")) {
                return f;
            }
        }
        // Fallback: the base APK is almost always larger than localized/config splits
        File largest = apkFiles.get(0);
        for (File f : apkFiles) {
            if (f != null && f.length() > largest.length()) {
                largest = f;
            }
        }
        return largest;
    }

    /**
     * Shows the install comparison before installing when the user asked for it
     * ("Show installation info": always / only when the signature differs /
     * never). It reports what the candidate would do to the installed copy -
     * newer, older or identical; same or different signer; matching checksums -
     * and, when the signatures differ, explains that Android will refuse the
     * install, links to Core Patch, and offers uninstall-and-install with an
     * optional data backup.
 */
    private void confirmThenInstall(List<File> apkFiles, String appName, File firstApk) {
        String infoMode = InstallerConfig.getInstallInfoMode(activity);
        if (firstApk == null || InstallerConfig.INFO_MODE_NEVER.equals(infoMode)
                || (!InstallerConfig.INFO_MODE_ALWAYS.equals(infoMode)
                && !InstallerConfig.INFO_MODE_WHEN_SIGNATURE_DIFFERS.equals(infoMode))) {
            installPrivilegedOrFallback(apkFiles, appName, firstApk);
            return;
        }
        List<File> splitsSnapshot = apkFiles == null ? Collections.emptyList() : new ArrayList<>(apkFiles);
        AppExecutors.io().execute(() -> {
            ApkInstallAnalysis analysis;
            try {
                analysis = ApkInstallAnalysis.analyze(activity, firstApk, splitsSnapshot);
            } catch (Throwable t) {
                analysis = null;
            }
            final ApkInstallAnalysis result = analysis;
            AppExecutors.runOnUiIfAlive(activity, () -> {
                if (activity.isFinishing() || activity.isDestroyed()) return;
                if (result == null || !InstallInfoDialog.shouldShow(activity, result)) {
                    installPrivilegedOrFallback(apkFiles, appName, firstApk);
                    return;
                }
                InstallInfoDialog.show(activity, new DialogUtil(activity), appName, result,
                        () -> installPrivilegedOrFallback(apkFiles, appName, firstApk));
            });
        });
    }

    private void installPrivilegedOrFallback(List<File> apkFiles, String appName, File firstApk) {
        if (PrivilegeManager.Installer.isPrivilegedSilentReady(activity)) {
            String installer = InstallerConfig.resolveInstallerPackageName(activity);
            ProgressManager pm = showProgress("Installing " + appName + " (as " + installer + ")...", true);
            if (pm != null) pm.onCancel(() -> dismissProgress(pm));
            PrivilegeManager.Installer.installAsync(activity, apkFiles, new PrivilegeManager.Installer.Callback() {
                @Override
                public void onSuccess(String recorded) {
                    if (pm != null && pm.isCancelling()) {
                        dismissProgress(pm);
                        return;
                    }
                    String pkg = firstApk != null ? getPackageNameForApk(firstApk) : null;
                    awaitRecordedInstaller(pkg, installer, recorded, pm, appName, firstApk);
                }

                @Override
                public void onError(Exception e) {
                    AppExecutors.runOnUiIfAlive(activity, () -> {
                        dismissProgress(pm);
                        if (pm != null && pm.isCancelling()) return;
                        if (apkFiles.size() == 1 && apkFiles.get(0) != null && isPermissionDeniedError(e)) {
                            InstallUtil.installApk(activity, apkFiles.get(0));
                            return;
                        }
                        new ErrorUtil(activity).showError(e);
                    });
                }
            });
            return;
        }

        if (apkFiles.size() == 1 && apkFiles.get(0) != null) {
            InstallUtil.installApk(activity, apkFiles.get(0));
        } else {
            ProgressManager pm = showProgress("Installing " + appName + "...", false);
            installSplitWithPackageInstaller(apkFiles, appName, pm, firstApk);
        }
    }

    private static boolean isPermissionDeniedError(Exception e) {
        if (e == null) return false;
        if (e instanceof SecurityException) return true;
        String msg = e.getMessage();
        if (msg == null) return false;
        String lower = msg.toLowerCase(Locale.ROOT);
        return lower.contains("permission denied")
                || lower.contains("shizuku permission")
                || lower.contains("not granted")
                || lower.contains("no privileged installer available");
    }

    /**
     * An installer-package session is committed asynchronously, so the recorded
     * value is only final a moment after the installer reports back. Poll it
     * briefly so the confirmation reflects what the system actually stored.
     */
    private void awaitRecordedInstaller(String packageName, String requestedInstaller, String fallback,
                                        ProgressManager pm, String appName, File firstApk) {
        if (packageName == null || packageName.isEmpty()) {
            finishInstall(fallback, pm, appName, firstApk);
            return;
        }
        Future<?> future = AppExecutors.io().submit(() -> {
            String recorded = fallback;
            for (int i = 0; i < 20; i++) {
                if (pm != null && pm.isCancelling() || Thread.currentThread().isInterrupted()) {
                    dismissProgress(pm);
                    return;
                }
                String now = PrivilegeManager.Installer.readRecordedInstaller(activity, packageName);
                if (now != null && !"?".equals(now)) {
                    recorded = now;
                    if (now.equals(requestedInstaller)) break;
                }
                try {
                    Thread.sleep(500);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    if (pm != null && pm.isCancelling()) {
                        dismissProgress(pm);
                        return;
                    }
                    break;
                }
            }
            if (pm != null && pm.isCancelling()) {
                dismissProgress(pm);
                return;
            }
            final String shown = recorded;
            AppExecutors.runOnUiIfAlive(activity, () -> finishInstall(shown, pm, appName, firstApk));
        });
        if (pm != null) pm.bindFuture(future);
    }

    private void finishInstall(String recorded, ProgressManager pm, String appName, File firstApk) {
        dismissProgress(pm);
        String message = appName + "\nInstaller: " + recorded;
        String requested = InstallerConfig.resolveInstallerPackageName(activity);
        if (requested != null && !requested.equals(recorded)) {
            String trace = PrivilegeManager.Installer.lastTrace();
            message += "\nSpoof: " + (trace.isEmpty() ? "system installer" : trace);
        }
        showInstallCompleteDialog(message, firstApk);
    }

    @SuppressLint("RequestInstallPackagesPolicy")
    @RequiresApi(api = Build.VERSION_CODES.LOLLIPOP)
    private void installWithIntent(File apkFile, ProgressManager pm) {
        PackageInstaller pi = null;
        int sessionId = -1;
        try {
            pi = activity.getPackageManager().getPackageInstaller();
            PackageInstaller.SessionParams params =
                    new PackageInstaller.SessionParams(
                            PackageInstaller.SessionParams.MODE_FULL_INSTALL);
            // Auto location: the INTERNAL_ONLY session default lets a
            // conservative free-space estimate reject the create upfront with
            // "Requested internal only, but not enough space" even when the
            // install would fit.
            params.setInstallLocation(PackageInfo.INSTALL_LOCATION_AUTO);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                // setSize exists only since S.
                params.setSize(apkFile.length());
            }

            sessionId = pi.createSession(params);
            if (pm != null) pm.setBytes(0, apkFile.length());
            try (PackageInstaller.Session session = pi.openSession(sessionId);
                 OutputStream out = session.openWrite("apk", 0, apkFile.length());
                 InputStream in = new FileInputStream(apkFile)) {
                byte[] buffer = new byte[65536];
                int bytesRead;
                while ((bytesRead = in.read(buffer)) != -1) {
                    if (pm != null) {
                        pm.control().checkpoint();
                        pm.addBytes(bytesRead);
                    }
                    out.write(buffer, 0, bytesRead);
                }
                session.fsync(out);
            }

            if (pm != null) pm.control().checkpoint();
            Intent callbackIntent = new Intent(activity, APKInstallService.class);
            PendingIntent pendingIntent = PendingIntent.getService(
                    activity, 0, callbackIntent, PendingIntent.FLAG_MUTABLE);

            try (PackageInstaller.Session commitSession = pi.openSession(sessionId)) {
                commitSession.commit(pendingIntent.getIntentSender());
            }
            sessionId = -1;
            dismissProgress(pm);
        } catch (Exception e) {
            if (pi != null && sessionId >= 0) {
                try (PackageInstaller.Session abandoned = pi.openSession(sessionId)) {
                    abandoned.abandon();
                } catch (Exception ignored) {}
            }
            dismissProgress(pm);
            if (!TransferCancelledException.isCancellation(e) && (pm == null || !pm.isCancelling())) {
                new ErrorUtil(activity).showError(e);
            }
        }
    }

    @SuppressLint("RequestInstallPackagesPolicy")
    @RequiresApi(api = Build.VERSION_CODES.LOLLIPOP)
    private void installSplitWithPackageInstaller(List<File> apkFiles, String appName, ProgressManager pm, File firstApk) {
        Future<?> future = AppExecutors.io().submit(() -> {
            BroadcastReceiver resultReceiver = null;
            PackageInstaller pi = null;
            int sessionId = -1;
            try {
                pi = activity.getPackageManager().getPackageInstaller();
                long totalSize = 0;
                for (File f : apkFiles) totalSize += f.length();
                if (pm != null) pm.setBytes(0, totalSize);
                String targetPkg = getPackageNameForApk(firstApk);
                String installerPkg = InstallerConfig.resolveInstallerPackageName(activity);
                if (pm != null) pm.control().checkpoint();
                sessionId = PrivilegeManager.Installer.createSessionWithMetadata(activity, pi,
                        targetPkg, totalSize, installerPkg, PrivilegeManager.Installer.collectFlags(activity));
                try (PackageInstaller.Session session = pi.openSession(sessionId)) {
                    for (Map.Entry<String, File> split : nameSplits(apkFiles).entrySet()) {
                        File apkFile = split.getValue();
                        try (OutputStream out = session.openWrite(split.getKey(), 0, apkFile.length());
                             InputStream in = new FileInputStream(apkFile)) {
                            byte[] buffer = new byte[65536];
                            int bytesRead;
                            while ((bytesRead = in.read(buffer)) != -1) {
                                if (pm != null) {
                                    pm.control().checkpoint();
                                    pm.addBytes(bytesRead);
                                }
                                out.write(buffer, 0, bytesRead);
                            }
                            session.fsync(out);
                        }
                    }
                }
                if (pm != null) pm.control().checkpoint();

                Intent callbackIntent = new Intent(activity, APKInstallService.class);
                PendingIntent pendingIntent = PendingIntent.getService(activity, 0, callbackIntent, PendingIntent.FLAG_MUTABLE);

                BroadcastReceiver receiver = new BroadcastReceiver() {
                    @Override
                    public void onReceive(Context context, Intent intent) {
                        try { activity.unregisterReceiver(this); } catch (Exception ignored) {}
                        dismissProgress(pm);
                        if (intent.getBooleanExtra(EXTRA_INSTALL_SUCCESS, false)) {
                            showInstallCompleteDialog(appName, firstApk);
                        } else {
                            feedback(activity.getString(R.string.installation_failed));
                        }
                    }
                };
                resultReceiver = receiver;
                IntentFilter filter = new IntentFilter(ACTION_INSTALL_RESULT);
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU)
                    activity.registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED);
                else activity.registerReceiver(receiver, filter);

                try (PackageInstaller.Session commitSession = pi.openSession(sessionId)) {
                    commitSession.commit(pendingIntent.getIntentSender());
                }
                sessionId = -1;
            } catch (Exception e) {
                if (resultReceiver != null) { try { activity.unregisterReceiver(resultReceiver); } catch (Exception ignored) {} }
                // A session left open leaks until the system times it out; abandon it.
                if (pi != null && sessionId >= 0) {
                    try (PackageInstaller.Session abandoned = pi.openSession(sessionId)) {
                        abandoned.abandon();
                    } catch (Exception ignored) {}
                }
                dismissProgress(pm);
                if (!TransferCancelledException.isCancellation(e) && (pm == null || !pm.isCancelling())) {
                    AppExecutors.runOnUiIfAlive(activity, () -> new ErrorUtil(activity).showError(e));
                }
            }
        });
        if (pm != null) pm.bindFuture(future);
    }

    /**
     * Split entries must keep the APK's own split names: PackageInstaller works
     * out which file is the base APK and which are feature splits from those
     * names, so "split_0"/"split_1" made real split sets fail to install.
     */
    private Map<String, File> nameSplits(List<File> apkFiles) {
        Map<String, File> named = new LinkedHashMap<>();
        Set<String> used = new HashSet<>();
        int fallback = 0;
        for (File apkFile : apkFiles) {
            String name = null;
            try {
                name = apkFile.getName();
            } catch (Exception ignored) {
            }
            if (name == null || name.isEmpty() || !name.toLowerCase(Locale.ROOT).endsWith(".apk")
                    || !used.add(name)) {
                name = "split_" + fallback++;
                while (!used.add(name)) name = "split_" + fallback++;
            }
            named.put(name, apkFile);
        }
        return named;
    }

    private ProgressManager showProgress(String text, boolean indeterminate) {
        if (activity instanceof AppCompatActivity) {
            ProgressManager pm = new ProgressManager((AppCompatActivity) activity, indeterminate)
                    .setCancellable(true)
                    .setOperation(activity.getString(R.string.install));
            pm.setText(text);
            pm.show();
            return pm;
        }
        return null;
    }

    private void dismissProgress(ProgressManager pm) {
        if (pm != null) {
            pm.onFinished();
            pm.dismiss();
        }
    }

    private void showInstallCompleteDialog(CharSequence appName, File apkFile) {
        String packageName = getPackageNameForApk(apkFile);
        String warning = PrivilegedInstaller.lastWarning();
        boolean hasWarning = warning != null && !warning.isEmpty();
        String baseMsg = activity.getString(R.string.installed_successfully, appName);

        CharSequence message;
        final boolean[] longPressed = {false};
        if (hasWarning) {
            String suffix = activity.getString(R.string.with_warning_suffix);
            String word = activity.getString(R.string.warning_word);
            SpannableStringBuilder ssb = new SpannableStringBuilder(baseMsg).append(suffix);
            int wordOffset = suffix.indexOf(word);
            if (wordOffset >= 0) {
                int start = baseMsg.length() + wordOffset;
                int end = start + word.length();
                ssb.setSpan(new ClickableSpan() {
                    @Override
                    public void onClick(View widget) {
                        if (longPressed[0]) {
                            longPressed[0] = false;
                            return;
                        }
                        new ErrorUtil(activity).showError(warning);
                    }

                    @Override
                    public void updateDrawState(TextPaint ds) {
                        ds.setColor(0xFFE53935);
                        ds.setUnderlineText(true);
                    }
                }, start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            }
            message = ssb;
        } else {
            message = baseMsg;
        }

        MaterialAlertDialogBuilder b = BaseDialog.builder(activity)
            .setTitle(R.string.installation_complete)
            .setMessage(message)
            .setPositiveButton(R.string.launch, (d, w) -> {
                if (packageName != null) {
                    Intent launchIntent = activity.getPackageManager().getLaunchIntentForPackage(packageName);
                    if (launchIntent != null) {
                        activity.startActivity(launchIntent);
                    } else {
                        feedback(activity.getString(R.string.install_cannot_launch));
                    }
                }
            })
            .setNegativeButton(android.R.string.ok, null);
        AppExecutors.runOnUiIfAlive(activity, () -> {
            androidx.appcompat.app.AlertDialog dialog = DialogUtil.showHorizontal(b);
            applyChrome(dialog);
            if (hasWarning) {
                TextView msgView = dialog.findViewById(android.R.id.message);
                if (msgView != null) {
                    msgView.setMovementMethod(LinkMovementMethod.getInstance());
                    msgView.setOnLongClickListener(v -> {
                        longPressed[0] = true;
                        ClipboardManager cm = (ClipboardManager) activity.getSystemService(Context.CLIPBOARD_SERVICE);
                        if (cm != null) {
                            cm.setPrimaryClip(ClipData.newPlainText("install_warning", warning));
                            feedback(activity.getString(R.string.copied));
                            return true;
                        }
                        return false;
                    });
                }
            }
        });
    }

    private CharSequence getAppNameForApk(File apkFile) {
        if (apkFile == null) return "APK";
        try {
            PackageManager pm = activity.getPackageManager();
            String path = apkFile.getAbsolutePath();
            PackageInfo info = pm.getPackageArchiveInfo(path, 0);
            if (info != null && info.applicationInfo != null) {
                info.applicationInfo.sourceDir = path;
                info.applicationInfo.publicSourceDir = path;
                return info.applicationInfo.loadLabel(pm);
            }
        } catch (Exception ignored) {}
        return apkFile.getName();
    }

    private String getPackageNameForApk(File apkFile) {
        if (apkFile == null) return null;
        try {
            PackageInfo info = activity.getPackageManager().getPackageArchiveInfo(apkFile.getAbsolutePath(), 0);
            if (info != null) return info.packageName;
        } catch (Exception ignored) {}
        return null;
    }

    private int dp(int dp) {
        return (int) (dp * activity.getResources().getDisplayMetrics().density + 0.5f);
    }

    private void feedback(CharSequence message) {
        MpFeedback.show(activity, message, activity.findViewById(R.id.bottomBar));
    }

    // Inflated dialog title/message/buttons bypass the activity inflater's
    // app-font factory, so apply it explicitly. No-op without a custom font.
    private static void applyChrome(androidx.appcompat.app.AlertDialog dialog) {
        if (dialog == null) return;
        AppFont.applyTo(dialog.findViewById(androidx.appcompat.R.id.alertTitle));
        AppFont.applyTo(dialog.findViewById(android.R.id.message));
        AppFont.applyTo(dialog.getButton(androidx.appcompat.app.AlertDialog.BUTTON_POSITIVE));
        AppFont.applyTo(dialog.getButton(androidx.appcompat.app.AlertDialog.BUTTON_NEGATIVE));
        AppFont.applyTo(dialog.getButton(androidx.appcompat.app.AlertDialog.BUTTON_NEUTRAL));
    }

    /** Bounded-scroll precedent: builder-context body capped at 55% of screen height. */
    private ScrollView boundedScroll(Context ctx, View body) {
        final int maxScrollHeight =
                (int) (ctx.getResources().getDisplayMetrics().heightPixels * 0.55f);
        ScrollView scroll = new ScrollView(ctx) {
            @Override
            protected void onMeasure(int widthSpec, int heightSpec) {
                if (MeasureSpec.getMode(heightSpec) == MeasureSpec.EXACTLY) {
                    super.onMeasure(widthSpec, heightSpec);
                    return;
                }
                int maxH = MeasureSpec.getMode(heightSpec) == MeasureSpec.UNSPECIFIED
                        ? maxScrollHeight
                        : Math.min(MeasureSpec.getSize(heightSpec), maxScrollHeight);
                super.onMeasure(widthSpec, MeasureSpec.makeMeasureSpec(maxH, MeasureSpec.AT_MOST));
            }
        };
        scroll.addView(body);
        return scroll;
    }

    /**
     * Runs batch APK installs strictly one after another, showing a single
     * progress indicator and a consolidated summary at the end.
     */
    private final class BatchInstallRunner {
        private final List<File> queue;
        private final List<String> succeeded = new ArrayList<>();
        private final List<String> failed = new ArrayList<>();
        private final List<String> cancelledList = new ArrayList<>();
        private final AtomicBoolean stopRequested = new AtomicBoolean(false);
        private final AtomicBoolean finished = new AtomicBoolean(false);
        private final Map<File, String> resolvedLabels = new ConcurrentHashMap<>();
        private ProgressManager pm;
        private BroadcastReceiver activeReceiver;
        /** PackageInstaller session currently being written/committed, so Cancel can abandon it. */
        private final AtomicInteger activeSessionId = new AtomicInteger(-1);
        private volatile PackageInstaller activeInstaller;
        private volatile java.util.concurrent.Future<?> activePrivilegedTask;
        private Application lifecycleApp;
        private Application.ActivityLifecycleCallbacks lifecycleCallbacks;

        BatchInstallRunner(List<File> queue) {
            this.queue = queue;
        }

        void start() {
            if (activity.isFinishing() || activity.isDestroyed()) return;
            registerDestroyCleanup();
            pm = new ProgressManager(activity, false);
            pm.setOperation(R.string.batch_install)
                    .setControllable(true)
                    .setConfirmCancel(false)
                    .setProgress(0, queue.size())
                    .show();
            pm.control().addListener(new TransferControl.Listener() {
                @Override
                public void onCancel() {
                    stopRequested.set(true);
                    java.util.concurrent.Future<?> task = activePrivilegedTask;
                    if (task != null) task.cancel(true);
                    // Abandon any in-flight standard install so it does not
                    // finish in the background and get reported as success.
                    abandonActiveSession();
                }
            });
            processIndex(0);
        }

        private void registerDestroyCleanup() {
            lifecycleApp = activity.getApplication();
            if (lifecycleApp == null) return;
            lifecycleCallbacks = new Application.ActivityLifecycleCallbacks() {
                @Override public void onActivityCreated(Activity a, Bundle savedInstanceState) {}
                @Override public void onActivityStarted(Activity a) {}
                @Override public void onActivityResumed(Activity a) {}
                @Override public void onActivityPaused(Activity a) {}
                @Override public void onActivityStopped(Activity a) {}
                @Override public void onActivitySaveInstanceState(Activity a, Bundle outState) {}
                @Override
                public void onActivityDestroyed(Activity a) {
                    if (a == activity) cleanupAndFinish(queue.size());
                }
            };
            lifecycleApp.registerActivityLifecycleCallbacks(lifecycleCallbacks);
        }

        private void unregisterDestroyCleanup() {
            Application app = lifecycleApp;
            Application.ActivityLifecycleCallbacks cb = lifecycleCallbacks;
            lifecycleApp = null;
            lifecycleCallbacks = null;
            if (app != null && cb != null) {
                try {
                    app.unregisterActivityLifecycleCallbacks(cb);
                } catch (Exception ignored) {
                }
            }
        }

        private void finishCancelledFrom(int startIndex) {
            for (int i = startIndex; i < queue.size(); i++) {
                cancelledList.add(labelForItem(queue.get(i)));
            }
        }

        private void processIndex(int index) {
            if (finished.get()) return;
            if (activity.isFinishing() || activity.isDestroyed()) {
                cleanupAndFinish(index);
                return;
            }
            if (stopRequested.get() || pm.control().isCancelled()) {
                finishCancelledFrom(index);
                showSummary();
                return;
            }
            if (index >= queue.size()) {
                showSummary();
                return;
            }

            // Honor Pause and resolve the archive label off the UI thread before launching.
            AppExecutors.io().execute(() -> {
                try {
                    pm.control().checkpoint();
                } catch (Exception cancelled) {
                    stopRequested.set(true);
                }
                if (!stopRequested.get()) {
                    resolveLabelOnWorker(queue.get(index));
                }
                AppExecutors.runOnUiIfAlive(activity, () -> launchItem(index));
            });
        }

        private void launchItem(int index) {
            if (finished.get() || stopRequested.get() || pm.control().isCancelled()) {
                finishCancelledFrom(index);
                showSummary();
                return;
            }

            File apk = queue.get(index);
            String label = labelForItem(apk);
            pm.setProgress(index, queue.size())
                    .setFile(apk)
                    .setText(activity.getString(R.string.batch_install_progress, index + 1, queue.size(), label));

            if (PrivilegeManager.Installer.isPrivilegedSilentReady(activity)) {
                installPrivilegedOne(apk, label, index);
            } else {
                installStandardOne(apk, label, index);
            }
        }

        private void installPrivilegedOne(File apk, String label, int index) {
            activePrivilegedTask = PrivilegeManager.Installer.installAsyncCancellable(activity, Collections.singletonList(apk),
                    new PrivilegeManager.Installer.Callback() {
                        @Override
                        public void onSuccess(String recorded) {
                            activePrivilegedTask = null;
                            AppExecutors.runOnUiIfAlive(activity, () -> {
                                if (stopRequested.get() || (pm != null && pm.control().isCancelled())) {
                                    succeeded.add(label);
                                    if (pm != null) pm.setProgress(index + 1, queue.size());
                                    finishCancelledFrom(index + 1);
                                    showSummary();
                                    return;
                                }
                                succeeded.add(label);
                                if (pm != null) pm.setProgress(index + 1, queue.size());
                                processIndex(index + 1);
                            });
                        }

                        @Override
                        public void onError(Exception e) {
                            activePrivilegedTask = null;
                            AppExecutors.runOnUiIfAlive(activity, () -> {
                                boolean cancelled = stopRequested.get()
                                        || (pm != null && pm.control().isCancelled())
                                        || TransferCancelledException.isCancellation(e);
                                if (cancelled) {
                                    cancelledList.add(label);
                                    if (pm != null) pm.setProgress(index + 1, queue.size());
                                    finishCancelledFrom(index + 1);
                                    showSummary();
                                    return;
                                }
                                String reason = e != null && e.getMessage() != null && !e.getMessage().isEmpty()
                                        ? e.getMessage()
                                        : activity.getString(R.string.installation_failed);
                                failed.add(label + ": " + reason);
                                if (pm != null) pm.setProgress(index + 1, queue.size());
                                processIndex(index + 1);
                            });
                        }
                    });
        }

        @SuppressLint("RequestInstallPackagesPolicy")
        private void installStandardOne(File apk, String label, int index) {
            final AtomicInteger expectedSessionId = new AtomicInteger(-1);
            final AtomicBoolean itemCompleted = new AtomicBoolean(false);
            final BroadcastReceiver receiver = new BroadcastReceiver() {
                @Override
                public void onReceive(Context ctx, Intent intent) {
                    int receivedId = intent.getIntExtra(EXTRA_INSTALL_SESSION_ID, -1);
                    int targetId = expectedSessionId.get();
                    if (targetId == -1 || (receivedId != -1 && receivedId != targetId)) return;
                    if (!itemCompleted.compareAndSet(false, true)) return;
                    unregisterActiveReceiver();
                    boolean ok = intent.getBooleanExtra(EXTRA_INSTALL_SUCCESS, false);
                    int status = intent.getIntExtra(EXTRA_INSTALL_STATUS, -1);
                    String msg = intent.getStringExtra(EXTRA_INSTALL_MESSAGE);
                    boolean cancelRequested = stopRequested.get()
                            || (pm != null && pm.control().isCancelled());
                    if (cancelRequested) {
                        cancelledList.add(label);
                    } else if (ok) {
                        succeeded.add(label);
                    } else if (status == PackageInstaller.STATUS_FAILURE_ABORTED) {
                        cancelledList.add(label);
                    } else {
                        String reason = (msg != null && !msg.isEmpty())
                                ? msg : activity.getString(R.string.installation_failed);
                        failed.add(label + ": " + reason);
                    }
                    pm.setProgress(index + 1, queue.size());
                    processIndex(index + 1);
                }
            };

            // Register synchronously on the UI thread before committing so no fast broadcast can race.
            unregisterActiveReceiver();
            activeReceiver = receiver;
            IntentFilter filter = new IntentFilter(ACTION_INSTALL_RESULT);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                activity.registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED);
            } else {
                activity.registerReceiver(receiver, filter);
            }

            AppExecutors.io().execute(() -> {
                PackageInstaller pi = null;
                int sessionId = -1;
                try {
                    pi = activity.getPackageManager().getPackageInstaller();
                    PackageInstaller.SessionParams params = new PackageInstaller.SessionParams(
                            PackageInstaller.SessionParams.MODE_FULL_INSTALL);
                    params.setInstallLocation(PackageInfo.INSTALL_LOCATION_AUTO);
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        params.setSize(apk.length());
                    }
                    final int createdSessionId = pi.createSession(params);
                    expectedSessionId.set(createdSessionId);
                    sessionId = createdSessionId;
                    activeInstaller = pi;
                    activeSessionId.set(createdSessionId);
                    // Honour Pause/Cancel requested before the copy starts.
                    pm.control().checkpoint();

                    try (PackageInstaller.Session session = pi.openSession(createdSessionId);
                         OutputStream out = session.openWrite("apk", 0, apk.length());
                         InputStream in = new FileInputStream(apk)) {
                        byte[] buf = new byte[65536];
                        int n;
                        while ((n = in.read(buf)) != -1) {
                            // Park here while paused; unwind (and abandon the
                            // session in the catch below) when cancelled.
                            pm.control().checkpoint();
                            out.write(buf, 0, n);
                        }
                        session.fsync(out);
                    }

                    // Do not commit a session the user paused/cancelled in the meantime.
                    pm.control().checkpoint();

                    Intent callbackIntent = new Intent(activity, APKInstallService.class);
                    PendingIntent pendingIntent = PendingIntent.getService(
                            activity, createdSessionId, callbackIntent,
                            PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_MUTABLE);
                    try (PackageInstaller.Session commitSession = pi.openSession(createdSessionId)) {
                        commitSession.commit(pendingIntent.getIntentSender());
                    }
                    sessionId = -1;
                    clearActiveSession(createdSessionId);
                } catch (Exception e) {
                    if (pi != null && sessionId >= 0) {
                        try (PackageInstaller.Session abandoned = pi.openSession(sessionId)) {
                            abandoned.abandon();
                        } catch (Exception ignored) {}
                    }
                    clearActiveSession(sessionId);
                    AppExecutors.runOnUiIfAlive(activity, () -> {
                        if (!itemCompleted.compareAndSet(false, true)) return;
                        unregisterActiveReceiver();
                        if (stopRequested.get() || pm.control().isCancelled()
                                || TransferCancelledException.isCancellation(e)) {
                            cancelledList.add(label);
                        } else {
                            String reason = e.getMessage() != null && !e.getMessage().isEmpty()
                                    ? e.getMessage() : activity.getString(R.string.installation_failed);
                            failed.add(label + ": " + reason);
                        }
                        pm.setProgress(index + 1, queue.size());
                        processIndex(index + 1);
                    });
                }
            });
        }

        /** Abandons the tracked standard-install session, if one is in flight. */
        private void abandonActiveSession() {
            int sid = activeSessionId.getAndSet(-1);
            if (sid < 0) return;
            try {
                PackageInstaller pi = activeInstaller;
                if (pi == null) {
                    pi = activity.getPackageManager().getPackageInstaller();
                }
                try (PackageInstaller.Session abandoned = pi.openSession(sid)) {
                    abandoned.abandon();
                }
            } catch (Exception ignored) {
            }
            activeInstaller = null;
        }

        private void clearActiveSession(int sessionId) {
            if (sessionId >= 0 && activeSessionId.compareAndSet(sessionId, -1)) {
                activeInstaller = null;
            }
        }

        private void unregisterActiveReceiver() {
            BroadcastReceiver r = activeReceiver;
            activeReceiver = null;
            if (r != null) {
                try {
                    activity.unregisterReceiver(r);
                } catch (Exception ignored) {
                }
            }
        }

        private void cleanupAndFinish(int index) {
            if (!finished.compareAndSet(false, true)) return;
            java.util.concurrent.Future<?> task = activePrivilegedTask;
            activePrivilegedTask = null;
            if (task != null) task.cancel(true);
            unregisterDestroyCleanup();
            unregisterActiveReceiver();
            AppExecutors.io().execute(this::abandonActiveSession);
            dismissProgress(pm);
            finishCancelledFrom(index);
        }

        private void showSummary() {
            if (!finished.compareAndSet(false, true)) return;
            unregisterDestroyCleanup();
            unregisterActiveReceiver();
            dismissProgress(pm);
            if (activity.isFinishing() || activity.isDestroyed()) return;

            StringBuilder sb = new StringBuilder();
            sb.append(activity.getString(R.string.batch_install_summary_counts,
                    succeeded.size(), failed.size(), cancelledList.size())).append('\n');

            appendSection(sb, activity.getString(R.string.batch_install_section_installed), succeeded);
            appendSection(sb, activity.getString(R.string.batch_install_section_failed), failed);
            appendSection(sb, activity.getString(R.string.batch_install_section_cancelled), cancelledList);

            String summaryText = sb.toString().trim();
            MaterialAlertDialogBuilder builder = BaseDialog.builder(activity);
            Context dlgCtx = builder.getContext();
            TextView tv = new TextView(dlgCtx);
            tv.setText(summaryText);
            tv.setTextIsSelectable(true);
            tv.setTextSize(13.5f);
            int pad = dp(16);
            tv.setPadding(pad, pad, pad, pad);
            AppFont.applyTo(tv);
            ScrollView scroll = boundedScroll(dlgCtx, tv);

            DialogUtil.showHorizontal(builder
                    .setTitle(R.string.batch_install_summary_title)
                    .setView(scroll)
                    .setPositiveButton(android.R.string.ok, null)
                    .setNeutralButton(R.string.copy, (d, w) -> {
                        CopyUtil.copyToClipboard(activity, summaryText);
                        MpFeedback.show(activity, activity.getString(R.string.copied), null);
                    }));
        }

        private void appendSection(StringBuilder sb, String heading, List<String> entries) {
            if (entries.isEmpty()) return;
            sb.append('\n').append(heading).append('\n');
            for (String item : entries) {
                sb.append("  • ").append(item).append('\n');
            }
        }

        private void resolveLabelOnWorker(File apk) {
            if (apk == null || resolvedLabels.containsKey(apk)) return;
            CharSequence appName = getAppNameForApk(apk);
            String fileName = apk.getName();
            String formatted = (appName != null && !appName.toString().equals(fileName))
                    ? appName + " (" + fileName + ")"
                    : fileName;
            resolvedLabels.put(apk, formatted);
        }

        private String labelForItem(File apk) {
            if (apk == null) return "";
            String cached = resolvedLabels.get(apk);
            return cached != null ? cached : apk.getName();
        }
    }
}

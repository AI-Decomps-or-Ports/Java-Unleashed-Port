package unleashed.android.launcher;

import android.app.Activity;
import android.content.ClipData;
import android.content.ComponentName;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;

import java.io.File;
import java.io.IOException;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static unleashed.launcher.LauncherUpdates.State.*;

import unleashed.launcher.Launcher;
import unleashed.launcher.LauncherUpdates;
import unleashed.launcher.ReleaseUpdate;

/** All UI state mutations happen on the activity thread; all network, digest and APK parsing off it. */
final class UpdateController {
    static final int INSTALL_REQUEST = 71;
    private static final long STALE_MS = TimeUnit.DAYS.toMillis(1);

    private final Activity activity;
    private final LauncherView view;
    private final LauncherUpdates ui;
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private ReleaseUpdate.Task task;
    private boolean automaticRequest, destroyed, resumed;
    private ReleaseUpdate.Release offered;
    private File verified, handedOff;
    private Uri granted;

    UpdateController(Activity activity, LauncherView view) {
        this.activity = activity;
        this.view = view;
        this.ui = view.launcher.updates;
        worker.execute(this::removeStale);
    }

    void start() {
        if (ui.automatic()) check(false);
    }

    void resume() { resumed = true; }
    void pause() { resumed = false; }

    void automaticChanged(boolean enabled) {
        if (!enabled && task != null && automaticRequest) {
            cancel();
        }
        // Turning it on affects future starts. CHECK FOR UPDATES is the only immediate manual request.
    }

    void check(boolean manual) {
        if (destroyed || handedOff != null) return;
        if (task != null) {
            if (ui.state == CHECKING && manual) automaticRequest = false;
            return;
        }
        deleteVerified();
        offered = null;
        automaticRequest = !manual;
        ReleaseUpdate.Task job = begin(CHECKING, null, "Checking the latest public release...");
        worker.execute(() -> {
            try {
                long installed = UpdatePackage.version(UpdatePackage.installed(activity));
                ReleaseUpdate.Release release = ReleaseUpdate.latest(job);
                job.check();
                activity.runOnUiThread(() -> {
                    if (!accept(job)) return;
                    boolean quiet = automaticRequest;
                    finishJob();
                    if (ReleaseUpdate.newer(installed, release)) {
                        offered = release;
                        ui.set(AVAILABLE, release, "Update available.");
                        if (quiet && resumed && view.launcher.screen() != Launcher.S_UPDATES) view.toast("UPDATE AVAILABLE");
                    } else {
                        ui.set(IDLE, null, quiet ? "Check for the latest public release." : "You already have the latest version.");
                    }
                });
            } catch (Exception failure) {
                postFailure(job, failure, "Could not check for updates. Check your connection and try again.");
            }
        });
    }

    void download() {
        if (destroyed || task != null || offered == null || ui.state != AVAILABLE || !resumed
                || view.launcher.screen() != Launcher.S_UPDATES) return;
        ReleaseUpdate.Release release = offered;
        automaticRequest = false;
        ReleaseUpdate.Task job = begin(DOWNLOADING, release, "Downloading and checking the update...");
        worker.execute(() -> {
            File part = null, result = null;
            try {
                File directory = updateDirectory();
                // PackageManager expects an .apk archive even during private staging.
                part = File.createTempFile("partial-", ".part.apk", directory);
                ReleaseUpdate.download(release, part, job, percent -> activity.runOnUiThread(() -> {
                    if (accept(job)) { ui.progress = percent; view.invalidate(); }
                }));
                job.check();
                UpdatePackage.verify(activity, part, release);
                job.check();
                result = new File(directory, "verified-" + UUID.randomUUID() + ".apk");
                // Only the verified-name namespace is accepted by the content provider.
                if (!part.renameTo(result)) throw new ReleaseUpdate.Problem("Could not stage the verified APK.");
                part = null;
                job.check();
                final File staged = result;
                activity.runOnUiThread(() -> {
                    if (!accept(job)) { staged.delete(); return; }
                    finishJob();
                    verified = staged;
                    ui.set(READY, release, "Verified. Choose INSTALL to continue.");
                });
                result = null;
            } catch (Exception failure) {
                postFailure(job, failure, "Download or verification failed. No update was installed.");
            } finally {
                if (part != null) part.delete();
                if (result != null) result.delete();
            }
        });
    }

    void install() {
        if (destroyed || !resumed || view.launcher.screen() != Launcher.S_UPDATES || task != null
                || verified == null || offered == null || ui.state != READY) return;
        if (!allowedToInstall()) {
            requestInstallPermission();
            return;
        }
        // A second digest + package/signers/version check, just before granting access to Android.
        final File apk = verified;
        final ReleaseUpdate.Release release = offered;
        automaticRequest = false;
        ReleaseUpdate.Task job = begin(VERIFYING, release, "Rechecking the APK before opening Android's installer...");
        worker.execute(() -> {
            try {
                ReleaseUpdate.verifyFile(apk, release, job);
                UpdatePackage.verify(activity, apk, release);
                job.check();
                activity.runOnUiThread(() -> {
                    if (!accept(job)) return;
                    finishJob();
                    if (!resumed || view.launcher.screen() != Launcher.S_UPDATES || !allowedToInstall()) {
                        ui.set(READY, release, "Verified. Choose INSTALL to continue.");
                        return;
                    }
                    handToInstaller(apk);
                });
            } catch (Exception failure) {
                postFailure(job, failure, "APK verification failed. No update was installed.");
            }
        });
    }

    private boolean allowedToInstall() {
        if (Build.VERSION.SDK_INT < 26) return true;
        try { return activity.getPackageManager().canRequestPackageInstalls(); }
        catch (RuntimeException denied) { return false; }
    }

    private void requestInstallPermission() {
        if (Build.VERSION.SDK_INT < 26) return;
        try {
            // The user may deny this. Returning from Settings NEVER starts an installation.
            activity.startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:" + activity.getPackageName())));
            view.toast("RETURN TO INSTALL IF YOU ALLOW IT");
        } catch (RuntimeException failure) {
            view.error("INSTALL PERMISSION", "Android did not open the install permission settings.");
            view.invalidate();
        }
    }

    @SuppressWarnings("deprecation")
    private void handToInstaller(File apk) {
        Uri uri = UpdateFileProvider.uri(activity, apk);
        Intent intent = new Intent(Intent.ACTION_INSTALL_PACKAGE);
        intent.setData(uri);
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        intent.setClipData(ClipData.newRawUri("Verified update APK", uri));
        intent.putExtra(Intent.EXTRA_RETURN_RESULT, true);
        try {
            // Do not grant the URI to an arbitrary app advertising an APK handler.
            PackageManager pm = activity.getPackageManager();
            List<ResolveInfo> matches = pm.queryIntentActivities(intent, PackageManager.MATCH_DEFAULT_ONLY);
            ComponentName component = null;
            for (ResolveInfo info : matches) {
                if (info.activityInfo == null || !info.activityInfo.exported || info.activityInfo.applicationInfo == null)
                    continue;
                int flags = info.activityInfo.applicationInfo.flags;
                if ((flags & (ApplicationInfo.FLAG_SYSTEM | ApplicationInfo.FLAG_UPDATED_SYSTEM_APP)) == 0) continue;
                ComponentName candidate = new ComponentName(info.activityInfo.packageName, info.activityInfo.name);
                if (component != null && !component.equals(candidate))
                    throw new ReleaseUpdate.Problem("Android has more than one system installer. No update was installed.");
                component = candidate;
            }
            if (component == null) throw new ReleaseUpdate.Problem("No Android system package installer is available.");
            intent.setComponent(component);
            handedOff = apk;
            granted = uri;
            verified = null;
            ui.set(INSTALLER, null, "Complete or cancel the installation in Android's confirmation screen.");
            activity.startActivityForResult(intent, INSTALL_REQUEST);
        } catch (Exception failure) {
            if (granted != null) activity.revokeUriPermission(granted, Intent.FLAG_GRANT_READ_URI_PERMISSION);
            granted = null;
            handedOff = null;
            verified = null;
            apk.delete();
            offered = null;
            ui.set(IDLE, null, message(failure, "Android could not open its installer. No update was installed."));
        }
    }

    void installerResult(int resultCode) {
        // If Android replaced this app the process may already have died; stale files expire later.
        if (granted != null) activity.revokeUriPermission(granted, Intent.FLAG_GRANT_READ_URI_PERMISSION);
        granted = null;
        if (handedOff != null) handedOff.delete();
        handedOff = null;
        offered = null;
        if (!destroyed) ui.set(IDLE, null, resultCode == Activity.RESULT_OK
                ? "Android reported the installation complete." : "Installation cancelled or not completed.");
    }

    void cancel() {
        if (task != null) {
            task.cancel();
            task = null;
        }
        automaticRequest = false;
        deleteVerified();
        offered = null;
        if (handedOff == null) ui.set(IDLE, null, "Update cancelled.");
    }

    void destroy() {
        destroyed = true;
        if (task != null) { task.cancel(); task = null; }
        deleteVerified();
        // Retain a file already granted to the installer until its result or stale-file cleanup.
        worker.shutdownNow();
    }

    private File updateDirectory() throws IOException {
        File dir = UpdateFileProvider.directory(activity);
        if ((!dir.isDirectory() && !dir.mkdirs()) || !dir.getCanonicalFile().equals(
                new File(activity.getCacheDir().getCanonicalFile(), "launcher-updates")))
            throw new ReleaseUpdate.Problem("Cannot open the update cache.");
        return dir;
    }

    /** Runs on worker; remove only our own known filenames, never visit game storage. */
    private void removeStale() {
        try {
            File dir = updateDirectory();
            File[] files = dir.listFiles();
            if (files == null) return;
            long cutoff = System.currentTimeMillis() - STALE_MS;
            for (File f : files) {
                String name = f.getName();
                if ((name.startsWith("partial-") && name.endsWith(".part.apk") || name.startsWith("verified-")
                        && name.endsWith(".apk")) && f.lastModified() < cutoff && f.isFile()
                        && f.equals(f.getCanonicalFile())) f.delete();
            }
        } catch (IOException ignored) { /* Cache may be unavailable: actual download checks it. */ }
    }

    private ReleaseUpdate.Task begin(LauncherUpdates.State state, ReleaseUpdate.Release selected, String status) {
        task = new ReleaseUpdate.Task();
        ui.set(state, selected, status);
        return task;
    }

    private boolean accept(ReleaseUpdate.Task job) {
        return !destroyed && task == job && !job.cancelled();
    }

    private void finishJob() { task = null; automaticRequest = false; }

    private void deleteVerified() {
        if (verified != null) verified.delete();
        verified = null;
    }

    private void postFailure(ReleaseUpdate.Task job, Exception failure, String fallback) {
        activity.runOnUiThread(() -> {
            if (!accept(job)) return;
            boolean quiet = automaticRequest;
            finishJob();
            deleteVerified();
            offered = null;
            ui.set(IDLE, null, quiet ? "Check for the latest public release." : message(failure, fallback));
        });
    }

    private static String message(Exception failure, String fallback) {
        // Never display/log arbitrary response text, exception messages, URLs or signed query strings.
        return failure instanceof ReleaseUpdate.Problem ? failure.getMessage() : fallback;
    }
}

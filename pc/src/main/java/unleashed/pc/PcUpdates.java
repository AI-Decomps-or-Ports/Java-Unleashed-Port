package unleashed.pc;

import static unleashed.launcher.LauncherUpdates.State.AVAILABLE;
import static unleashed.launcher.LauncherUpdates.State.CHECKING;
import static unleashed.launcher.LauncherUpdates.State.IDLE;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import javax.swing.SwingUtilities;
import unleashed.launcher.Launcher;
import unleashed.launcher.LauncherUpdates;
import unleashed.launcher.ReleaseUpdate;

/**
 * UPDATES on the PC (docs/UPDATES.md, "The PC version"): reads this repository's latest public
 * release, the same way the Android app does, and looks for its Windows zip
 * ({@link ReleaseUpdate#PC_WINDOWS}, "SonicUnleashed-PC-Windows-x64-&lt;versionCode&gt;.zip", with a
 * SHA-256 digest). If that build is newer than this one, the screen shows it and its changelog and
 * opens its release page; the player downloads the zip there and unzips it. The program does not
 * replace itself (files of a running program are locked on Windows, and it may sit in a folder only an
 * administrator can write); saves and settings live in the user's folders, so they are kept.
 *
 * <p>All state changes happen on the Swing thread; the network on a worker thread.
 */
final class PcUpdates {
    private final Launcher launcher;
    private final LauncherUpdates ui;
    private final ExecutorService worker = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "updates");
        t.setDaemon(true);
        return t;
    });
    private ReleaseUpdate.Task task;
    private boolean automaticRequest;

    PcUpdates(Launcher launcher) {
        this.launcher = launcher;
        this.ui = launcher.updates;
    }

    /** At start: a quiet check unless AUTO CHECK AT START is off. */
    void start() {
        if (ui.automatic()) check(false);
    }

    void check(boolean manual) {
        if (task != null) {
            if (manual) automaticRequest = false;
            return;
        }
        automaticRequest = !manual;
        final ReleaseUpdate.Task job = new ReleaseUpdate.Task();
        task = job;
        ui.set(CHECKING, null, "Checking the latest public release...");
        final long installed = PcMain.versionCode();
        worker.execute(() -> {
            try {
                ReleaseUpdate.Release release = ReleaseUpdate.latest(job, ReleaseUpdate.PC_WINDOWS);
                job.check();
                SwingUtilities.invokeLater(() -> {
                    if (task != job || job.cancelled()) return;
                    boolean quiet = automaticRequest;
                    finish();
                    if (ReleaseUpdate.newer(installed, release)) {
                        ui.set(AVAILABLE, release, "Update available.");
                        if (quiet && launcher.screen() != Launcher.S_UPDATES) launcher.toast("UPDATE AVAILABLE");
                    } else {
                        ui.set(IDLE, null, quiet ? "Check for the latest public release." : "You already have the latest version.");
                    }
                });
            } catch (Exception failure) {
                SwingUtilities.invokeLater(() -> {
                    if (task != job || job.cancelled()) return;
                    boolean quiet = automaticRequest;
                    finish();
                    // never show arbitrary response text, exception messages or addresses
                    ui.set(IDLE, null, quiet ? "Check for the latest public release."
                            : failure instanceof ReleaseUpdate.Problem ? failure.getMessage()
                            : "Could not check for updates. Check your connection and try again.");
                });
            }
        });
    }

    void cancel() {
        if (task != null) {
            task.cancel();
            task = null;
        }
        automaticRequest = false;
        if (ui.state == CHECKING) ui.set(IDLE, null, "Update cancelled.");
    }

    void automaticChanged(boolean enabled) {
        if (!enabled && task != null && automaticRequest) cancel();
    }

    private void finish() {
        task = null;
        automaticRequest = false;
    }
}

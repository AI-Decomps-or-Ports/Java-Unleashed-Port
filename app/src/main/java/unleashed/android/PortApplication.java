package unleashed.android;

import android.app.Application;
import android.os.Process;
import java.io.File;
import java.util.concurrent.atomic.AtomicBoolean;

/** Installed in both the launcher process and :game; preserves Android's crash handler. */
public final class PortApplication extends Application {
    @Override
    public void onCreate() {
        super.onCreate();
        final File directory = getNoBackupFilesDir();
        final Thread.UncaughtExceptionHandler previous = Thread.getDefaultUncaughtExceptionHandler();
        final AtomicBoolean recording = new AtomicBoolean();
        Thread.setDefaultUncaughtExceptionHandler((thread, error) -> {
            try {
                if (recording.compareAndSet(false, true)) unleashed.launcher.LastCrash.record(directory, error);
            } finally {
                if (previous != null) {
                    previous.uncaughtException(thread, error);
                } else {
                    Process.killProcess(Process.myPid());
                    System.exit(10);
                }
            }
        });
    }
}

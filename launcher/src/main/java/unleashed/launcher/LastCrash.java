package unleashed.launcher;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.regex.Pattern;

/** A bounded, private, structured diagnostic, not a full stack trace or logcat dump. */
public final class LastCrash {
    private LastCrash() {}

    private static final String FILE_NAME = "last-crash.txt";
    public static final int MAX_BYTES = 1800;
    private static final int MAX_FRAMES = 12;
    private static final Pattern CLASS = Pattern.compile("[A-Za-z_$][A-Za-z0-9_$.]{0,159}");
    private static final Pattern METHOD = Pattern.compile("(?:[A-Za-z_$][A-Za-z0-9_$]{0,95}|<init>|<clinit>)");
    private static final Pattern LINE = Pattern.compile("[0-9]{1,7}");
    // Game classes in the default package, plus the port and MIDP compatibility packages.
    private static final String[] GAME_CLASSES = {"Actor", "Constants", "Entity", "Game", "GameLib",
            "Player", "Sprite", "FrameRate", "Enhancements", "ExtrasHooks", "AdvanceHooks"};

    private static boolean appClass(String name) {
        if (!CLASS.matcher(name).matches()) return false;
        if (name.startsWith("unleashed.android.") || name.startsWith("unleashed.port.")
                || name.startsWith("unleashed.launcher.") || name.startsWith("unleashed.pc.")
                || name.startsWith("unleashed.advance.") || name.startsWith("unleashed.editor.")
                || name.startsWith("javax.microedition.")) return true;
        for (String base : GAME_CLASSES)
            if (name.equals(base) || name.startsWith(base + "$")) return true;
        return false;
    }

    static String format(Throwable error) {
        String type = error.getClass().getName();
        StringBuilder out = new StringBuilder("Exception: ").append(CLASS.matcher(type).matches()
                ? type : "unknown").append('\n');
        int added = 0, examined = 0;
        for (StackTraceElement frame : error.getStackTrace()) {
            if (++examined > 256 || added == MAX_FRAMES) break;
            String name = frame.getClassName(), method = frame.getMethodName();
            if (!appClass(name) || !METHOD.matcher(method).matches()) continue;
            int line = frame.getLineNumber();
            String entry = "at " + name + "#" + method
                    + (line > 0 && line <= 9999999 ? ":" + line : "") + "\n";
            if (out.length() + entry.length() > MAX_BYTES) break;
            out.append(entry);
            added++;
        }
        // No error message, filenames, thread, causes, suppressed errors, or other arbitrary text.
        return out.toString();
    }

    /** Also called for the caught game-start failure. Never change the original error path. */
    public static void record(File directory, Throwable error) {
        File temp = null;
        try {
            if (!directory.isDirectory() && !directory.mkdirs() && !directory.isDirectory()) return;
            temp = File.createTempFile("last-crash-", ".tmp", directory);
            try (FileOutputStream out = new FileOutputStream(temp)) {
                out.write(format(error).getBytes(StandardCharsets.US_ASCII));
                out.getFD().sync();
            }
            // Same directory and process-specific temp files. Android's Linux rename atomically
            // replaces the previous file; the last completed write wins across processes.
            File target = new File(directory, FILE_NAME);
            if (!temp.renameTo(target)) {
                // Windows: a rename never replaces an existing file, so the old one goes first (not atomic there;
                // the last completed write still wins). java.nio.file is not on Android 7.
                target.delete();
                temp.renameTo(target);
            }
        } catch (Throwable ignored) {
            // Best effort even if the original failure was an out-of-memory error.
        } finally {
            if (temp != null) {
                try { temp.delete(); } catch (Throwable ignored) {}
            }
        }
    }

    /** Reject malformed or oversized files rather than echoing arbitrary local text. */
    public static String read(File directory) {
        byte[] bytes = new byte[MAX_BYTES + 1];
        try (FileInputStream in = new FileInputStream(new File(directory, FILE_NAME))) {
            int size = 0;
            while (size < bytes.length) {
                int n = in.read(bytes, size, bytes.length - size);
                if (n < 0) break;
                size += n;
            }
            if (size > MAX_BYTES) return "";
            String data = new String(bytes, 0, size, StandardCharsets.US_ASCII);
            return validate(data) ? data : "";
        } catch (IOException | RuntimeException ignored) {
            return "";
        }
    }

    static boolean validate(String data) {
        if (data.length() > MAX_BYTES || !data.endsWith("\n")) return false;
        String[] lines = data.split("\n");
        if (lines.length == 0 || lines.length > MAX_FRAMES + 1
                || !lines[0].startsWith("Exception: ")
                || !CLASS.matcher(lines[0].substring("Exception: ".length())).matches()) return false;
        for (int i = 1; i < lines.length; i++) {
            String s = lines[i];
            if (!s.startsWith("at ")) return false;
            int hash = s.indexOf('#', 3), colon = s.indexOf(':', hash + 1);
            if (hash < 0 || !appClass(s.substring(3, hash))) return false;
            String method = colon < 0 ? s.substring(hash + 1) : s.substring(hash + 1, colon);
            if (!METHOD.matcher(method).matches()) return false;
            if (colon >= 0 && !LINE.matcher(s.substring(colon + 1)).matches()) return false;
        }
        return true;
    }
}

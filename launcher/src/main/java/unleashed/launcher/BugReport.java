package unleashed.launcher;

import java.io.UnsupportedEncodingException;
import java.net.URLEncoder;

/** A fixed allowlist of diagnostic fields; never enumerates preferences or user files. */
public final class BugReport {
    public static final String TITLE = "Bug report";
    public static final String ISSUE_URL = "https://github.com/AI-Decomps-or-Ports/Java-Unleashed-Port/issues/new";
    public static final int MAX_URL = 6000;
    /** What is shown, copied, and put in the issue. */
    public final String body;
    /** The pre-filled GitHub issue address, or null if the report is too long for one. */
    public final String url;

    /**
     * A report from the platform's fixed diagnostics (version, commit, system, effective settings) and
     * the last crash as {@link LastCrash} stores it (app frames only), or "".
     */
    public static BugReport of(String diagnostics, String crash) {
        return new BugReport(diagnostics, crash == null ? "" : crash);
    }

    private BugReport(String diagnostics, String crash) {
        String head = "## Describe the problem\n\n"
                + "## Steps to reproduce\n\n"
                + "## Expected behavior\n\n"
                + "## Diagnostics\n\n";
        String prefix = head + "```text\n" + diagnostics
                + "\nLast crash (app frames only; may be from an older build/process):\n";
        String details = crash.isEmpty() ? "None recorded.\n" : crash;
        String candidate = prefix + details + "```\n";
        // Bound the actual encoded URL. Trim complete crash lines, never encoded bytes.
        while (issueUrl(candidate).length() > MAX_URL && !details.isEmpty()) {
            int last = details.lastIndexOf('\n', details.length() - 2);
            details = last < 0 ? "" : details.substring(0, last + 1);
            candidate = prefix + details + "[Crash excerpt shortened.]\n```\n";
        }
        // Fixed fields and bounded values are deliberately much smaller than the URL budget.
        // If that assumption changes, prefer copying the full report into a blank issue.
        body = candidate;
        String encoded = issueUrl(body);
        url = encoded.length() <= MAX_URL ? encoded : null;
    }

    public static String issueUrl(String body) {
        return ISSUE_URL + "?title=" + encode(TITLE) + "&body=" + encode(body);
    }

    private static String encode(String value) {
        try {
            return URLEncoder.encode(value, "UTF-8").replace("+", "%20");
        } catch (UnsupportedEncodingException impossible) {
            throw new AssertionError(impossible);
        }
    }

    /** OS/build metadata, not any device identifier. Reject disallowed punctuation/control chars. */
    public static String safeLabel(String value) {
        return value != null && value.length() <= 64 && value.matches("[A-Za-z0-9][A-Za-z0-9 _().+,-]{0,63}")
                ? value : "unknown";
    }
}

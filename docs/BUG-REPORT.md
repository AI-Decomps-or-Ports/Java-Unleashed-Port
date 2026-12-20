# Reporting a bug

From the launcher's main menu, choose **REPORT BUG**. The button is also on
the setup screen, so it works without an installed game. Use the Previous
and Next buttons to read the complete report with touch or a controller.

The preview is assembled locally, and does not open a browser or send
anything. It includes the app version and build commit, the device
manufacturer/model and Android version/API, and the effective values of
explicitly supported display, input, gameplay, enhancement, extras and
launcher preferences. It does not include game files, file paths, saves,
stage names, custom touch layouts, raw controller mappings, identifiers,
or arbitrary preference entries.

**COPY** copies the exact text shown to your device clipboard. You can
edit/redact it before pasting it into an issue. **OPEN GITHUB** opens a
draft with that same text as the issue body, not a submitted issue. Opening
the link sends the shown text to GitHub as a URL parameter; it may also
remain in your browser history. The repository may require you to sign in
and be granted access. If the browser cannot open the URL or you cannot
access the repository, copy the text and share it with a maintainer
through an appropriate channel. Review the body again before submitting
and do not attach retail game data. The URL uses GitHub's documented
`title` and `body` parameters
([creating an issue from a URL query](https://docs.github.com/en/issues/tracking-your-work-with-issues/using-issues/creating-an-issue#creating-an-issue-from-a-url-query)).
The Markdown bug report template is also available for manually created
issues. The prefilled URL is limited to 6,000 characters, with a clearly
marked shortened crash excerpt if necessary; if no safe-size URL can be
made, the report remains available to copy.

## Last crash

On a Java uncaught exception in either the launcher or game process, the
app attempts to replace a single private diagnostic file in its no-backup
directory, then delegates to Android's existing handler. The game
startup failure that already returns to the launcher also records a
diagnostic. The file contains the exception class and up to twelve
app/MIDP stack frames (class, method and optional line number), bounded
to 1,800 ASCII bytes. Exception messages, filenames, paths, thread names,
causes, suppressed exceptions and logcat are not captured. The file is
validated before reading. Each process uses its own temporary file and
an atomic same-directory replacement so a reader sees a complete report.
This is best effort: a process termination before writing, native
crash or ANR may not leave a report. The last completed capture wins
and may come from a previous app version or another process. The file is
not uploaded automatically. Clearing app data removes it.

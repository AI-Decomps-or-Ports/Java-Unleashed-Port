package unleashed.pc.editor;

/**
 * The test-play's game process, so the editor takes a test-play as over only when the game has really
 * ended: getting the focus back while the game still runs (a click on the editor mid-play) reads no trail
 * and says nothing. When the game ends, {@code onEnd} runs (on the process's own thread); the editor
 * then reads the trail at once if it has the focus, or at the next focus gain.
 */
final class TestPlayWatch {
    private Process process;
    private boolean out;

    /** A test-play was started; {@code p} is its game (null: not known, taken as ended at once). */
    synchronized void started(Process p, Runnable onEnd) {
        process = p;
        out = true;
        if (p != null && onEnd != null) {
            p.onExit().thenRun(onEnd);
        }
    }

    /** True when a test-play was started and its game has ended (not yet taken back). */
    synchronized boolean over() {
        return out && (process == null || !process.isAlive());
    }

    /** True while a started test-play's game still runs. */
    synchronized boolean running() {
        return out && process != null && process.isAlive();
    }

    /** The test-play was taken back (trail read): the next focus gain does nothing. */
    synchronized void takenBack() {
        out = false;
        process = null;
    }
}

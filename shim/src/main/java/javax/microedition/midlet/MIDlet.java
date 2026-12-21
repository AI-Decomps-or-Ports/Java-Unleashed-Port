package javax.microedition.midlet;

/**
 * MIDP 2.0 MIDlet. The shim creates the application's MIDlet and calls its lifecycle methods
 * on the event thread (see {@code unleashed.port.Port}).
 */
public abstract class MIDlet {
    protected MIDlet() {
    }

    protected abstract void startApp() throws MIDletStateChangeException;

    protected abstract void pauseApp();

    protected abstract void destroyApp(boolean unconditional) throws MIDletStateChangeException;

    /** The MIDlet is done: the platform is told to exit ({@code Host.exit}). */
    public final void notifyDestroyed() {
        unleashed.port.Shim.midletDestroyed();
    }

    /** The MIDlet paused itself; the shim takes note but changes nothing on screen. */
    public final void notifyPaused() {
    }

    /** A property from the application's descriptor or manifest ({@code Host.appProperty}). */
    public final String getAppProperty(String key) {
        if (key == null) {
            throw new NullPointerException();
        }
        unleashed.port.Host host = unleashed.port.Port.host();
        return host == null ? null : host.appProperty(key);
    }

    public final void resumeRequest() {
    }

    /** No platform services here: always false (nothing to do before exiting). */
    public final boolean platformRequest(String url) throws javax.microedition.io.ConnectionNotFoundException {
        if (url == null) {
            throw new NullPointerException();
        }
        throw new javax.microedition.io.ConnectionNotFoundException("platformRequest is not supported");
    }

    /** All permissions are granted. */
    public final int checkPermission(String permission) {
        return 1;
    }
}

package javax.microedition.midlet;

/**
 * Not MIDP: lets the shim ({@code unleashed.port.Shim}) create a MIDlet and call its protected
 * lifecycle methods. Applications and platforms don't call this.
 */
public final class MIDletAccess {
    private MIDletAccess() {
    }

    public static MIDlet create(String className) throws Exception {
        Class c;
        try {
            c = Class.forName(className);
        } catch (ClassNotFoundException e) {
            ClassLoader context = Thread.currentThread().getContextClassLoader();
            if (context == null) {
                throw e;
            }
            c = Class.forName(className, true, context);
        }
        return (MIDlet) c.newInstance();
    }

    public static void startApp(MIDlet m) throws MIDletStateChangeException {
        m.startApp();
    }

    public static void pauseApp(MIDlet m) {
        m.pauseApp();
    }

    public static void destroyApp(MIDlet m, boolean unconditional) throws MIDletStateChangeException {
        m.destroyApp(unconditional);
    }
}

package javax.microedition.midlet;

/** MIDP: the MIDlet could not change state as asked. */
public class MIDletStateChangeException extends Exception {
    public MIDletStateChangeException() {
    }

    public MIDletStateChangeException(String s) {
        super(s);
    }
}

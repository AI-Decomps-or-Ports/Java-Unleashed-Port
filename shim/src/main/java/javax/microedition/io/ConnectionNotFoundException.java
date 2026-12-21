package javax.microedition.io;

/** CLDC: the requested connection (here: a platformRequest URL) can't be made. */
public class ConnectionNotFoundException extends java.io.IOException {
    public ConnectionNotFoundException() {
    }

    public ConnectionNotFoundException(String s) {
        super(s);
    }
}

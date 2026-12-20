package javax.microedition.rms;

/** MIDP RMS: there is no room left for the record store. */
public class RecordStoreFullException extends RecordStoreException {
    public RecordStoreFullException() {
    }

    public RecordStoreFullException(String message) {
        super(message);
    }
}

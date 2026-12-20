package javax.microedition.rms;

/** MIDP RMS: there is no record with that id. */
public class InvalidRecordIDException extends RecordStoreException {
    public InvalidRecordIDException() {
    }

    public InvalidRecordIDException(String message) {
        super(message);
    }
}

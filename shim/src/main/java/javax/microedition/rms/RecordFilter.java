package javax.microedition.rms;

/** MIDP RMS: chooses records for an enumeration. */
public interface RecordFilter {
    boolean matches(byte[] candidate);
}

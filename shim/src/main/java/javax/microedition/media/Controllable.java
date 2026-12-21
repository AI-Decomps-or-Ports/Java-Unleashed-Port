package javax.microedition.media;

/** MMAPI / MIDP 2.0 media: an object that has controls. */
public interface Controllable {
    /** The control named {@code controlType} ("VolumeControl" or its full class name), or null. */
    Control getControl(String controlType);

    Control[] getControls();
}

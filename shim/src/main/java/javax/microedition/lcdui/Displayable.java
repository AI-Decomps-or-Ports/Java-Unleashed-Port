package javax.microedition.lcdui;

/**
 * MIDP Displayable: something that can be shown on the {@link Display}. Its size is the whole
 * screen the platform gives (the shim has no title or soft-key bars).
 *
 * <p>Not implemented (this game uses none of them): commands, tickers.
 */
public abstract class Displayable {
    private String title;
    /** The size last reported to {@link #sizeChanged} (or the size when it was created). */
    int knownWidth;
    int knownHeight;
    /** True between the showNotify and hideNotify the display sent it. */
    boolean shownNotified;

    Displayable() {
        knownWidth = Display.screenWidth;
        knownHeight = Display.screenHeight;
    }

    public String getTitle() {
        return title;
    }

    public void setTitle(String s) {
        title = s;
    }

    public boolean isShown() {
        return Display.isShownNow(this);
    }

    public int getWidth() {
        return Display.screenWidth;
    }

    public int getHeight() {
        return Display.screenHeight;
    }

    /** MIDP 2.0: the drawable area changed size. */
    protected void sizeChanged(int w, int h) {
    }

    /** Called by the display when this becomes visible (Canvas forwards it to showNotify). */
    void notifyShown() {
    }

    /** Called by the display when this stops being visible (Canvas forwards it to hideNotify). */
    void notifyHidden() {
    }
}

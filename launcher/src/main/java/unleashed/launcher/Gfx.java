package unleashed.launcher;

/**
 * What the launcher draws with, in the virtual 540-unit-high coordinates of {@link Ui} (the
 * platform sets up the scaling). Every primitive is drawn without anti-aliasing: the launcher is
 * pixel art, drawn small and scaled up with sharp pixels by the platform. Colours are ARGB.
 *
 * <p>Fonts: {@link Ui#F_REG} and {@link Ui#F_BOLD} (Silkscreen Regular and Bold). Letter spacing is
 * extra space after each letter, in virtual units.
 */
public interface Gfx {
    void fillRect(float x, float y, float w, float h, int argb);

    /** A filled polygon; {@code xy} holds x0, y0, x1, y1, ... */
    void fillPolygon(float[] xy, int argb);

    float textWidth(int font, float size, String s, float spacing);

    /** Text with its baseline at {@code baseline}. */
    void text(int font, float size, float x, float baseline, int argb, String s, float spacing);

    /** Limits drawing to a rectangle until {@link #popClip}. */
    void pushClip(float x, float y, float w, float h);

    void popClip();

    // ---- line drawing for the small icons (round caps and joins) ----

    /** A polyline (closed: back to the first point). */
    void strokePolyline(float[] xy, boolean closed, float width, int argb);

    void strokeCircle(float cx, float cy, float r, float width, int argb);

    void fillCircle(float cx, float cy, float r, int argb);

    /**
     * An arc of the ellipse in the box; angles in degrees, 0 at 3 o'clock, positive clockwise (as on
     * screen, y down).
     */
    void strokeArc(float left, float top, float right, float bottom, float startDeg, float sweepDeg,
            float width, int argb);

    void strokeRoundRect(float left, float top, float right, float bottom, float radius, float width, int argb);

    void strokeRect(float left, float top, float right, float bottom, float width, int argb);
}

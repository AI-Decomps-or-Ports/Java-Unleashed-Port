package unleashed.hdart;

/** A v1.2.5 font: its glyphs (a {@link SpriteView}) and the character map of its jar. */
public interface HdFont {
    SpriteView view();

    /** Frame of character {@code ch} (frame 1 if the font has none). */
    int charFrame(int ch);

    /** Pen advance after frame {@code frame}, in the font's pixels. */
    int advance(int frame);

    int spaceWidth();
}

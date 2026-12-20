package javax.microedition.lcdui;

/**
 * MIDP Font. Every face and size uses the shim's one bitmap font ({@link DefaultFontData});
 * bold draws each pixel twice (one pixel wider per character), italic slants, underlined adds a
 * line under the baseline.
 */
public final class Font {
    public static final int STYLE_PLAIN = 0;
    public static final int STYLE_BOLD = 1;
    public static final int STYLE_ITALIC = 2;
    public static final int STYLE_UNDERLINED = 4;
    public static final int SIZE_SMALL = 8;
    public static final int SIZE_MEDIUM = 0;
    public static final int SIZE_LARGE = 16;
    public static final int FACE_SYSTEM = 0;
    public static final int FACE_MONOSPACE = 32;
    public static final int FACE_PROPORTIONAL = 64;
    public static final int FONT_STATIC_TEXT = 0;
    public static final int FONT_INPUT_TEXT = 1;

    private static final Font DEFAULT = new Font(FACE_SYSTEM, STYLE_PLAIN, SIZE_MEDIUM);

    private final int face;
    private final int style;
    private final int size;

    private Font(int face, int style, int size) {
        this.face = face;
        this.style = style;
        this.size = size;
    }

    public static Font getDefaultFont() {
        return DEFAULT;
    }

    public static Font getFont(int fontSpecifier) {
        if (fontSpecifier != FONT_STATIC_TEXT && fontSpecifier != FONT_INPUT_TEXT) {
            throw new IllegalArgumentException("font specifier");
        }
        return DEFAULT;
    }

    public static Font getFont(int face, int style, int size) {
        if (face != FACE_SYSTEM && face != FACE_MONOSPACE && face != FACE_PROPORTIONAL) {
            throw new IllegalArgumentException("face");
        }
        if ((style & ~(STYLE_BOLD | STYLE_ITALIC | STYLE_UNDERLINED)) != 0) {
            throw new IllegalArgumentException("style");
        }
        if (size != SIZE_SMALL && size != SIZE_MEDIUM && size != SIZE_LARGE) {
            throw new IllegalArgumentException("size");
        }
        if (face == FACE_SYSTEM && style == STYLE_PLAIN && size == SIZE_MEDIUM) {
            return DEFAULT;
        }
        return new Font(face, style, size);
    }

    public int getStyle() {
        return style;
    }

    public int getSize() {
        return size;
    }

    public int getFace() {
        return face;
    }

    public boolean isPlain() {
        return style == STYLE_PLAIN;
    }

    public boolean isBold() {
        return (style & STYLE_BOLD) != 0;
    }

    public boolean isItalic() {
        return (style & STYLE_ITALIC) != 0;
    }

    public boolean isUnderlined() {
        return (style & STYLE_UNDERLINED) != 0;
    }

    public int getHeight() {
        return DefaultFontData.HEIGHT;
    }

    public int getBaselinePosition() {
        return DefaultFontData.BASELINE;
    }

    public int charWidth(char ch) {
        return DefaultFontData.ADVANCE + (isBold() ? 1 : 0);
    }

    public int charsWidth(char[] ch, int offset, int length) {
        if (ch == null) {
            throw new NullPointerException();
        }
        if (offset < 0 || length < 0 || offset + length > ch.length) {
            throw new ArrayIndexOutOfBoundsException();
        }
        return length * charWidth(' ');
    }

    public int stringWidth(String str) {
        if (str == null) {
            throw new NullPointerException();
        }
        return str.length() * charWidth(' ');
    }

    public int substringWidth(String str, int offset, int len) {
        if (str == null) {
            throw new NullPointerException();
        }
        if (offset < 0 || len < 0 || offset + len > str.length()) {
            throw new StringIndexOutOfBoundsException();
        }
        return len * charWidth(' ');
    }
}

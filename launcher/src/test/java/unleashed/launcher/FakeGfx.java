package unleashed.launcher;

/** A Gfx that draws nothing; text is 8 units a letter (plus spacing). */
final class FakeGfx implements Gfx {
    @Override public void fillRect(float x, float y, float w, float h, int argb) {}
    @Override public void fillPolygon(float[] xy, int argb) {}
    @Override public float textWidth(int font, float size, String s, float spacing) { return s.length() * (size / 2 + spacing); }
    @Override public void text(int font, float size, float x, float baseline, int argb, String s, float spacing) {}
    @Override public void pushClip(float x, float y, float w, float h) {}
    @Override public void popClip() {}
    @Override public void strokePolyline(float[] xy, boolean closed, float width, int argb) {}
    @Override public void strokeCircle(float cx, float cy, float r, float width, int argb) {}
    @Override public void fillCircle(float cx, float cy, float r, int argb) {}
    @Override public void strokeArc(float l, float t, float r, float b, float s, float w, float width, int argb) {}
    @Override public void strokeRoundRect(float l, float t, float r, float b, float radius, float width, int argb) {}
    @Override public void strokeRect(float l, float t, float r, float b, float width, int argb) {}
}

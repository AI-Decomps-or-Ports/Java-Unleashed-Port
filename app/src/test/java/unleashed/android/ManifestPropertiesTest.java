package unleashed.android;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;

public class ManifestPropertiesTest {
    @Test
    public void readsMidletProperties() throws Exception {
        String mf = "Manifest-Version: 1.0\r\n"
                + "MIDlet-1: Sonic Unleashed, /icon.png, GloftSOUN\r\n"
                + "MIDlet-Name: Sonic Unleashed\r\n"
                + "MIDlet-Version: 1.0.2\r\n"
                + "MIDlet-Vendor: Gameloft"; // no newline at the end
        ManifestProperties p = ManifestProperties.read(
                new ByteArrayInputStream(mf.getBytes(StandardCharsets.UTF_8)));
        assertEquals("1.0.2", p.get("MIDlet-Version"));
        assertEquals("Sonic Unleashed, /icon.png, GloftSOUN", p.get("MIDlet-1"));
        assertEquals("Gameloft", p.get("MIDlet-Vendor"));
        assertNull(p.get("Nope"));
        assertNull(p.get(null));
    }

    @Test
    public void continuationLinesAndOtherLineEnds() {
        ManifestProperties p = ManifestProperties.parse(
                "\uFEFFA: one\nLong: abc\n def\n ghi\rB:two  \r\n\r\nName: x\nA: later\n");
        assertEquals("one", p.get("A"));
        assertEquals("abcdefghi", p.get("Long"));
        assertEquals("two", p.get("B"));
        assertEquals("x", p.get("Name"));
    }

    @Test
    public void caseInsensitiveFallbackAndValuesWithColons() {
        ManifestProperties p = ManifestProperties.parse("MIDlet-Info-URL: http://example.com:80/x\n");
        assertEquals("http://example.com:80/x", p.get("midlet-info-url"));
        assertEquals(1, p.size());
    }

    @Test
    public void emptyIsEmpty() {
        assertEquals(0, ManifestProperties.parse("").size());
        assertNull(ManifestProperties.empty().get("A"));
    }
}

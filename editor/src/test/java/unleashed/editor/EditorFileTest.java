package unleashed.editor;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.Assume;
import org.junit.BeforeClass;
import org.junit.Test;
import unleashed.advance.stage.StageLoader;
import unleashed.advance.stage.StageObject.Kind;

/**
 * Stage files hold no game data: only ids, positions, params and names. Every original day stage
 * (the most game-like document there is) is saved and every value in the file is checked: names
 * from a fixed list of keys, small integers, a few short texts (format, stage and section names,
 * object kinds). No pixels, sprites, images, encoded blobs or level bytes can hide in that.
 */
public class EditorFileTest {
    static boolean haveJar;

    @BeforeClass
    public static void installJar() throws Exception {
        haveJar = EditorTest.installGameJar();
    }

    static final Set<String> KEYS = new HashSet<String>(Arrays.asList(
            "format", "version", "name", "sourceLevel", "tileset", "background", "cols", "rows", "tiles", "flips", "sections",
            "x", "y", "collision", "objects", "paths", "kind", "type", "sprite", "anim", "flip", "id", "params", "flags", "points"));
    static final Set<String> TEXT_KEYS = new HashSet<String>(Arrays.asList("format", "name", "kind"));

    @Test
    public void filesHoldOnlyIdsPositionsAndParams() throws Exception {
        Assume.assumeTrue("game jar not available", haveJar);
        for (int level : StageLoader.DAY_STAGES) {
            StageDoc d = StageDoc.fromOriginal(level);
            // with a joined section and edits, too
            Editor e = new Editor(d);
            e.addSection(0, true, Sections.Mode.RUNWAY, 20);
            e.addSection(1, true, Sections.Mode.COPY, 0);
            byte[] file = EditorTest.save(d);
            String text = new String(file, StandardCharsets.UTF_8);
            Object root = Json.parse(text);
            int[] counts = new int[2];
            check(root, null, counts);
            assertTrue("level " + level + " numbers " + counts[0], counts[0] > 1000);
            assertTrue("few texts", counts[1] < 1000);
            for (char c : text.toCharArray()) assertTrue("plain text only", c == '\n' || c >= 32 && c < 127 || Character.isLetter(c));
        }
    }

    private static void check(Object v, String key, int[] counts) {
        if (v instanceof Map) {
            for (Map.Entry<?, ?> e : ((Map<?, ?>) v).entrySet()) {
                String k = (String) e.getKey();
                assertTrue("unknown key " + k, KEYS.contains(k));
                check(e.getValue(), k, counts);
            }
        } else if (v instanceof List) {
            for (Object o : (List<?>) v) check(o, key, counts);
        } else if (v instanceof String) {
            assertTrue("text only under format / name / kind, not " + key, TEXT_KEYS.contains(key));
            String s = (String) v;
            assertTrue("short text: " + s, s.length() <= 48);
            if ("kind".equals(key)) Kind.valueOf(s);
            if ("format".equals(key)) assertEquals(DocFormat.JsonV1.FORMAT, s);
            counts[1]++;
        } else if (v instanceof Long) {
            long n = (Long) v;
            // "type" is the original's runtime actor type id (65537, 196608, Integer.MIN_VALUE, ...)
            if ("type".equals(key)) assertTrue(n >= Integer.MIN_VALUE && n <= Integer.MAX_VALUE);
            else assertTrue("small numbers only (" + key + " " + n + ")", Math.abs(n) <= 1 << 20);
            counts[0]++;
        } else {
            throw new AssertionError("unexpected value " + v + " under " + key);
        }
    }
}

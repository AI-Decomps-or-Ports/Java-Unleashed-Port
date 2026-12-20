package unleashed.android;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Reads the properties of a jar's META-INF/MANIFEST.MF ("Key: value" lines) for
 * {@code MIDlet.getAppProperty}. More forgiving than java.util.jar.Manifest, which drops a last line
 * without a newline: phone jars often have one. Handles CRLF / LF / CR, continuation lines (a line
 * starting with one space continues the previous value), blank lines between sections, and a UTF-8
 * byte order mark. The first value of a key wins (the main section comes first).
 */
public final class ManifestProperties {
    private final Map<String, String> props;

    private ManifestProperties(Map<String, String> props) {
        this.props = props;
    }

    public static ManifestProperties empty() {
        return new ManifestProperties(Collections.<String, String>emptyMap());
    }

    public static ManifestProperties read(InputStream in) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[4096];
        int n;
        while ((n = in.read(buf)) > 0) {
            out.write(buf, 0, n);
        }
        return parse(new String(out.toByteArray(), StandardCharsets.UTF_8));
    }

    public static ManifestProperties parse(String text) {
        if (text.startsWith("\uFEFF")) {
            text = text.substring(1);
        }
        Map<String, String> props = new LinkedHashMap<>();
        String[] lines = text.split("\r\n|\r|\n", -1);
        String key = null;
        StringBuilder value = null;
        for (String line : lines) {
            if (line.startsWith(" ") && key != null) {
                value.append(line.substring(1));
                continue;
            }
            if (key != null) {
                put(props, key, value.toString());
                key = null;
            }
            int colon = line.indexOf(':');
            if (colon <= 0) {
                continue; // blank line or junk
            }
            key = line.substring(0, colon).trim();
            String v = line.substring(colon + 1);
            if (v.startsWith(" ")) {
                v = v.substring(1);
            }
            value = new StringBuilder(v);
        }
        if (key != null) {
            put(props, key, value.toString());
        }
        return new ManifestProperties(props);
    }

    private static void put(Map<String, String> props, String key, String value) {
        if (!key.isEmpty() && !props.containsKey(key)) {
            props.put(key, value.trim());
        }
    }

    /** The value of {@code key}, or null. Keys match exactly, as MIDP asks (then ignoring case). */
    public String get(String key) {
        if (key == null) {
            return null;
        }
        String v = props.get(key);
        if (v != null) {
            return v;
        }
        for (Map.Entry<String, String> e : props.entrySet()) {
            if (e.getKey().equalsIgnoreCase(key)) {
                return e.getValue();
            }
        }
        return null;
    }

    public int size() {
        return props.size();
    }
}

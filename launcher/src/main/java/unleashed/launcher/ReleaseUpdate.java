package unleashed.launcher;

import javax.net.ssl.HttpsURLConnection;
import java.io.*;
import java.net.*;
import java.nio.ByteBuffer;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.*;
import java.util.concurrent.TimeUnit;
import java.util.function.IntConsumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * A fixed, public-only GitHub release protocol (docs/UPDATES.md). No account, game files, or Android
 * dependency. Each platform looks for its own asset in the same latest release: the Android app for
 * one {@link #APK} ("SonicUnleashed-&lt;versionCode&gt;.apk"), the PC version for one
 * {@link #PC_WINDOWS} zip ("SonicUnleashed-PC-Windows-x64-&lt;versionCode&gt;.zip").
 */
public final class ReleaseUpdate {
    public static final String REPOSITORY = "AI-Decomps-or-Ports/Java-Unleashed-Port";
    private static final String API = "https://api.github.com/repos/" + REPOSITORY + "/releases/latest";
    private static final Pattern TAG = Pattern.compile("[A-Za-z0-9][A-Za-z0-9._+\\-]{0,79}");
    private static final Pattern DIGEST = Pattern.compile("sha256:([0-9a-fA-F]{64})");
    static final long MAX_APK = 128L * 1024 * 1024;
    private static final int MAX_JSON = 1024 * 1024, MAX_NOTES = 16384;
    private static final int READ_TIMEOUT_MS = 10000;

    private ReleaseUpdate() {}

    public static final class Problem extends IOException {
        public Problem(String safeMessage) { super(safeMessage); }
    }

    /** Cooperatively cancelled by the UI; socket reads have their own finite timeout. */
    public static final class Task {
        private volatile boolean cancelled;
        private final long deadline = System.nanoTime() + TimeUnit.MINUTES.toNanos(4);
        public void cancel() { cancelled = true; }
        public boolean cancelled() { return cancelled || Thread.currentThread().isInterrupted(); }
        public void check() throws IOException {
            if (cancelled()) throw new InterruptedIOException("Cancelled");
            if (System.nanoTime() - deadline >= 0) throw new Problem("The update request timed out.");
        }
    }

    public static final class Release {
        public final String tag, notes, assetName;
        public final int versionCode;
        public final long size;
        private final byte[] sha256;
        private final URL url;

        private Release(String tag, String notes, String assetName, int versionCode, long size,
                        byte[] sha256, URL url) {
            this.tag = tag; this.notes = notes; this.assetName = assetName;
            this.versionCode = versionCode; this.size = size;
            this.sha256 = sha256.clone(); this.url = url;
        }
    }

    /** The latest release's Android APK. */
    public static Release latest(Task task) throws IOException {
        return latest(task, APK);
    }

    /** The latest release's asset of the given kind. */
    public static Release latest(Task task, Asset kind) throws IOException {
        return parse(latestJson(task), kind);
    }

    /** The latest release's metadata, as text (bounded, strict UTF-8). Parse it with {@link #parse} or {@link #news}. */
    public static String latestJson(Task task) throws IOException {
        HttpsURLConnection c = connect(new URL(API), false, task);
        try (InputStream in = c.getInputStream()) {
            byte[] bytes = readBounded(in, MAX_JSON, task);
            return StandardCharsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(bytes)).toString();
        } finally {
            c.disconnect();
        }
    }

    /** A release's tag and changelog, for a news panel (plain text, cleaned like the update notes). */
    public static final class News {
        public final String tag, notes;

        News(String tag, String notes) {
            this.tag = tag;
            this.notes = notes;
        }
    }

    /** The news of a stable public release (any assets); fails like {@link #parse} on anything malformed. */
    public static News news(String json) throws IOException {
        if (json.length() > MAX_JSON) throw new Problem("The release information is too large.");
        Map<?, ?> root = object(new Json(json).read());
        if (!Boolean.FALSE.equals(root.get("draft")) || !Boolean.FALSE.equals(root.get("prerelease")))
            throw new Problem("No stable public release is available.");
        String tag = string(root.get("tag_name"));
        if (!TAG.matcher(tag).matches()) throw new Problem("The release version tag is unsupported.");
        String notes = cleanNotes(string(root.get("body")));
        if (notes.trim().isEmpty()) throw new Problem("The release has no changelog.");
        return new News(tag, notes);
    }

    /**
     * Which asset of a release a platform takes: the assets it {@code considers} (exactly one may be
     * there), the name they must have (group 1: the positive decimal version code) and the size limit.
     */
    public static final class Asset {
        final String what, missing, several;
        final java.util.function.Predicate<String> considers;
        final Pattern name;
        final long max;

        Asset(String what, String missing, String several, java.util.function.Predicate<String> considers,
              Pattern name, long max) {
            this.what = what; this.missing = missing; this.several = several;
            this.considers = considers; this.name = name; this.max = max;
        }
    }

    /** The Android app: the one .apk of the release, "SonicUnleashed-<versionCode>.apk". */
    public static final Asset APK = new Asset("APK", "The release does not include an APK.",
            "The release contains more than one APK.", n -> n.toLowerCase(Locale.ROOT).endsWith(".apk"),
            Pattern.compile("SonicUnleashed-([1-9][0-9]{0,9})\\.apk"), MAX_APK);

    /** The PC version for Windows: "SonicUnleashed-PC-Windows-x64-<versionCode>.zip" (other assets are ignored). */
    public static final Asset PC_WINDOWS = new Asset("Windows download", "The release does not include the Windows download.",
            "The release contains more than one Windows download.",
            n -> n.toLowerCase(Locale.ROOT).startsWith("sonicunleashed-pc-windows-"),
            Pattern.compile("SonicUnleashed-PC-Windows-x64-([1-9][0-9]{0,9})\\.zip"), 512L * 1024 * 1024);

    /** The release's page on GitHub (for platforms that don't install in the app). */
    public static String releasePage(Release r) {
        return "https://github.com/" + REPOSITORY + "/releases/tag/" + r.tag;
    }

    /** Select one APK unambiguously; filenames carry the real Android versionCode. */
    static Release parse(String json) throws IOException {
        return parse(json, APK);
    }

    /** Select the platform's one asset unambiguously; its filename carries the real version code. */
    public static Release parse(String json, Asset kind) throws IOException {
        if (json.length() > MAX_JSON) throw new Problem("The release information is too large.");
        Map<?, ?> root = object(new Json(json).read());
        if (!Boolean.FALSE.equals(root.get("draft")) || !Boolean.FALSE.equals(root.get("prerelease")))
            throw new Problem("No stable public release is available.");
        String tag = string(root.get("tag_name"));
        if (!TAG.matcher(tag).matches()) throw new Problem("The release version tag is unsupported.");
        String notes = cleanNotes(string(root.get("body")));
        if (notes.trim().isEmpty()) throw new Problem("The release has no changelog.");
        if (!(root.get("assets") instanceof List<?>)) throw invalid();
        Map<?, ?> apk = null;
        for (Object entry : (List<?>) root.get("assets")) {
            Map<?, ?> asset = object(entry);
            String name = string(asset.get("name"));
            if (kind.considers.test(name)) {
                if (apk != null) throw new Problem(kind.several);
                apk = asset;
            }
        }
        if (apk == null) throw new Problem(kind.missing);
        String name = string(apk.get("name"));
        Matcher named = kind.name.matcher(name);
        if (!named.matches()) throw new Problem("The update " + kind.what + " has an unsupported name.");
        int code;
        try { code = Integer.parseInt(named.group(1)); }
        catch (NumberFormatException e) { throw new Problem("The update version code is invalid."); }
        if (code <= 0) throw new Problem("The update version code is invalid.");
        if (!"uploaded".equals(apk.get("state"))) throw new Problem("The update " + kind.what + " is not available.");
        Object sizeValue = apk.get("size");
        if (!(sizeValue instanceof Long) || (Long) sizeValue <= 0 || (Long) sizeValue > kind.max)
            throw new Problem("The update " + kind.what + " has an invalid size.");
        String digest = apk.get("digest") instanceof String ? (String) apk.get("digest") : "";
        Matcher hash = DIGEST.matcher(digest);
        if (!hash.matches()) throw new Problem("The release has no valid SHA-256 digest.");
        byte[] sha256 = new byte[32];
        for (int i = 0; i < sha256.length; i++) {
            sha256[i] = (byte) Integer.parseInt(hash.group(1).substring(i * 2, i * 2 + 2), 16);
        }

        // Derive the download address, never request an arbitrary URL from release metadata.
        String path = "/" + REPOSITORY + "/releases/download/" + tag + "/" + name;
        try {
            URI given = new URI(string(apk.get("browser_download_url")));
            if (!safeHttps(given) || !"github.com".equalsIgnoreCase(given.getHost())
                    || given.getRawQuery() != null || !path.equals(given.getPath()))
                throw new Problem("The release " + kind.what + " address is not valid.");
            URL download = new URI("https", "github.com", path, null).toURL();
            return new Release(tag, notes, name, code, (Long) sizeValue, sha256, download);
        } catch (URISyntaxException | IllegalArgumentException e) {
            throw new Problem("The release " + kind.what + " address is not valid.");
        }
    }

    private static Map<?, ?> object(Object v) throws IOException {
        if (!(v instanceof Map<?, ?>)) throw invalid();
        return (Map<?, ?>) v;
    }

    private static String string(Object v) throws IOException {
        if (!(v instanceof String)) throw invalid();
        return (String) v;
    }

    private static Problem invalid() { return new Problem("The release information is malformed."); }

    /** Plain text only, including Markdown characters: no rich text or untrusted links/actions. */
    private static String cleanNotes(String value) {
        StringBuilder s = new StringBuilder();
        boolean truncated = false;
        for (int i = 0; i < value.length();) {
            int cp = value.codePointAt(i);
            i += Character.charCount(cp);
            if (s.length() + Character.charCount(cp) > MAX_NOTES) { truncated = true; break; }
            if (cp == '\r') {
                if (i == value.length() || value.charAt(i) != '\n') s.append('\n');
            } else if (cp == '\t') {
                s.append(' ');
            } else if (cp == '\n' || (!Character.isISOControl(cp) && Character.getType(cp) != Character.FORMAT
                    && Character.getType(cp) != Character.SURROGATE)) {
                s.appendCodePoint(cp);
            }
        }
        if (truncated) s.append("\n[Changelog shortened by the launcher.]");
        return s.toString();
    }

    public static boolean newer(long installed, Release release) {
        return installed >= 0 && release.versionCode > installed;
    }

    /** Download a selected release into an app-private temporary file; delete all partial failures. */
    public static void download(Release release, File part, Task task, IntConsumer progress) throws IOException {
        boolean complete = false;
        HttpsURLConnection c = null;
        try {
            c = connect(release.url, true, task);
            long length = c.getContentLengthLong();
            if (length >= 0 && length != release.size) throw new Problem("The APK size does not match the release.");
            try (InputStream in = c.getInputStream(); FileOutputStream out = new FileOutputStream(part)) {
                copyAndVerify(in, out, release, task, progress);
            }
            task.check();
            complete = true;
        } finally {
            if (c != null) c.disconnect();
            if (!complete) part.delete();
        }
    }

    /** Also used to re-check the immutable selected file immediately before installer handoff. */
    public static void verifyFile(File file, Release release, Task task) throws IOException {
        if (!file.isFile() || file.length() != release.size) throw new Problem("The downloaded APK is missing or incomplete.");
        try (InputStream in = new FileInputStream(file)) {
            copyAndVerify(in, null, release, task, percent -> {});
        }
    }

    static void copyAndVerify(InputStream in, OutputStream out, Release release, Task task, IntConsumer progress)
            throws IOException {
        MessageDigest sha = sha256();
        byte[] buf = new byte[32768];
        long count = 0;
        int previous = -1;
        while (true) {
            task.check();
            int n = in.read(buf);
            if (n < 0) break;
            if (n == 0) continue;
            count += n;
            if (count > release.size || count > MAX_APK) throw new Problem("The APK exceeds its declared size.");
            sha.update(buf, 0, n);
            if (out != null) out.write(buf, 0, n);
            int percent = (int) (count * 100 / release.size);
            if (percent != previous) { previous = percent; progress.accept(percent); }
        }
        task.check();
        if (count != release.size) throw new Problem("The downloaded APK is incomplete.");
        if (!MessageDigest.isEqual(release.sha256, sha.digest())) throw new Problem("The APK SHA-256 check failed.");
    }

    /** Require exact package, strictly greater and advertised versionCode, and the current signer set. */
    public static void verifyCandidate(String installedPackage, long installedCode, byte[][] installedSigners,
                                String candidatePackage, long candidateCode, byte[][] candidateSigners,
                                Release release) throws IOException {
        if (installedPackage == null || !installedPackage.equals(candidatePackage))
            throw new Problem("The APK belongs to a different app.");
        if (!newer(installedCode, release) || candidateCode <= installedCode || candidateCode != release.versionCode)
            throw new Problem("The APK version code is not the advertised newer version.");
        if (!sameSigners(installedSigners, candidateSigners))
            throw new Problem("The APK signing certificates differ. No in-app update is possible with this key.");
    }

    /** Order does not matter. Missing or duplicated signer entries fail closed; no rotation accepted. */
    static boolean sameSigners(byte[][] a, byte[][] b) {
        Set<String> aa = signerSet(a), bb = signerSet(b);
        return aa != null && bb != null && aa.equals(bb);
    }

    private static Set<String> signerSet(byte[][] signers) {
        if (signers == null || signers.length == 0) return null;
        Set<String> result = new HashSet<>();
        for (byte[] cert : signers) {
            if (cert == null || cert.length == 0 || !result.add(hexDigest(sha256().digest(cert))))
                return null;
        }
        return result;
    }

    private static String hexDigest(byte[] bytes) {
        final char[] alphabet = "0123456789abcdef".toCharArray();
        char[] chars = new char[bytes.length * 2];
        for (int i = 0; i < bytes.length; i++) {
            chars[i * 2] = alphabet[(bytes[i] & 255) >>> 4];
            chars[i * 2 + 1] = alphabet[bytes[i] & 15];
        }
        return new String(chars);
    }

    private static MessageDigest sha256() {
        try { return MessageDigest.getInstance("SHA-256"); }
        catch (NoSuchAlgorithmException e) { throw new AssertionError(e); }
    }

    private static byte[] readBounded(InputStream in, int limit, Task task) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] b = new byte[8192];
        while (true) {
            task.check();
            int n = in.read(b);
            if (n < 0) break;
            if (out.size() > limit - n) throw new Problem("The release information is too large.");
            out.write(b, 0, n);
        }
        task.check();
        return out.toByteArray();
    }

    private static boolean safeHttps(URI uri) {
        return "https".equalsIgnoreCase(uri.getScheme()) && uri.getHost() != null
                && !uri.isOpaque() && uri.getRawUserInfo() == null && uri.getRawFragment() == null
                && (uri.getPort() == -1 || uri.getPort() == 443);
    }

    /** Only the fixed GitHub download entrypoint may redirect, and only to exact release CDN hosts. */
    static boolean trustedAssetRedirect(URI uri) {
        if (!safeHttps(uri)) return false;
        String host = uri.getHost().toLowerCase(Locale.ROOT);
        return host.equals("release-assets.githubusercontent.com") || host.equals("objects.githubusercontent.com")
                || host.equals("github-releases.githubusercontent.com");
    }

    private static HttpsURLConnection connect(URL url, boolean download, Task task) throws IOException {
        for (int redirects = 0; redirects <= 3; redirects++) {
            task.check();
            HttpsURLConnection c = (HttpsURLConnection) url.openConnection();
            c.setInstanceFollowRedirects(false);
            c.setConnectTimeout(READ_TIMEOUT_MS);
            c.setReadTimeout(READ_TIMEOUT_MS);
            c.setUseCaches(false);
            c.setRequestProperty("User-Agent", "Unleashed-Launcher-Updater/1");
            c.setRequestProperty("Accept", download ? "application/octet-stream" : "application/vnd.github+json");
            c.setRequestProperty("Accept-Encoding", "identity");
            boolean success = false;
            try {
                int status = c.getResponseCode();
                if (status == 200) {
                    task.check();
                    success = true;
                    return c;
                }
                if (status == 301 || status == 302 || status == 303 || status == 307 || status == 308) {
                    String location = c.getHeaderField("Location");
                    if (!download || location == null || redirects == 3)
                        throw new Problem("GitHub returned an unsupported redirect.");
                    try {
                        URI next = url.toURI().resolve(location);
                        if (!trustedAssetRedirect(next)) throw new Problem("GitHub returned an untrusted download address.");
                        url = next.toURL();
                    } catch (URISyntaxException | IllegalArgumentException e) {
                        throw new Problem("GitHub returned an invalid download address.");
                    }
                    continue;
                }
                if (status == 404) throw new Problem("No public update is available.");
                if (status == 403 || status == 429) throw new Problem("GitHub refused or rate-limited the update request. Try later.");
                throw new Problem("GitHub is unavailable. Try again later.");
            } finally {
                if (!success) c.disconnect();
            }
        }
        throw new Problem("Too many download redirects.");
    }

    /** Minimal bounded, duplicate-rejecting JSON parser: Android and local JDK use the same parser. */
    private static final class Json {
        final String input;
        int at;
        Json(String input) { this.input = input; }
        Object read() throws IOException {
            Object v = value(0);
            space();
            if (at != input.length()) throw invalid();
            return v;
        }
        void space() {
            while (at < input.length() && " \r\n\t".indexOf(input.charAt(at)) >= 0) at++;
        }
        boolean accept(char c) {
            space();
            if (at < input.length() && input.charAt(at) == c) { at++; return true; }
            return false;
        }
        void need(char c) throws IOException { if (!accept(c)) throw invalid(); }
        Object value(int depth) throws IOException {
            if (depth > 32) throw invalid();
            space();
            if (at == input.length()) throw invalid();
            char c = input.charAt(at);
            if (c == '{') {
                at++;
                Map<String,Object> map = new HashMap<>();
                if (!accept('}')) {
                    do {
                        space();
                        String key = str();
                        if (map.containsKey(key)) throw invalid();
                        need(':');
                        map.put(key, value(depth + 1));
                    } while (accept(','));
                    need('}');
                }
                return map;
            }
            if (c == '[') {
                at++;
                List<Object> list = new ArrayList<>();
                if (!accept(']')) {
                    do { list.add(value(depth + 1)); } while (accept(','));
                    need(']');
                }
                return list;
            }
            if (c == '"') return str();
            if (input.startsWith("true", at)) { at += 4; return Boolean.TRUE; }
            if (input.startsWith("false", at)) { at += 5; return Boolean.FALSE; }
            if (input.startsWith("null", at)) { at += 4; return null; }
            return number();
        }
        String str() throws IOException {
            if (at == input.length() || input.charAt(at++) != '"') throw invalid();
            StringBuilder s = new StringBuilder();
            while (at < input.length()) {
                char c = input.charAt(at++);
                if (c == '"') return s.toString();
                if (c < 32) throw invalid();
                if (c != '\\') { s.append(c); continue; }
                if (at == input.length()) throw invalid();
                switch (input.charAt(at++)) {
                    case '"': s.append('"'); break;
                    case '\\': s.append('\\'); break;
                    case '/': s.append('/'); break;
                    case 'b': s.append('\b'); break;
                    case 'f': s.append('\f'); break;
                    case 'n': s.append('\n'); break;
                    case 'r': s.append('\r'); break;
                    case 't': s.append('\t'); break;
                    case 'u':
                        if (at + 4 > input.length()) throw invalid();
                        int ch = 0;
                        for (int i = 0; i < 4; i++) {
                            int x = hex(input.charAt(at++));
                            if (x < 0) throw invalid();
                            ch = (ch << 4) | x;
                        }
                        s.append((char) ch);
                        break;
                    default: throw invalid();
                }
            }
            throw invalid();
        }
        private static int hex(char c) {
            if (c >= '0' && c <= '9') return c - '0';
            if (c >= 'a' && c <= 'f') return c - 'a' + 10;
            if (c >= 'A' && c <= 'F') return c - 'A' + 10;
            return -1;
        }
        private boolean digit() { return at < input.length() && input.charAt(at) >= '0' && input.charAt(at) <= '9'; }
        private void digits() throws IOException {
            if (!digit()) throw invalid();
            do { at++; } while (digit());
        }
        private Object number() throws IOException {
            int start = at;
            if (at < input.length() && input.charAt(at) == '-') at++;
            if (at < input.length() && input.charAt(at) == '0') at++;
            else digits();
            boolean integral = true;
            if (at < input.length() && input.charAt(at) == '.') {
                at++; digits(); integral = false;
            }
            if (at < input.length() && (input.charAt(at) == 'e' || input.charAt(at) == 'E')) {
                at++;
                if (at < input.length() && (input.charAt(at) == '+' || input.charAt(at) == '-')) at++;
                digits(); integral = false;
            }
            String token = input.substring(start, at);
            try {
                if (integral) return Long.valueOf(token);
                double d = Double.parseDouble(token);
                if (Double.isNaN(d) || Double.isInfinite(d)) throw invalid();
                return d;
            } catch (NumberFormatException e) { throw invalid(); }
        }
    }
}

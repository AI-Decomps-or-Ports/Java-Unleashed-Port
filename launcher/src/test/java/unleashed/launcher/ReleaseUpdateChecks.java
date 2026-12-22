package unleashed.launcher;

import java.io.*;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.security.MessageDigest;
import java.util.Arrays;

/** Network-free, synthetic fixtures; runnable on a standalone Java 17+ JDK. */
final class ReleaseUpdateChecks {
    private static final byte[] PAYLOAD = "synthetic test bytes, not an APK".getBytes(StandardCharsets.UTF_8);
    private static final String NAME = "SonicUnleashed-42.apk";
    private static final String URL = "https://github.com/" + ReleaseUpdate.REPOSITORY + "/releases/download/v0.42/" + NAME;
    private static final String SHA = "sha256:" + digest(PAYLOAD);

    private static String digest(byte[] bytes) {
        try {
            StringBuilder text = new StringBuilder();
            for (byte b : MessageDigest.getInstance("SHA-256").digest(bytes)) text.append(String.format("%02x", b & 255));
            return text.toString();
        } catch (Exception e) { throw new AssertionError(e); }
    }

    private static String asset() {
        return "{\"name\":\"" + NAME + "\",\"state\":\"uploaded\",\"size\":" + PAYLOAD.length
                + ",\"browser_download_url\":\"" + URL + "\",\"digest\":\"" + SHA + "\"}";
    }

    private static String release(String assets) {
        return "{\"draft\":false,\"prerelease\":false,\"tag_name\":\"v0.42\","
                + "\"body\":\"Fixed a test case.\\nSecond entry.\",\"assets\":[" + assets + "]}";
    }

    private static String pcAsset(String name) {
        return "{\"name\":\"" + name + "\",\"state\":\"uploaded\",\"size\":" + PAYLOAD.length
                + ",\"browser_download_url\":\"https://github.com/" + ReleaseUpdate.REPOSITORY
                + "/releases/download/v0.42/" + name + "\",\"digest\":\"" + SHA + "\"}";
    }

    /** The PC takes its own zip from the same release; the Android selection is unchanged by it. */
    static void pcAssets() throws Exception {
        String zip = "SonicUnleashed-PC-Windows-x64-7.zip";
        String both = release(asset() + "," + pcAsset(zip) + ",{\"name\":\"SonicUnleashed-PC-macOS-7.zip\"}");
        ReleaseUpdate.Release pc = ReleaseUpdate.parse(both, ReleaseUpdate.PC_WINDOWS);
        require(pc.versionCode == 7 && pc.assetName.equals(zip) && pc.size == PAYLOAD.length);
        require(ReleaseUpdate.releasePage(pc).equals("https://github.com/" + ReleaseUpdate.REPOSITORY + "/releases/tag/v0.42"));
        require(ReleaseUpdate.parse(both).versionCode == 42); // Android still finds its one APK
        fail(() -> ReleaseUpdate.parse(release(asset()), ReleaseUpdate.PC_WINDOWS)); // no Windows zip
        fail(() -> ReleaseUpdate.parse(release(pcAsset(zip) + "," + pcAsset("SonicUnleashed-PC-Windows-x64-8.zip")),
                ReleaseUpdate.PC_WINDOWS)); // two
        for (String bad : new String[] {"SonicUnleashed-PC-Windows-x64-07.zip", "SonicUnleashed-PC-Windows-x64-0.zip",
                "SonicUnleashed-PC-Windows-7.zip", "SonicUnleashed-PC-Windows-x64-7.exe"}) {
            fail(() -> ReleaseUpdate.parse(release(pcAsset(bad)), ReleaseUpdate.PC_WINDOWS));
        }
        fail(() -> ReleaseUpdate.parse(release(pcAsset(zip)).replace(SHA, "sha256:bad"), ReleaseUpdate.PC_WINDOWS));
        // the news panel reads the notes of any stable release, with or without a Windows zip
        ReleaseUpdate.News n = ReleaseUpdate.news(release(asset()));
        require(n.tag.equals("v0.42") && n.notes.equals("Fixed a test case.\nSecond entry."));
        fail(() -> ReleaseUpdate.news(release("").replace("\"draft\":false", "\"draft\":true")));
        fail(() -> ReleaseUpdate.news(release("").replace("Fixed a test case.\\nSecond entry.", " ")));
        require(ReleaseUpdate.news(release("").replace("Fixed a test case.", "a\\u0007b")).notes.startsWith("ab"));
    }

    interface Action { void run() throws Exception; }

    private static void fail(Action action) throws Exception {
        try { action.run(); }
        catch (IOException expected) { return; }
        throw new AssertionError("Expected an IOException");
    }

    private static void require(boolean value) {
        if (!value) throw new AssertionError("Assertion failed");
    }

    static void metadata() throws Exception {
        String json = release("{\"name\":\"release-notes.txt\"}," + asset());
        ReleaseUpdate.Release good = ReleaseUpdate.parse(json);
        require(good.versionCode == 42 && good.tag.equals("v0.42") && good.size == PAYLOAD.length);
        require(good.assetName.equals(NAME) && good.notes.equals("Fixed a test case.\nSecond entry."));
        require(ReleaseUpdate.newer(41, good) && !ReleaseUpdate.newer(42, good)
                && !ReleaseUpdate.newer(43, good) && !ReleaseUpdate.newer(-1, good));

        fail(() -> ReleaseUpdate.parse("{"));
        fail(() -> ReleaseUpdate.parse(json + " trailing"));
        fail(() -> ReleaseUpdate.parse(json.replace("\"draft\":false", "\"draft\":false,\"draft\":false")));
        fail(() -> ReleaseUpdate.parse(json.replace("\"name\":\"" + NAME + "\"", "\"name\":\"" + NAME + "\",\"name\":\"" + NAME + "\"")));
        fail(() -> ReleaseUpdate.parse(json.replace("\"draft\":false", "\"draft\":true")));
        fail(() -> ReleaseUpdate.parse(json.replace("\"prerelease\":false", "\"prerelease\":true")));
        fail(() -> ReleaseUpdate.parse(json.replace("v0.42", "../other")));
        fail(() -> ReleaseUpdate.parse(json.replace("Fixed a test case.\\nSecond entry.", "   ")));
        fail(() -> ReleaseUpdate.parse(release("")));
        fail(() -> ReleaseUpdate.parse(release(asset() + "," + asset())));
        fail(() -> ReleaseUpdate.parse(release(asset() + ",{\"name\":\"alternate.APK\"}")));
        for (String name : new String[]{"other.apk", "SonicUnleashed-0.apk", "SonicUnleashed-042.apk",
                "SonicUnleashed-2147483648.apk", "SonicUnleashed-42.APK"}) {
            fail(() -> ReleaseUpdate.parse(json.replace(NAME, name)));
        }
        fail(() -> ReleaseUpdate.parse(json.replace("\"state\":\"uploaded\"", "\"state\":\"open\"")));
        for (String size : new String[]{"0", "-1", "134217729", "1.0", "\"1\""}) {
            fail(() -> ReleaseUpdate.parse(json.replace("\"size\":" + PAYLOAD.length, "\"size\":" + size)));
        }
        fail(() -> ReleaseUpdate.parse(json.replace(",\"digest\":\"" + SHA + "\"", "")));
        fail(() -> ReleaseUpdate.parse(json.replace(SHA, "sha256:bad")));
        fail(() -> ReleaseUpdate.parse(json.replace(SHA, "md5:" + SHA.substring(7))));
        for (String url : new String[]{"http://github.com/path", "https://github.com.evil.example/path",
                URL + "?anything=1", URL + "#fragment", URL.replace("github.com", "user@github.com"),
                URL.replace("github.com", "github.com:444"), URL.replace("v0.42", "v0.43")}) {
            fail(() -> ReleaseUpdate.parse(json.replace(URL, url)));
        }
        fail(() -> ReleaseUpdate.parse(json.substring(0, json.length()-1) + ",\"nested\":"
                + "[".repeat(34) + "0" + "]".repeat(34) + "}"));
        ReleaseUpdate.Release sanitized = ReleaseUpdate.parse(json.replace(
                "Fixed a test case.\\nSecond entry.", "a\\u202Eb\\u0000c\\td"));
        require(sanitized.notes.equals("abc d"));
        require(ReleaseUpdate.parse(json.replace("Fixed a test case.\\nSecond entry.", "a".repeat(20000)))
                .notes.endsWith("[Changelog shortened by the launcher.]"));
    }

    static void downloadChecks() throws Exception {
        ReleaseUpdate.Release selected = ReleaseUpdate.parse(release(asset()));
        ByteArrayOutputStream result = new ByteArrayOutputStream();
        int[] last = {-1};
        ReleaseUpdate.copyAndVerify(new ByteArrayInputStream(PAYLOAD), result, selected,
                new ReleaseUpdate.Task(), percent -> { require(percent >= last[0] && percent <= 100); last[0] = percent; });
        require(Arrays.equals(PAYLOAD, result.toByteArray()) && last[0] == 100);

        byte[] wrong = PAYLOAD.clone();
        wrong[0] ^= 1;
        for (byte[] bytes : new byte[][]{wrong, Arrays.copyOf(PAYLOAD, PAYLOAD.length - 1), Arrays.copyOf(PAYLOAD, PAYLOAD.length + 1)}) {
            fail(() -> ReleaseUpdate.copyAndVerify(new ByteArrayInputStream(bytes), null, selected,
                    new ReleaseUpdate.Task(), percent -> {}));
        }
        ReleaseUpdate.Task before = new ReleaseUpdate.Task();
        before.cancel();
        fail(() -> ReleaseUpdate.copyAndVerify(new ByteArrayInputStream(PAYLOAD), null, selected, before, percent -> {}));
        ReleaseUpdate.Task during = new ReleaseUpdate.Task();
        fail(() -> ReleaseUpdate.copyAndVerify(new ByteArrayInputStream(PAYLOAD), null, selected, during,
                percent -> during.cancel()));
        require(during.cancelled());

        // A later tampering with the staged bytes must fail the pre-install re-check.
        File f = Files.createTempFile("synthetic-release-test-", ".bin").toFile();
        try {
            Files.write(f.toPath(), PAYLOAD);
            ReleaseUpdate.verifyFile(f, selected, new ReleaseUpdate.Task());
            Files.write(f.toPath(), wrong);
            fail(() -> ReleaseUpdate.verifyFile(f, selected, new ReleaseUpdate.Task()));
            Files.write(f.toPath(), new byte[0]);
            fail(() -> ReleaseUpdate.verifyFile(f, selected, new ReleaseUpdate.Task()));
        } finally { Files.deleteIfExists(f.toPath()); }
    }

    static void packageChecks() throws Exception {
        ReleaseUpdate.Release selected = ReleaseUpdate.parse(release(asset()));
        byte[] a = {1, 2}, b = {3, 4};
        byte[][] old = {a, b}, reorder = {b, a};
        require(ReleaseUpdate.sameSigners(old, reorder));
        require(!ReleaseUpdate.sameSigners(old, null));
        require(!ReleaseUpdate.sameSigners(old, new byte[0][]));
        require(!ReleaseUpdate.sameSigners(old, new byte[][]{a}));
        require(!ReleaseUpdate.sameSigners(old, new byte[][]{a, b, new byte[]{5}}));
        require(!ReleaseUpdate.sameSigners(old, new byte[][]{a, a}));
        require(!ReleaseUpdate.sameSigners(new byte[][]{a, a}, new byte[][]{a, a}));
        require(!ReleaseUpdate.sameSigners(old, new byte[][]{a, null}));
        require(!ReleaseUpdate.sameSigners(old, new byte[][]{a, new byte[0]}));
        ReleaseUpdate.verifyCandidate("test.application", 41, old, "test.application", 42, reorder, selected);
        fail(() -> ReleaseUpdate.verifyCandidate("test.application", 41, old, "other.application", 42, reorder, selected));
        fail(() -> ReleaseUpdate.verifyCandidate("test.application", 42, old, "test.application", 42, reorder, selected));
        fail(() -> ReleaseUpdate.verifyCandidate("test.application", 41, old, "test.application", 43, reorder, selected));
        fail(() -> ReleaseUpdate.verifyCandidate("test.application", 41, old, "test.application", 42, new byte[][]{b}, selected));
    }

    static void redirects() throws Exception {
        for (String u : new String[]{"https://release-assets.githubusercontent.com/path?signature=test",
                "https://objects.githubusercontent.com/path", "https://github-releases.githubusercontent.com/path"}) {
            require(ReleaseUpdate.trustedAssetRedirect(new URI(u)));
        }
        for (String u : new String[]{"http://objects.githubusercontent.com/path", "https://github.com/path",
                "https://objects.githubusercontent.com.evil.example/path", "https://x@objects.githubusercontent.com/path",
                "https://objects.githubusercontent.com:444/path", "https://objects.githubusercontent.com/path#fragment",
                "//objects.githubusercontent.com/path", "file:/objects"}) {
            require(!ReleaseUpdate.trustedAssetRedirect(new URI(u)));
        }
    }

    public static void main(String[] args) throws Exception {
        metadata(); downloadChecks(); packageChecks(); redirects();
        System.out.println("All synthetic release validation checks passed.");
    }
}

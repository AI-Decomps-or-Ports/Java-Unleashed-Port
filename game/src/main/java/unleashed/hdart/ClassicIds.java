package unleashed.hdart;

/**
 * Checksums of the sprite payloads of the v1.2.9 jar (SHA-1 0e42b102...), so a sprite can be
 * recognised by its bytes whichever loader reads it. Only CRC32s and sizes: no game data.
 * Regenerate with "desktop hd-art --classic-ids" if the supported jar ever changes.
 */
final class ClassicIds {
    private ClassicIds() {}

    /** {crc32, size, pack, entry} */
    private static final int[][] IDS = {
        {0xd8dd7d70, 7131, 2, 0},
        {0x588df1fa, 7237, 5, 0},
        {0xbf9b1eec, 21309, 5, 1},
        {0xfa259cc2, 7917, 5, 2},
        {0x1214960d, 5637, 5, 3},
        {0x1678ef66, 14800, 7, 0},
        {0xb619f733, 6420, 7, 1},
        {0x4124785a, 923, 7, 3},
        {0xf061e9af, 5827, 7, 4},
        {0xd0aa566a, 1749, 7, 5},
        {0x85222b9d, 2802, 7, 6},
        {0xd960d6cb, 4003, 7, 7},
        {0xa456ea1a, 1492, 7, 8},
        {0x0bec7f9e, 1989, 7, 10},
        {0x4f565843, 7455, 7, 11},
        {0xe1ddf5e5, 2146, 7, 12},
        {0x87cc3c69, 2751, 7, 13},
        {0xa5af2f96, 16641, 7, 14},
        {0x2f0fc964, 3065, 7, 15},
        {0x32aad3cf, 2066, 7, 17},
        {0x6cbc2459, 32569, 7, 19},
        {0x271c9cf8, 1911, 7, 20},
        {0x508efad4, 1794, 7, 21},
        {0xec98550e, 3252, 7, 22},
        {0x67ce54a0, 2098, 7, 24},
        {0xc8fb7443, 80, 7, 25},
        {0x9cdb167c, 2586, 7, 26},
        {0xf9b3c67a, 644, 7, 27},
        {0x4db4acd8, 4523, 7, 28},
        {0x658ed026, 75, 7, 29},
        {0x72b8b54d, 21822, 7, 30},
        {0x3faf6dbf, 2060, 7, 34},
        {0x7a95668b, 812, 7, 35},
        {0x763d3fa1, 285, 7, 36},
        {0x35dcc3fc, 2290, 7, 37},
        {0xe713f681, 2288, 7, 38},
        {0xf185e6a5, 2244, 7, 39},
        {0xa3fb539d, 986, 7, 40},
        {0x28b28bbe, 642, 7, 41},
        {0xd1e8d015, 1438, 8, 0},
        {0xbd1b0551, 11597, 8, 1},
        {0xd15f1684, 523, 9, 0},
        {0x7570ff14, 16159, 9, 1},
        {0x6378249b, 3032, 10, 0},
        {0xe4ae1be6, 12014, 10, 1},
        {0xb32dd2ed, 12154, 11, 0},
        {0x8ccb147d, 16881, 11, 1},
    };

    /** "pack/entry" of the v1.2.9 sprite with this payload checksum and size, or null. */
    static String find(int crc, int size) {
        for (int[] r : IDS) {
            if (r[0] == crc && r[1] == size) {
                return r[2] + "/" + r[3];
            }
        }
        return null;
    }
}

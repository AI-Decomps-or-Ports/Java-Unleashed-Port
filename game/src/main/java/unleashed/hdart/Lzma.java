package unleashed.hdart;

import java.io.IOException;
import java.util.Arrays;

/**
 * A small LZMA decoder for the "LZMA alone" streams the 240x320 build (v1.2.5) wraps its pack
 * entries in: 1 property byte (lc/lp/pb), a 4-byte dictionary size, an 8-byte unpacked size
 * (little-endian; all ones = unknown, then an end marker), then the range-coded data. Written for
 * this port from the published LZMA algorithm; whole-buffer only (pack entries are small).
 */
public final class Lzma {
    private Lzma() {}

    /** Biggest unpacked entry accepted (the 240x320 jar's biggest is about 165 KB). */
    public static final int MAX_SIZE = 16 << 20;
    private static final int NUM_STATES = 12;
    private static final int END_POS_MODEL_INDEX = 14;
    private static final int NUM_FULL_DISTANCES = 128;
    private static final int NUM_ALIGN_BITS = 4;

    /** True if {@code data} at {@code off} starts like the build's LZMA entries (properties 0x5D). */
    public static boolean looksLikeLzma(byte[] data, int off) {
        return data.length - off >= 13 && (data[off] & 0xFF) == 0x5D;
    }

    /** Decodes the LZMA-alone stream in {@code data[off..]}. */
    public static byte[] decode(byte[] data, int off) throws IOException {
        if (data.length - off < 13) {
            throw new IOException("LZMA header truncated");
        }
        int props = data[off] & 0xFF;
        if (props >= 9 * 5 * 5) {
            throw new IOException("bad LZMA properties " + props);
        }
        int lc = props % 9;
        int lp = (props / 9) % 5;
        int pb = props / 45;
        long size = 0;
        boolean known = false;
        for (int i = 0; i < 8; i++) {
            int b = data[off + 5 + i] & 0xFF;
            if (b != 0xFF) {
                known = true;
            }
            size |= (long) b << (8 * i);
        }
        if (!known) {
            size = -1;
        } else if (size > MAX_SIZE) {
            throw new IOException("LZMA entry too large: " + size + " bytes");
        }
        return new Decoder(data, off + 13, lc, lp, pb).run(size);
    }

    private static void init(short[] p) {
        Arrays.fill(p, (short) 1024);
    }

    private static final class Decoder {
        private final byte[] in;
        private int inPos;
        private int range = -1;
        private int code;
        private final int lc, lp, pb;
        private byte[] out = new byte[1 << 16];
        private int outPos;

        private final short[] isMatch = new short[NUM_STATES << 4];
        private final short[] isRep = new short[NUM_STATES];
        private final short[] isRepG0 = new short[NUM_STATES];
        private final short[] isRepG1 = new short[NUM_STATES];
        private final short[] isRepG2 = new short[NUM_STATES];
        private final short[] isRep0Long = new short[NUM_STATES << 4];
        private final short[][] posSlot = new short[4][1 << 6];
        private final short[] posDecoders = new short[1 + NUM_FULL_DISTANCES - END_POS_MODEL_INDEX];
        private final short[] align = new short[1 << NUM_ALIGN_BITS];
        private final short[] literal;
        private final Len lenDecoder = new Len();
        private final Len repLenDecoder = new Len();

        Decoder(byte[] in, int pos, int lc, int lp, int pb) throws IOException {
            this.in = in;
            this.inPos = pos;
            this.lc = lc;
            this.lp = lp;
            this.pb = pb;
            literal = new short[0x300 << (lc + lp)];
            init(isMatch); init(isRep); init(isRepG0); init(isRepG1); init(isRepG2); init(isRep0Long);
            for (short[] p : posSlot) {
                init(p);
            }
            init(posDecoders); init(align); init(literal);
            next(); // first byte of the range coder is always 0
            for (int i = 0; i < 4; i++) {
                code = code << 8 | next();
            }
        }

        private int next() throws IOException {
            if (inPos >= in.length) {
                throw new IOException("LZMA data truncated");
            }
            return in[inPos++] & 0xFF;
        }

        private void normalize() throws IOException {
            if ((range & 0xFF000000) == 0) {
                range <<= 8;
                code = code << 8 | next();
            }
        }

        private int bit(short[] probs, int i) throws IOException {
            int p = probs[i];
            int bound = (range >>> 11) * p;
            int r;
            if (Integer.compareUnsigned(code, bound) < 0) {
                range = bound;
                probs[i] = (short) (p + ((2048 - p) >>> 5));
                r = 0;
            } else {
                range -= bound;
                code -= bound;
                probs[i] = (short) (p - (p >>> 5));
                r = 1;
            }
            normalize();
            return r;
        }

        private int direct(int count) throws IOException {
            int result = 0;
            for (; count > 0; count--) {
                range >>>= 1;
                int b = Integer.compareUnsigned(code, range) >= 0 ? 1 : 0;
                if (b != 0) {
                    code -= range;
                }
                result = result << 1 | b;
                normalize();
            }
            return result;
        }

        private int tree(short[] probs, int base, int bits) throws IOException {
            int m = 1;
            for (int i = 0; i < bits; i++) {
                m = (m << 1) + bit(probs, base + m);
            }
            return m - (1 << bits);
        }

        private int reverseTree(short[] probs, int base, int bits) throws IOException {
            int m = 1, sym = 0;
            for (int i = 0; i < bits; i++) {
                int b = bit(probs, base + m);
                m = (m << 1) + b;
                sym |= b << i;
            }
            return sym;
        }

        private final class Len {
            final short[] choice = new short[2];
            final short[] low = new short[16 << 3];
            final short[] mid = new short[16 << 3];
            final short[] high = new short[256];

            Len() {
                init(choice); init(low); init(mid); init(high);
            }

            int decode(int posState) throws IOException {
                if (bit(choice, 0) == 0) {
                    return tree(low, posState << 3, 3);
                }
                if (bit(choice, 1) == 0) {
                    return 8 + tree(mid, posState << 3, 3);
                }
                return 16 + tree(high, 0, 8);
            }
        }

        private void put(byte b) throws IOException {
            if (outPos == out.length) {
                if (out.length >= MAX_SIZE) {
                    throw new IOException("LZMA entry too large (over " + MAX_SIZE + " bytes)");
                }
                out = Arrays.copyOf(out, Math.min(MAX_SIZE, out.length * 2));
            }
            out[outPos++] = b;
        }

        byte[] run(long size) throws IOException {
            if (size >= 0) {
                out = new byte[(int) Math.max(size, 1)];
            }
            int state = 0;
            int rep0 = 0, rep1 = 0, rep2 = 0, rep3 = 0;
            int pbMask = (1 << pb) - 1;
            int lpMask = (1 << lp) - 1;
            while (size < 0 || outPos < size) {
                int posState = outPos & pbMask;
                if (bit(isMatch, (state << 4) + posState) == 0) {
                    int prev = outPos > 0 ? out[outPos - 1] & 0xFF : 0;
                    int base = 0x300 * (((outPos & lpMask) << lc) + (prev >>> (8 - lc)));
                    int sym = 1;
                    if (state >= 7) {
                        int matchByte = out[outPos - rep0 - 1] & 0xFF;
                        do {
                            int matchBit = (matchByte >>> 7) & 1;
                            matchByte <<= 1;
                            int b = bit(literal, base + ((1 + matchBit) << 8) + sym);
                            sym = sym << 1 | b;
                            if (matchBit != b) {
                                break;
                            }
                        } while (sym < 0x100);
                    }
                    while (sym < 0x100) {
                        sym = sym << 1 | bit(literal, base + sym);
                    }
                    put((byte) sym);
                    state = state < 4 ? 0 : (state < 10 ? state - 3 : state - 6);
                    continue;
                }
                int len;
                if (bit(isRep, state) != 0) {
                    if (outPos == 0) {
                        throw new IOException("LZMA rep match at start");
                    }
                    if (bit(isRepG0, state) == 0) {
                        if (bit(isRep0Long, (state << 4) + posState) == 0) {
                            state = state < 7 ? 9 : 11;
                            put(out[outPos - rep0 - 1]);
                            continue;
                        }
                    } else {
                        int dist;
                        if (bit(isRepG1, state) == 0) {
                            dist = rep1;
                        } else {
                            if (bit(isRepG2, state) == 0) {
                                dist = rep2;
                            } else {
                                dist = rep3;
                                rep3 = rep2;
                            }
                            rep2 = rep1;
                        }
                        rep1 = rep0;
                        rep0 = dist;
                    }
                    len = repLenDecoder.decode(posState);
                    state = state < 7 ? 8 : 11;
                } else {
                    rep3 = rep2;
                    rep2 = rep1;
                    rep1 = rep0;
                    len = lenDecoder.decode(posState);
                    state = state < 7 ? 7 : 10;
                    int slot = tree(posSlot[Math.min(len, 3)], 0, 6);
                    if (slot >= 4) {
                        int numDirect = (slot >>> 1) - 1;
                        rep0 = (2 | (slot & 1)) << numDirect;
                        if (slot < END_POS_MODEL_INDEX) {
                            rep0 += reverseTree(posDecoders, rep0 - slot - 1, numDirect);
                        } else {
                            rep0 += direct(numDirect - NUM_ALIGN_BITS) << NUM_ALIGN_BITS;
                            rep0 += reverseTree(align, 0, NUM_ALIGN_BITS);
                            if (rep0 == -1) {
                                break; // end marker
                            }
                        }
                    } else {
                        rep0 = slot;
                    }
                    if (rep0 < 0 || rep0 >= outPos) {
                        throw new IOException("LZMA distance out of range");
                    }
                }
                len += 2;
                for (; len > 0 && (size < 0 || outPos < size); len--) {
                    put(out[outPos - rep0 - 1]);
                }
            }
            return outPos == out.length ? out : Arrays.copyOf(out, outPos);
        }
    }
}

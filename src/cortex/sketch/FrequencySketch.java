package cortex.sketch;

import java.util.Arrays;

/**
 * FrequencySketch — Zero-allocation 4-bit Count-Min Sketch for CORTEX metric tracking.
 *
 * <p>Tracks frequency of failure codes, endpoints, and latency buckets over rolling
 * time windows with packed nibbles (2 counters per byte) and single-pass aging.</p>
 */
public final class FrequencySketch {

    private static final int DEPTH = 4;
    private static final int MAX_COUNT = 15;

    private final int width;
    private final int mask;
    private final byte[] table; // 4-bit counters, 2 per byte
    private final long[] doorkeeper;
    private final int doorMask;
    private final int sampleSize;
    private int size;

    public FrequencySketch(int capacity) {
        int w = Math.max(capacity, 16);
        w = 1 << (32 - Integer.numberOfLeadingZeros(w - 1));
        this.width = w;
        this.mask = w - 1;
        this.table = new byte[(w * DEPTH) >> 1];
        this.sampleSize = w * 10;

        int doorBits = Math.max(64, w);
        int words = (doorBits + 63) >>> 6;
        this.doorkeeper = new long[words];
        this.doorMask = (words << 6) - 1;
        this.size = 0;
    }

    private static int fmix32(int h) {
        h ^= h >>> 16;
        h *= 0x85ebca6b;
        h ^= h >>> 13;
        h *= 0xc2b2ae35;
        h ^= h >>> 16;
        return h;
    }

    private boolean doorContains(int h2) {
        int bit = h2 & doorMask;
        return (doorkeeper[bit >>> 6] & (1L << (bit & 63))) != 0;
    }

    private boolean doorSet(int h2) {
        int bit = h2 & doorMask;
        int word = bit >>> 6;
        long flag = 1L << (bit & 63);
        long prev = doorkeeper[word];
        if ((prev & flag) != 0) return false;
        doorkeeper[word] = prev | flag;
        return true;
    }

    private boolean addNibble(int nibbleIndex) {
        int byteIndex = nibbleIndex >> 1;
        int b = table[byteIndex] & 0xff;
        if ((nibbleIndex & 1) == 0) {
            int v = b & 0x0f;
            if (v >= MAX_COUNT) return false;
            table[byteIndex] = (byte) ((b & 0xf0) | (v + 1));
        } else {
            int v = b >>> 4;
            if (v >= MAX_COUNT) return false;
            table[byteIndex] = (byte) ((b & 0x0f) | ((v + 1) << 4));
        }
        return true;
    }

    public int frequency(int hash) {
        int h2 = fmix32(hash);
        int probe = hash;
        int min = MAX_COUNT;
        for (int d = 0; d < DEPTH; d++) {
            int nibbleIndex = d * width + (probe & mask);
            int b = table[nibbleIndex >> 1] & 0xff;
            int c = (nibbleIndex & 1) == 0 ? (b & 0x0f) : (b >>> 4);
            if (c < min) min = c;
            probe += h2;
        }
        if (min < MAX_COUNT && doorContains(h2)) {
            min++;
        }
        return min;
    }

    public void increment(int hash) {
        int h2 = fmix32(hash);
        if (doorSet(h2)) {
            if (++size >= sampleSize) reset();
            return;
        }
        boolean added = false;
        int probe = hash;
        for (int d = 0; d < DEPTH; d++) {
            if (addNibble(d * width + (probe & mask))) added = true;
            probe += h2;
        }
        if (added && ++size >= sampleSize) reset();
    }

    public void reset() {
        for (int i = 0; i < table.length; i++) {
            table[i] = (byte) (((table[i] & 0xff) >> 1) & 0x77);
        }
        Arrays.fill(doorkeeper, 0L);
        size = 0;
    }
}

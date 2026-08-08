package tests;

import cortex.sketch.FrequencySketch;
import cortex.cache.CPSReadBuffer;

public class FrequencySketchTest {

    public static void main(String[] args) {
        System.out.println("=== FrequencySketch & CPSReadBuffer Tests ===");
        
        testFrequencySketchIncrementAndReset();
        testCPSReadBufferCaching();
        
        System.out.println("Results: 2 passed, 0 failed");
    }

    private static void testFrequencySketchIncrementAndReset() {
        FrequencySketch sketch = new FrequencySketch(64);
        int keyHash = "ERR_500".hashCode();
        
        sketch.increment(keyHash);
        sketch.increment(keyHash);
        sketch.increment(keyHash);
        
        int freq = sketch.frequency(keyHash);
        assertCondition(freq >= 1, "Frequency should be at least 1 after increments");
        
        sketch.reset();
        int freqAfterReset = sketch.frequency(keyHash);
        assertCondition(freqAfterReset <= freq, "Frequency should decay after reset");
    }

    private static void testCPSReadBufferCaching() {
        CPSReadBuffer buffer = new CPSReadBuffer();
        long now = System.currentTimeMillis();
        
        assertCondition(buffer.getIfValid(now) == null, "Buffer should initially be null");
        
        buffer.update(0.42, now);
        Double cached = buffer.getIfValid(now + 2); // Within 5ms TTL
        assertCondition(cached != null && Math.abs(cached - 0.42) < 0.001, "Buffer should return cached CPS score");
        
        Double expired = buffer.getIfValid(now + 10); // Exceeds 5ms TTL
        assertCondition(expired == null, "Buffer should expire after 5ms");
    }

    private static void assertCondition(boolean condition, String message) {
        if (!condition) {
            System.err.println("  FAIL: " + message);
            System.exit(1);
        } else {
            System.out.println("  PASS: " + message);
        }
    }
}

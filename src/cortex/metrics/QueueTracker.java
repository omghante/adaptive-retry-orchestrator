package cortex.metrics;

import java.util.concurrent.atomic.AtomicInteger;

/**
 * Queue Tracker -- Computes Signal Q (Queue Pressure) for the CPS formula.
 *
 * Tracks the number of pending retries in the internal queue
 * and reports pressure as a fraction of maximum capacity.
 */
public final class QueueTracker {

    private final AtomicInteger currentSize;
    private final int maxCapacity;

    public QueueTracker(int maxCapacity) {
        if (maxCapacity <= 0) throw new IllegalArgumentException("Max capacity must be positive");
        this.maxCapacity = maxCapacity;
        this.currentSize = new AtomicInteger(0);
    }

    /**
     * Returns Signal Q: queue pressure in range [0.0, 1.0].
     */
    public double getSignal() {
        return Math.min(1.0, (double) currentSize.get() / maxCapacity);
    }

    /**
     * Increments queue size (retry enqueued).
     */
    public void enqueue() {
        currentSize.incrementAndGet();
    }

    /**
     * Decrements queue size (retry completed or rejected).
     */
    public void dequeue() {
        currentSize.updateAndGet(v -> Math.max(0, v - 1));
    }

    /**
     * Returns current queue size.
     */
    public int getCurrentSize() {
        return currentSize.get();
    }

    /**
     * Returns maximum capacity.
     */
    public int getMaxCapacity() {
        return maxCapacity;
    }

    /**
     * Returns true if queue is at or over capacity.
     */
    public boolean isFull() {
        return currentSize.get() >= maxCapacity;
    }

    /**
     * Resets queue size to zero.
     */
    public void reset() {
        currentSize.set(0);
    }
}

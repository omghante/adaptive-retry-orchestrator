package cortex.model;

/**
 * Request Priority Classification
 *
 * Defines priority levels (0-10) for retry decisions.
 * During high CPS, low-priority requests are shed first.
 *
 * Priority threshold formula: minPriority = floor(CPS x 10)
 *   CPS 0.30 -> only priority >= 3 retries allowed
 *   CPS 0.62 -> only priority >= 6 retries allowed
 *   CPS 0.90 -> only priority >= 9 retries allowed
 */
public enum RequestPriority {

    ANALYTICS(1, "Analytics, logging, metrics collection"),
    RECOMMENDATION(2, "Recommendation engine, personalization"),
    NOTIFICATION(3, "Push notifications, email, SMS"),
    SEARCH(4, "Search results, browse, discovery"),
    CONTENT(5, "Content pages, restaurant details, product pages"),
    CART(6, "Cart operations, menu loading for active sessions"),
    ORDER(7, "Order placement, cart checkout"),
    DELIVERY(8, "Active delivery tracking, rider assignment"),
    PAYMENT(9, "Payment processing, order confirmation"),
    HEALTH_CHECK(10, "Health checks, circuit breaker probes");

    private final int level;
    private final String description;

    RequestPriority(int level, String description) {
        this.level = level;
        this.description = description;
    }

    public int getLevel() { return level; }
    public String getDescription() { return description; }

    /**
     * Auto-detects priority from an endpoint path pattern.
     */
    public static RequestPriority fromEndpoint(String path) {
        if (path == null) return CONTENT;

        String lower = path.toLowerCase();
        if (lower.contains("/payment") || lower.contains("/checkout/pay"))  return PAYMENT;
        if (lower.contains("/delivery") || lower.contains("/tracking"))     return DELIVERY;
        if (lower.contains("/order"))                                       return ORDER;
        if (lower.contains("/cart"))                                        return CART;
        if (lower.contains("/menu") || lower.contains("/product"))          return CONTENT;
        if (lower.contains("/search") || lower.contains("/browse"))         return SEARCH;
        if (lower.contains("/notification") || lower.contains("/sms"))      return NOTIFICATION;
        if (lower.contains("/recommend") || lower.contains("/suggest"))     return RECOMMENDATION;
        if (lower.contains("/analytics") || lower.contains("/metrics"))     return ANALYTICS;
        if (lower.contains("/health") || lower.contains("/ping"))           return HEALTH_CHECK;

        return CONTENT; // Default to mid-priority
    }

    /**
     * Returns the priority for a given numeric level (clamped to 1-10).
     */
    public static RequestPriority fromLevel(int level) {
        int clamped = Math.max(1, Math.min(10, level));
        for (RequestPriority p : values()) {
            if (p.level == clamped) return p;
        }
        return CONTENT;
    }
}

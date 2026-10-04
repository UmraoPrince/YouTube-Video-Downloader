package com.quickfetch.policy;

import com.quickfetch.config.AppProperties;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Simple sliding-window-per-minute rate limiter keyed by client (IP for anonymous MVP).
 * Isolated so it can be replaced with authenticated-user limits later (Section 22).
 */
@Component
public class RateLimiter {

    private final int limitPerMinute;
    private final Map<String, Window> windows = new ConcurrentHashMap<>();

    public RateLimiter(AppProperties props) {
        this.limitPerMinute = props.maxRequestsPerMinutePerClient();
    }

    private static class Window {
        final long startMs = System.currentTimeMillis();
        final AtomicInteger count = new AtomicInteger(0);
    }

    /** @return true if the request is allowed, false if rate-limited. */
    public boolean tryAcquire(String clientKey) {
        if (clientKey == null) return true;
        long now = System.currentTimeMillis();
        Window w = windows.compute(clientKey, (k, existing) -> {
            if (existing == null || now - existing.startMs > 60_000) {
                return new Window();
            }
            return existing;
        });
        return w.count.incrementAndGet() <= limitPerMinute;
    }
}

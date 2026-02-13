package com.skyhigh.checkin.seat;

import com.skyhigh.checkin.api.ApiException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.time.Clock;
import java.time.Instant;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

@Component
public class SeatMapRateLimiterInterceptor implements HandlerInterceptor {
    private final Clock clock;
    private final int maxRequests;
    private final long windowSeconds;
    private final ConcurrentHashMap<String, WindowCounter> counters = new ConcurrentHashMap<>();

    public SeatMapRateLimiterInterceptor(
            Clock clock,
            @Value("${skyhigh.rate-limit.seat-map.max-requests:30}") int maxRequests,
            @Value("${skyhigh.rate-limit.seat-map.window-seconds:1}") long windowSeconds
    ) {
        this.clock = clock;
        this.maxRequests = maxRequests;
        this.windowSeconds = windowSeconds;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        String sourceId = request.getHeader("X-Source-Id");
        String sourceKey = sourceId != null && !sourceId.isBlank() ? sourceId : request.getRemoteAddr();
        Instant now = Instant.now(clock);

        WindowCounter counter = counters.computeIfAbsent(sourceKey, key -> new WindowCounter(now, 0));
        synchronized (counter) {
            if (now.isAfter(counter.windowStart.plusSeconds(windowSeconds))) {
                counter.windowStart = now;
                counter.count = 0;
            }
            counter.count++;
            if (counter.count > maxRequests) {
                throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "RATE_LIMIT_EXCEEDED",
                        "Too many seat map requests. Try again later.");
            }
        }
        return true;
    }

    private static final class WindowCounter {
        private Instant windowStart;
        private int count;

        private WindowCounter(Instant windowStart, int count) {
            this.windowStart = windowStart;
            this.count = count;
        }
    }
}

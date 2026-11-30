package com.abhijeet.loan_approval_api.security;

import io.github.bucket4j.Bandwidth;
import io.github.bucket4j.Bucket;
import io.github.bucket4j.ConsumptionProbe;
import io.github.bucket4j.Refill;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.util.UrlPathHelper;

import java.io.IOException;
import java.time.Duration;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@Component
public class RateLimitFilter extends OncePerRequestFilter {

    // Upper bound on tracked client IPs so the map cannot grow without limit.
    private static final int MAX_TRACKED_CLIENTS = 10_000;

    private final Map<String, Bucket> buckets = new ConcurrentHashMap<>();
    private final int apiLimit;
    private final int authLimit;

    public RateLimitFilter(@Value("${ratelimit.requests-per-minute:60}") int apiLimit,
                           @Value("${ratelimit.auth-requests-per-minute:10}") int authLimit) {
        this.apiLimit = apiLimit;
        this.authLimit = authLimit;
    }

    /** Only the API is limited: health checks and Swagger's static files must always load. */
    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !path(request).startsWith("/api/");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        boolean auth = path(request).startsWith("/api/auth/");
        int limit = auth ? authLimit : apiLimit;
        if (buckets.size() >= MAX_TRACKED_CLIENTS) {
            buckets.clear();
        }
        Bucket bucket = buckets.computeIfAbsent((auth ? "auth:" : "api:") + request.getRemoteAddr(),
            key -> Bucket.builder()
                .addLimit(Bandwidth.classic(limit, Refill.greedy(limit, Duration.ofMinutes(1))))
                .build());
        ConsumptionProbe probe = bucket.tryConsumeAndReturnRemaining(1);
        if (probe.isConsumed()) {
            filterChain.doFilter(request, response);
            return;
        }
        long seconds = Duration.ofNanos(probe.getNanosToWaitForRefill()).toSeconds() + 1;
        response.setHeader("Retry-After", Long.toString(seconds));
        JsonError.write(response, HttpStatus.TOO_MANY_REQUESTS, "Rate limit exceeded");
    }

    private static String path(HttpServletRequest request) {
        // Decoded and normalised, as the dispatcher sees it, so encoding cannot skip the limit.
        return UrlPathHelper.defaultInstance.getPathWithinApplication(request);
    }
}

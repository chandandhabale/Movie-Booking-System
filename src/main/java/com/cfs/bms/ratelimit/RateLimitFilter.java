package com.cfs.bms.ratelimit;

import io.github.bucket4j.Bandwidth;
import io.github.bucket4j.Bucket;
import io.github.bucket4j.BucketConfiguration;
import io.github.bucket4j.distributed.proxy.ProxyManager;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Lazy;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.Duration;
import java.util.function.Supplier;

@Component
public class RateLimitFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(RateLimitFilter.class);

    private final ProxyManager<String> proxyManager;

    @Value("${rate-limit.booking.capacity:10}")
    private long bookingCapacity;

    @Value("${rate-limit.booking.refill-tokens:10}")
    private long bookingRefillTokens;

    @Value("${rate-limit.booking.refill-period-minutes:1}")
    private long bookingRefillMinutes;

    @Value("${rate-limit.api.capacity:100}")
    private long apiCapacity;

    @Value("${rate-limit.api.refill-tokens:100}")
    private long apiRefillTokens;

    @Value("${rate-limit.api.refill-period-minutes:1}")
    private long apiRefillMinutes;

    // FIX: Set to true only if your app is deployed behind a trusted reverse proxy
    // (e.g. nginx, AWS ALB). If false, we use the direct socket IP which cannot be spoofed.
    @Value("${rate-limit.trust-proxy:false}")
    private boolean trustProxy;

    @Autowired
    public RateLimitFilter(@Lazy ProxyManager<String> proxyManager) {
        this.proxyManager = proxyManager;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {

        String clientKey = resolveClientKey(request);
        String uri = request.getRequestURI();
        boolean isBookingEndpoint = uri.contains("/api/bookings") && "POST".equalsIgnoreCase(request.getMethod());

        BucketConfiguration config = isBookingEndpoint
                ? buildConfig(bookingCapacity, bookingRefillTokens, bookingRefillMinutes)
                : buildConfig(apiCapacity, apiRefillTokens, apiRefillMinutes);

        String bucketKey = (isBookingEndpoint ? "booking:" : "api:") + clientKey;
        Supplier<BucketConfiguration> configSupplier = () -> config;
        Bucket bucket = proxyManager.builder().build(bucketKey, configSupplier);

        if (bucket.tryConsume(1)) {
            filterChain.doFilter(request, response);
        } else {
            log.warn("Rate limit exceeded for client: {} on URI: {}", clientKey, uri);
            response.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
            response.getWriter().write("""
                {"error":"Too Many Requests","message":"Rate limit exceeded. Please try again later.","status":429}
                """);
        }
    }

    private BucketConfiguration buildConfig(long capacity, long refillTokens, long periodMinutes) {
        Bandwidth limit = Bandwidth.builder()
                .capacity(capacity)
                .refillIntervally(refillTokens, Duration.ofMinutes(periodMinutes))
                .build();
        return BucketConfiguration.builder().addLimit(limit).build();
    }

    /**
     * FIX: The old code trusted X-Forwarded-For unconditionally.
     * Any client could send "X-Forwarded-For: 1.1.1.1" and bypass rate limiting entirely.
     *
     * Now:
     * - If trustProxy = false (default): use the real socket IP. Cannot be faked.
     * - If trustProxy = true (you know you're behind nginx/ALB): take the LAST IP in the
     *   X-Forwarded-For chain. The last entry is set by YOUR proxy, not by the client.
     *   The client cannot fake it because your proxy always appends the real client IP.
     */
    private String resolveClientKey(HttpServletRequest request) {
        if (trustProxy) {
            String xForwardedFor = request.getHeader("X-Forwarded-For");
            if (xForwardedFor != null && !xForwardedFor.isBlank()) {
                // Take the LAST IP — set by our trusted proxy, not the client
                String[] ips = xForwardedFor.split(",");
                return ips[ips.length - 1].trim();
            }
        }
        // Default: direct socket address, always reliable
        return request.getRemoteAddr();
    }
}

package com.homeinterior.security;

import com.homeinterior.config.AppProperties;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Fixed-window in-memory rate limiter for the public auth endpoints, protecting
 * registration and login from brute-force and credential-stuffing bursts.
 */
@Component
public class AuthRateLimitFilter extends OncePerRequestFilter {
    private final AppProperties properties;
    private final Map<String, AtomicInteger> counts = new ConcurrentHashMap<>();
    private volatile long currentWindowMinute = -1;

    public AuthRateLimitFilter(AppProperties properties) {
        this.properties = properties;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !request.getRequestURI().startsWith("/auth/") || "OPTIONS".equalsIgnoreCase(request.getMethod());
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {
        int limit = properties.getAuthRateLimitPerMinute();
        if (limit <= 0) {
            filterChain.doFilter(request, response);
            return;
        }

        long minute = System.currentTimeMillis() / 60_000L;
        if (minute != currentWindowMinute) {
            synchronized (this) {
                if (minute != currentWindowMinute) {
                    counts.clear();
                    currentWindowMinute = minute;
                }
            }
        }

        int attempts = counts.computeIfAbsent(clientKey(request), key -> new AtomicInteger()).incrementAndGet();
        if (attempts > limit) {
            response.setStatus(429);
            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
            response.getWriter().write("{\"error\":\"Too many requests. Please try again in a minute.\"}");
            return;
        }
        filterChain.doFilter(request, response);
    }

    private String clientKey(HttpServletRequest request) {
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            return forwarded.split(",")[0].trim();
        }
        return request.getRemoteAddr();
    }
}

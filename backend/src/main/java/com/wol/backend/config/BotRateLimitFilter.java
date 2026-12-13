package com.wol.backend.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 10)
public class BotRateLimitFilter extends OncePerRequestFilter {

    private static final String PREFIX = "/api/public/bot/";
    private static final long WINDOW_MILLIS = 60_000L;

    private final int limitPerMinute;
    private final ConcurrentHashMap<String, Window> windows = new ConcurrentHashMap<>();

    public BotRateLimitFilter(@Value("${app.bot.rate-limit-per-minute:20}") int limitPerMinute) {
        this.limitPerMinute = Math.max(1, limitPerMinute);
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !request.getRequestURI().startsWith(PREFIX);
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        if ("OPTIONS".equalsIgnoreCase(request.getMethod())) {
            filterChain.doFilter(request, response);
            return;
        }

        String clientKey = clientIp(request);
        long now = System.currentTimeMillis();
        long windowStart = now - (now % WINDOW_MILLIS);
        Window window = windows.compute(clientKey, (key, current) -> {
            if (current == null || current.windowStart != windowStart) {
                return new Window(windowStart);
            }
            current.count.incrementAndGet();
            return current;
        });

        if (window.count.get() > limitPerMinute) {
            long retryAfterSeconds = Math.max(1L, (windowStart + WINDOW_MILLIS - now) / 1000L);
            response.setStatus(429);
            response.setCharacterEncoding(StandardCharsets.UTF_8.name());
            response.setContentType("application/json");
            response.setHeader("Retry-After", String.valueOf(retryAfterSeconds));
            response.getWriter().write("{\"message\":\"Слишком много запросов. Попробуйте позже.\",\"conflicts\":[]}");
            return;
        }

        if (windows.size() > 10_000) {
            windows.entrySet().removeIf(entry -> entry.getValue().windowStart < windowStart);
        }

        filterChain.doFilter(request, response);
    }

    private String clientIp(HttpServletRequest request) {
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            return forwarded.split(",")[0].trim();
        }
        return request.getRemoteAddr();
    }

    private static final class Window {
        private final long windowStart;
        private final AtomicLong count = new AtomicLong(1);

        private Window(long windowStart) {
            this.windowStart = windowStart;
        }
    }
}

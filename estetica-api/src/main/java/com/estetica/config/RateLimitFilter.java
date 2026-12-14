package com.estetica.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.lang.NonNull;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Rate limiter leve em memória (sliding window por IP + grupo de rota) para proteger
 * endpoints públicos sensíveis contra brute-force, spam e abuso de recursos.
 */
@Slf4j
@Component
public class RateLimitFilter extends OncePerRequestFilter {

    private static final long WINDOW_MS = 60_000L;
    private static final int MAX_KEYS = 10_000;

    @Value("${app.security.rate-limit.enabled:true}")
    private boolean enabled;

    private final Map<String, Deque<Long>> buckets = new ConcurrentHashMap<>();
    private final AtomicLong requestCounter = new AtomicLong(0);

    @Override
    protected void doFilterInternal(
            @NonNull HttpServletRequest request,
            @NonNull HttpServletResponse response,
            @NonNull FilterChain filterChain) throws ServletException, IOException {

        if (!enabled) {
            filterChain.doFilter(request, response);
            return;
        }

        String method = request.getMethod();
        String uri = request.getRequestURI();
        Rule rule = matchRule(method, uri);

        if (rule == null) {
            filterChain.doFilter(request, response);
            return;
        }

        String clientIp = extrairIp(request);
        String key = rule.group() + ":" + clientIp;
        long now = System.currentTimeMillis();

        if (requestCounter.incrementAndGet() % 500 == 0 && buckets.size() > MAX_KEYS) {
            limparExpirados(now);
        }

        Deque<Long> timestamps = buckets.computeIfAbsent(key, k -> new ArrayDeque<>());
        boolean allowed;
        synchronized (timestamps) {
            while (!timestamps.isEmpty() && now - timestamps.peekFirst() > WINDOW_MS) {
                timestamps.pollFirst();
            }
            if (timestamps.size() < rule.limitPerMinute()) {
                timestamps.addLast(now);
                allowed = true;
            } else {
                allowed = false;
            }
        }

        if (!allowed) {
            log.warn("[RateLimit] Bloqueado IP {} em {} {} (grupo={}, limite={}/min)",
                    clientIp, method, uri, rule.group(), rule.limitPerMinute());
            response.setStatus(429);
            response.setContentType("application/problem+json;charset=UTF-8");
            response.setHeader("Retry-After", "60");
            response.getWriter().write(
                    "{\"status\":429,\"title\":\"Muitas Requisições\"," +
                    "\"detail\":\"Você excedeu o limite temporário de tentativas. Aguarde 1 minuto e tente novamente.\"}"
            );
            return;
        }

        filterChain.doFilter(request, response);
    }

    private Rule matchRule(String method, String uri) {
        if (!"POST".equalsIgnoreCase(method)) {
            return null;
        }
        if (uri.startsWith("/api/v1/auth/login")
                || uri.startsWith("/api/v1/auth/esqueci-senha")
                || uri.startsWith("/api/v1/auth/redefinir-senha")
                || uri.startsWith("/api/v1/auth/primeiro-acesso")) {
            return new Rule("auth", 15);
        }
        if (uri.equals("/api/v1/onboarding/lojista")) {
            return new Rule("onboarding", 5);
        }
        if (uri.equals("/api/v1/suporte/chamados")) {
            return new Rule("suporte", 10);
        }
        if (uri.equals("/api/v1/agendamentos")) {
            return new Rule("agendamento", 30);
        }
        if (uri.equals("/api/v1/uploads")) {
            return new Rule("upload", 20);
        }
        return null;
    }

    private String extrairIp(HttpServletRequest req) {
        String xff = req.getHeader("X-Forwarded-For");
        if (xff != null && !xff.isBlank()) {
            return xff.split(",")[0].trim();
        }
        String realIp = req.getHeader("X-Real-IP");
        if (realIp != null && !realIp.isBlank()) {
            return realIp.trim();
        }
        return req.getRemoteAddr() != null ? req.getRemoteAddr() : "unknown";
    }

    private void limparExpirados(long now) {
        buckets.entrySet().removeIf(entry -> {
            Deque<Long> q = entry.getValue();
            synchronized (q) {
                while (!q.isEmpty() && now - q.peekFirst() > WINDOW_MS) {
                    q.pollFirst();
                }
                return q.isEmpty();
            }
        });
    }

    private record Rule(String group, int limitPerMinute) {}
}

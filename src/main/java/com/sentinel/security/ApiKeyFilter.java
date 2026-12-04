package com.sentinel.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

/**
 * Optional shared-secret API gate for non-health endpoints.
 *
 * Leave SENTINEL_API_KEY unset only for local development. Production deployments
 * must inject a high-entropy secret through a secret manager/environment variable.
 */
@Component
public class ApiKeyFilter extends OncePerRequestFilter {

    private final String configuredKey;

    public ApiKeyFilter(@Value("${SENTINEL_API_KEY:}") String configuredKey) {
        this.configuredKey = configuredKey == null ? "" : configuredKey;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return "OPTIONS".equalsIgnoreCase(request.getMethod())
                || request.getRequestURI().endsWith("/health");
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {
        // No key means local-development mode. Production must set SENTINEL_API_KEY.
        if (configuredKey.isBlank()) {
            filterChain.doFilter(request, response);
            return;
        }

        String supplied = request.getHeader("X-API-Key");
        boolean valid = supplied != null && MessageDigest.isEqual(
                configuredKey.getBytes(StandardCharsets.UTF_8),
                supplied.getBytes(StandardCharsets.UTF_8)
        );

        if (!valid) {
            response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
            response.setContentType("application/json");
            response.setCharacterEncoding(StandardCharsets.UTF_8.name());
            response.getWriter().write(
                    "{"error":"unauthorized","message":"A valid X-API-Key header is required."}"
            );
            return;
        }

        filterChain.doFilter(request, response);
    }
}

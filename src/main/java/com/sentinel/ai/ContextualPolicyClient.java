package com.sentinel.ai;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sentinel.domain.CallEvent;
import com.sentinel.domain.Severity;
import com.sentinel.domain.Violation;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;

/** Best-effort additive evaluator. Failure returns no contextual findings; deterministic checks remain authoritative. */
@Component
public class ContextualPolicyClient {
    private static final Logger log = LoggerFactory.getLogger(ContextualPolicyClient.class);
    private final ObjectMapper mapper;
    private final HttpClient client;
    private final String endpoint;
    private final boolean enabled;
    private final Duration requestTimeout;

    public ContextualPolicyClient(ObjectMapper mapper,
            @Value("${sentinel.contextual.enabled:false}") boolean enabled,
            @Value("${sentinel.contextual.url:http://localhost:8001/v1/evaluate}") String endpoint,
            @Value("${sentinel.contextual.timeout-ms:700}") long timeoutMs) {
        this.mapper = mapper;
        this.enabled = enabled;
        this.endpoint = endpoint;
        this.requestTimeout = Duration.ofMillis(Math.max(100, timeoutMs));
        this.client = HttpClient.newBuilder().connectTimeout(Duration.ofMillis(300)).build();
    }

    public List<Violation> evaluate(CallEvent event) {
        if (!enabled) return List.of();
        try {
            String body = mapper.writeValueAsString(new Request(event.eventId(), event.callId(),
                event.identityVerified(), event.consentGiven(), event.messages()));
            HttpRequest request = HttpRequest.newBuilder(URI.create(endpoint))
                .timeout(requestTimeout).header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body)).build();
            HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() != 200) {
                log.warn("Contextual evaluator returned HTTP {}; deterministic evaluation continues", response.statusCode());
                return List.of();
            }
            Response parsed = mapper.readValue(response.body(), Response.class);
            if (!event.eventId().equals(parsed.eventId()) || parsed.findings() == null) {
                log.warn("Contextual evaluator response failed correlation/shape validation; ignoring it");
                return List.of();
            }
            return parsed.findings().stream().filter(this::isValidFinding)
                .map(f -> new Violation(f.policyId(), f.category(), Severity.valueOf(f.severity().toUpperCase()),
                    f.evidence(), f.speaker(), f.occurredAt(),
                    f.explanation() + " (contextual confidence=" + f.confidence() + ")"))
                .toList();
        } catch (Exception ex) {
            log.warn("Contextual evaluator unavailable or invalid; deterministic evaluation continues: {}", ex.toString());
            return List.of();
        }
    }

    private boolean isValidFinding(Finding finding) {
        if (finding == null || blankOrTooLong(finding.policyId(), 64)
                || blankOrTooLong(finding.category(), 128)
                || blankOrTooLong(finding.evidence(), 12000)
                || blankOrTooLong(finding.speaker(), 32)
                || finding.occurredAt() == null
                || blankOrTooLong(finding.explanation(), 1000)
                || !Double.isFinite(finding.confidence())
                || finding.confidence() < 0 || finding.confidence() > 1) return false;
        try { Severity.valueOf(finding.severity().toUpperCase()); return true; }
        catch (Exception ignored) { return false; }
    }

    private boolean blankOrTooLong(String value, int maxLength) {
        return value == null || value.isBlank() || value.length() > maxLength;
    }

    private record Request(String eventId, String callId, boolean identityVerified,
                           boolean consentGiven, Object messages) {}
    private record Response(String eventId, List<Finding> findings) {}
    private record Finding(String policyId, String category, String severity, String evidence,
                           String speaker, java.time.Instant occurredAt, String explanation,
                           double confidence) {}
}

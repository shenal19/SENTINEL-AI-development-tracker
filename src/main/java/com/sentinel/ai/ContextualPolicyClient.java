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
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;

/**
 * Best-effort additive evaluator.
 *
 * Contextual findings are additive only.
 * If the evaluator fails, deterministic policy findings remain authoritative.
 */
@Component
public class ContextualPolicyClient {

    private static final Logger log =
            LoggerFactory.getLogger(ContextualPolicyClient.class);

    private final ObjectMapper mapper;
    private final HttpClient client;
    private final String endpoint;
    private final boolean enabled;
    private final Duration requestTimeout;

    public ContextualPolicyClient(
            ObjectMapper mapper,
            @Value("${sentinel.contextual.enabled:false}") boolean enabled,
            @Value("${sentinel.contextual.url:http://localhost:8001/v1/evaluate}") String endpoint,
            @Value("${sentinel.contextual.timeout-ms:700}") long timeoutMs) {

        this.mapper = mapper;
        this.enabled = enabled;
        this.endpoint = endpoint;
        this.requestTimeout = Duration.ofMillis(Math.max(100, timeoutMs));

        this.client = HttpClient.newBuilder()
                .version(HttpClient.Version.HTTP_1_1)
                .connectTimeout(Duration.ofSeconds(3))
                .build();
    }

    public List<Violation> evaluate(CallEvent event) {

        if (!enabled) {
            log.debug("Contextual evaluation is disabled");
            return List.of();
        }

        try {
            // Build request payload.
            String body = mapper.writeValueAsString(
                    new Request(
                            event.eventId(),
                            event.callId(),
                            event.identityVerified(),
                            event.consentGiven(),
                            event.messages()
                    )
            );

            // Log payload size without exposing transcript contents.
            int payloadBytes = body.getBytes(StandardCharsets.UTF_8).length;

            log.info(
                    "Sending contextual evaluation: eventId={}, payloadBytes={}, endpoint={}",
                    event.eventId(),
                    payloadBytes,
                    endpoint
            );

            if (payloadBytes == 0) {
                log.error(
                        "Contextual request payload is empty for eventId={}",
                        event.eventId()
                );
                return List.of();
            }

            // Build HTTP request.
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(endpoint))
                    .version(HttpClient.Version.HTTP_1_1)
                    .timeout(requestTimeout)
                    .header("Content-Type", "application/json")
                    .header("Accept", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(
                            body,
                            StandardCharsets.UTF_8
                    ))
                    .build();

            // Send request to Python evaluator.
            HttpResponse<String> response = client.send(
                    request,
                    HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8)
            );

            // Handle non-success responses with diagnostic details.
            if (response.statusCode() != 200) {

                log.warn(
        "Contextual evaluator returned HTTP {}; deterministic evaluation continues",
        response.statusCode()
               );

                return List.of();
            }

            // Parse Python response.
            Response parsed = mapper.readValue(
                    response.body(),
                    Response.class
            );

            // Validate response correlation.
            if (parsed == null
                    || !event.eventId().equals(parsed.eventId())
                    || parsed.findings() == null) {

                log.warn(
                        "Contextual evaluator response failed correlation/shape validation for eventId={}; ignoring response",
                        event.eventId()
                );

                return List.of();
            }

            log.info(
                    "Contextual evaluator successfully processed eventId={} and returned {} finding(s)",
                    event.eventId(),
                    parsed.findings().size()
            );

            // Convert valid contextual findings into domain violations.
            return parsed.findings()
                    .stream()
                    .filter(this::isValidFinding)
                    .map(f -> new Violation(
                            f.policyId(),
                            f.category(),
                            Severity.valueOf(f.severity().toUpperCase()),
                            f.evidence(),
                            f.speaker(),
                            f.occurredAt(),
                            f.explanation()
                                    + " (contextual confidence="
                                    + f.confidence()
                                    + ")"
                    ))
                    .toList();

        } catch (InterruptedException ex) {

            Thread.currentThread().interrupt();

            log.warn(
                    "Contextual evaluation interrupted for eventId={}; deterministic evaluation continues",
                    event.eventId()
            );


            return List.of();

        } catch (Exception ex) {

            log.warn(
                    "Contextual evaluator unavailable or invalid for eventId={}: {}",
                    event.eventId(),
                    ex.toString()
            );

            return List.of();
        }
    }

    /**
     * Validate individual findings before converting them.
     */
    private boolean isValidFinding(Finding finding) {

        if (finding == null
                || blankOrTooLong(finding.policyId(), 64)
                || blankOrTooLong(finding.category(), 128)
                || blankOrTooLong(finding.evidence(), 12000)
                || blankOrTooLong(finding.speaker(), 32)
                || finding.occurredAt() == null
                || blankOrTooLong(finding.explanation(), 1000)
                || !Double.isFinite(finding.confidence())
                || finding.confidence() < 0
                || finding.confidence() > 1) {

            return false;
        }

        if (finding.severity() == null) {
            return false;
        }

        try {
            Severity.valueOf(finding.severity().toUpperCase());
            return true;
        } catch (Exception ignored) {
            return false;
        }
    }

    private boolean blankOrTooLong(String value, int maxLength) {
        return value == null
                || value.isBlank()
                || value.length() > maxLength;
    }

    /**
     * Request schema expected by the Python FastAPI evaluator.
     */
    private record Request(
            String eventId,
            String callId,
            boolean identityVerified,
            boolean consentGiven,
            Object messages
    ) {}

    /**
     * Response schema returned by the Python evaluator.
     */
    private record Response(
            String eventId,
            String provider,
            List<Finding> findings,
            List<String> limitations
    ) {}

    /**
     * Individual contextual finding.
     */
    private record Finding(
            String policyId,
            String category,
            String severity,
            String evidence,
            String speaker,
            java.time.Instant occurredAt,
            String explanation,
            double confidence
    ) {}
}

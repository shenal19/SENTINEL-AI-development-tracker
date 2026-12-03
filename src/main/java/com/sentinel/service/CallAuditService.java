package com.sentinel.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sentinel.domain.*;
import com.sentinel.ai.ContextualPolicyClient;
import com.sentinel.persistence.CallAuditEntity;
import com.sentinel.persistence.CallAuditRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Objects;

/** Durable audit service. Database primary-key uniqueness is the cross-instance idempotency gate. */
@Service
public class CallAuditService {
    private final DeterministicPolicyEngine policyEngine;
    private final CallAuditRepository repository;
    private final ObjectMapper objectMapper;
    private final ContextualPolicyClient contextualPolicyClient;

    // Bounded per-process lock striping prevents same-instance requests for one eventId\n    // from racing past the initial read. Database primary-key uniqueness remains the\n    // cross-instance idempotency gate.\n    private final Object[] eventLocks = createEventLocks();\n\n    private static Object[] createEventLocks() {\n        Object[] locks = new Object[256];\n        for (int i = 0; i < locks.length; i++) locks[i] = new Object();\n        return locks;\n    }\n
    public CallAuditService(DeterministicPolicyEngine policyEngine,
                            CallAuditRepository repository,
                            ObjectMapper objectMapper,
                            ContextualPolicyClient contextualPolicyClient) {
        this.policyEngine = policyEngine;
        this.repository = repository;
        this.objectMapper = objectMapper;
        this.contextualPolicyClient = contextualPolicyClient;
    }

    public EvaluationResult evaluate(CallEvent event) {\n        Objects.requireNonNull(event, "event");\n        int stripe = Math.floorMod(Objects.requireNonNull(event.eventId(), "eventId").hashCode(), eventLocks.length);\n        synchronized (eventLocks[stripe]) {\n            return evaluateUnderEventLock(event);\n        }\n    }\n\n    private EvaluationResult evaluateUnderEventLock(CallEvent event) {\n        Optional<CallAuditEntity> existing = repository.findById(event.eventId());
        if (existing.isPresent()) return duplicateOrReject(toRecord(existing.get()), event);

        // Contextual findings are additive only. They cannot remove or downgrade deterministic findings.
        List<Violation> violations = new java.util.ArrayList<>(policyEngine.evaluate(event));
        violations.addAll(contextualPolicyClient.evaluate(event));
        EvaluationResult candidate = new EvaluationResult(event.eventId(), event.callId(),
            violations.isEmpty() ? "NO_VIOLATION" : "FLAGGED",
            false, Instant.now(), violations);
        try {
            // saveAndFlush forces the unique-key check before returning. Concurrent replicas
            // racing on the same eventId cannot both create an original audit record.
            repository.saveAndFlush(new CallAuditEntity(event.eventId(), event.callId(),
                event.occurredAt(), write(event), write(candidate)));
            return candidate;
        } catch (DataIntegrityViolationException race) {
            CallAuditEntity winner = repository.findById(event.eventId())
                .orElseThrow(() -> race);
            return duplicateOrReject(toRecord(winner), event);
        }
    }

    public Optional<AuditRecord> findEvent(String eventId) {
        return repository.findById(eventId).map(this::toRecord);
    }

    public List<AuditRecord> findCall(String callId) {
        return repository.findAllByCallIdOrderByOccurredAtAsc(callId).stream()
            .map(this::toRecord).toList();
    }

    /** Re-evaluates the immutable persisted input; it does not overwrite the original decision. */
    public Optional<EvaluationResult> replay(String eventId) {
        return findEvent(eventId).map(record -> {
            List<Violation> replayed = policyEngine.evaluate(record.event());
            return new EvaluationResult(eventId, record.event().callId(),
                replayed.isEmpty() ? "NO_VIOLATION" : "FLAGGED",
                false, Instant.now(), replayed);
        });
    }

    private AuditRecord toRecord(CallAuditEntity entity) {
        try {
            return new AuditRecord(objectMapper.readValue(entity.getEventJson(), CallEvent.class),
                objectMapper.readValue(entity.getEvaluationJson(), EvaluationResult.class));
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Stored audit JSON could not be decoded", ex);
        }
    }

    private String write(Object value) {
        try { return objectMapper.writeValueAsString(value); }
        catch (JsonProcessingException ex) {
            throw new IllegalArgumentException("Audit payload could not be serialized", ex);
        }
    }

    private EvaluationResult duplicateOrReject(AuditRecord original, CallEvent incoming) {
        if (!original.event().equals(incoming)) {
            throw new EventIdConflictException("eventId already exists with a different payload");
        }
        EvaluationResult result = original.evaluation();
        return new EvaluationResult(result.eventId(), result.callId(), result.status(), true,
            result.evaluatedAt(), result.violations());
    }
}

package com.sentinel.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import java.time.Instant;

/** Durable audit envelope. eventId is the database-enforced idempotency key. */
@Entity
@Table(name = "call_audit_events", indexes = {
    @Index(name = "idx_call_audit_call_time", columnList = "call_id, occurred_at")
})
public class CallAuditEntity {
    @Id
    @Column(name = "event_id", nullable = false, updatable = false, length = 128)
    private String eventId;

    @Column(name = "call_id", nullable = false, updatable = false, length = 128)
    private String callId;

    @Column(name = "occurred_at", nullable = false, updatable = false)
    private Instant occurredAt;

    @Column(name = "event_json", nullable = false, updatable = false, columnDefinition = "text")
    private String eventJson;

    @Column(name = "evaluation_json", nullable = false, updatable = false, columnDefinition = "text")
    private String evaluationJson;

    protected CallAuditEntity() {}

    public CallAuditEntity(String eventId, String callId, Instant occurredAt,
                           String eventJson, String evaluationJson) {
        this.eventId = eventId;
        this.callId = callId;
        this.occurredAt = occurredAt;
        this.eventJson = eventJson;
        this.evaluationJson = evaluationJson;
    }

    public String getEventId() { return eventId; }
    public String getCallId() { return callId; }
    public Instant getOccurredAt() { return occurredAt; }
    public String getEventJson() { return eventJson; }
    public String getEvaluationJson() { return evaluationJson; }
}

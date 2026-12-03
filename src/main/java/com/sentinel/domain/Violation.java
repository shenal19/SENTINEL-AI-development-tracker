package com.sentinel.domain;

import java.time.Instant;

/** Evidence-backed policy finding. Evidence is limited to the triggering transcript message. */
public record Violation(
    String policyId,
    String category,
    Severity severity,
    String evidence,
    String speaker,
    Instant occurredAt,
    String explanation
) {}

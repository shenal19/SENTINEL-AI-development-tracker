package com.sentinel.ai;

import java.time.Instant;

public record ContextualFinding(
    String policyId, String category, String severity, String evidence,
    String speaker, Instant occurredAt, String explanation, double confidence
) {}

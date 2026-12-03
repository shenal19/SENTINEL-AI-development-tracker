package com.sentinel.domain;

/** Original immutable input and its first evaluation, retained for deterministic replay. */
public record AuditRecord(CallEvent event, EvaluationResult evaluation) {}

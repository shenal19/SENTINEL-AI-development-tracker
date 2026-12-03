package com.sentinel.domain;

import java.time.Instant;
import java.util.List;

public record EvaluationResult(
    String eventId,
    String callId,
    String status,
    boolean duplicate,
    Instant evaluatedAt,
    List<Violation> violations
) {}

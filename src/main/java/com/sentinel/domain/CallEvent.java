package com.sentinel.domain;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;

/** Immutable input envelope for one transcript event. */
public record CallEvent(
    @NotBlank @Size(max = 128) String eventId,
    @NotBlank @Size(max = 128) String callId,
    @NotNull Instant occurredAt,
    boolean identityVerified,
    boolean consentGiven,
    @NotEmpty List<@Valid TranscriptMessage> messages
) {}

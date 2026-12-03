package com.sentinel.domain;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.time.Instant;

public record TranscriptMessage(
    @NotBlank String speaker,
    @NotBlank String text,
    @NotNull Instant timestamp
) {}

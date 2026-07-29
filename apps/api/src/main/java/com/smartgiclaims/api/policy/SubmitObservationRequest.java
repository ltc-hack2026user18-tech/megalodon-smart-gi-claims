package com.smartgiclaims.api.policy;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import java.time.Instant;

record SubmitObservationRequest(
    @NotBlank String eventId,
    @NotNull Instant observedAt,
    @PositiveOrZero int rainfallMillimetres,
    @NotBlank String sourceHash) {}

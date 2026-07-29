package com.smartgiclaims.api.quote;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.time.Instant;

record CreateQuoteRequest(
    @NotBlank String productVersion,
    @NotBlank String locationBucket,
    @NotNull Instant coverStartsAt,
    @NotNull Instant coverEndsAt,
    @Positive long benefitMinorUnits) {}

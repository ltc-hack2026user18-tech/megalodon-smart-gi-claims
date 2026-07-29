package com.smartgiclaims.api.policy;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import java.time.Instant;
import java.util.UUID;

record CreatePolicyRequest(
    @NotNull UUID policyId,
    @NotBlank String productVersion,
    @NotNull Instant coverStartsAt,
    @NotNull Instant coverEndsAt,
    @NotBlank String locationCommitment,
    @PositiveOrZero int rainfallThresholdMillimetres,
    @PositiveOrZero long payoutCapMinorUnits,
    @NotBlank String metadataHash) {}

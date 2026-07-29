package com.smartgiclaims.api.onboarding;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.util.UUID;

record CompleteOnboardingRequest(
    @NotNull UUID quoteId,
    @NotBlank String consentVersion,
    @NotBlank String consentHash,
    @NotBlank String payoutInstrumentTokenHash) {}

package com.smartgiclaims.api.policy;

import jakarta.validation.constraints.NotNull;
import java.util.UUID;

record PurchasePolicyRequest(@NotNull UUID onboardingId, @NotNull UUID policyId) {}

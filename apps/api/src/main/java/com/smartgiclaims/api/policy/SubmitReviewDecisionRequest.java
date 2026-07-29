package com.smartgiclaims.api.policy;

import jakarta.validation.constraints.NotBlank;

record SubmitReviewDecisionRequest(boolean approved, @NotBlank String reasonHash) {}

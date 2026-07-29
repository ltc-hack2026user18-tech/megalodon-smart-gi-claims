package com.smartgiclaims.api.policy;

import jakarta.validation.constraints.NotBlank;

record RequestReviewRequest(@NotBlank String reasonHash) {}

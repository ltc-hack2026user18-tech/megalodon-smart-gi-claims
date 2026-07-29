package com.smartgiclaims.api.policy;

import jakarta.validation.constraints.NotBlank;

record ChangeAutomationRequest(@NotBlank String reasonHash) {}

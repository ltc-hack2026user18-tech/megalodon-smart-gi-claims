package com.smartgiclaims.domain;

import java.util.Objects;
import java.util.UUID;

public record OnboardingId(UUID value) {
  public OnboardingId {
    Objects.requireNonNull(value, "value must not be null");
  }
}

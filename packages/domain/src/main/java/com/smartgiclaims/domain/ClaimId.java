package com.smartgiclaims.domain;

import java.util.Objects;
import java.util.UUID;

public record ClaimId(UUID value) {
  public ClaimId {
    Objects.requireNonNull(value, "value must not be null");
  }

  public static ClaimId random() {
    return new ClaimId(UUID.randomUUID());
  }

  public static ClaimId parse(String value) {
    return new ClaimId(UUID.fromString(value));
  }

  @Override
  public String toString() {
    return value.toString();
  }
}

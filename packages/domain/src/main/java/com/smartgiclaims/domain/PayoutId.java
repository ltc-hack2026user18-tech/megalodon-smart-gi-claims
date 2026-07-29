package com.smartgiclaims.domain;

import java.util.Objects;
import java.util.UUID;

public record PayoutId(UUID value) {
  public PayoutId {
    Objects.requireNonNull(value, "value must not be null");
  }

  public static PayoutId random() {
    return new PayoutId(UUID.randomUUID());
  }

  public static PayoutId parse(String value) {
    return new PayoutId(UUID.fromString(value));
  }

  @Override
  public String toString() {
    return value.toString();
  }
}

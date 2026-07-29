package com.smartgiclaims.domain;

import java.util.Objects;
import java.util.UUID;

public record ReviewId(UUID value) {
  public ReviewId {
    Objects.requireNonNull(value, "value must not be null");
  }

  public static ReviewId random() {
    return new ReviewId(UUID.randomUUID());
  }

  public static ReviewId parse(String value) {
    return new ReviewId(UUID.fromString(value));
  }

  @Override
  public String toString() {
    return value.toString();
  }
}

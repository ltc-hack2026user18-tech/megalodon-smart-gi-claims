package com.smartgiclaims.domain;

import java.util.Objects;
import java.util.UUID;

public record PolicyId(UUID value) {
  public PolicyId {
    Objects.requireNonNull(value, "value must not be null");
  }

  public static PolicyId random() {
    return new PolicyId(UUID.randomUUID());
  }

  public static PolicyId parse(String value) {
    return new PolicyId(UUID.fromString(value));
  }

  @Override
  public String toString() {
    return value.toString();
  }
}

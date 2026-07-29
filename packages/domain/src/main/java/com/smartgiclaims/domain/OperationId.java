package com.smartgiclaims.domain;

import java.util.Objects;
import java.util.UUID;

public record OperationId(UUID value) {
  public OperationId {
    Objects.requireNonNull(value, "value must not be null");
  }

  @Override
  public String toString() {
    return value.toString();
  }
}

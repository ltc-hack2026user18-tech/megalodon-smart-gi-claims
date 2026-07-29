package com.smartgiclaims.application.port.ledger;

import java.util.Objects;

final class LedgerValues {
  private LedgerValues() {}

  static String requireText(String value, String field) {
    if (value == null || value.isBlank()) {
      throw new IllegalArgumentException(field + " must not be blank");
    }
    return value;
  }

  static <T> T require(T value, String field) {
    return Objects.requireNonNull(value, field + " must not be null");
  }
}

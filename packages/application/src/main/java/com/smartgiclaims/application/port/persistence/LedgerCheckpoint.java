package com.smartgiclaims.application.port.persistence;

import com.smartgiclaims.application.port.ledger.LedgerBackend;
import com.smartgiclaims.application.port.ledger.OperationCursor;
import java.time.Instant;
import java.util.Objects;

public record LedgerCheckpoint(
    String consumerName, LedgerBackend backend, OperationCursor cursor, Instant updatedAt) {
  public LedgerCheckpoint {
    consumerName = requireText(consumerName, "consumerName");
    Objects.requireNonNull(backend, "backend must not be null");
    Objects.requireNonNull(cursor, "cursor must not be null");
    Objects.requireNonNull(updatedAt, "updatedAt must not be null");
  }

  private static String requireText(String value, String name) {
    Objects.requireNonNull(value, name + " must not be null");
    if (value.isBlank()) {
      throw new IllegalArgumentException(name + " must not be blank");
    }
    return value;
  }
}

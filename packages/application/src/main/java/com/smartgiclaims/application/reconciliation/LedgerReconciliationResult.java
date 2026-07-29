package com.smartgiclaims.application.reconciliation;

import com.smartgiclaims.application.port.ledger.OperationCursor;
import java.util.Objects;

public record LedgerReconciliationResult(
    OperationCursor previousCursor,
    OperationCursor nextCursor,
    int observedOperations,
    int finalizedOperations,
    int unknownOperations,
    boolean hasMore) {
  public LedgerReconciliationResult {
    Objects.requireNonNull(previousCursor, "previousCursor must not be null");
    Objects.requireNonNull(nextCursor, "nextCursor must not be null");
    if (observedOperations < 0 || finalizedOperations < 0 || unknownOperations < 0) {
      throw new IllegalArgumentException("operation counts must not be negative");
    }
  }
}

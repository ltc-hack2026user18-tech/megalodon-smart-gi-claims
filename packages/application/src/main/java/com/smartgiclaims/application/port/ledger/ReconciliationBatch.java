package com.smartgiclaims.application.port.ledger;

import java.util.List;

public record ReconciliationBatch(
    OperationCursor nextCursor, List<LedgerOperationStatus> operations, boolean hasMore) {
  public ReconciliationBatch {
    nextCursor = LedgerValues.require(nextCursor, "nextCursor");
    operations = List.copyOf(LedgerValues.require(operations, "operations"));
  }
}

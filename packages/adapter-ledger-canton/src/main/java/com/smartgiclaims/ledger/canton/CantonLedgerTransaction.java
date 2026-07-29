package com.smartgiclaims.ledger.canton;

import java.time.Instant;

record CantonLedgerTransaction(
    String updateId,
    long offset,
    String commandId,
    String workflowId,
    CantonPolicySnapshot policy,
    Instant recordedAt) {
  CantonLedgerTransaction {
    java.util.Objects.requireNonNull(updateId, "updateId must not be null");
    if (offset < 0) {
      throw new IllegalArgumentException("offset must not be negative");
    }
    java.util.Objects.requireNonNull(commandId, "commandId must not be null");
    java.util.Objects.requireNonNull(workflowId, "workflowId must not be null");
    java.util.Objects.requireNonNull(policy, "policy must not be null");
    java.util.Objects.requireNonNull(recordedAt, "recordedAt must not be null");
  }
}

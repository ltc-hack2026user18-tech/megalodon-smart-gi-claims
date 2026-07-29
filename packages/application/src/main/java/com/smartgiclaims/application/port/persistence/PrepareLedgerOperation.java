package com.smartgiclaims.application.port.persistence;

import com.smartgiclaims.application.port.ledger.LedgerBackend;
import com.smartgiclaims.domain.ActorRef;
import com.smartgiclaims.domain.OperationId;
import com.smartgiclaims.domain.PayoutId;
import com.smartgiclaims.domain.PolicyId;
import java.time.Instant;
import java.util.Objects;
import java.util.Optional;

public record PrepareLedgerOperation(
    OperationId operationId,
    PolicyId policyId,
    LedgerOperationType operationType,
    String idempotencyKey,
    String requestHash,
    LedgerBackend backend,
    ActorRef actor,
    Optional<PayoutId> payoutId,
    Instant createdAt) {
  public PrepareLedgerOperation {
    Objects.requireNonNull(operationId, "operationId must not be null");
    Objects.requireNonNull(policyId, "policyId must not be null");
    Objects.requireNonNull(operationType, "operationType must not be null");
    idempotencyKey = requireText(idempotencyKey, "idempotencyKey");
    requestHash = requireText(requestHash, "requestHash");
    Objects.requireNonNull(backend, "backend must not be null");
    Objects.requireNonNull(actor, "actor must not be null");
    payoutId = Objects.requireNonNull(payoutId, "payoutId must not be null");
    Objects.requireNonNull(createdAt, "createdAt must not be null");
  }

  private static String requireText(String value, String name) {
    Objects.requireNonNull(value, name + " must not be null");
    if (value.isBlank()) {
      throw new IllegalArgumentException(name + " must not be blank");
    }
    return value;
  }
}

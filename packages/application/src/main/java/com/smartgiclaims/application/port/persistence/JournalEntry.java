package com.smartgiclaims.application.port.persistence;

import com.smartgiclaims.application.port.ledger.LedgerBackend;
import com.smartgiclaims.application.port.ledger.LedgerOperationRef;
import com.smartgiclaims.application.port.ledger.LedgerOperationState;
import com.smartgiclaims.domain.ActorRef;
import com.smartgiclaims.domain.OperationId;
import com.smartgiclaims.domain.PayoutId;
import com.smartgiclaims.domain.PolicyId;
import com.smartgiclaims.domain.ReasonCode;
import java.time.Instant;
import java.util.Objects;
import java.util.Optional;

public record JournalEntry(
    OperationId operationId,
    PolicyId policyId,
    LedgerOperationType operationType,
    String idempotencyKey,
    String requestHash,
    LedgerBackend backend,
    ActorRef actor,
    Optional<PayoutId> payoutId,
    LedgerOperationState state,
    Optional<LedgerOperationRef> ledgerOperationRef,
    Optional<ReasonCode> resultCode,
    Optional<String> resultHash,
    Instant createdAt,
    Optional<Instant> finalizedAt) {
  public JournalEntry {
    Objects.requireNonNull(operationId, "operationId must not be null");
    Objects.requireNonNull(policyId, "policyId must not be null");
    Objects.requireNonNull(operationType, "operationType must not be null");
    Objects.requireNonNull(idempotencyKey, "idempotencyKey must not be null");
    Objects.requireNonNull(requestHash, "requestHash must not be null");
    Objects.requireNonNull(backend, "backend must not be null");
    Objects.requireNonNull(actor, "actor must not be null");
    payoutId = Objects.requireNonNull(payoutId, "payoutId must not be null");
    Objects.requireNonNull(state, "state must not be null");
    ledgerOperationRef = Objects.requireNonNull(ledgerOperationRef, "ledgerOperationRef");
    resultCode = Objects.requireNonNull(resultCode, "resultCode");
    resultHash = Objects.requireNonNull(resultHash, "resultHash");
    Objects.requireNonNull(createdAt, "createdAt must not be null");
    finalizedAt = Objects.requireNonNull(finalizedAt, "finalizedAt");
  }
}

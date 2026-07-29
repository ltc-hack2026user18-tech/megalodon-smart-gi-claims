package com.smartgiclaims.persistence;

import com.smartgiclaims.application.IdempotencyConflictException;
import com.smartgiclaims.application.port.ledger.LedgerBackend;
import com.smartgiclaims.application.port.ledger.LedgerOperationRef;
import com.smartgiclaims.application.port.ledger.LedgerOperationState;
import com.smartgiclaims.application.port.ledger.LedgerOperationStatus;
import com.smartgiclaims.application.port.ledger.LedgerSubmission;
import com.smartgiclaims.application.port.persistence.JournalEntry;
import com.smartgiclaims.application.port.persistence.LedgerOperationJournal;
import com.smartgiclaims.application.port.persistence.LedgerOperationType;
import com.smartgiclaims.application.port.persistence.PrepareLedgerOperation;
import com.smartgiclaims.domain.ActorRef;
import com.smartgiclaims.domain.OperationId;
import com.smartgiclaims.domain.PayoutId;
import com.smartgiclaims.domain.PolicyId;
import com.smartgiclaims.domain.ReasonCode;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;

public final class JdbcLedgerOperationJournal implements LedgerOperationJournal {
  private final JdbcClient jdbc;

  public JdbcLedgerOperationJournal(JdbcClient jdbc) {
    this.jdbc = java.util.Objects.requireNonNull(jdbc, "jdbc must not be null");
  }

  @Override
  public JournalEntry prepare(PrepareLedgerOperation operation) {
    jdbc.sql(
            """
            INSERT INTO ledger_operations (
                operation_id, policy_id, operation_type, idempotency_key,
              request_hash, ledger_backend, actor_ref, payout_id, status, created_at
            ) VALUES (
                :operationId, :policyId, :operationType, :idempotencyKey,
              :requestHash, :ledgerBackend, :actorRef, :payoutId, 'prepared', :createdAt
            )
            ON CONFLICT (operation_type, idempotency_key) DO NOTHING
            """)
        .param("operationId", operation.operationId().value())
        .param("policyId", operation.policyId().value())
        .param("operationType", databaseValue(operation.operationType()))
        .param("idempotencyKey", operation.idempotencyKey())
        .param("requestHash", operation.requestHash())
        .param("ledgerBackend", databaseValue(operation.backend()))
        .param("actorRef", operation.actor().value())
        .param("payoutId", operation.payoutId().map(PayoutId::value).orElse(null))
        .param("createdAt", offset(operation.createdAt()))
        .update();

    JournalEntry stored = find(operation.operationType(), operation.idempotencyKey());
    if (!stored.requestHash().equals(operation.requestHash())
        || !stored.policyId().equals(operation.policyId())
        || stored.backend() != operation.backend()) {
      throw new IdempotencyConflictException(operation.idempotencyKey());
    }
    return stored;
  }

  @Override
  public JournalEntry markSubmitted(OperationId operationId, LedgerSubmission submission) {
    int updated =
        jdbc.sql(
                """
                UPDATE ledger_operations
                SET ledger_operation_ref = :ledgerOperationRef,
                    status = 'submitted',
                    attempt_count = attempt_count + 1
                WHERE operation_id = :operationId
                  AND status IN ('prepared', 'submitted', 'unknown')
                """)
            .param("ledgerOperationRef", submission.operationRef().value())
            .param("operationId", operationId.value())
            .update();
    if (updated != 1) {
      throw new IllegalStateException("operation cannot transition to submitted: " + operationId);
    }
    return find(operationId);
  }

  @Override
  public JournalEntry markTerminal(OperationId operationId, LedgerOperationStatus status) {
    if (status.state() != LedgerOperationState.FINALIZED
        && status.state() != LedgerOperationState.REJECTED) {
      throw new IllegalArgumentException("terminal status must be FINALIZED or REJECTED");
    }
    int updated =
        jdbc.sql(
                """
                UPDATE ledger_operations
                SET ledger_operation_ref = :ledgerOperationRef,
                    status = :status,
                    result_code = :resultCode,
                    result_hash = :resultHash,
                    finalized_at = :finalizedAt
                WHERE operation_id = :operationId
                  AND status IN ('prepared', 'submitted', 'unknown')
                """)
            .param("ledgerOperationRef", status.operationRef().value())
            .param("status", databaseValue(status.state()))
            .param("resultCode", status.reasonCode().map(Enum::name).orElse(null))
            .param("resultHash", status.resultHash().orElse(null))
            .param("finalizedAt", offset(status.updatedAt()))
            .param("operationId", operationId.value())
            .update();
    if (updated != 1) {
      JournalEntry current = find(operationId);
      if (current.state() == status.state()
          && current.ledgerOperationRef().equals(Optional.of(status.operationRef()))) {
        return current;
      }
      throw new IllegalStateException("operation cannot transition to terminal: " + operationId);
    }
    return find(operationId);
  }

  @Override
  public Optional<JournalEntry> findByLedgerOperationRef(LedgerOperationRef operationRef) {
    return jdbc.sql("SELECT * FROM ledger_operations WHERE ledger_operation_ref = :operationRef")
        .param("operationRef", operationRef.value())
        .query(JdbcLedgerOperationJournal::map)
        .optional();
  }

  private JournalEntry find(LedgerOperationType type, String idempotencyKey) {
    return jdbc.sql(
            """
            SELECT * FROM ledger_operations
            WHERE operation_type = :operationType AND idempotency_key = :idempotencyKey
            """)
        .param("operationType", databaseValue(type))
        .param("idempotencyKey", idempotencyKey)
        .query(JdbcLedgerOperationJournal::map)
        .single();
  }

  private JournalEntry find(OperationId operationId) {
    return jdbc.sql("SELECT * FROM ledger_operations WHERE operation_id = :operationId")
        .param("operationId", operationId.value())
        .query(JdbcLedgerOperationJournal::map)
        .single();
  }

  private static JournalEntry map(ResultSet resultSet, int rowNumber) throws SQLException {
    String operationRef = resultSet.getString("ledger_operation_ref");
    String resultCode = resultSet.getString("result_code");
    String resultHash = resultSet.getString("result_hash");
    OffsetDateTime finalizedAt = resultSet.getObject("finalized_at", OffsetDateTime.class);
    return new JournalEntry(
        new OperationId(resultSet.getObject("operation_id", UUID.class)),
        new PolicyId(resultSet.getObject("policy_id", UUID.class)),
        LedgerOperationType.valueOf(resultSet.getString("operation_type").toUpperCase()),
        resultSet.getString("idempotency_key"),
        resultSet.getString("request_hash"),
        LedgerBackend.valueOf(resultSet.getString("ledger_backend").toUpperCase()),
        new ActorRef(resultSet.getString("actor_ref")),
        Optional.ofNullable(resultSet.getObject("payout_id", UUID.class)).map(PayoutId::new),
        LedgerOperationState.valueOf(resultSet.getString("status").toUpperCase()),
        Optional.ofNullable(operationRef).map(LedgerOperationRef::new),
        Optional.ofNullable(resultCode).map(ReasonCode::valueOf),
        Optional.ofNullable(resultHash),
        resultSet.getObject("created_at", OffsetDateTime.class).toInstant(),
        Optional.ofNullable(finalizedAt).map(OffsetDateTime::toInstant));
  }

  private static String databaseValue(Enum<?> value) {
    return value.name().toLowerCase(java.util.Locale.ROOT);
  }

  private static OffsetDateTime offset(java.time.Instant value) {
    return value.atOffset(ZoneOffset.UTC);
  }
}

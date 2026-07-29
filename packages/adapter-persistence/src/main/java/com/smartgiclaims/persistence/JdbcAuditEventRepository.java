package com.smartgiclaims.persistence;

import com.smartgiclaims.application.port.ledger.LedgerBackend;
import com.smartgiclaims.application.port.ledger.LedgerOperationRef;
import com.smartgiclaims.application.port.persistence.AuditEvent;
import com.smartgiclaims.application.port.persistence.AuditEventRepository;
import com.smartgiclaims.domain.PolicyId;
import com.smartgiclaims.domain.ReasonCode;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;

public final class JdbcAuditEventRepository implements AuditEventRepository {
  private final JdbcClient jdbc;

  public JdbcAuditEventRepository(JdbcClient jdbc) {
    this.jdbc = java.util.Objects.requireNonNull(jdbc, "jdbc must not be null");
  }

  @Override
  public void append(AuditEvent event) {
    int inserted =
        jdbc.sql(
                """
                INSERT INTO audit_events (
                    event_id, occurred_at, correlation_id, actor_type, actor_id,
                    action, entity_type, entity_id, before_state, after_state,
                    reason_code, request_hash, ledger_backend, ledger_operation_ref,
                    payout_attempt_ref, outcome, details
                ) VALUES (
                    :eventId, :occurredAt, :correlationId, :actorType, :actorId,
                    :action, :entityType, :entityId, :beforeState, :afterState,
                    :reasonCode, :requestHash, :ledgerBackend, :ledgerOperationRef,
                    :payoutAttemptRef, :outcome, '{}'::jsonb
                )
                ON CONFLICT (event_id) DO NOTHING
                """)
            .param("eventId", event.eventId())
            .param("occurredAt", event.occurredAt().atOffset(ZoneOffset.UTC))
            .param("correlationId", event.correlationId())
            .param("actorType", event.actorType())
            .param("actorId", event.actorId())
            .param("action", event.action())
            .param("entityType", event.entityType())
            .param("entityId", event.entityId().value())
            .param("beforeState", event.beforeState().orElse(null))
            .param("afterState", event.afterState().orElse(null))
            .param("reasonCode", event.reasonCode().map(Enum::name).orElse(null))
            .param(
                "ledgerBackend",
                event
                    .ledgerBackend()
                    .map(value -> value.name().toLowerCase(Locale.ROOT))
                    .orElse(null))
            .param("requestHash", event.requestHash())
            .param(
                "ledgerOperationRef",
                event.ledgerOperationRef().map(LedgerOperationRef::value).orElse(null))
            .param("payoutAttemptRef", event.payoutAttemptRef().orElse(null))
            .param("outcome", event.outcome())
            .update();
    if (inserted == 0 && !find(event.eventId()).equals(event)) {
      throw new IllegalStateException("audit event ID already contains different evidence");
    }
  }

  private AuditEvent find(UUID eventId) {
    return jdbc.sql("SELECT * FROM audit_events WHERE event_id = :eventId")
        .param("eventId", eventId)
        .query(JdbcAuditEventRepository::map)
        .single();
  }

  private static AuditEvent map(ResultSet resultSet, int rowNumber) throws SQLException {
    String reasonCode = resultSet.getString("reason_code");
    String ledgerBackend = resultSet.getString("ledger_backend");
    String ledgerOperationRef = resultSet.getString("ledger_operation_ref");
    return new AuditEvent(
        resultSet.getObject("event_id", UUID.class),
        resultSet.getObject("occurred_at", OffsetDateTime.class).toInstant(),
        resultSet.getString("correlation_id"),
        resultSet.getString("actor_type"),
        resultSet.getString("actor_id"),
        resultSet.getString("action"),
        resultSet.getString("entity_type"),
        new PolicyId(resultSet.getObject("entity_id", UUID.class)),
        Optional.ofNullable(resultSet.getString("before_state")),
        Optional.ofNullable(resultSet.getString("after_state")),
        Optional.ofNullable(reasonCode).map(ReasonCode::valueOf),
        resultSet.getString("request_hash"),
        Optional.ofNullable(ledgerBackend)
            .map(value -> LedgerBackend.valueOf(value.toUpperCase(Locale.ROOT))),
        Optional.ofNullable(ledgerOperationRef).map(LedgerOperationRef::new),
        Optional.ofNullable(resultSet.getString("payout_attempt_ref")),
        resultSet.getString("outcome"));
  }
}

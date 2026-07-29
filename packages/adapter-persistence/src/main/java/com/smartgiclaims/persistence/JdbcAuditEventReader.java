package com.smartgiclaims.persistence;

import com.smartgiclaims.application.port.ledger.LedgerBackend;
import com.smartgiclaims.application.port.ledger.LedgerOperationRef;
import com.smartgiclaims.application.port.persistence.AuditEvent;
import com.smartgiclaims.application.port.persistence.AuditEventReader;
import com.smartgiclaims.domain.PolicyId;
import com.smartgiclaims.domain.ReasonCode;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;

public final class JdbcAuditEventReader implements AuditEventReader {
  private final JdbcClient jdbc;

  public JdbcAuditEventReader(JdbcClient jdbc) {
    this.jdbc = java.util.Objects.requireNonNull(jdbc, "jdbc must not be null");
  }

  @Override
  public List<AuditEvent> findByPolicyId(PolicyId policyId) {
    return jdbc.sql(
            """
            SELECT * FROM audit_events
            WHERE entity_type = 'POLICY' AND entity_id = :policyId
            ORDER BY occurred_at, event_id
            """)
        .param("policyId", policyId.value())
        .query(JdbcAuditEventReader::map)
        .list();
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

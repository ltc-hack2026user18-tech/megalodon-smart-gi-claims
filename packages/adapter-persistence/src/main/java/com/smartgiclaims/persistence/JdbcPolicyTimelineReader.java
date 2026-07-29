package com.smartgiclaims.persistence;

import com.smartgiclaims.application.port.ledger.LedgerBackend;
import com.smartgiclaims.application.port.ledger.LedgerOperationRef;
import com.smartgiclaims.application.port.persistence.PolicyTimelineReader;
import com.smartgiclaims.application.timeline.PolicyTimelineAction;
import com.smartgiclaims.application.timeline.PolicyTimelineEntry;
import com.smartgiclaims.application.timeline.PolicyTimelineEntryType;
import com.smartgiclaims.application.timeline.PolicyTimelineStatus;
import com.smartgiclaims.domain.PayoutId;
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

public final class JdbcPolicyTimelineReader implements PolicyTimelineReader {
  private final JdbcClient jdbc;

  public JdbcPolicyTimelineReader(JdbcClient jdbc) {
    this.jdbc = java.util.Objects.requireNonNull(jdbc, "jdbc must not be null");
  }

  @Override
  public List<PolicyTimelineEntry> findByPolicyId(PolicyId policyId) {
    return jdbc.sql(
            """
            SELECT *
            FROM (
                SELECT
                    operation_id AS entry_id,
                    policy_id,
                    'ledger_operation' AS entry_type,
                    operation_type AS action,
                    status,
                    result_code AS reason_code,
                    ledger_backend,
                    ledger_operation_ref,
                    NULL::uuid AS payout_id,
                    NULL::varchar AS provider_reference,
                    created_at AS occurred_at,
                    finalized_at AS completed_at
                FROM ledger_operations
                WHERE policy_id = :policyId
                UNION ALL
                SELECT
                    payout_id AS entry_id,
                    policy_id,
                    'payout_attempt' AS entry_type,
                    'initiate_payout' AS action,
                    provider_status AS status,
                    NULL::varchar AS reason_code,
                    NULL::varchar AS ledger_backend,
                    NULL::varchar AS ledger_operation_ref,
                    payout_id,
                    provider_reference,
                    created_at AS occurred_at,
                    completed_at
                FROM payout_attempts
                WHERE policy_id = :policyId
            ) timeline
            ORDER BY occurred_at, entry_id
            """)
        .param("policyId", policyId.value())
        .query(JdbcPolicyTimelineReader::map)
        .list();
  }

  private static PolicyTimelineEntry map(ResultSet resultSet, int rowNumber) throws SQLException {
    String ledgerBackend = resultSet.getString("ledger_backend");
    String ledgerOperationRef = resultSet.getString("ledger_operation_ref");
    UUID payoutId = resultSet.getObject("payout_id", UUID.class);
    OffsetDateTime completedAt = resultSet.getObject("completed_at", OffsetDateTime.class);
    return new PolicyTimelineEntry(
        resultSet.getObject("entry_id", UUID.class),
        new PolicyId(resultSet.getObject("policy_id", UUID.class)),
        PolicyTimelineEntryType.valueOf(upper(resultSet.getString("entry_type"))),
        PolicyTimelineAction.valueOf(upper(resultSet.getString("action"))),
        PolicyTimelineStatus.valueOf(upper(resultSet.getString("status"))),
        Optional.ofNullable(resultSet.getString("reason_code")).map(ReasonCode::valueOf),
        Optional.ofNullable(ledgerBackend).map(value -> LedgerBackend.valueOf(upper(value))),
        Optional.ofNullable(ledgerOperationRef).map(LedgerOperationRef::new),
        Optional.ofNullable(payoutId).map(PayoutId::new),
        Optional.ofNullable(resultSet.getString("provider_reference")),
        resultSet.getObject("occurred_at", OffsetDateTime.class).toInstant(),
        Optional.ofNullable(completedAt).map(OffsetDateTime::toInstant));
  }

  private static String upper(String value) {
    return value.toUpperCase(Locale.ROOT);
  }
}

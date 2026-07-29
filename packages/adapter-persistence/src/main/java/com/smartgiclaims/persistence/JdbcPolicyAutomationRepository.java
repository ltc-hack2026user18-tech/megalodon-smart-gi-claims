package com.smartgiclaims.persistence;

import com.smartgiclaims.application.automation.PolicyAutomationState;
import com.smartgiclaims.application.port.persistence.PolicyAutomationRepository;
import com.smartgiclaims.domain.ActorRef;
import com.smartgiclaims.domain.PolicyId;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;

public final class JdbcPolicyAutomationRepository implements PolicyAutomationRepository {
  private final JdbcClient jdbc;

  public JdbcPolicyAutomationRepository(JdbcClient jdbc) {
    this.jdbc = java.util.Objects.requireNonNull(jdbc, "jdbc must not be null");
  }

  @Override
  public Optional<PolicyAutomationState> find(PolicyId policyId) {
    return jdbc.sql("SELECT * FROM policy_automation_state WHERE policy_id = :policyId")
        .param("policyId", policyId.value())
        .query(JdbcPolicyAutomationRepository::map)
        .optional();
  }

  @Override
  public PolicyAutomationState save(PolicyAutomationState state) {
    jdbc.sql(
            """
            INSERT INTO policy_automation_state (
                policy_id, paused, reason_hash, changed_by, updated_at
            ) VALUES (
                :policyId, :paused, :reasonHash, :changedBy, :updatedAt
            )
            ON CONFLICT (policy_id) DO UPDATE
            SET paused = EXCLUDED.paused,
                reason_hash = EXCLUDED.reason_hash,
                changed_by = EXCLUDED.changed_by,
                updated_at = EXCLUDED.updated_at
            """)
        .param("policyId", state.policyId().value())
        .param("paused", state.paused())
        .param("reasonHash", state.reasonHash())
        .param("changedBy", state.changedBy().value())
        .param("updatedAt", state.updatedAt().atOffset(ZoneOffset.UTC))
        .update();
    return find(state.policyId()).orElseThrow();
  }

  private static PolicyAutomationState map(ResultSet resultSet, int rowNumber) throws SQLException {
    return new PolicyAutomationState(
        new PolicyId(resultSet.getObject("policy_id", java.util.UUID.class)),
        resultSet.getBoolean("paused"),
        resultSet.getString("reason_hash"),
        new ActorRef(resultSet.getString("changed_by")),
        resultSet.getObject("updated_at", OffsetDateTime.class).toInstant());
  }
}

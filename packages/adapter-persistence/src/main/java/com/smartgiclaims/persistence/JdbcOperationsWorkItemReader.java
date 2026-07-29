package com.smartgiclaims.persistence;

import com.smartgiclaims.application.operations.OperationsWorkItem;
import com.smartgiclaims.application.port.persistence.OperationsWorkItemReader;
import com.smartgiclaims.domain.PolicyId;
import com.smartgiclaims.domain.ReviewId;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;

public final class JdbcOperationsWorkItemReader implements OperationsWorkItemReader {
  private final JdbcClient jdbc;

  public JdbcOperationsWorkItemReader(JdbcClient jdbc) {
    this.jdbc = java.util.Objects.requireNonNull(jdbc, "jdbc must not be null");
  }

  @Override
  public List<OperationsWorkItem> list(
      Optional<String> type,
      Optional<String> status,
      Optional<Instant> updatedBefore,
      Optional<UUID> policyIdBefore,
      int limit) {
    return jdbc.sql(
            """
            WITH candidates AS (
              SELECT
                b.policy_id,
                CASE
                  WHEN EXISTS (
                    SELECT 1 FROM payout_attempts pa
                    WHERE pa.policy_id = b.policy_id AND pa.provider_status = 'failed'
                      AND NOT EXISTS (
                        SELECT 1 FROM payout_attempts ok
                        WHERE ok.policy_id = b.policy_id AND ok.provider_status = 'succeeded'
                          AND ok.created_at > pa.created_at
                      )
                  ) THEN 'PAYOUT_RETRY'
                  WHEN EXISTS (
                    SELECT 1 FROM ledger_operations lo
                    WHERE lo.policy_id = b.policy_id
                      AND lo.operation_type = 'request_review'
                      AND lo.status = 'finalized'
                      AND NOT EXISTS (
                        SELECT 1 FROM ledger_operations rd
                        WHERE rd.policy_id = b.policy_id
                          AND rd.operation_type = 'submit_review_decision'
                          AND rd.status = 'finalized'
                          AND rd.result_code = 'REVIEW_APPROVED'
                          AND rd.finalized_at > lo.finalized_at
                      )
                      AND (
                        SELECT COUNT(*) FROM ledger_operations rd2
                        WHERE rd2.policy_id = b.policy_id
                          AND rd2.operation_type = 'submit_review_decision'
                          AND rd2.status = 'finalized'
                          AND rd2.finalized_at >= lo.finalized_at
                      ) < 2
                  ) THEN 'REVIEW'
                  WHEN EXISTS (
                    SELECT 1 FROM policy_automation_state pas
                    WHERE pas.policy_id = b.policy_id AND pas.paused = TRUE
                  ) THEN 'AUTOMATION_PAUSED'
                  WHEN EXISTS (
                    SELECT 1 FROM ledger_operations pending
                    WHERE pending.policy_id = b.policy_id
                      AND pending.status IN ('prepared', 'submitted', 'unknown')
                  ) THEN 'PENDING_OPERATION'
                  ELSE NULL
                END AS work_item_type,
                COALESCE(
                  (
                    SELECT MAX(lo.finalized_at)
                    FROM ledger_operations lo
                    WHERE lo.policy_id = b.policy_id AND lo.finalized_at IS NOT NULL
                  ),
                  (
                    SELECT MAX(pa.created_at)
                    FROM payout_attempts pa
                    WHERE pa.policy_id = b.policy_id
                  ),
                  b.bound_at
                ) AS updated_at,
                b.bound_at AS created_at,
                (
                  SELECT lo.result_code
                  FROM ledger_operations lo
                  WHERE lo.policy_id = b.policy_id AND lo.finalized_at IS NOT NULL
                  ORDER BY lo.finalized_at DESC
                  LIMIT 1
                ) AS reason_code,
                EXISTS (
                  SELECT 1 FROM policy_automation_state pas
                  WHERE pas.policy_id = b.policy_id AND pas.paused = TRUE
                ) AS automation_paused,
                (
                  SELECT lo.operation_id
                  FROM ledger_operations lo
                  WHERE lo.policy_id = b.policy_id
                    AND lo.operation_type = 'request_review'
                    AND lo.status = 'finalized'
                  ORDER BY lo.finalized_at DESC
                  LIMIT 1
                ) AS review_id,
                (
                  SELECT lo.result_code
                  FROM ledger_operations lo
                  WHERE lo.policy_id = b.policy_id
                    AND lo.operation_type IN ('request_review', 'submit_review_decision')
                    AND lo.status = 'finalized'
                  ORDER BY lo.finalized_at DESC
                  LIMIT 1
                ) AS review_state,
                (
                  SELECT pa.provider_status
                  FROM payout_attempts pa
                  WHERE pa.policy_id = b.policy_id
                  ORDER BY pa.created_at DESC
                  LIMIT 1
                ) AS payout_state
              FROM policy_ledger_bindings b
            )
            SELECT *
            FROM candidates
            WHERE work_item_type IS NOT NULL
              AND (CAST(:typeFilter AS TEXT) IS NULL OR work_item_type = CAST(:typeFilter AS TEXT))
              AND (
                CAST(:statusFilter AS TEXT) IS NULL
                OR UPPER(reason_code) = UPPER(CAST(:statusFilter AS TEXT))
                OR UPPER(payout_state) = UPPER(CAST(:statusFilter AS TEXT))
                OR UPPER(review_state) = UPPER(CAST(:statusFilter AS TEXT))
                OR (UPPER(CAST(:statusFilter AS TEXT)) = 'PAUSED' AND automation_paused)
              )
              AND (
                CAST(:updatedBefore AS TIMESTAMPTZ) IS NULL
                OR updated_at < CAST(:updatedBefore AS TIMESTAMPTZ)
                OR (
                  updated_at = CAST(:updatedBefore AS TIMESTAMPTZ)
                  AND policy_id < CAST(:policyIdBefore AS UUID)
                )
              )
            ORDER BY updated_at DESC, policy_id DESC
            LIMIT :limit
            """)
        .param("typeFilter", type.orElse(null))
        .param("statusFilter", status.orElse(null))
        .param(
            "updatedBefore",
            updatedBefore.map(value -> value.atOffset(ZoneOffset.UTC)).orElse(null))
        .param("policyIdBefore", policyIdBefore.orElse(null))
        .param("limit", limit)
        .query(this::map)
        .list();
  }

  private OperationsWorkItem map(ResultSet resultSet, int rowNumber) throws SQLException {
    return new OperationsWorkItem(
        new PolicyId(resultSet.getObject("policy_id", UUID.class)),
        resultSet.getString("work_item_type"),
        Optional.ofNullable(resultSet.getString("reason_code")).orElse("OPEN"),
        Optional.ofNullable(resultSet.getString("reason_code")),
        resultSet.getBoolean("automation_paused"),
        Optional.ofNullable(resultSet.getObject("review_id", UUID.class)).map(ReviewId::new),
        Optional.ofNullable(resultSet.getString("review_state")),
        Optional.ofNullable(resultSet.getString("payout_state")),
        resultSet.getObject("created_at", OffsetDateTime.class).toInstant(),
        resultSet.getObject("updated_at", OffsetDateTime.class).toInstant());
  }
}

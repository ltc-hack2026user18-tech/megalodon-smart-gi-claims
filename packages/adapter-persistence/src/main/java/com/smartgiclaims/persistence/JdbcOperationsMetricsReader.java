package com.smartgiclaims.persistence;

import com.smartgiclaims.application.operations.OperationsMetrics;
import com.smartgiclaims.application.port.persistence.OperationsMetricsReader;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Clock;
import org.springframework.jdbc.core.simple.JdbcClient;

public final class JdbcOperationsMetricsReader implements OperationsMetricsReader {
  private final JdbcClient jdbc;
  private final Clock clock;

  public JdbcOperationsMetricsReader(JdbcClient jdbc, Clock clock) {
    this.jdbc = java.util.Objects.requireNonNull(jdbc, "jdbc must not be null");
    this.clock = java.util.Objects.requireNonNull(clock, "clock must not be null");
  }

  @Override
  public OperationsMetrics read() {
    return jdbc.sql(
            """
            SELECT
                (SELECT COUNT(*) FROM policy_ledger_bindings) AS policies,
                COUNT(*) FILTER (WHERE status = 'finalized') AS finalized_operations,
                COUNT(*) FILTER (WHERE status = 'rejected') AS rejected_operations,
                COUNT(*) FILTER (WHERE status IN ('prepared', 'submitted', 'unknown')) AS pending_operations,
                COUNT(*) FILTER (
                    WHERE operation_type = 'submit_observation'
                      AND status = 'finalized'
                      AND result_code = 'THRESHOLD_MET'
                ) AS authorized_claims,
                COUNT(*) FILTER (
                    WHERE operation_type = 'submit_observation'
                      AND status = 'finalized'
                      AND result_code IN ('THRESHOLD_NOT_MET', 'OUTSIDE_COVER_WINDOW')
                ) AS denied_claims,
                COUNT(*) FILTER (WHERE operation_type = 'request_review') AS review_requests,
                COUNT(*) FILTER (WHERE operation_type = 'submit_review_decision') AS review_decisions,
                (SELECT COUNT(*) FROM payout_attempts) AS payout_attempts,
                (SELECT COUNT(*) FROM payout_attempts WHERE provider_status = 'succeeded') AS successful_payouts,
                (SELECT COUNT(*) FROM payout_attempts WHERE provider_status = 'failed') AS failed_payouts,
                COUNT(*) FILTER (
                    WHERE result_code IN (
                        'DUPLICATE_EVENT',
                        'REVIEWER_ALREADY_VOTED',
                        'DUPLICATE_PAYOUT'
                    )
                ) AS duplicate_rejections,
                COALESCE(
                    AVG(EXTRACT(EPOCH FROM (finalized_at - created_at)) * 1000)
                        FILTER (
                            WHERE operation_type = 'submit_observation'
                              AND status = 'finalized'
                              AND finalized_at IS NOT NULL
                        ),
                    0
                )::BIGINT AS observation_to_decision_milliseconds,
                COALESCE(
                    (
                        SELECT AVG(EXTRACT(EPOCH FROM (settlement.finalized_at - decision.finalized_at)) * 1000)
                        FROM ledger_operations settlement
                        JOIN LATERAL (
                            SELECT candidate.finalized_at
                            FROM ledger_operations candidate
                            WHERE candidate.policy_id = settlement.policy_id
                              AND candidate.operation_type IN (
                                  'submit_observation',
                                  'submit_review_decision'
                              )
                              AND candidate.status = 'finalized'
                              AND candidate.result_code IN ('THRESHOLD_MET', 'REVIEW_APPROVED')
                              AND candidate.finalized_at <= settlement.finalized_at
                            ORDER BY candidate.finalized_at DESC, candidate.operation_id DESC
                            LIMIT 1
                        ) decision ON TRUE
                        WHERE settlement.operation_type = 'record_settlement'
                          AND settlement.status = 'finalized'
                          AND settlement.result_code = 'CLAIM_SETTLED'
                    ),
                    0
                )::BIGINT AS decision_to_settlement_milliseconds,
                COUNT(DISTINCT policy_id) FILTER (
                    WHERE operation_type = 'submit_observation'
                      AND status = 'finalized'
                      AND result_code IN (
                          'THRESHOLD_MET',
                          'THRESHOLD_NOT_MET',
                          'OUTSIDE_COVER_WINDOW'
                      )
                ) AS unique_observation_claims,
                COUNT(DISTINCT policy_id) FILTER (
                    WHERE operation_type = 'submit_observation'
                      AND status = 'finalized'
                      AND result_code = 'THRESHOLD_MET'
                ) AS straight_through_eligible_claims
            FROM ledger_operations
            """)
        .query(this::map)
        .single();
  }

  private OperationsMetrics map(ResultSet resultSet, int rowNumber) throws SQLException {
    long uniqueClaims = resultSet.getLong("unique_observation_claims");
    long straightThroughEligible = resultSet.getLong("straight_through_eligible_claims");
    int straightThroughRate =
        uniqueClaims == 0 ? 0 : Math.toIntExact((straightThroughEligible * 10_000L) / uniqueClaims);
    return new OperationsMetrics(
        resultSet.getLong("policies"),
        resultSet.getLong("finalized_operations"),
        resultSet.getLong("rejected_operations"),
        resultSet.getLong("pending_operations"),
        resultSet.getLong("authorized_claims"),
        resultSet.getLong("denied_claims"),
        resultSet.getLong("review_requests"),
        resultSet.getLong("review_decisions"),
        resultSet.getLong("payout_attempts"),
        resultSet.getLong("successful_payouts"),
        resultSet.getLong("failed_payouts"),
        resultSet.getLong("duplicate_rejections"),
        resultSet.getLong("observation_to_decision_milliseconds"),
        resultSet.getLong("decision_to_settlement_milliseconds"),
        uniqueClaims,
        straightThroughEligible,
        straightThroughRate,
        clock.instant());
  }
}

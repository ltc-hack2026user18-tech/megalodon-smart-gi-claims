package com.smartgiclaims.persistence;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

@Testcontainers
class JdbcOperationsMetricsReaderIntegrationTest {
  private static final Instant NOW = Instant.parse("2026-07-28T00:00:00Z");

  @Container
  private static final PostgreSQLContainer POSTGRES =
      new PostgreSQLContainer("postgres:16.9-alpine");

  private JdbcClient jdbc;

  @BeforeEach
  void setUp() {
    Flyway.configure()
        .dataSource(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword())
        .load()
        .migrate();
    jdbc =
        JdbcClient.create(
            new DriverManagerDataSource(
                POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword()));
    jdbc.sql(
            "TRUNCATE audit_events, payout_attempts, policy_ledger_bindings, ledger_operations CASCADE")
        .update();
  }

  @Test
  void calculatesJudgeMetricsFromUniquePoliciesAndLatestGoverningDecisions() {
    UUID automaticPolicy = UUID.fromString("0190f1d0-8e30-7000-8000-000000000061");
    UUID reviewedPolicy = UUID.fromString("0190f1d0-8e30-7000-8000-000000000062");
    UUID latestDecisionPolicy = UUID.fromString("0190f1d0-8e30-7000-8000-000000000063");
    insertBinding(automaticPolicy);
    insertBinding(reviewedPolicy);
    insertBinding(latestDecisionPolicy);

    insertOperation(automaticPolicy, "submit_observation", "THRESHOLD_MET", 0, 2, "finalized");
    insertOperation(automaticPolicy, "record_settlement", "CLAIM_SETTLED", 11, 12, "finalized");

    insertOperation(reviewedPolicy, "submit_observation", "THRESHOLD_NOT_MET", 0, 4, "finalized");
    insertOperation(reviewedPolicy, "submit_review_decision", "REVIEW_APPROVED", 5, 7, "finalized");
    insertOperation(reviewedPolicy, "record_settlement", "CLAIM_SETTLED", 16, 17, "finalized");

    insertOperation(latestDecisionPolicy, "submit_observation", "THRESHOLD_MET", 0, 6, "finalized");
    insertOperation(
        latestDecisionPolicy, "submit_review_decision", "REVIEW_APPROVED", 8, 10, "finalized");
    insertOperation(
        latestDecisionPolicy, "record_settlement", "CLAIM_SETTLED", 19, 20, "finalized");

    insertOperation(automaticPolicy, "submit_observation", "DUPLICATE_EVENT", 21, 22, "rejected");
    insertOperation(
        reviewedPolicy, "submit_review_decision", "REVIEWER_ALREADY_VOTED", 21, 22, "rejected");
    insertOperation(
        latestDecisionPolicy, "record_settlement", "DUPLICATE_PAYOUT", 21, 22, "rejected");

    var metrics = new JdbcOperationsMetricsReader(jdbc, Clock.fixed(NOW, ZoneOffset.UTC)).read();

    assertEquals(3, metrics.policies());
    assertEquals(2, metrics.authorizedClaims());
    assertEquals(1, metrics.deniedClaims());
    assertEquals(3, metrics.duplicateRejections());
    assertEquals(4_000, metrics.observationToDecisionAverageMilliseconds());
    assertEquals(10_000, metrics.decisionToSettlementAverageMilliseconds());
    assertEquals(3, metrics.uniqueObservationClaims());
    assertEquals(2, metrics.straightThroughEligibleClaims());
    assertEquals(6_666, metrics.straightThroughRateBasisPoints());
    assertEquals(NOW, metrics.measuredAt());
  }

  private void insertBinding(UUID policyId) {
    jdbc.sql(
            """
            INSERT INTO policy_ledger_bindings (
                policy_id, ledger_backend, ledger_network, ledger_policy_ref,
                contract_schema_version, bound_at, policyholder_ref
            ) VALUES (
                :policyId, 'mock', 'local', :ledgerPolicyRef, '1', :boundAt, :policyholderRef
            )
            """)
        .param("policyId", policyId)
        .param("ledgerPolicyRef", "mock:policy:" + policyId)
        .param("boundAt", OffsetDateTime.ofInstant(NOW, ZoneOffset.UTC))
        .param("policyholderRef", "customer:" + policyId)
        .update();
  }

  private void insertOperation(
      UUID policyId,
      String operationType,
      String resultCode,
      long createdOffsetSeconds,
      long finalizedOffsetSeconds,
      String status) {
    UUID operationId = UUID.randomUUID();
    jdbc.sql(
            """
            INSERT INTO ledger_operations (
                operation_id, policy_id, operation_type, idempotency_key, request_hash,
                ledger_backend, status, attempt_count, result_code, result_hash,
                created_at, finalized_at, actor_ref
            ) VALUES (
                :operationId, :policyId, :operationType, :idempotencyKey, :requestHash,
                'mock', :status, 1, :resultCode, :resultHash,
                :createdAt, :finalizedAt, 'system:metrics-test'
            )
            """)
        .param("operationId", operationId)
        .param("policyId", policyId)
        .param("operationType", operationType)
        .param("idempotencyKey", "metrics-" + operationId)
        .param("requestHash", "sha256:request-" + operationId)
        .param("status", status)
        .param("resultCode", resultCode)
        .param("resultHash", "sha256:result-" + operationId)
        .param(
            "createdAt",
            OffsetDateTime.ofInstant(NOW.plusSeconds(createdOffsetSeconds), ZoneOffset.UTC))
        .param(
            "finalizedAt",
            OffsetDateTime.ofInstant(NOW.plusSeconds(finalizedOffsetSeconds), ZoneOffset.UTC))
        .update();
  }
}

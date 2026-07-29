package com.smartgiclaims.persistence;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.smartgiclaims.application.port.ledger.LedgerBackend;
import com.smartgiclaims.application.port.ledger.OperationCursor;
import com.smartgiclaims.application.port.persistence.LedgerCheckpoint;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

@Testcontainers
class OperationalFoundationMigrationTest {
  private static final String POLICY_ID_PARAM = "policyId";

  @Container
  private static final PostgreSQLContainer POSTGRES =
      new PostgreSQLContainer("postgres:16.9-alpine");

  private static JdbcClient jdbcClient;

  @BeforeAll
  static void migrate() {
    Flyway.configure()
        .dataSource(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword())
        .load()
        .migrate();

    DriverManagerDataSource dataSource =
        new DriverManagerDataSource(
            POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
    jdbcClient = JdbcClient.create(dataSource);
  }

  @Test
  void createsTheJournalOutboxAuditAndBindingTables() {
    Integer tableCount =
        jdbcClient
            .sql(
                """
                                SELECT COUNT(*)
                                FROM information_schema.tables
                                WHERE table_schema = 'public'
                                  AND table_name IN (
                                      'policy_ledger_bindings',
                                      'ledger_operations',
                                      'ledger_checkpoints',
                                      'outbox_events',
                                      'audit_events',
                                      'payout_attempts',
                                      'quotes',
                                      'onboarding_sessions',
                                      'policy_automation_state',
                                      'policy_documents'
                                  )
                                """)
            .query(Integer.class)
            .single();

    assertEquals(10, tableCount);
  }

  @Test
  void persistsAndAdvancesLedgerCheckpoint() {
    JdbcLedgerCheckpointRepository checkpoints = new JdbcLedgerCheckpointRepository(jdbcClient);
    checkpoints.save(
        new LedgerCheckpoint(
            "canton-reconciliation",
            LedgerBackend.CANTON,
            new OperationCursor("41"),
            Instant.parse("2026-07-26T00:00:00Z")));
    checkpoints.save(
        new LedgerCheckpoint(
            "canton-reconciliation",
            LedgerBackend.CANTON,
            new OperationCursor("84"),
            Instant.parse("2026-07-26T00:01:00Z")));

    LedgerCheckpoint checkpoint =
        checkpoints.find("canton-reconciliation", LedgerBackend.CANTON).orElseThrow();

    assertEquals(new OperationCursor("84"), checkpoint.cursor());
    assertEquals(Instant.parse("2026-07-26T00:01:00Z"), checkpoint.updatedAt());
  }

  @Test
  void rejectsDuplicateIdempotencyKeysForTheSameOperationType() {
    UUID policyId = UUID.randomUUID();
    insertOperation(UUID.randomUUID(), policyId, "issue-duplicate");

    assertThrows(
        DataAccessException.class,
        () -> insertOperation(UUID.randomUUID(), policyId, "issue-duplicate"));
  }

  @Test
  void preventsChangesToLedgerBindingsAndAuditEvents() {
    UUID policyId = UUID.randomUUID();
    jdbcClient
        .sql(
            """
                        INSERT INTO policy_ledger_bindings (
                            policy_id,
                            policyholder_ref,
                            ledger_backend,
                            ledger_network,
                            ledger_policy_ref,
                            contract_schema_version,
                            bound_at
                        ) VALUES (
                            :policyId, 'customer:migration-test',
                            'mock', 'local', :ledgerRef, '1', :boundAt
                        )
                        """)
        .param(POLICY_ID_PARAM, policyId)
        .param("ledgerRef", "policy:" + policyId)
        .param("boundAt", now())
        .update();

    assertThrows(
        DataAccessException.class,
        () ->
            jdbcClient
                .sql(
                    "UPDATE policy_ledger_bindings SET ledger_backend = 'canton' "
                        + "WHERE policy_id = :policyId")
                .param(POLICY_ID_PARAM, policyId)
                .update());

    UUID auditId = UUID.randomUUID();
    jdbcClient
        .sql(
            """
                        INSERT INTO audit_events (
                            event_id,
                            occurred_at,
                            correlation_id,
                            actor_type,
                            actor_id,
                            action,
                            entity_type,
                            entity_id,
                            outcome
                        ) VALUES (
                            :eventId,
                            :occurredAt,
                            'correlation-1',
                            'system',
                            'test',
                            'policy_issued',
                            'policy',
                            :entityId,
                            'success'
                        )
                        """)
        .param("eventId", auditId)
        .param("occurredAt", now())
        .param("entityId", policyId)
        .update();

    assertThrows(
        DataAccessException.class,
        () ->
            jdbcClient
                .sql("DELETE FROM audit_events WHERE event_id = :eventId")
                .param("eventId", auditId)
                .update());
  }

  private static void insertOperation(UUID operationId, UUID policyId, String idempotencyKey) {
    jdbcClient
        .sql(
            """
                        INSERT INTO ledger_operations (
                            operation_id,
                            policy_id,
                            operation_type,
                            idempotency_key,
                            request_hash,
                            ledger_backend,
                            actor_ref,
                            status,
                            created_at
                        ) VALUES (
                            :operationId,
                            :policyId,
                            'issue_policy',
                            :idempotencyKey,
                            :requestHash,
                            'mock',
                            'system:migration-test',
                            'prepared',
                            :createdAt
                        )
                        """)
        .param("operationId", operationId)
        .param(POLICY_ID_PARAM, policyId)
        .param("idempotencyKey", idempotencyKey)
        .param("requestHash", "sha256:" + operationId)
        .param("createdAt", now())
        .update();
  }

  private static OffsetDateTime now() {
    return OffsetDateTime.now(ZoneOffset.UTC);
  }
}

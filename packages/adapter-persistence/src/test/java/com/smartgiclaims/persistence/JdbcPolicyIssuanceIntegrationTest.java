package com.smartgiclaims.persistence;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.smartgiclaims.application.IdempotencyConflictException;
import com.smartgiclaims.application.policy.IssuePolicyResult;
import com.smartgiclaims.application.policy.IssuePolicyService;
import com.smartgiclaims.application.port.ledger.IssuePolicyCommand;
import com.smartgiclaims.application.port.ledger.LedgerBackend;
import com.smartgiclaims.domain.ActorRef;
import com.smartgiclaims.domain.CoverWindow;
import com.smartgiclaims.domain.Money;
import com.smartgiclaims.domain.PolicyId;
import com.smartgiclaims.ledger.mock.MockClaimsLedger;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

@Testcontainers
class JdbcPolicyIssuanceIntegrationTest {
  private static final Instant NOW = Instant.parse("2026-07-26T00:00:00Z");

  @Container
  private static final PostgreSQLContainer POSTGRES =
      new PostgreSQLContainer("postgres:16.9-alpine");

  private JdbcClient jdbc;
  private IssuePolicyService service;

  @BeforeEach
  void setUp() {
    Flyway.configure()
        .dataSource(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword())
        .load()
        .migrate();
    DriverManagerDataSource dataSource =
        new DriverManagerDataSource(
            POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
    jdbc = JdbcClient.create(dataSource);
    jdbc.sql(
            "TRUNCATE audit_events, payout_attempts, policy_ledger_bindings, ledger_operations CASCADE")
        .update();
    service =
        new IssuePolicyService(
            new MockClaimsLedger(Clock.fixed(NOW, ZoneOffset.UTC)),
            LedgerBackend.MOCK,
            "local",
            "1",
            new JdbcAuditEventRepository(jdbc),
            new JdbcLedgerOperationJournal(jdbc),
            new JdbcPolicyLedgerBindingRepository(jdbc),
            new SpringTransactionRunner(
                new TransactionTemplate(new DataSourceTransactionManager(dataSource))),
            () -> UUID.fromString("0190f1d0-8e30-7000-8000-000000000099"),
            Clock.fixed(NOW, ZoneOffset.UTC));
  }

  @Test
  void persistsOneFinalizedOperationAndImmutableBindingAcrossReplay() {
    IssuePolicyCommand command = command("issue-policy-1", "metadata:one");

    IssuePolicyResult first = service.issue(command);
    IssuePolicyResult replay = service.issue(command);

    assertEquals(first, replay);
    assertEquals(
        1, jdbc.sql("SELECT COUNT(*) FROM ledger_operations").query(Integer.class).single());
    assertEquals(
        "finalized", jdbc.sql("SELECT status FROM ledger_operations").query(String.class).single());
    assertEquals(
        1, jdbc.sql("SELECT COUNT(*) FROM policy_ledger_bindings").query(Integer.class).single());
    assertEquals(1, jdbc.sql("SELECT COUNT(*) FROM audit_events").query(Integer.class).single());
    assertEquals(
        "insurer:weather-income-shield",
        jdbc.sql("SELECT actor_type || ':' || actor_id FROM audit_events")
            .query(String.class)
            .single());
  }

  @Test
  void rejectsReusingTheIdempotencyKeyWithDifferentContent() {
    service.issue(command("issue-policy-1", "metadata:one"));

    assertThrows(
        IdempotencyConflictException.class,
        () -> service.issue(command("issue-policy-1", "metadata:changed")));
  }

  private static IssuePolicyCommand command(String idempotencyKey, String metadataHash) {
    return new IssuePolicyCommand(
        new PolicyId(UUID.fromString("0190f1d0-8e30-7000-8000-000000000001")),
        new ActorRef("insurer:weather-income-shield"),
        new ActorRef("customer:synthetic-001"),
        "weather-income-shield@1",
        new CoverWindow(
            Instant.parse("2026-07-26T00:00:00Z"), Instant.parse("2026-08-02T00:00:00Z")),
        "location:blr-zone-1",
        50,
        Money.inr(100_000),
        metadataHash,
        idempotencyKey);
  }
}

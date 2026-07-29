package com.smartgiclaims.persistence;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.smartgiclaims.application.payout.InitiatePayoutInput;
import com.smartgiclaims.application.payout.InitiatePayoutService;
import com.smartgiclaims.application.port.ledger.IssuePolicyCommand;
import com.smartgiclaims.application.port.ledger.LedgerBackend;
import com.smartgiclaims.application.port.ledger.LedgerPolicyRef;
import com.smartgiclaims.application.port.ledger.ObservationCommand;
import com.smartgiclaims.application.port.payout.PayoutProviderStatus;
import com.smartgiclaims.application.port.persistence.PolicyLedgerBinding;
import com.smartgiclaims.application.timeline.PolicyTimelineAction;
import com.smartgiclaims.application.timeline.PolicyTimelineStatus;
import com.smartgiclaims.domain.ActorRef;
import com.smartgiclaims.domain.CoverWindow;
import com.smartgiclaims.domain.Money;
import com.smartgiclaims.domain.PayoutStatus;
import com.smartgiclaims.domain.PolicyId;
import com.smartgiclaims.domain.PolicyStatus;
import com.smartgiclaims.ledger.mock.MockClaimsLedger;
import com.smartgiclaims.payout.mock.MockPayoutProvider;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayDeque;
import java.util.List;
import java.util.Queue;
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
class JdbcPayoutFlowIntegrationTest {
  private static final Instant NOW = Instant.parse("2026-07-26T00:00:00Z");

  @Container
  private static final PostgreSQLContainer POSTGRES =
      new PostgreSQLContainer("postgres:16.9-alpine");

  private JdbcClient jdbc;
  private MockClaimsLedger ledger;
  private InitiatePayoutService payouts;
  private PolicyId policyId;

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

    Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);
    ledger = new MockClaimsLedger(clock);
    policyId = new PolicyId(UUID.fromString("0190f1d0-8e30-7000-8000-000000000050"));
    IssuePolicyCommand issue =
        new IssuePolicyCommand(
            policyId,
            new ActorRef("insurer:weather-income-shield"),
            new ActorRef("customer:synthetic-050"),
            "weather-income-shield@1",
            new CoverWindow(NOW, NOW.plusSeconds(604_800)),
            "location:blr-zone-5",
            50,
            Money.inr(100_000),
            "sha256:policy-050",
            "issue-050");
    ledger.issuePolicy(issue);
    ledger.submitObservation(
        new ObservationCommand(
            policyId,
            new ActorRef("oracle:weather-simulator"),
            "event-050",
            NOW.plusSeconds(3600),
            55,
            "sha256:event-050",
            "observe-050"));

    JdbcPolicyLedgerBindingRepository bindings = new JdbcPolicyLedgerBindingRepository(jdbc);
    bindings.saveImmutable(
        new PolicyLedgerBinding(
            policyId,
            new ActorRef("customer:synthetic-050"),
            LedgerBackend.MOCK,
            "local",
            new LedgerPolicyRef("mock:policy:" + policyId),
            "1",
            NOW));
    Queue<UUID> ids =
        new ArrayDeque<>(
            List.of(
                UUID.fromString("0190f1d0-8e30-7000-8000-000000000051"),
                UUID.fromString("0190f1d0-8e30-7000-8000-000000000052"),
                UUID.fromString("0190f1d0-8e30-7000-8000-000000000053"),
                UUID.fromString("0190f1d0-8e30-7000-8000-000000000054"),
                UUID.fromString("0190f1d0-8e30-7000-8000-000000000055"),
                UUID.fromString("0190f1d0-8e30-7000-8000-000000000056")));
    payouts =
        new InitiatePayoutService(
            backend -> ledger,
            new MockPayoutProvider(
                clock, List.of(PayoutProviderStatus.FAILED, PayoutProviderStatus.SUCCEEDED)),
            new JdbcPayoutAttemptRepository(jdbc),
            new JdbcAuditEventRepository(jdbc),
            new JdbcLedgerOperationJournal(jdbc),
            bindings,
            new SpringTransactionRunner(
                new TransactionTemplate(new DataSourceTransactionManager(dataSource))),
            ids::remove,
            clock);
  }

  @Test
  void recordsFailureReplaysExactlyAndSettlesOneSuccessfulRetry() {
    InitiatePayoutInput first =
        new InitiatePayoutInput(policyId, new ActorRef("payout:operator"), "payout-050-fail");
    InitiatePayoutInput retry =
        new InitiatePayoutInput(policyId, new ActorRef("payout:operator"), "payout-050-retry");

    var failure = payouts.initiate(first);
    var replay = payouts.initiate(first);
    var success = payouts.initiate(retry);
    var successReplay = payouts.initiate(retry);

    assertEquals(PayoutProviderStatus.FAILED, failure.providerStatus());
    assertEquals(failure, replay);
    assertEquals(PayoutProviderStatus.SUCCEEDED, success.providerStatus());
    assertEquals(success, successReplay);
    assertEquals(
        PolicyStatus.CLAIMED,
        ledger.getPolicyState(new LedgerPolicyRef("mock:policy:" + policyId)).policyStatus());
    assertEquals(
        PayoutStatus.CLAIM_SETTLED,
        ledger
            .getPolicyState(new LedgerPolicyRef("mock:policy:" + policyId))
            .payoutStatus()
            .orElseThrow());
    assertEquals(2, jdbc.sql("SELECT COUNT(*) FROM payout_attempts").query(Integer.class).single());
    assertEquals(
        2,
        jdbc.sql(
                "SELECT COUNT(*) FROM ledger_operations WHERE operation_type = 'record_settlement'")
            .query(Integer.class)
            .single());
    assertEquals(
        2,
        jdbc.sql("SELECT COUNT(*) FROM audit_events WHERE entity_id = :policyId")
            .param("policyId", policyId.value())
            .query(Integer.class)
            .single());
    assertEquals(
        2,
        jdbc.sql(
                "SELECT COUNT(*) FROM audit_events WHERE actor_type = 'payout' AND actor_id = 'operator' AND payout_attempt_ref IS NOT NULL")
            .query(Integer.class)
            .single());
    var timeline = new JdbcPolicyTimelineReader(jdbc).findByPolicyId(policyId);
    assertEquals(4, timeline.size());
    assertEquals(
        List.of(
            PolicyTimelineAction.INITIATE_PAYOUT,
            PolicyTimelineAction.RECORD_SETTLEMENT,
            PolicyTimelineAction.INITIATE_PAYOUT,
            PolicyTimelineAction.RECORD_SETTLEMENT),
        timeline.stream().map(entry -> entry.action()).toList());
    assertEquals(
        List.of(
            PolicyTimelineStatus.FAILED,
            PolicyTimelineStatus.FINALIZED,
            PolicyTimelineStatus.SUCCEEDED,
            PolicyTimelineStatus.FINALIZED),
        timeline.stream().map(entry -> entry.status()).toList());
  }
}

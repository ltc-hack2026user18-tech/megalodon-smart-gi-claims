package com.smartgiclaims.ledger.mock;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.smartgiclaims.conformance.ClaimsLedgerConformance;
import com.smartgiclaims.conformance.ClaimsLedgerConformanceProfile;
import com.smartgiclaims.domain.ActorRef;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class MockClaimsLedgerConformanceTest {
  @Test
  void passesSharedGovernedLifecycle() {
    Instant startsAt = Instant.parse("2026-07-27T00:00:00Z");
    ActorRef issuer = new ActorRef("insurer:conformance");
    ActorRef policyholder = new ActorRef("customer:conformance");
    ActorRef oracle = new ActorRef("oracle:conformance");
    ActorRef maker = new ActorRef("reviewer:conformance-maker");
    ActorRef checker = new ActorRef("reviewer:conformance-checker");
    ActorRef payout = new ActorRef("payout:conformance");
    MockClaimsLedger ledger =
        new MockClaimsLedger(
            Clock.fixed(startsAt, ZoneOffset.UTC),
            Set.of(oracle),
            Set.of(maker, checker),
            Set.of(payout));

    var report =
        ClaimsLedgerConformance.verifyGovernedLifecycle(
            new ClaimsLedgerConformanceProfile(
                "MOCK", ledger, issuer, policyholder, oracle, maker, checker, payout, startsAt));

    assertEquals(7, report.passedScenarios().size());
    assertEquals(
        List.of(
            "ISSUE_AND_REPLAY",
            "BELOW_THRESHOLD_DENIAL",
            "DUPLICATE_EVENT_REJECTION",
            "POLICYHOLDER_REVIEW",
            "TWO_REVIEWER_APPROVAL",
            "PAYOUT_FAILURE_AND_RETRY",
            "FINAL_STATE_QUERY"),
        report.passedScenarios());
  }
}

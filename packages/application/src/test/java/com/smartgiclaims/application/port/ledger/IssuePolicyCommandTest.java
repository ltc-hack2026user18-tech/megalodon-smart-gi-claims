package com.smartgiclaims.application.port.ledger;

import static org.junit.jupiter.api.Assertions.assertThrows;

import com.smartgiclaims.domain.ActorRef;
import com.smartgiclaims.domain.CoverWindow;
import com.smartgiclaims.domain.Money;
import com.smartgiclaims.domain.PolicyId;
import java.time.Instant;
import org.junit.jupiter.api.Test;

class IssuePolicyCommandTest {
  @Test
  void rejectsNegativeRainfallThreshold() {
    Instant start = Instant.parse("2026-07-26T00:00:00Z");

    assertThrows(
        IllegalArgumentException.class,
        () ->
            new IssuePolicyCommand(
                PolicyId.random(),
                new ActorRef("insurer"),
                new ActorRef("policyholder"),
                "weather-income-v1",
                new CoverWindow(start, start.plusSeconds(86_400)),
                "sha256:location",
                -1,
                Money.inr(100_000),
                "sha256:metadata",
                "issue-1"));
  }
}

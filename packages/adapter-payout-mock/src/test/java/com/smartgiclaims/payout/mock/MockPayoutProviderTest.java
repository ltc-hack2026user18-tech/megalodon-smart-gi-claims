package com.smartgiclaims.payout.mock;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import com.smartgiclaims.application.port.payout.PayoutInstruction;
import com.smartgiclaims.application.port.payout.PayoutProviderStatus;
import com.smartgiclaims.domain.Money;
import com.smartgiclaims.domain.PayoutId;
import com.smartgiclaims.domain.PolicyId;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class MockPayoutProviderTest {
  @Test
  void returnsConfiguredFailureThenSuccessAndReplaysExactly() {
    MockPayoutProvider provider =
        new MockPayoutProvider(
            Clock.fixed(Instant.parse("2026-07-26T00:00:00Z"), ZoneOffset.UTC),
            List.of(PayoutProviderStatus.FAILED, PayoutProviderStatus.SUCCEEDED));
    PayoutInstruction first = instruction("payout-1", "000000000020");
    PayoutInstruction second = instruction("payout-2", "000000000021");

    var failure = provider.initiate(first);
    var replay = provider.initiate(first);
    var success = provider.initiate(second);

    assertEquals(PayoutProviderStatus.FAILED, failure.status());
    assertSame(failure, replay);
    assertEquals(PayoutProviderStatus.SUCCEEDED, success.status());
  }

  private static PayoutInstruction instruction(String key, String uuidSuffix) {
    return new PayoutInstruction(
        new PayoutId(UUID.fromString("0190f1d0-8e30-7000-8000-" + uuidSuffix)),
        new PolicyId(UUID.fromString("0190f1d0-8e30-7000-8000-000000000001")),
        Money.inr(100_000),
        key);
  }
}

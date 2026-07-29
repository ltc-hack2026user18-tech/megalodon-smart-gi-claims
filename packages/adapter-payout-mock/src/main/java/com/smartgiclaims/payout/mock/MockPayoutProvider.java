package com.smartgiclaims.payout.mock;

import com.smartgiclaims.application.IdempotencyConflictException;
import com.smartgiclaims.application.port.payout.PayoutInstruction;
import com.smartgiclaims.application.port.payout.PayoutProvider;
import com.smartgiclaims.application.port.payout.PayoutProviderResult;
import com.smartgiclaims.application.port.payout.PayoutProviderStatus;
import java.time.Clock;
import java.util.Collection;
import java.util.Map;
import java.util.Objects;
import java.util.Queue;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;

public final class MockPayoutProvider implements PayoutProvider {
  private final Clock clock;
  private final Queue<PayoutProviderStatus> outcomes;
  private final Map<String, Attempt> attempts = new ConcurrentHashMap<>();

  public MockPayoutProvider(Clock clock, Collection<PayoutProviderStatus> outcomes) {
    this.clock = Objects.requireNonNull(clock, "clock must not be null");
    this.outcomes = new ConcurrentLinkedQueue<>(outcomes);
  }

  @Override
  public synchronized PayoutProviderResult initiate(PayoutInstruction instruction) {
    Objects.requireNonNull(instruction, "instruction must not be null");
    Attempt replay = attempts.get(instruction.idempotencyKey());
    if (replay != null) {
      if (!replay.instruction().equals(instruction)) {
        throw new IdempotencyConflictException(instruction.idempotencyKey());
      }
      return replay.result();
    }

    PayoutProviderStatus status = outcomes.poll();
    if (status == null) {
      status = PayoutProviderStatus.SUCCEEDED;
    }
    PayoutProviderResult result =
        new PayoutProviderResult(
            instruction.payoutId(),
            status,
            "mock-payout:" + instruction.payoutId(),
            clock.instant());
    attempts.put(instruction.idempotencyKey(), new Attempt(instruction, result));
    return result;
  }

  private record Attempt(PayoutInstruction instruction, PayoutProviderResult result) {}
}

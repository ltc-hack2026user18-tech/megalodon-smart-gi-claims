package com.smartgiclaims.application.port.payout;

import com.smartgiclaims.domain.PayoutId;
import java.time.Instant;
import java.util.Objects;

public record PayoutProviderResult(
    PayoutId payoutId, PayoutProviderStatus status, String providerReference, Instant completedAt) {
  public PayoutProviderResult {
    Objects.requireNonNull(payoutId, "payoutId must not be null");
    Objects.requireNonNull(status, "status must not be null");
    Objects.requireNonNull(providerReference, "providerReference must not be null");
    if (providerReference.isBlank()) {
      throw new IllegalArgumentException("providerReference must not be blank");
    }
    Objects.requireNonNull(completedAt, "completedAt must not be null");
  }
}

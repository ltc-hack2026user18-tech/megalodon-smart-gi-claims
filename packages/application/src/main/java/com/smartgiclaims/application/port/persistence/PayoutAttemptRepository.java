package com.smartgiclaims.application.port.persistence;

import com.smartgiclaims.application.port.payout.PayoutProviderResult;
import com.smartgiclaims.domain.PayoutId;
import java.util.Optional;

public interface PayoutAttemptRepository {
  Optional<PayoutAttempt> findByIdempotencyKey(String idempotencyKey);

  PayoutAttempt prepare(PreparePayoutAttempt attempt);

  PayoutAttempt recordProviderResult(PayoutId payoutId, PayoutProviderResult result);
}

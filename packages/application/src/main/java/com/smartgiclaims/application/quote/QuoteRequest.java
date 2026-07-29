package com.smartgiclaims.application.quote;

import com.smartgiclaims.domain.ActorRef;
import com.smartgiclaims.domain.CoverWindow;
import com.smartgiclaims.domain.Money;
import java.util.Objects;

public record QuoteRequest(
    ActorRef policyholder,
    String productVersion,
    String locationBucket,
    CoverWindow coverWindow,
    Money benefit,
    String idempotencyKey) {
  public QuoteRequest {
    Objects.requireNonNull(policyholder, "policyholder must not be null");
    productVersion = requireText(productVersion, "productVersion");
    locationBucket = requireText(locationBucket, "locationBucket");
    Objects.requireNonNull(coverWindow, "coverWindow must not be null");
    Objects.requireNonNull(benefit, "benefit must not be null");
    if (benefit.minorUnits() <= 0) {
      throw new IllegalArgumentException("benefit must be positive");
    }
    idempotencyKey = requireText(idempotencyKey, "idempotencyKey");
  }

  private static String requireText(String value, String name) {
    Objects.requireNonNull(value, name + " must not be null");
    if (value.isBlank()) {
      throw new IllegalArgumentException(name + " must not be blank");
    }
    return value;
  }
}

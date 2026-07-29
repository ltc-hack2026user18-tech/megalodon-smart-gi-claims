package com.smartgiclaims.domain;

import java.util.Currency;
import java.util.Objects;

public record Money(Currency currency, long minorUnits) {
  public Money {
    Objects.requireNonNull(currency, "currency must not be null");
    if (minorUnits < 0) {
      throw new IllegalArgumentException("minorUnits must not be negative");
    }
  }

  public static Money inr(long paise) {
    return new Money(Currency.getInstance("INR"), paise);
  }
}

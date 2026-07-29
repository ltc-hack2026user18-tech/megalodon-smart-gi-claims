package com.smartgiclaims.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

class MoneyTest {
  @Test
  void storesIndianRupeesAsIntegerMinorUnits() {
    Money money = Money.inr(12_500);

    assertEquals("INR", money.currency().getCurrencyCode());
    assertEquals(12_500, money.minorUnits());
  }

  @Test
  void rejectsNegativeAmounts() {
    assertThrows(IllegalArgumentException.class, () -> Money.inr(-1));
  }
}

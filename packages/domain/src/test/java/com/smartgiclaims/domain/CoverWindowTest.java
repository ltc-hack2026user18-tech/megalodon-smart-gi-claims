package com.smartgiclaims.domain;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import org.junit.jupiter.api.Test;

class CoverWindowTest {
  private static final Instant START = Instant.parse("2026-07-26T00:00:00Z");
  private static final Instant END = Instant.parse("2026-07-27T00:00:00Z");

  @Test
  void includesBothCoverBoundaries() {
    CoverWindow coverWindow = new CoverWindow(START, END);

    assertTrue(coverWindow.contains(START));
    assertTrue(coverWindow.contains(END));
    assertFalse(coverWindow.contains(START.minusNanos(1)));
    assertFalse(coverWindow.contains(END.plusNanos(1)));
  }

  @Test
  void rejectsEmptyOrReversedWindows() {
    assertThrows(IllegalArgumentException.class, () -> new CoverWindow(START, START));
    assertThrows(IllegalArgumentException.class, () -> new CoverWindow(END, START));
  }
}

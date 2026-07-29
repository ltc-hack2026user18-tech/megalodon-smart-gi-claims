package com.smartgiclaims.domain;

import java.time.Instant;
import java.util.Objects;

public record CoverWindow(Instant startsAt, Instant endsAt) {
  public CoverWindow {
    Objects.requireNonNull(startsAt, "startsAt must not be null");
    Objects.requireNonNull(endsAt, "endsAt must not be null");
    if (!startsAt.isBefore(endsAt)) {
      throw new IllegalArgumentException("startsAt must be before endsAt");
    }
  }

  public boolean contains(Instant observedAt) {
    Objects.requireNonNull(observedAt, "observedAt must not be null");
    return !observedAt.isBefore(startsAt) && !observedAt.isAfter(endsAt);
  }
}

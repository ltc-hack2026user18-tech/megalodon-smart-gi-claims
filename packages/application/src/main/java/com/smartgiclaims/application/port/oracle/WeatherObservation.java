package com.smartgiclaims.application.port.oracle;

import java.time.Instant;
import java.util.Objects;

public record WeatherObservation(
    String provider,
    String eventId,
    Instant observedAt,
    int rainfallMillimetres,
    String sourceHash) {
  public WeatherObservation {
    provider = requireText(provider, "provider");
    eventId = requireText(eventId, "eventId");
    Objects.requireNonNull(observedAt, "observedAt must not be null");
    if (rainfallMillimetres < 0) {
      throw new IllegalArgumentException("rainfallMillimetres must not be negative");
    }
    sourceHash = requireText(sourceHash, "sourceHash");
  }

  private static String requireText(String value, String name) {
    Objects.requireNonNull(value, name + " must not be null");
    if (value.isBlank()) {
      throw new IllegalArgumentException(name + " must not be blank");
    }
    return value;
  }
}

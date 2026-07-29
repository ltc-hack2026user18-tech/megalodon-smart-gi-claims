package com.smartgiclaims.api.oracle;

import com.smartgiclaims.application.port.oracle.WeatherObservation;
import java.time.Instant;

record WeatherObservationResponse(
    String provider,
    String eventId,
    Instant observedAt,
    int rainfallMillimetres,
    String sourceHash) {
  static WeatherObservationResponse from(WeatherObservation observation) {
    return new WeatherObservationResponse(
        observation.provider(),
        observation.eventId(),
        observation.observedAt(),
        observation.rainfallMillimetres(),
        observation.sourceHash());
  }
}

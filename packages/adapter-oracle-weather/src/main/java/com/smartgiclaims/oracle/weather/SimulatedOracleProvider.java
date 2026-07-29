package com.smartgiclaims.oracle.weather;

import com.smartgiclaims.application.port.oracle.OracleProvider;
import com.smartgiclaims.application.port.oracle.WeatherObservation;
import com.smartgiclaims.application.port.oracle.WeatherQuery;
import java.nio.charset.StandardCharsets;
import java.time.ZoneOffset;

public final class SimulatedOracleProvider implements OracleProvider {
  private final int rainfallMillimetres;

  public SimulatedOracleProvider(int rainfallMillimetres) {
    if (rainfallMillimetres < 0) {
      throw new IllegalArgumentException("rainfallMillimetres must not be negative");
    }
    this.rainfallMillimetres = rainfallMillimetres;
  }

  @Override
  public WeatherObservation observe(WeatherQuery query) {
    String canonical =
        query.latitude() + "|" + query.longitude() + "|" + query.date() + "|" + rainfallMillimetres;
    String hash = WeatherHashes.sha256(canonical.getBytes(StandardCharsets.UTF_8));
    return new WeatherObservation(
        "SIMULATOR",
        "simulated-weather:" + hash.substring("sha256:".length(), "sha256:".length() + 24),
        query.date().atStartOfDay().toInstant(ZoneOffset.UTC),
        rainfallMillimetres,
        hash);
  }
}

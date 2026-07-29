package com.smartgiclaims.api.oracle;

import com.smartgiclaims.application.port.oracle.OracleProvider;
import com.smartgiclaims.oracle.weather.OpenMeteoOracleProvider;
import com.smartgiclaims.oracle.weather.SimulatedOracleProvider;
import java.net.URI;
import java.time.Duration;
import java.util.Locale;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
class OracleConfiguration {
  @Bean
  OracleProvider oracleProvider(
      @Value("${smartgi.oracle.backend}") String backend,
      @Value("${smartgi.oracle.simulated-rainfall-millimetres}") int simulatedRainfall,
      @Value("${smartgi.oracle.open-meteo-base-url}") URI openMeteoBaseUrl,
      @Value("${smartgi.oracle.timeout}") Duration timeout) {
    return switch (backend.toUpperCase(Locale.ROOT)) {
      case "SIMULATOR" -> new SimulatedOracleProvider(simulatedRainfall);
      case "OPEN_METEO" -> new OpenMeteoOracleProvider(openMeteoBaseUrl, timeout);
      default -> throw new IllegalArgumentException("unsupported oracle backend: " + backend);
    };
  }
}

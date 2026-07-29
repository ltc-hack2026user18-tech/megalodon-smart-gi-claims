package com.smartgiclaims.application.port.oracle;

public interface OracleProvider {
  WeatherObservation observe(WeatherQuery query);
}

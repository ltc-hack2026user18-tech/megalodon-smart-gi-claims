package com.smartgiclaims.oracle.weather;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.smartgiclaims.application.port.oracle.WeatherQuery;
import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;

class OracleProvidersTest {
  @Test
  void simulatorIsDeterministic() {
    SimulatedOracleProvider provider = new SimulatedOracleProvider(55);
    WeatherQuery query = new WeatherQuery(12.9716, 77.5946, LocalDate.parse("2026-07-27"));

    var first = provider.observe(query);
    var replay = provider.observe(query);

    assertEquals(first, replay);
    assertEquals("SIMULATOR", first.provider());
    assertEquals(55, first.rainfallMillimetres());
  }

  @Test
  void openMeteoDecodesOneUtcDailyRainValueAndHashesRawEvidence() throws Exception {
    HttpServer server = HttpServer.create(new InetSocketAddress(0), 0);
    server.createContext(
        "/v1/forecast",
        exchange -> {
          String body = "{\"daily\":{\"time\":[\"2026-07-27\"],\"rain_sum\":[54.6]}}";
          byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
          exchange.getResponseHeaders().add("Content-Type", "application/json");
          exchange.sendResponseHeaders(200, bytes.length);
          exchange.getResponseBody().write(bytes);
          exchange.close();
        });
    server.start();
    try {
      OpenMeteoOracleProvider provider =
          new OpenMeteoOracleProvider(
              URI.create("http://localhost:" + server.getAddress().getPort() + "/v1/forecast"),
              Duration.ofSeconds(5));

      var observation =
          provider.observe(new WeatherQuery(12.9716, 77.5946, LocalDate.parse("2026-07-27")));

      assertEquals("OPEN_METEO", observation.provider());
      assertEquals(55, observation.rainfallMillimetres());
      assertTrue(observation.sourceHash().startsWith("sha256:"));
    } finally {
      server.stop(0);
    }
  }
}

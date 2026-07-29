package com.smartgiclaims.oracle.weather;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartgiclaims.application.port.oracle.OracleProvider;
import com.smartgiclaims.application.port.oracle.WeatherObservation;
import com.smartgiclaims.application.port.oracle.WeatherQuery;
import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.ZoneOffset;
import java.util.Objects;

public final class OpenMeteoOracleProvider implements OracleProvider {
  private final HttpClient http;
  private final ObjectMapper json;
  private final URI baseUri;
  private final Duration timeout;

  public OpenMeteoOracleProvider(URI baseUri, Duration timeout) {
    this(
        HttpClient.newBuilder().connectTimeout(timeout).build(),
        new ObjectMapper(),
        baseUri,
        timeout);
  }

  OpenMeteoOracleProvider(HttpClient http, ObjectMapper json, URI baseUri, Duration timeout) {
    this.http = Objects.requireNonNull(http, "http must not be null");
    this.json = Objects.requireNonNull(json, "json must not be null");
    this.baseUri = Objects.requireNonNull(baseUri, "baseUri must not be null");
    this.timeout = Objects.requireNonNull(timeout, "timeout must not be null");
  }

  @Override
  public WeatherObservation observe(WeatherQuery query) {
    URI uri =
        URI.create(
            baseUri
                + "?latitude="
                + encode(query.latitude())
                + "&longitude="
                + encode(query.longitude())
                + "&daily=rain_sum&timezone=UTC&start_date="
                + query.date()
                + "&end_date="
                + query.date());
    HttpRequest request =
        HttpRequest.newBuilder(uri)
            .timeout(timeout)
            .header("Accept", "application/json")
            .GET()
            .build();
    try {
      HttpResponse<byte[]> response = http.send(request, HttpResponse.BodyHandlers.ofByteArray());
      if (response.statusCode() != 200) {
        throw new IllegalStateException("Open-Meteo returned HTTP " + response.statusCode());
      }
      JsonNode root = json.readTree(response.body());
      JsonNode times = root.path("daily").path("time");
      JsonNode rain = root.path("daily").path("rain_sum");
      if (!times.isArray() || times.size() != 1 || !rain.isArray() || rain.size() != 1) {
        throw new IllegalStateException("Open-Meteo response did not contain one daily rain value");
      }
      int rainfallMillimetres = Math.max(0, (int) Math.round(rain.get(0).asDouble()));
      String hash = WeatherHashes.sha256(response.body());
      return new WeatherObservation(
          "OPEN_METEO",
          "open-meteo:" + hash.substring("sha256:".length(), "sha256:".length() + 24),
          query.date().atStartOfDay().toInstant(ZoneOffset.UTC),
          rainfallMillimetres,
          hash);
    } catch (IOException exception) {
      throw new IllegalStateException("Open-Meteo response could not be decoded", exception);
    } catch (InterruptedException exception) {
      Thread.currentThread().interrupt();
      throw new IllegalStateException("Open-Meteo request was interrupted", exception);
    }
  }

  private static String encode(double value) {
    return URLEncoder.encode(Double.toString(value), StandardCharsets.UTF_8);
  }
}

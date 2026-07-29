package com.smartgiclaims.application.quote;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

public final class QuoteRequestFingerprint {
  private QuoteRequestFingerprint() {}

  public static String sha256(QuoteRequest request) {
    String canonical =
        String.join(
            "|",
            request.policyholder().value(),
            request.productVersion(),
            request.locationBucket(),
            request.coverWindow().startsAt().toString(),
            request.coverWindow().endsAt().toString(),
            request.benefit().currency().getCurrencyCode(),
            Long.toString(request.benefit().minorUnits()));
    try {
      return "sha256:"
          + HexFormat.of()
              .formatHex(
                  MessageDigest.getInstance("SHA-256")
                      .digest(canonical.getBytes(StandardCharsets.UTF_8)));
    } catch (NoSuchAlgorithmException exception) {
      throw new IllegalStateException("SHA-256 is not available", exception);
    }
  }
}

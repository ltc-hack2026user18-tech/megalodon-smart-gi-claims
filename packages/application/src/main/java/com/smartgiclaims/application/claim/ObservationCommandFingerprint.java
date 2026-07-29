package com.smartgiclaims.application.claim;

import com.smartgiclaims.application.port.ledger.ObservationCommand;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

public final class ObservationCommandFingerprint {
  private ObservationCommandFingerprint() {}

  public static String sha256(ObservationCommand command) {
    String canonical =
        String.join(
            "|",
            command.policyId().toString(),
            command.oracle().value(),
            command.eventId(),
            command.observedAt().toString(),
            Integer.toString(command.rainfallMillimetres()),
            command.sourceHash());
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

package com.smartgiclaims.application.payout;

import com.smartgiclaims.application.port.ledger.SettlementCommand;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

public final class SettlementCommandFingerprint {
  private SettlementCommandFingerprint() {}

  public static String sha256(SettlementCommand command) {
    String canonical =
        String.join(
            "|",
            command.policyId().toString(),
            command.payoutId().toString(),
            command.operator().value(),
            Boolean.toString(command.succeeded()),
            command.referenceHash());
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

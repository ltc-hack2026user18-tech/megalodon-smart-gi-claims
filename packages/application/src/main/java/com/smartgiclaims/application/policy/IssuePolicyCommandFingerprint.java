package com.smartgiclaims.application.policy;

import com.smartgiclaims.application.port.ledger.IssuePolicyCommand;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

public final class IssuePolicyCommandFingerprint {
  private IssuePolicyCommandFingerprint() {}

  public static String sha256(IssuePolicyCommand command) {
    String canonical =
        String.join(
            "|",
            command.policyId().toString(),
            command.issuer().value(),
            command.policyholder().value(),
            command.productVersion(),
            command.coverWindow().startsAt().toString(),
            command.coverWindow().endsAt().toString(),
            command.locationCommitment(),
            Integer.toString(command.rainfallThresholdMillimetres()),
            command.payoutCap().currency().getCurrencyCode(),
            Long.toString(command.payoutCap().minorUnits()),
            command.metadataHash());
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

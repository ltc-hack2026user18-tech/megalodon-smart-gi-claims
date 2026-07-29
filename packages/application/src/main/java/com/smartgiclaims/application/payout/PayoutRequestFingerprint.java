package com.smartgiclaims.application.payout;

import com.smartgiclaims.domain.Money;
import com.smartgiclaims.domain.PolicyId;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

public final class PayoutRequestFingerprint {
  private PayoutRequestFingerprint() {}

  public static String sha256(PolicyId policyId, Money amount) {
    String canonical =
        String.join(
            "|",
            policyId.toString(),
            amount.currency().getCurrencyCode(),
            Long.toString(amount.minorUnits()));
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

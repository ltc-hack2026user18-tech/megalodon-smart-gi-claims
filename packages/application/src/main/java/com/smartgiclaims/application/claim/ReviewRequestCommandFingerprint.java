package com.smartgiclaims.application.claim;

import com.smartgiclaims.application.port.ledger.ReviewRequestCommand;
import com.smartgiclaims.domain.ActorRef;
import com.smartgiclaims.domain.PolicyId;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

public final class ReviewRequestCommandFingerprint {
  private ReviewRequestCommandFingerprint() {}

  public static String sha256(ReviewRequestCommand command) {
    return sha256(command.policyId(), command.policyholder(), command.reasonHash());
  }

  public static String sha256(PolicyId policyId, ActorRef policyholder, String reasonHash) {
    return hash(String.join("|", policyId.toString(), policyholder.value(), reasonHash));
  }

  private static String hash(String canonical) {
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

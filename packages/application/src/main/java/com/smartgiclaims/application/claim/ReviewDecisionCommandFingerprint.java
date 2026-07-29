package com.smartgiclaims.application.claim;

import com.smartgiclaims.application.port.ledger.ReviewDecisionCommand;
import com.smartgiclaims.domain.ActorRef;
import com.smartgiclaims.domain.PolicyId;
import com.smartgiclaims.domain.ReviewId;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

public final class ReviewDecisionCommandFingerprint {
  private ReviewDecisionCommandFingerprint() {}

  public static String sha256(ReviewDecisionCommand command) {
    return sha256(
        command.policyId(),
        command.reviewId(),
        command.reviewer(),
        command.approved(),
        command.reasonHash());
  }

  public static String sha256(
      PolicyId policyId,
      ReviewId reviewId,
      ActorRef reviewer,
      boolean approved,
      String reasonHash) {
    String canonical =
        String.join(
            "|",
            policyId.toString(),
            reviewId.toString(),
            reviewer.value(),
            Boolean.toString(approved),
            reasonHash);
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

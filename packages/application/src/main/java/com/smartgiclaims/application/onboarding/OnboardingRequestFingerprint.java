package com.smartgiclaims.application.onboarding;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

public final class OnboardingRequestFingerprint {
  private OnboardingRequestFingerprint() {}

  public static String sha256(OnboardingRequest request) {
    String canonical =
        String.join(
            "|",
            request.quoteId().value().toString(),
            request.policyholder().value(),
            request.consentVersion(),
            request.consentHash(),
            request.payoutInstrumentTokenHash());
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

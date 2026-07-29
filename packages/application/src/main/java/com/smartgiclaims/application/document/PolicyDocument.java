package com.smartgiclaims.application.document;

import com.smartgiclaims.domain.PolicyId;
import java.time.Instant;
import java.util.Arrays;
import java.util.Objects;

public record PolicyDocument(
    PolicyId policyId, byte[] content, String sha256, Instant generatedAt) {
  public PolicyDocument {
    Objects.requireNonNull(policyId, "policyId must not be null");
    content =
        Arrays.copyOf(Objects.requireNonNull(content, "content must not be null"), content.length);
    if (content.length == 0) {
      throw new IllegalArgumentException("content must not be empty");
    }
    if (sha256 == null || !sha256.startsWith("sha256:")) {
      throw new IllegalArgumentException("sha256 must be a SHA-256 reference");
    }
    Objects.requireNonNull(generatedAt, "generatedAt must not be null");
  }

  @Override
  public byte[] content() {
    return Arrays.copyOf(content, content.length);
  }
}

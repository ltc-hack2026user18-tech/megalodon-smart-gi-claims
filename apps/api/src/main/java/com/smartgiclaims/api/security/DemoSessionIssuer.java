package com.smartgiclaims.api.security;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.Objects;

/**
 * Mints short-lived signed sessions for the demonstration identity provider.
 *
 * <p>Tokens are validated through the same resource-server pipeline as production OIDC access
 * tokens: issuer, audience, expiry, a required actor claim, and role claims mapped to authorities.
 * The only difference is who signs them.
 */
public final class DemoSessionIssuer {
  static final String ISSUER = "https://smartgi-demo.local/identity";
  static final String AUDIENCE = "smart-gi-claims-api";
  private static final Duration LIFETIME = Duration.ofHours(8);
  private static final int MINIMUM_SECRET_BYTES = 32;

  private final byte[] secret;
  private final Clock clock;

  public DemoSessionIssuer(String secret, Clock clock) {
    Objects.requireNonNull(secret, "secret must not be null");
    byte[] bytes = secret.getBytes(StandardCharsets.UTF_8);
    if (bytes.length < MINIMUM_SECRET_BYTES) {
      throw new IllegalArgumentException(
          "DEMO_JWT_SECRET must be at least " + MINIMUM_SECRET_BYTES + " characters");
    }
    this.secret = bytes;
    this.clock = Objects.requireNonNull(clock, "clock must not be null");
  }

  /** A signed session plus the expiry the client should plan around. */
  public record DemoSession(String token, String actorRef, List<String> roles, Instant expiresAt) {}

  public DemoSession issue(DemoPersonaCatalog.DemoPersona persona) {
    Objects.requireNonNull(persona, "persona must not be null");
    Instant issuedAt = clock.instant();
    Instant expiresAt = issuedAt.plus(LIFETIME);
    JWTClaimsSet claims =
        new JWTClaimsSet.Builder()
            .issuer(ISSUER)
            .audience(AUDIENCE)
            .subject(persona.actorRef())
            .claim("actor_ref", persona.actorRef())
            .claim("roles", persona.roles())
            .claim("persona", persona.id())
            .issueTime(Date.from(issuedAt))
            .expirationTime(Date.from(expiresAt))
            .build();
    SignedJWT jwt = new SignedJWT(new JWSHeader(JWSAlgorithm.HS256), claims);
    try {
      jwt.sign(new MACSigner(secret));
    } catch (JOSEException exception) {
      throw new IllegalStateException("demo session could not be signed", exception);
    }
    return new DemoSession(jwt.serialize(), persona.actorRef(), persona.roles(), expiresAt);
  }
}

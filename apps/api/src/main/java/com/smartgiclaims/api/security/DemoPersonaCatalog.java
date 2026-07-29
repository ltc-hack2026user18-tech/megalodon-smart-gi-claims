package com.smartgiclaims.api.security;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/**
 * Server-owned catalogue of demonstration identities.
 *
 * <p>The browser cannot choose its own authority. A client asks for a persona by identifier and the
 * server decides which actor reference and roles that persona carries, then signs them into a token.
 * This mirrors the production model where an identity provider is the authority, and it is why the
 * deployed profile can stop trusting request headers entirely.
 */
public final class DemoPersonaCatalog {
  /** Identifier, actor reference, and the roles the server is willing to grant. */
  public record DemoPersona(String id, String label, String actorRef, List<String> roles) {}

  private static final List<DemoPersona> PERSONAS =
      List.of(
          new DemoPersona("meera", "Meera (policyholder)", "customer:meera", List.of()),
          new DemoPersona(
              "arjun",
              "Arjun (claims operator)",
              "claims-operator:arjun",
              List.of("CLAIMS_OPERATOR")),
          new DemoPersona(
              "reviewer-maker", "Reviewer (maker)", "reviewer:maker", List.of("CLAIMS_REVIEWER")),
          new DemoPersona(
              "reviewer-checker",
              "Reviewer (checker)",
              "reviewer:checker",
              List.of("CLAIMS_CHECKER")),
          new DemoPersona(
              "payout-operator", "Payout operator", "payout:operator", List.of("PAYOUT_OPERATOR")),
          new DemoPersona(
              "security-auditor",
              "Security auditor",
              "security-auditor:audit",
              List.of("SECURITY_AUDITOR")),
          new DemoPersona(
              "platform-admin",
              "Platform administrator",
              "platform-admin:admin",
              List.of("PLATFORM_ADMIN")));

  private static final Map<String, DemoPersona> BY_ID =
      PERSONAS.stream()
          .collect(
              java.util.stream.Collectors.toUnmodifiableMap(
                  persona -> persona.id().toLowerCase(Locale.ROOT), persona -> persona));

  private DemoPersonaCatalog() {}

  public static List<DemoPersona> all() {
    return PERSONAS;
  }

  public static Optional<DemoPersona> find(String id) {
    if (id == null || id.isBlank()) {
      return Optional.empty();
    }
    return Optional.ofNullable(BY_ID.get(id.trim().toLowerCase(Locale.ROOT)));
  }
}

package com.smartgiclaims.api.security;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.Jwt;

class OidcSecurityConfigurationTest {
  @Test
  void allowsTheSpaShellButNotApiRoutesBeforeBrowserAuthentication() {
    assertThat(OidcSecurityConfiguration.PUBLIC_BROWSER_PATHS)
        .contains(
            "/",
            "/index.html",
            "/assets/**",
            "/customer/**",
            "/operations/**",
            "/not-authorized",
            "/service-unavailable")
        .noneMatch(path -> path.startsWith("/api/"));
  }

  @Test
  void acceptsOnlyTheConfiguredAudience() {
    assertThat(
            OidcSecurityConfiguration.validateAudience(
                    List.of("smart-gi-api", "other"), "smart-gi-api")
                .hasErrors())
        .isFalse();
    assertThat(
            OidcSecurityConfiguration.validateAudience(List.of("other"), "smart-gi-api")
                .hasErrors())
        .isTrue();
    assertThat(OidcSecurityConfiguration.validateAudience(List.of("smart-gi-api"), "").hasErrors())
        .isTrue();
  }

  @Test
  void mapsTheConfiguredActorRolesAndScopes() {
    Jwt jwt =
        Jwt.withTokenValue("token")
            .header("alg", "none")
            .subject("identity-provider-subject")
            .issuedAt(Instant.parse("2026-07-28T00:00:00Z"))
            .expiresAt(Instant.parse("2026-07-28T01:00:00Z"))
            .claim("actor_ref", "customer:meera")
            .claim("roles", List.of("platform-admin", "ROLE_CLAIMS_REVIEWER"))
            .claim("scope", "audit.read policy.read")
            .build();

    var authentication =
        OidcSecurityConfiguration.jwtAuthenticationConverter("actor_ref", "roles").convert(jwt);

    assertThat(authentication).isNotNull();
    assertThat(authentication.getName()).isEqualTo("customer:meera");
    assertThat(authentication.getAuthorities())
        .extracting(authority -> authority.getAuthority())
        .containsExactlyInAnyOrder(
            "SCOPE_audit.read", "SCOPE_policy.read", "ROLE_PLATFORM_ADMIN", "ROLE_CLAIMS_REVIEWER");
  }

  @Test
  void rejectsAMissingActorClaim() {
    Jwt jwt =
        Jwt.withTokenValue("token")
            .header("alg", "none")
            .subject("identity-provider-subject")
            .claim("roles", Set.of("customer"))
            .build();

    assertThat(OidcSecurityConfiguration.validateActor(jwt, "actor_ref").hasErrors()).isTrue();
  }
}

package com.smartgiclaims.api.security;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;

class AuditAccessAuthorizerTest {
  @Test
  void restrictsDevelopmentAccessToExplicitAuditActors() {
    AuditAccessAuthorizer authorizer = new AuditAccessAuthorizer("development");

    assertDoesNotThrow(() -> authorizer.authorize(null, "security-auditor:synthetic-auditor"));
    assertThrows(
        AccessDeniedException.class,
        () -> authorizer.authorize(null, "customer:synthetic-customer"));
  }

  @Test
  void requiresAuditAuthorityInOidcMode() {
    AuditAccessAuthorizer authorizer = new AuditAccessAuthorizer("oidc");
    var allowed =
        new UsernamePasswordAuthenticationToken(
            "auditor", "n/a", List.of(new SimpleGrantedAuthority("SCOPE_audit.read")));
    var denied =
        new UsernamePasswordAuthenticationToken(
            "customer", "n/a", List.of(new SimpleGrantedAuthority("SCOPE_policy.read")));

    assertDoesNotThrow(() -> authorizer.authorize(allowed, null));
    assertThrows(AccessDeniedException.class, () -> authorizer.authorize(denied, null));
  }
}

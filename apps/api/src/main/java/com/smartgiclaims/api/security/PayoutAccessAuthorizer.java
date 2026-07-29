package com.smartgiclaims.api.security;

import java.util.Set;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Component;

@Component
public final class PayoutAccessAuthorizer {
  private static final Set<String> OIDC_AUTHORITIES =
      Set.of("SCOPE_claims.payout.write", "ROLE_PAYOUT_OPERATOR", "ROLE_PLATFORM_ADMIN");

  private final String authMode;

  PayoutAccessAuthorizer(@Value("${smartgi.auth.mode}") String authMode) {
    this.authMode = authMode;
  }

  public void authorize(Authentication authentication, String developmentActorRef) {
    if ("development".equalsIgnoreCase(authMode)) {
      if (developmentActorRef != null
          && (developmentActorRef.startsWith("payout:")
              || developmentActorRef.startsWith("platform-admin:"))) {
        return;
      }
      throw new AccessDeniedException("payout initiation requires a payout operator");
    }
    if (authentication != null
        && authentication.isAuthenticated()
        && authentication.getAuthorities().stream()
            .anyMatch(authority -> OIDC_AUTHORITIES.contains(authority.getAuthority()))) {
      return;
    }
    throw new AccessDeniedException("claims payout authority is required");
  }
}

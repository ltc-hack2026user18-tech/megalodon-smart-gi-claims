package com.smartgiclaims.api.security;

import com.smartgiclaims.domain.ActorRef;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Component;

@Component
public final class RequestActorResolver {
  private final String authMode;

  RequestActorResolver(@Value("${smartgi.auth.mode}") String authMode) {
    this.authMode = authMode;
  }

  public ActorRef resolve(Authentication authentication, String developmentActorRef) {
    if ("development".equalsIgnoreCase(authMode)) {
      if (developmentActorRef == null || developmentActorRef.isBlank()) {
        throw new IllegalArgumentException("X-Actor-Ref is required in development mode");
      }
      return new ActorRef(developmentActorRef);
    }
    if (authentication == null
        || !authentication.isAuthenticated()
        || authentication instanceof AnonymousAuthenticationToken) {
      throw new AccessDeniedException("authenticated actor is required");
    }
    return new ActorRef(authentication.getName());
  }
}

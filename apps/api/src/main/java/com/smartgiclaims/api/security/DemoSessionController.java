package com.smartgiclaims.api.security;

import jakarta.validation.constraints.NotBlank;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Demonstration identity provider.
 *
 * <p>Exchanges a shared demonstration passcode plus a persona identifier for a short-lived signed
 * session. The server decides which roles a persona carries; the client cannot assert its own.
 */
@RestController
@RequestMapping("/api/v1/demo")
@ConditionalOnProperty(name = "smartgi.auth.mode", havingValue = "demo")
class DemoSessionController {
  private final DemoSessionIssuer issuer;
  private final byte[] passcode;

  DemoSessionController(
      DemoSessionIssuer issuer, @Value("${DEMO_ACCESS_PASSCODE}") String passcode) {
    this.issuer = issuer;
    this.passcode = passcode.getBytes(StandardCharsets.UTF_8);
  }

  record PersonaResponse(String id, String label, List<String> roles) {}

  record CreateSessionRequest(@NotBlank String personaId, @NotBlank String passcode) {}

  record SessionResponse(
      String token, String actorRef, String personaId, List<String> roles, Instant expiresAt) {}

  @GetMapping("/personas")
  List<PersonaResponse> personas() {
    return DemoPersonaCatalog.all().stream()
        .map(persona -> new PersonaResponse(persona.id(), persona.label(), persona.roles()))
        .toList();
  }

  @PostMapping("/sessions")
  @ResponseStatus(HttpStatus.CREATED)
  SessionResponse createSession(@RequestBody CreateSessionRequest request) {
    if (request == null
        || request.passcode() == null
        || !MessageDigest.isEqual(passcode, request.passcode().getBytes(StandardCharsets.UTF_8))) {
      throw new AccessDeniedException("demo passcode is not valid");
    }
    DemoPersonaCatalog.DemoPersona persona =
        DemoPersonaCatalog.find(request.personaId())
            .orElseThrow(() -> new AccessDeniedException("unknown demo persona"));
    DemoSessionIssuer.DemoSession session = issuer.issue(persona);
    return new SessionResponse(
        session.token(), session.actorRef(), persona.id(), session.roles(), session.expiresAt());
  }
}

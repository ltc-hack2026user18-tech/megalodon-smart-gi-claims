package com.smartgiclaims.api.security;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.util.List;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.web.SecurityFilterChain;

/**
 * Authorization for publicly reachable demonstration deployments.
 *
 * <p>Development mode trusts an {@code X-Actor-Ref} request header, which is convenient locally and
 * unacceptable on an internet-reachable service: any caller could assert any role. This mode keeps
 * the same authorization vocabulary but requires a signed bearer token, so a role can only be
 * changed by obtaining a new signed session, not by editing a header.
 *
 * <p>Tokens are validated exactly like production OIDC access tokens.
 */
@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(name = "smartgi.auth.mode", havingValue = "demo")
class DemoSecurityConfiguration {
  private static final OAuth2Error INVALID_AUDIENCE =
      new OAuth2Error("invalid_token", "Required audience is missing", null);
  private static final OAuth2Error INVALID_ACTOR =
      new OAuth2Error("invalid_token", "Required actor claim is missing", null);

  static final List<String> PUBLIC_PATHS =
      List.of(
          "/api/v1/demo/personas", "/api/v1/demo/sessions", "/api/v1/platform", "/api/v1/products");

  @Bean
  DemoSessionIssuer demoSessionIssuer(@Value("${DEMO_JWT_SECRET}") String secret, Clock clock) {
    return new DemoSessionIssuer(secret, clock);
  }

  @Bean
  JwtDecoder demoJwtDecoder(@Value("${DEMO_JWT_SECRET}") String secret) {
    NimbusJwtDecoder decoder =
        NimbusJwtDecoder.withSecretKey(
                new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"))
            .macAlgorithm(MacAlgorithm.HS256)
            .build();
    OAuth2TokenValidator<Jwt> issuer =
        JwtValidators.createDefaultWithIssuer(DemoSessionIssuer.ISSUER);
    OAuth2TokenValidator<Jwt> audience =
        token ->
            token.getAudience().contains(DemoSessionIssuer.AUDIENCE)
                ? OAuth2TokenValidatorResult.success()
                : OAuth2TokenValidatorResult.failure(INVALID_AUDIENCE);
    OAuth2TokenValidator<Jwt> actor =
        token -> {
          String value = token.getClaimAsString("actor_ref");
          return value != null && !value.isBlank()
              ? OAuth2TokenValidatorResult.success()
              : OAuth2TokenValidatorResult.failure(INVALID_ACTOR);
        };
    decoder.setJwtValidator(new DelegatingOAuth2TokenValidator<>(issuer, audience, actor));
    return decoder;
  }

  @Bean
  SecurityFilterChain demoSecurityFilterChain(HttpSecurity http) throws Exception {
    return http.csrf(csrf -> csrf.disable())
        .authorizeHttpRequests(
            authorize ->
                authorize
                    .requestMatchers(
                        OidcSecurityConfiguration.PUBLIC_BROWSER_PATHS.toArray(String[]::new))
                    .permitAll()
                    .requestMatchers("/actuator/health/**")
                    .permitAll()
                    .requestMatchers(PUBLIC_PATHS.toArray(String[]::new))
                    .permitAll()
                    .anyRequest()
                    .authenticated())
        .oauth2ResourceServer(
            oauth2 ->
                oauth2.jwt(
                    jwt ->
                        jwt.jwtAuthenticationConverter(
                            OidcSecurityConfiguration.jwtAuthenticationConverter(
                                "actor_ref", "roles"))))
        .build();
  }
}

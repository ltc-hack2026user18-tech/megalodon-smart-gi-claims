package com.smartgiclaims.api.security;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.convert.converter.Converter;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtDecoders;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.authentication.JwtGrantedAuthoritiesConverter;
import org.springframework.security.web.SecurityFilterChain;

@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(name = "smartgi.auth.mode", havingValue = "oidc")
class OidcSecurityConfiguration {
  static final List<String> PUBLIC_BROWSER_PATHS =
      List.of(
          "/",
          "/index.html",
          "/assets/**",
          "/favicon.ico",
          "/favicon.svg",
          "/customer/**",
          "/operations/**",
          "/not-authorized",
          "/service-unavailable");

  private static final OAuth2Error INVALID_AUDIENCE =
      new OAuth2Error("invalid_token", "Required audience is missing", null);
  private static final OAuth2Error INVALID_ACTOR =
      new OAuth2Error("invalid_token", "Required actor claim is missing", null);

  @Bean
  JwtDecoder jwtDecoder(
      @Value("${OIDC_ISSUER_URI}") String issuerUri,
      @Value("${OIDC_AUDIENCE}") String audience,
      @Value("${OIDC_ACTOR_CLAIM:actor_ref}") String actorClaim) {
    NimbusJwtDecoder decoder = (NimbusJwtDecoder) JwtDecoders.fromIssuerLocation(issuerUri);
    OAuth2TokenValidator<Jwt> issuerValidator = JwtValidators.createDefaultWithIssuer(issuerUri);
    OAuth2TokenValidator<Jwt> audienceValidator =
        token -> validateAudience(token.getAudience(), audience);
    OAuth2TokenValidator<Jwt> actorValidator = token -> validateActor(token, actorClaim);
    decoder.setJwtValidator(
        new DelegatingOAuth2TokenValidator<>(issuerValidator, audienceValidator, actorValidator));
    return decoder;
  }

  @Bean
  SecurityFilterChain oidcSecurityFilterChain(
      HttpSecurity http,
      @Value("${OIDC_ACTOR_CLAIM:actor_ref}") String actorClaim,
      @Value("${OIDC_ROLES_CLAIM:roles}") String rolesClaim)
      throws Exception {
    return http.csrf(csrf -> csrf.disable())
        .authorizeHttpRequests(
            authorize ->
                authorize
                    .requestMatchers(PUBLIC_BROWSER_PATHS.toArray(String[]::new))
                    .permitAll()
                    .requestMatchers("/actuator/health/**")
                    .permitAll()
                    .anyRequest()
                    .authenticated())
        .oauth2ResourceServer(
            oauth2 ->
                oauth2.jwt(
                    jwt ->
                        jwt.jwtAuthenticationConverter(
                            jwtAuthenticationConverter(actorClaim, rolesClaim))))
        .build();
  }

  static Converter<Jwt, AbstractAuthenticationToken> jwtAuthenticationConverter(
      String actorClaim, String rolesClaim) {
    if (actorClaim == null || actorClaim.isBlank()) {
      throw new IllegalArgumentException("OIDC actor claim must not be blank");
    }
    JwtAuthenticationConverter converter = new JwtAuthenticationConverter();
    converter.setPrincipalClaimName(actorClaim);
    converter.setJwtGrantedAuthoritiesConverter(jwt -> authorities(jwt, rolesClaim));
    return converter;
  }

  static Set<GrantedAuthority> authorities(Jwt jwt, String rolesClaim) {
    Set<GrantedAuthority> authorities = new LinkedHashSet<>();
    authorities.addAll(new JwtGrantedAuthoritiesConverter().convert(jwt));
    if (rolesClaim == null || rolesClaim.isBlank()) {
      return authorities;
    }
    Object roles = jwt.getClaim(rolesClaim);
    if (roles instanceof String roleList) {
      roleList
          .lines()
          .flatMap(line -> List.of(line.split("[ ,]")).stream())
          .map(String::trim)
          .filter(role -> !role.isEmpty())
          .map(OidcSecurityConfiguration::roleAuthority)
          .forEach(authorities::add);
    } else if (roles instanceof Iterable<?> roleList) {
      for (Object role : roleList) {
        if (role instanceof String value && !value.isBlank()) {
          authorities.add(roleAuthority(value));
        }
      }
    }
    return authorities;
  }

  private static GrantedAuthority roleAuthority(String role) {
    String normalized = role.trim().replace('-', '_').replace('.', '_').toUpperCase(Locale.ROOT);
    if (normalized.startsWith("ROLE_")) {
      normalized = normalized.substring("ROLE_".length());
    }
    return new SimpleGrantedAuthority("ROLE_" + normalized);
  }

  static OAuth2TokenValidatorResult validateAudience(
      List<String> tokenAudiences, String requiredAudience) {
    if (requiredAudience != null
        && !requiredAudience.isBlank()
        && tokenAudiences.contains(requiredAudience)) {
      return OAuth2TokenValidatorResult.success();
    }
    return OAuth2TokenValidatorResult.failure(INVALID_AUDIENCE);
  }

  static OAuth2TokenValidatorResult validateActor(Jwt token, String actorClaim) {
    if (actorClaim != null && !actorClaim.isBlank()) {
      String actor = token.getClaimAsString(actorClaim);
      if (actor != null && !actor.isBlank()) {
        return OAuth2TokenValidatorResult.success();
      }
    }
    return OAuth2TokenValidatorResult.failure(INVALID_ACTOR);
  }
}

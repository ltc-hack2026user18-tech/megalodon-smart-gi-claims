package com.smartgiclaims.api.oracle;

import com.smartgiclaims.api.security.AutomationAccessAuthorizer;
import com.smartgiclaims.application.port.oracle.OracleProvider;
import com.smartgiclaims.application.port.oracle.WeatherQuery;
import jakarta.validation.Valid;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/oracle")
class OracleController {
  private final OracleProvider oracle;
  private final AutomationAccessAuthorizer access;

  OracleController(OracleProvider oracle, AutomationAccessAuthorizer access) {
    this.oracle = oracle;
    this.access = access;
  }

  @PostMapping("/observations/resolve")
  WeatherObservationResponse resolve(
      @RequestHeader(value = "X-Actor-Ref", required = false) String developmentActorRef,
      Authentication authentication,
      @Valid @RequestBody ResolveWeatherRequest request) {
    access.authorize(authentication, developmentActorRef);
    return WeatherObservationResponse.from(
        oracle.observe(new WeatherQuery(request.latitude(), request.longitude(), request.date())));
  }
}

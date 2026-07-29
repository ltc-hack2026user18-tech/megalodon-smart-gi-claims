package com.smartgiclaims.api.platform;

import java.time.Instant;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/platform")
class PlatformController {
  private final String applicationName;

  PlatformController(@Value("${spring.application.name}") String applicationName) {
    this.applicationName = applicationName;
  }

  @GetMapping
  PlatformStatusResponse status() {
    return new PlatformStatusResponse(applicationName, "AVAILABLE", Instant.now());
  }
}

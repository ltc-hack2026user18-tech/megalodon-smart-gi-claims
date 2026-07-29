package com.smartgiclaims.migrations;

import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;

public final class SmartGiClaimsMigrationApplication {
  private SmartGiClaimsMigrationApplication() {}

  public static void main(String[] args) {
    try (ConfigurableApplicationContext context =
        new SpringApplicationBuilder(SmartGiClaimsMigrationConfiguration.class)
            .web(WebApplicationType.NONE)
            .run(args)) {
      if (!context.isActive()) {
        throw new IllegalStateException("Migration application context did not become active");
      }
    }
  }
}

package com.smartgiclaims.api;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication(scanBasePackages = "com.smartgiclaims")
public class SmartGiClaimsApiApplication {
  public static void main(String[] args) {
    SpringApplication.run(SmartGiClaimsApiApplication.class, args);
  }
}

package com.smartgiclaims.worker;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication(scanBasePackages = "com.smartgiclaims")
public class SmartGiClaimsWorkerApplication {
  public static void main(String[] args) {
    SpringApplication.run(SmartGiClaimsWorkerApplication.class, args);
  }
}

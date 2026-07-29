package com.smartgiclaims.application.architecture;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;

@AnalyzeClasses(packages = "com.smartgiclaims")
class ArchitectureRulesTest {
  @ArchTest
  static final ArchRule CORE_HAS_NO_INFRASTRUCTURE_DEPENDENCIES =
      noClasses()
          .that()
          .resideInAnyPackage("com.smartgiclaims.domain..", "com.smartgiclaims.application..")
          .should()
          .dependOnClassesThat()
          .resideInAnyPackage(
              "org.springframework..",
              "java.sql..",
              "javax.sql..",
              "io.grpc..",
              "com.daml..",
              "com.digitalasset..",
              "com.google.cloud..");
}

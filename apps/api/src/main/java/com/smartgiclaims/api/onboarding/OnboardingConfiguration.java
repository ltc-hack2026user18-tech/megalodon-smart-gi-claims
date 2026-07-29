package com.smartgiclaims.api.onboarding;

import com.smartgiclaims.application.document.GetPolicyDocumentService;
import com.smartgiclaims.application.onboarding.OnboardingService;
import com.smartgiclaims.application.policy.IssuePolicyService;
import com.smartgiclaims.application.policy.PurchasePolicyService;
import com.smartgiclaims.application.port.IdGenerator;
import com.smartgiclaims.application.port.document.PolicyDocumentGenerator;
import com.smartgiclaims.application.port.persistence.OnboardingRepository;
import com.smartgiclaims.application.port.persistence.PolicyDocumentRepository;
import com.smartgiclaims.application.port.persistence.PolicyLedgerBindingRepository;
import com.smartgiclaims.application.port.persistence.QuoteRepository;
import com.smartgiclaims.document.pdf.PdfBoxPolicyDocumentGenerator;
import com.smartgiclaims.persistence.JdbcOnboardingRepository;
import com.smartgiclaims.persistence.JdbcPolicyDocumentRepository;
import java.time.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.simple.JdbcClient;

@Configuration(proxyBeanMethods = false)
class OnboardingConfiguration {
  @Bean
  OnboardingRepository onboardingRepository(JdbcClient jdbc) {
    return new JdbcOnboardingRepository(jdbc);
  }

  @Bean
  PolicyDocumentRepository policyDocumentRepository(JdbcClient jdbc) {
    return new JdbcPolicyDocumentRepository(jdbc);
  }

  @Bean
  PolicyDocumentGenerator policyDocumentGenerator() {
    return new PdfBoxPolicyDocumentGenerator();
  }

  @Bean
  GetPolicyDocumentService getPolicyDocumentService(
      PolicyDocumentRepository documents, PolicyLedgerBindingRepository bindings) {
    return new GetPolicyDocumentService(documents, bindings);
  }

  @Bean
  OnboardingService onboardingService(
      QuoteRepository quotes, OnboardingRepository onboarding, IdGenerator ids, Clock clock) {
    return new OnboardingService(quotes, onboarding, ids, clock);
  }

  @Bean
  PurchasePolicyService purchasePolicyService(
      OnboardingRepository onboarding,
      QuoteRepository quotes,
      IssuePolicyService issuance,
      PolicyDocumentGenerator documentGenerator,
      PolicyDocumentRepository documents,
      Clock clock) {
    return new PurchasePolicyService(
        onboarding, quotes, issuance, documentGenerator, documents, clock);
  }
}

package com.smartgiclaims.api.policy;

import com.smartgiclaims.application.audit.GetPolicyAuditService;
import com.smartgiclaims.application.automation.PolicyAutomationService;
import com.smartgiclaims.application.claim.RequestReviewService;
import com.smartgiclaims.application.claim.SubmitObservationService;
import com.smartgiclaims.application.claim.SubmitReviewDecisionService;
import com.smartgiclaims.application.integrity.GetPolicyIntegrityService;
import com.smartgiclaims.application.notification.GetPolicyNotificationsService;
import com.smartgiclaims.application.payout.InitiatePayoutService;
import com.smartgiclaims.application.policy.GetPolicyStateService;
import com.smartgiclaims.application.policy.IssuePolicyService;
import com.smartgiclaims.application.policy.ListPoliciesByOwnerService;
import com.smartgiclaims.application.port.IdGenerator;
import com.smartgiclaims.application.port.TransactionRunner;
import com.smartgiclaims.application.port.ledger.ClaimsLedger;
import com.smartgiclaims.application.port.ledger.ClaimsLedgerRouter;
import com.smartgiclaims.application.port.ledger.LedgerBackend;
import com.smartgiclaims.application.port.payout.PayoutProvider;
import com.smartgiclaims.application.port.payout.PayoutProviderStatus;
import com.smartgiclaims.application.port.persistence.AuditEventReader;
import com.smartgiclaims.application.port.persistence.AuditEventRepository;
import com.smartgiclaims.application.port.persistence.LedgerOperationJournal;
import com.smartgiclaims.application.port.persistence.OnboardingRepository;
import com.smartgiclaims.application.port.persistence.PayoutAttemptRepository;
import com.smartgiclaims.application.port.persistence.PolicyAutomationRepository;
import com.smartgiclaims.application.port.persistence.PolicyDocumentRepository;
import com.smartgiclaims.application.port.persistence.PolicyLedgerBindingRepository;
import com.smartgiclaims.application.port.persistence.PolicyTimelineReader;
import com.smartgiclaims.application.port.persistence.QuoteRepository;
import com.smartgiclaims.application.timeline.GetPolicyTimelineService;
import com.smartgiclaims.domain.ActorRef;
import com.smartgiclaims.ledger.mock.MockClaimsLedger;
import com.smartgiclaims.payout.mock.MockPayoutProvider;
import com.smartgiclaims.persistence.JdbcAuditEventReader;
import com.smartgiclaims.persistence.JdbcAuditEventRepository;
import com.smartgiclaims.persistence.JdbcLedgerOperationJournal;
import com.smartgiclaims.persistence.JdbcPayoutAttemptRepository;
import com.smartgiclaims.persistence.JdbcPolicyAutomationRepository;
import com.smartgiclaims.persistence.JdbcPolicyLedgerBindingRepository;
import com.smartgiclaims.persistence.JdbcPolicyTimelineReader;
import com.smartgiclaims.persistence.SpringTransactionRunner;
import java.time.Clock;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@Configuration(proxyBeanMethods = false)
class PolicyIssuanceConfiguration {
  @Bean
  Clock applicationClock() {
    return Clock.systemUTC();
  }

  @Bean
  IdGenerator idGenerator() {
    return UUID::randomUUID;
  }

  @Bean
  MockClaimsLedger mockClaimsLedger(
      Clock clock,
      @Value("${smartgi.ledger.oracle-ref}") String oracleRef,
      @Value("${smartgi.ledger.reviewer-refs}") String reviewerRefs,
      @Value("${smartgi.ledger.payout-operator-ref}") String payoutOperatorRef) {
    Set<ActorRef> reviewers =
        java.util.Arrays.stream(reviewerRefs.split(","))
            .map(String::trim)
            .filter(value -> !value.isBlank())
            .map(ActorRef::new)
            .collect(java.util.stream.Collectors.toUnmodifiableSet());
    return new MockClaimsLedger(
        clock, Set.of(new ActorRef(oracleRef)), reviewers, Set.of(new ActorRef(payoutOperatorRef)));
  }

  @Bean
  @Primary
  ClaimsLedger claimsLedger(
      MockClaimsLedger mockLedger,
      ObjectProvider<com.smartgiclaims.ledger.canton.CantonClaimsLedger> cantonLedger,
      @Value("${smartgi.ledger.backend}") String backendValue) {
    LedgerBackend backend = LedgerBackend.valueOf(backendValue.toUpperCase(Locale.ROOT));
    if (backend == LedgerBackend.MOCK) {
      return mockLedger;
    }
    if (backend == LedgerBackend.CANTON) {
      com.smartgiclaims.ledger.canton.CantonClaimsLedger configured = cantonLedger.getIfAvailable();
      if (configured != null) {
        return configured;
      }
    }
    throw new IllegalStateException("configured ledger adapter is not available: " + backendValue);
  }

  @Bean
  ClaimsLedgerRouter claimsLedgerRouter(
      MockClaimsLedger mockLedger,
      ObjectProvider<com.smartgiclaims.ledger.canton.CantonClaimsLedger> cantonLedger) {
    return backend -> {
      if (backend == LedgerBackend.MOCK) {
        return mockLedger;
      }
      if (backend == LedgerBackend.CANTON) {
        com.smartgiclaims.ledger.canton.CantonClaimsLedger configured =
            cantonLedger.getIfAvailable();
        if (configured != null) {
          return configured;
        }
      }
      throw new IllegalStateException("ledger adapter is not available: " + backend);
    };
  }

  @Bean
  LedgerOperationJournal ledgerOperationJournal(JdbcClient jdbc) {
    return new JdbcLedgerOperationJournal(jdbc);
  }

  @Bean
  AuditEventRepository auditEventRepository(JdbcClient jdbc) {
    return new JdbcAuditEventRepository(jdbc);
  }

  @Bean
  AuditEventReader auditEventReader(JdbcClient jdbc) {
    return new JdbcAuditEventReader(jdbc);
  }

  @Bean
  PolicyLedgerBindingRepository policyLedgerBindingRepository(JdbcClient jdbc) {
    return new JdbcPolicyLedgerBindingRepository(jdbc);
  }

  @Bean
  PayoutAttemptRepository payoutAttemptRepository(JdbcClient jdbc) {
    return new JdbcPayoutAttemptRepository(jdbc);
  }

  @Bean
  PolicyTimelineReader policyTimelineReader(JdbcClient jdbc) {
    return new JdbcPolicyTimelineReader(jdbc);
  }

  @Bean
  PolicyAutomationRepository policyAutomationRepository(JdbcClient jdbc) {
    return new JdbcPolicyAutomationRepository(jdbc);
  }

  @Bean
  PayoutProvider payoutProvider(
      Clock clock, @Value("${smartgi.payout.mock-outcomes}") String outcomeValues) {
    java.util.List<PayoutProviderStatus> outcomes =
        java.util.Arrays.stream(outcomeValues.split(","))
            .map(String::trim)
            .filter(value -> !value.isBlank())
            .map(value -> PayoutProviderStatus.valueOf(value.toUpperCase(Locale.ROOT)))
            .toList();
    return new MockPayoutProvider(clock, outcomes);
  }

  @Bean
  TransactionRunner transactionRunner(PlatformTransactionManager transactionManager) {
    return new SpringTransactionRunner(new TransactionTemplate(transactionManager));
  }

  @Bean
  PolicyAutomationService policyAutomationService(
      PolicyAutomationRepository automation,
      PolicyLedgerBindingRepository bindings,
      AuditEventRepository audits,
      TransactionRunner transactions,
      IdGenerator ids,
      Clock clock) {
    return new PolicyAutomationService(automation, bindings, audits, transactions, ids, clock);
  }

  @Bean
  IssuePolicyService issuePolicyService(
      ClaimsLedger ledger,
      AuditEventRepository auditEventRepository,
      LedgerOperationJournal journal,
      PolicyLedgerBindingRepository bindings,
      TransactionRunner transactions,
      IdGenerator ids,
      Clock clock,
      @Value("${smartgi.ledger.backend}") String backendValue,
      @Value("${smartgi.ledger.network}") String network,
      @Value("${smartgi.ledger.contract-schema-version}") String contractSchemaVersion) {
    return new IssuePolicyService(
        ledger,
        LedgerBackend.valueOf(backendValue.toUpperCase(Locale.ROOT)),
        network,
        contractSchemaVersion,
        auditEventRepository,
        journal,
        bindings,
        transactions,
        ids,
        clock);
  }

  @Bean
  SubmitObservationService submitObservationService(
      ClaimsLedgerRouter ledgers,
      AuditEventRepository audits,
      LedgerOperationJournal journal,
      PolicyLedgerBindingRepository bindings,
      PolicyAutomationService automation,
      TransactionRunner transactions,
      IdGenerator ids,
      Clock clock) {
    return new SubmitObservationService(
        ledgers, audits, journal, bindings, automation, transactions, ids, clock);
  }

  @Bean
  GetPolicyStateService getPolicyStateService(
      ClaimsLedgerRouter ledgers, PolicyLedgerBindingRepository bindings) {
    return new GetPolicyStateService(ledgers, bindings);
  }

  @Bean
  ListPoliciesByOwnerService listPoliciesByOwnerService(
      PolicyLedgerBindingRepository bindings, GetPolicyStateService policyState) {
    return new ListPoliciesByOwnerService(bindings, policyState);
  }

  @Bean
  GetPolicyTimelineService getPolicyTimelineService(
      PolicyTimelineReader timeline, PolicyLedgerBindingRepository bindings) {
    return new GetPolicyTimelineService(timeline, bindings);
  }

  @Bean
  GetPolicyAuditService getPolicyAuditService(
      AuditEventReader audits, PolicyLedgerBindingRepository bindings) {
    return new GetPolicyAuditService(audits, bindings);
  }

  @Bean
  GetPolicyIntegrityService getPolicyIntegrityService(
      PolicyLedgerBindingRepository bindings,
      OnboardingRepository onboardings,
      QuoteRepository quotes,
      PolicyDocumentRepository documents,
      PolicyTimelineReader timeline,
      GetPolicyStateService policyState) {
    return new GetPolicyIntegrityService(
        bindings, onboardings, quotes, documents, timeline, policyState);
  }

  @Bean
  GetPolicyNotificationsService getPolicyNotificationsService(
      PolicyTimelineReader timeline, PolicyLedgerBindingRepository bindings) {
    return new GetPolicyNotificationsService(timeline, bindings);
  }

  @Bean
  RequestReviewService requestReviewService(
      ClaimsLedgerRouter ledgers,
      AuditEventRepository audits,
      LedgerOperationJournal journal,
      PolicyLedgerBindingRepository bindings,
      TransactionRunner transactions,
      IdGenerator ids,
      Clock clock) {
    return new RequestReviewService(ledgers, audits, journal, bindings, transactions, ids, clock);
  }

  @Bean
  SubmitReviewDecisionService submitReviewDecisionService(
      ClaimsLedgerRouter ledgers,
      AuditEventRepository audits,
      LedgerOperationJournal journal,
      PolicyLedgerBindingRepository bindings,
      TransactionRunner transactions,
      IdGenerator ids,
      Clock clock) {
    return new SubmitReviewDecisionService(
        ledgers, audits, journal, bindings, transactions, ids, clock);
  }

  @Bean
  InitiatePayoutService initiatePayoutService(
      ClaimsLedgerRouter ledgers,
      PayoutProvider provider,
      PayoutAttemptRepository attempts,
      AuditEventRepository audits,
      LedgerOperationJournal journal,
      PolicyLedgerBindingRepository bindings,
      TransactionRunner transactions,
      IdGenerator ids,
      Clock clock) {
    return new InitiatePayoutService(
        ledgers, provider, attempts, audits, journal, bindings, transactions, ids, clock);
  }
}

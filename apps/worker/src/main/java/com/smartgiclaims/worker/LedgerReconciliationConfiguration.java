package com.smartgiclaims.worker;

import com.smartgiclaims.application.port.TransactionRunner;
import com.smartgiclaims.application.port.ledger.LedgerBackend;
import com.smartgiclaims.application.port.persistence.AuditEventRepository;
import com.smartgiclaims.application.port.persistence.LedgerCheckpointRepository;
import com.smartgiclaims.application.port.persistence.LedgerOperationJournal;
import com.smartgiclaims.application.reconciliation.LedgerReconciliationService;
import com.smartgiclaims.ledger.canton.CantonClaimsLedger;
import com.smartgiclaims.persistence.JdbcAuditEventRepository;
import com.smartgiclaims.persistence.JdbcLedgerCheckpointRepository;
import com.smartgiclaims.persistence.JdbcLedgerOperationJournal;
import com.smartgiclaims.persistence.SpringTransactionRunner;
import java.time.Clock;
import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@Configuration(proxyBeanMethods = false)
@EnableScheduling
@ConditionalOnProperty(name = "smartgi.reconciliation.enabled", havingValue = "true")
class LedgerReconciliationConfiguration {
  @Bean
  Clock reconciliationClock() {
    return Clock.systemUTC();
  }

  @Bean
  CantonClaimsLedger reconciliationLedger(
      Clock clock,
      @Value("${smartgi.canton.host}") String host,
      @Value("${smartgi.canton.port}") int port,
      @Value("${smartgi.canton.application-id}") String applicationId,
      @Value("${smartgi.canton.package-id}") String packageId,
      @Value("${smartgi.canton.reader-party}") String readerParty,
      @Value("${smartgi.canton.timeout}") Duration timeout) {
    return CantonClaimsLedger.readOnly(
        host, port, applicationId, packageId, readerParty, timeout, clock);
  }

  @Bean
  LedgerCheckpointRepository ledgerCheckpointRepository(JdbcClient jdbc) {
    return new JdbcLedgerCheckpointRepository(jdbc);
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
  TransactionRunner transactionRunner(PlatformTransactionManager transactionManager) {
    return new SpringTransactionRunner(new TransactionTemplate(transactionManager));
  }

  @Bean
  LedgerReconciliationService ledgerReconciliationService(
      CantonClaimsLedger ledger,
      LedgerCheckpointRepository checkpoints,
      LedgerOperationJournal journal,
      AuditEventRepository audits,
      TransactionRunner transactions,
      Clock clock,
      @Value("${smartgi.reconciliation.consumer-name}") String consumerName) {
    return new LedgerReconciliationService(
        consumerName,
        LedgerBackend.CANTON,
        ledger,
        checkpoints,
        journal,
        audits,
        transactions,
        clock);
  }
}

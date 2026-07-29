package com.smartgiclaims.api.operations;

import com.smartgiclaims.application.operations.GetOperationsMetricsService;
import com.smartgiclaims.application.operations.ListOperationsWorkItemsService;
import com.smartgiclaims.application.port.persistence.OperationsMetricsReader;
import com.smartgiclaims.application.port.persistence.OperationsWorkItemReader;
import com.smartgiclaims.persistence.JdbcOperationsMetricsReader;
import com.smartgiclaims.persistence.JdbcOperationsWorkItemReader;
import java.time.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.simple.JdbcClient;

@Configuration(proxyBeanMethods = false)
class OperationsConfiguration {
  @Bean
  OperationsMetricsReader operationsMetricsReader(JdbcClient jdbc, Clock clock) {
    return new JdbcOperationsMetricsReader(jdbc, clock);
  }

  @Bean
  GetOperationsMetricsService getOperationsMetricsService(OperationsMetricsReader metrics) {
    return new GetOperationsMetricsService(metrics);
  }

  @Bean
  OperationsWorkItemReader operationsWorkItemReader(JdbcClient jdbc) {
    return new JdbcOperationsWorkItemReader(jdbc);
  }

  @Bean
  ListOperationsWorkItemsService listOperationsWorkItemsService(OperationsWorkItemReader reader) {
    return new ListOperationsWorkItemsService(reader);
  }
}

package com.smartgiclaims.api.quote;

import com.smartgiclaims.application.port.IdGenerator;
import com.smartgiclaims.application.port.persistence.QuoteRepository;
import com.smartgiclaims.application.port.product.ProductCatalog;
import com.smartgiclaims.application.quote.QuoteService;
import com.smartgiclaims.persistence.JdbcQuoteRepository;
import java.time.Clock;
import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.simple.JdbcClient;

@Configuration(proxyBeanMethods = false)
class QuoteConfiguration {
  @Bean
  QuoteRepository quoteRepository(JdbcClient jdbc) {
    return new JdbcQuoteRepository(jdbc);
  }

  @Bean
  QuoteService quoteService(
      QuoteRepository quotes,
      IdGenerator ids,
      Clock clock,
      @Value("${smartgi.quote.validity}") Duration validity,
      ProductCatalog products) {
    return new QuoteService(quotes, ids, clock, validity, products);
  }
}

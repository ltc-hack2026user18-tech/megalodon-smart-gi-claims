package com.smartgiclaims.application.port.persistence;

import com.smartgiclaims.application.quote.Quote;
import com.smartgiclaims.domain.QuoteId;
import java.util.Optional;

public interface QuoteRepository {
  Optional<Quote> findByIdempotencyKey(String idempotencyKey);

  Optional<Quote> findById(QuoteId quoteId);

  Quote save(Quote quote);
}

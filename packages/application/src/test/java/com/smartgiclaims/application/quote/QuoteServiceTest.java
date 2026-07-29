package com.smartgiclaims.application.quote;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.smartgiclaims.application.IdempotencyConflictException;
import com.smartgiclaims.application.port.persistence.QuoteRepository;
import com.smartgiclaims.application.port.product.ProductCatalog;
import com.smartgiclaims.application.product.ProductDefinition;
import com.smartgiclaims.application.product.TriggerType;
import com.smartgiclaims.domain.ActorRef;
import com.smartgiclaims.domain.CoverWindow;
import com.smartgiclaims.domain.Money;
import com.smartgiclaims.domain.QuoteId;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class QuoteServiceTest {
  private static final Instant NOW = Instant.parse("2026-07-27T00:00:00Z");
  private static final UUID QUOTE_ID = UUID.fromString("00000000-0000-0000-0000-000000000100");

  @Test
  void pricesWeeklyCoverWithExplicitTaxAndExpiry() {
    QuoteService service = service(new InMemoryQuotes());

    Quote quote = service.quote(request("quote-1", "location:blr-zone-1", 8));

    assertEquals(350, quote.weeklyRateBasisPoints());
    assertEquals(2, quote.coverageBlocks());
    assertEquals(Money.inr(70_000), quote.basePremium());
    assertEquals(Money.inr(12_600), quote.tax());
    assertEquals(Money.inr(82_600), quote.totalPremium());
    assertEquals(NOW.plus(Duration.ofMinutes(15)), quote.expiresAt());
  }

  @Test
  void returnsExactReplayAndRejectsChangedReuse() {
    QuoteService service = service(new InMemoryQuotes());
    QuoteRequest request = request("quote-1", "location:blr-zone-1", 7);

    Quote first = service.quote(request);
    Quote replay = service.quote(request);

    assertSame(first, replay);
    assertThrows(
        IdempotencyConflictException.class,
        () -> service.quote(request("quote-1", "location:coastal-high", 7)));
  }

  @Test
  void rejectsUnsupportedLocation() {
    QuoteService service = service(new InMemoryQuotes());

    assertThrows(
        IllegalArgumentException.class,
        () -> service.quote(request("quote-1", "location:unsupported", 7)));
  }

  @Test
  void rejectsUnknownProductAndUsesProductSpecificRates() {
    QuoteService service = service(new InMemoryQuotes());

    Quote floodQuote =
        service.quote(
            request("quote-flood", "home-flood-event-cover@1", "location:coastal-high", 7));

    assertEquals(700, floodQuote.weeklyRateBasisPoints());
    assertThrows(
        IllegalArgumentException.class,
        () ->
            service.quote(
                request("quote-unknown", "invented-product@1", "location:blr-zone-1", 7)));
  }

  private static QuoteService service(QuoteRepository quotes) {
    return new QuoteService(
        quotes,
        () -> QUOTE_ID,
        Clock.fixed(NOW, ZoneOffset.UTC),
        Duration.ofMinutes(15),
        new TestProductCatalog());
  }

  private static QuoteRequest request(String idempotencyKey, String location, int days) {
    return request(idempotencyKey, "weather-income-shield@1", location, days);
  }

  private static QuoteRequest request(
      String idempotencyKey, String productVersion, String location, int days) {
    return new QuoteRequest(
        new ActorRef("customer:synthetic-quote"),
        productVersion,
        location,
        new CoverWindow(NOW.plus(Duration.ofDays(1)), NOW.plus(Duration.ofDays(1 + days))),
        Money.inr(1_000_000),
        idempotencyKey);
  }

  private static final class TestProductCatalog implements ProductCatalog {
    private final List<ProductDefinition> products =
        List.of(
            product(
                "weather-income-shield@1",
                "Weather Income Shield",
                Map.of("location:blr-zone-1", 350, "location:coastal-high", 525),
                50),
            product(
                "home-flood-event-cover@1",
                "Home Flood Event Cover",
                Map.of("location:blr-zone-1", 475, "location:coastal-high", 700),
                80));

    @Override
    public Optional<ProductDefinition> findByVersion(String productVersion) {
      return products.stream()
          .filter(product -> product.productVersion().equals(productVersion))
          .findFirst();
    }

    @Override
    public List<ProductDefinition> activeProducts() {
      return products;
    }
  }

  private static ProductDefinition product(
      String version, String name, Map<String, Integer> rates, int threshold) {
    return new ProductDefinition(
        version,
        name,
        "Parametric weather cover",
        "Fixed benefit after a qualifying rainfall event",
        TriggerType.RAINFALL_AT_OR_ABOVE,
        "mm",
        threshold,
        rates,
        Money.inr(100_000),
        Money.inr(10_000_000),
        Duration.ofDays(28),
        "rainfall-at-or-above@1",
        true,
        "Payment follows the configured event, so actual loss may differ.");
  }

  private static final class InMemoryQuotes implements QuoteRepository {
    private Quote quote;

    @Override
    public Optional<Quote> findByIdempotencyKey(String idempotencyKey) {
      return Optional.ofNullable(quote)
          .filter(value -> value.idempotencyKey().equals(idempotencyKey));
    }

    @Override
    public Optional<Quote> findById(QuoteId quoteId) {
      return Optional.ofNullable(quote).filter(value -> value.quoteId().equals(quoteId));
    }

    @Override
    public Quote save(Quote value) {
      if (quote == null) {
        quote = value;
      }
      return quote;
    }
  }
}

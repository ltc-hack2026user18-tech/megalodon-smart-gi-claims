package com.smartgiclaims.application.quote;

import com.smartgiclaims.application.IdempotencyConflictException;
import com.smartgiclaims.application.port.IdGenerator;
import com.smartgiclaims.application.port.persistence.QuoteRepository;
import com.smartgiclaims.application.port.product.ProductCatalog;
import com.smartgiclaims.application.product.ProductDefinition;
import com.smartgiclaims.domain.Money;
import com.smartgiclaims.domain.QuoteId;
import java.math.BigInteger;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Objects;

public final class QuoteService {
  private static final int TAX_BASIS_POINTS = 1_800;
  private static final long MINIMUM_BASE_PREMIUM_MINOR_UNITS = 10_000;

  private final QuoteRepository quotes;
  private final IdGenerator ids;
  private final Clock clock;
  private final Duration validity;
  private final ProductCatalog products;

  public QuoteService(
      QuoteRepository quotes,
      IdGenerator ids,
      Clock clock,
      Duration validity,
      ProductCatalog products) {
    this.quotes = Objects.requireNonNull(quotes, "quotes must not be null");
    this.ids = Objects.requireNonNull(ids, "ids must not be null");
    this.clock = Objects.requireNonNull(clock, "clock must not be null");
    this.validity = Objects.requireNonNull(validity, "validity must not be null");
    if (validity.isZero() || validity.isNegative()) {
      throw new IllegalArgumentException("validity must be positive");
    }
    this.products = Objects.requireNonNull(products, "products must not be null");
  }

  public Quote quote(QuoteRequest request) {
    Objects.requireNonNull(request, "request must not be null");
    requireInr(request.benefit());
    String requestHash = QuoteRequestFingerprint.sha256(request);
    var existing = quotes.findByIdempotencyKey(request.idempotencyKey());
    if (existing.isPresent()) {
      Quote stored = existing.orElseThrow();
      if (!stored.requestHash().equals(requestHash)) {
        throw new IdempotencyConflictException(request.idempotencyKey());
      }
      return stored;
    }

    ProductDefinition product =
        products
            .findByVersion(request.productVersion())
            .orElseThrow(
                () ->
                    new IllegalArgumentException(
                        "product is not supported: " + request.productVersion()));
    product.validateQuote(request.coverWindow(), request.benefit());
    int weeklyRate = product.weeklyRateBasisPoints(request.locationBucket());
    long coveredDays =
        Math.max(
            1,
            ChronoUnit.DAYS.between(
                request.coverWindow().startsAt(), request.coverWindow().endsAt()));
    int coverageBlocks = Math.toIntExact((coveredDays + 6) / 7);
    long basePremiumMinorUnits =
        Math.max(
            MINIMUM_BASE_PREMIUM_MINOR_UNITS,
            multiplyAndRoundUp(request.benefit().minorUnits(), weeklyRate, coverageBlocks, 10_000));
    long taxMinorUnits = multiplyAndRoundUp(basePremiumMinorUnits, TAX_BASIS_POINTS, 1, 10_000);
    Instant quotedAt = clock.instant();
    Quote candidate =
        new Quote(
            new QuoteId(ids.nextUuid()),
            request.policyholder(),
            request.productVersion(),
            product.displayName(),
            product.ruleVersion(),
            product.triggerType(),
            product.triggerUnit(),
            product.triggerThreshold(),
            product.basisRiskNotice(),
            request.locationBucket(),
            request.coverWindow(),
            request.benefit(),
            weeklyRate,
            coverageBlocks,
            Money.inr(basePremiumMinorUnits),
            Money.inr(taxMinorUnits),
            Money.inr(Math.addExact(basePremiumMinorUnits, taxMinorUnits)),
            request.idempotencyKey(),
            requestHash,
            quotedAt,
            quotedAt.plus(validity));
    return quotes.save(candidate);
  }

  private static long multiplyAndRoundUp(long value, int rate, int multiplier, int divisor) {
    BigInteger numerator =
        BigInteger.valueOf(value)
            .multiply(BigInteger.valueOf(rate))
            .multiply(BigInteger.valueOf(multiplier));
    BigInteger denominator = BigInteger.valueOf(divisor);
    return numerator.add(denominator).subtract(BigInteger.ONE).divide(denominator).longValueExact();
  }

  private static void requireInr(Money value) {
    if (!value.currency().getCurrencyCode().equals("INR")) {
      throw new IllegalArgumentException("quote pricing supports INR only");
    }
  }
}

package com.smartgiclaims.persistence;

import com.smartgiclaims.application.IdempotencyConflictException;
import com.smartgiclaims.application.port.persistence.QuoteRepository;
import com.smartgiclaims.application.product.TriggerType;
import com.smartgiclaims.application.quote.Quote;
import com.smartgiclaims.domain.ActorRef;
import com.smartgiclaims.domain.CoverWindow;
import com.smartgiclaims.domain.Money;
import com.smartgiclaims.domain.QuoteId;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Currency;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;

public final class JdbcQuoteRepository implements QuoteRepository {
  private final JdbcClient jdbc;

  public JdbcQuoteRepository(JdbcClient jdbc) {
    this.jdbc = java.util.Objects.requireNonNull(jdbc, "jdbc must not be null");
  }

  @Override
  public Optional<Quote> findByIdempotencyKey(String idempotencyKey) {
    return jdbc.sql("SELECT * FROM quotes WHERE idempotency_key = :idempotencyKey")
        .param("idempotencyKey", idempotencyKey)
        .query(JdbcQuoteRepository::map)
        .optional();
  }

  @Override
  public Optional<Quote> findById(QuoteId quoteId) {
    return jdbc.sql("SELECT * FROM quotes WHERE quote_id = :quoteId")
        .param("quoteId", quoteId.value())
        .query(JdbcQuoteRepository::map)
        .optional();
  }

  @Override
  public Quote save(Quote quote) {
    jdbc.sql(
            """
            INSERT INTO quotes (
                quote_id, policyholder_ref, product_version, product_display_name,
                rule_version, trigger_type, trigger_unit, trigger_threshold, basis_risk_notice,
                location_bucket,
                cover_starts_at, cover_ends_at, benefit_currency, benefit_minor_units,
                weekly_rate_basis_points, coverage_blocks, base_premium_minor_units,
                tax_minor_units, total_premium_minor_units, idempotency_key,
                request_hash, quoted_at, expires_at
            ) VALUES (
                :quoteId, :policyholderRef, :productVersion, :productDisplayName,
                :ruleVersion, :triggerType, :triggerUnit, :triggerThreshold, :basisRiskNotice,
                :locationBucket,
                :coverStartsAt, :coverEndsAt, :benefitCurrency, :benefitMinorUnits,
                :weeklyRateBasisPoints, :coverageBlocks, :basePremiumMinorUnits,
                :taxMinorUnits, :totalPremiumMinorUnits, :idempotencyKey,
                :requestHash, :quotedAt, :expiresAt
            )
            ON CONFLICT (idempotency_key) DO NOTHING
            """)
        .param("quoteId", quote.quoteId().value())
        .param("policyholderRef", quote.policyholder().value())
        .param("productVersion", quote.productVersion())
        .param("productDisplayName", quote.productDisplayName())
        .param("ruleVersion", quote.ruleVersion())
        .param("triggerType", quote.triggerType().name())
        .param("triggerUnit", quote.triggerUnit())
        .param("triggerThreshold", quote.triggerThreshold())
        .param("basisRiskNotice", quote.basisRiskNotice())
        .param("locationBucket", quote.locationBucket())
        .param("coverStartsAt", quote.coverWindow().startsAt().atOffset(ZoneOffset.UTC))
        .param("coverEndsAt", quote.coverWindow().endsAt().atOffset(ZoneOffset.UTC))
        .param("benefitCurrency", quote.benefit().currency().getCurrencyCode())
        .param("benefitMinorUnits", quote.benefit().minorUnits())
        .param("weeklyRateBasisPoints", quote.weeklyRateBasisPoints())
        .param("coverageBlocks", quote.coverageBlocks())
        .param("basePremiumMinorUnits", quote.basePremium().minorUnits())
        .param("taxMinorUnits", quote.tax().minorUnits())
        .param("totalPremiumMinorUnits", quote.totalPremium().minorUnits())
        .param("idempotencyKey", quote.idempotencyKey())
        .param("requestHash", quote.requestHash())
        .param("quotedAt", quote.quotedAt().atOffset(ZoneOffset.UTC))
        .param("expiresAt", quote.expiresAt().atOffset(ZoneOffset.UTC))
        .update();
    Quote stored = findByIdempotencyKey(quote.idempotencyKey()).orElseThrow();
    if (!stored.requestHash().equals(quote.requestHash())) {
      throw new IdempotencyConflictException(quote.idempotencyKey());
    }
    return stored;
  }

  private static Quote map(ResultSet resultSet, int rowNumber) throws SQLException {
    Currency currency = Currency.getInstance(resultSet.getString("benefit_currency"));
    return new Quote(
        new QuoteId(resultSet.getObject("quote_id", UUID.class)),
        new ActorRef(resultSet.getString("policyholder_ref")),
        resultSet.getString("product_version"),
        resultSet.getString("product_display_name"),
        resultSet.getString("rule_version"),
        TriggerType.valueOf(resultSet.getString("trigger_type")),
        resultSet.getString("trigger_unit"),
        resultSet.getInt("trigger_threshold"),
        resultSet.getString("basis_risk_notice"),
        resultSet.getString("location_bucket"),
        new CoverWindow(
            resultSet.getObject("cover_starts_at", OffsetDateTime.class).toInstant(),
            resultSet.getObject("cover_ends_at", OffsetDateTime.class).toInstant()),
        new Money(currency, resultSet.getLong("benefit_minor_units")),
        resultSet.getInt("weekly_rate_basis_points"),
        resultSet.getInt("coverage_blocks"),
        new Money(currency, resultSet.getLong("base_premium_minor_units")),
        new Money(currency, resultSet.getLong("tax_minor_units")),
        new Money(currency, resultSet.getLong("total_premium_minor_units")),
        resultSet.getString("idempotency_key"),
        resultSet.getString("request_hash"),
        resultSet.getObject("quoted_at", OffsetDateTime.class).toInstant(),
        resultSet.getObject("expires_at", OffsetDateTime.class).toInstant());
  }
}

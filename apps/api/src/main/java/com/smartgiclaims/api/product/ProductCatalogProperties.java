package com.smartgiclaims.api.product;

import com.smartgiclaims.application.product.ProductDefinition;
import com.smartgiclaims.application.product.TriggerType;
import com.smartgiclaims.domain.Money;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("smartgi.products")
public record ProductCatalogProperties(List<Entry> definitions) {
  public ProductCatalogProperties {
    definitions = definitions == null ? List.of() : List.copyOf(definitions);
  }

  List<ProductDefinition> toDefinitions() {
    return definitions.stream().map(Entry::toDefinition).toList();
  }

  public record Entry(
      String productVersion,
      String displayName,
      String insuranceCategory,
      String useCase,
      TriggerType triggerType,
      String triggerUnit,
      int triggerThreshold,
      Map<String, Integer> locationWeeklyRateBasisPoints,
      long minimumBenefitMinorUnits,
      long maximumBenefitMinorUnits,
      Duration maximumCoverDuration,
      String ruleVersion,
      boolean active,
      String basisRiskNotice) {
    ProductDefinition toDefinition() {
      return new ProductDefinition(
          productVersion,
          displayName,
          insuranceCategory,
          useCase,
          triggerType,
          triggerUnit,
          triggerThreshold,
          locationWeeklyRateBasisPoints,
          Money.inr(minimumBenefitMinorUnits),
          Money.inr(maximumBenefitMinorUnits),
          maximumCoverDuration,
          ruleVersion,
          active,
          basisRiskNotice);
    }
  }
}

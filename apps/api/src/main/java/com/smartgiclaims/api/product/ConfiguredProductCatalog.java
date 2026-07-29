package com.smartgiclaims.api.product;

import com.smartgiclaims.application.port.product.ProductCatalog;
import com.smartgiclaims.application.product.ProductDefinition;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

final class ConfiguredProductCatalog implements ProductCatalog {
  private final Map<String, ProductDefinition> products;

  ConfiguredProductCatalog(List<ProductDefinition> definitions) {
    Map<String, ProductDefinition> byVersion = new LinkedHashMap<>();
    for (ProductDefinition definition : definitions) {
      if (byVersion.putIfAbsent(definition.productVersion(), definition) != null) {
        throw new IllegalArgumentException(
            "duplicate product version: " + definition.productVersion());
      }
    }
    if (byVersion.isEmpty()) {
      throw new IllegalArgumentException("at least one product definition is required");
    }
    products = Map.copyOf(byVersion);
  }

  @Override
  public Optional<ProductDefinition> findByVersion(String productVersion) {
    return Optional.ofNullable(products.get(productVersion));
  }

  @Override
  public List<ProductDefinition> activeProducts() {
    return products.values().stream().filter(ProductDefinition::active).toList();
  }
}

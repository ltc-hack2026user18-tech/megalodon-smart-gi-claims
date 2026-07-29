package com.smartgiclaims.application.port.product;

import com.smartgiclaims.application.product.ProductDefinition;
import java.util.List;
import java.util.Optional;

public interface ProductCatalog {
  Optional<ProductDefinition> findByVersion(String productVersion);

  List<ProductDefinition> activeProducts();
}

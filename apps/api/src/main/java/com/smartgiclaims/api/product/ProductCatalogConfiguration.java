package com.smartgiclaims.api.product;

import com.smartgiclaims.application.port.product.ProductCatalog;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(ProductCatalogProperties.class)
class ProductCatalogConfiguration {
  @Bean
  ProductCatalog productCatalog(ProductCatalogProperties properties) {
    return new ConfiguredProductCatalog(properties.toDefinitions());
  }
}

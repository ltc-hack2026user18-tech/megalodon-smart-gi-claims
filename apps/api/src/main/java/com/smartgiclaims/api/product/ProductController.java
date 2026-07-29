package com.smartgiclaims.api.product;

import com.smartgiclaims.application.port.product.ProductCatalog;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/products")
class ProductController {
  private final ProductCatalog products;

  ProductController(ProductCatalog products) {
    this.products = products;
  }

  @GetMapping
  List<ProductResponse> listActiveProducts() {
    return products.activeProducts().stream().map(ProductResponse::from).toList();
  }
}

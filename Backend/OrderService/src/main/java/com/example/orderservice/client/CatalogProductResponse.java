package com.example.orderservice.client;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.math.BigDecimal;

@JsonIgnoreProperties(ignoreUnknown = true)
public record CatalogProductResponse(Long id, Long shopId, String name, BigDecimal price) {
}

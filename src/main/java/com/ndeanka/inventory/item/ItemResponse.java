package com.ndeanka.inventory.item;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record ItemResponse(
    UUID id,
    String sku,
    String name,
    int quantityOnHand,
    BigDecimal unitPrice,
    long version,
    Instant createdAt,
    Instant updatedAt) {

  static ItemResponse from(Item item) {
    return new ItemResponse(
        item.getId(),
        item.getSku(),
        item.getName(),
        item.getQuantityOnHand(),
        item.getUnitPrice(),
        item.getVersion(),
        item.getCreatedAt(),
        item.getUpdatedAt());
  }
}

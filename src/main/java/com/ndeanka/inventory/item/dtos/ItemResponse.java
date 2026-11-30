package com.ndeanka.inventory.item.dtos;

import com.ndeanka.inventory.item.entities.Item;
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

  public static ItemResponse from(Item item) {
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

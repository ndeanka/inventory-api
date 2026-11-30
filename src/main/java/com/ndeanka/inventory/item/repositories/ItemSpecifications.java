package com.ndeanka.inventory.item.repositories;

import com.ndeanka.inventory.item.dtos.CatalogQuery;
import com.ndeanka.inventory.item.entities.Item;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import org.springframework.data.jpa.domain.Specification;

public final class ItemSpecifications {

  private static final char LIKE_ESCAPE = '\\';

  private ItemSpecifications() {}

  public static Specification<Item> matching(CatalogQuery query, UUID organizationId) {
    List<Specification<Item>> parts = new ArrayList<>();
    parts.add((root, cq, cb) -> cb.equal(root.get("organizationId"), organizationId));
    parts.add((root, cq, cb) -> cb.isNull(root.get("deletedAt")));
    if (!query.search().isEmpty()) {
      parts.add(search(query.search()));
    }
    if (query.stock() != CatalogQuery.StockFilter.ALL) {
      parts.add(stock(query.stock()));
    }
    if (query.minPrice() != null) {
      parts.add(
          (root, cq, cb) ->
              cb.greaterThanOrEqualTo(root.<BigDecimal>get("unitPrice"), query.minPrice()));
    }
    if (query.maxPrice() != null) {
      parts.add(
          (root, cq, cb) ->
              cb.lessThanOrEqualTo(root.<BigDecimal>get("unitPrice"), query.maxPrice()));
    }
    return Specification.allOf(parts);
  }

  private static Specification<Item> search(String text) {
    String pattern = "%" + escape(text.toLowerCase(Locale.ROOT)) + "%";
    return (root, cq, cb) ->
        cb.or(
            cb.like(cb.lower(root.get("sku")), pattern, LIKE_ESCAPE),
            cb.like(cb.lower(root.get("name")), pattern, LIKE_ESCAPE));
  }

  private static Specification<Item> stock(CatalogQuery.StockFilter filter) {
    return (root, cq, cb) -> {
      var quantity = root.<Integer>get("quantityOnHand");
      return switch (filter) {
        case IN -> cb.greaterThan(quantity, 0);
        case OUT -> cb.equal(quantity, 0);
        case LOW ->
            cb.and(
                cb.greaterThan(quantity, 0),
                cb.lessThanOrEqualTo(quantity, CatalogQuery.LOW_STOCK_MAX));
        case ALL -> cb.conjunction();
      };
    };
  }

  private static String escape(String text) {
    return text.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
  }
}

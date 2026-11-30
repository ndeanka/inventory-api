package com.ndeanka.inventory.item.dtos;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/**
 * Normalized catalog request for {@code GET /api/v1/items}. Unknown or malformed values fall back
 * to defaults so a stale link never fails the request.
 */
public record CatalogQuery(
    String search,
    StockFilter stock,
    BigDecimal minPrice,
    BigDecimal maxPrice,
    SortColumn sort,
    boolean descending,
    int page,
    int size) {

  /** Quantity above zero and at or below this count is low stock. */
  public static final int LOW_STOCK_MAX = 5;

  public static final List<Integer> PAGE_SIZES = List.of(5, 10, 25);
  public static final int DEFAULT_PAGE_SIZE = 10;

  public enum StockFilter {
    ALL,
    IN,
    LOW,
    OUT;

    static StockFilter parse(String raw) {
      if (raw == null) {
        return ALL;
      }
      return Arrays.stream(values())
          .filter(filter -> filter.name().equals(raw.trim().toUpperCase(Locale.ROOT)))
          .findFirst()
          .orElse(ALL);
    }
  }

  /** Columns the catalog may be sorted by; the request value never reaches the query directly. */
  public enum SortColumn {
    SKU("sku"),
    NAME("name"),
    QUANTITY_ON_HAND("quantityOnHand"),
    UNIT_PRICE("unitPrice");

    private final String property;

    SortColumn(String property) {
      this.property = property;
    }

    public String property() {
      return property;
    }

    static SortColumn parse(String raw) {
      if (raw == null) {
        return null;
      }
      return Arrays.stream(values())
          .filter(column -> column.property.equals(raw.trim()))
          .findFirst()
          .orElse(null);
    }
  }

  public static CatalogQuery of(
      String search,
      String stock,
      String min,
      String max,
      String sort,
      String dir,
      String page,
      String size) {
    return new CatalogQuery(
        search == null ? "" : search.trim(),
        StockFilter.parse(stock),
        price(min),
        price(max),
        SortColumn.parse(sort),
        dir != null && "desc".equalsIgnoreCase(dir.trim()),
        Math.max(1, integer(page, 1)),
        pageSize(size));
  }

  private static int pageSize(String raw) {
    int size = integer(raw, DEFAULT_PAGE_SIZE);
    return PAGE_SIZES.contains(size) ? size : DEFAULT_PAGE_SIZE;
  }

  private static int integer(String raw, int fallback) {
    if (raw == null || raw.isBlank()) {
      return fallback;
    }
    try {
      return Integer.parseInt(raw.trim());
    } catch (NumberFormatException ex) {
      return fallback;
    }
  }

  private static BigDecimal price(String raw) {
    if (raw == null || raw.isBlank()) {
      return null;
    }
    try {
      BigDecimal value = new BigDecimal(raw.trim());
      return value.signum() < 0 ? null : value;
    } catch (NumberFormatException ex) {
      return null;
    }
  }

  public CatalogQuery onPage(int target) {
    return new CatalogQuery(search, stock, minPrice, maxPrice, sort, descending, target, size);
  }
}

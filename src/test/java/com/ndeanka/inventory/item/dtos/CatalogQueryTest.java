package com.ndeanka.inventory.item.dtos;

import static org.assertj.core.api.Assertions.assertThat;

import com.ndeanka.inventory.item.dtos.CatalogQuery.SortColumn;
import com.ndeanka.inventory.item.dtos.CatalogQuery.StockFilter;
import org.junit.jupiter.api.Test;

class CatalogQueryTest {

  @Test
  void emptyRequestUsesDefaults() {
    CatalogQuery query = CatalogQuery.of(null, null, null, null, null, null, null, null);

    assertThat(query.search()).isEmpty();
    assertThat(query.stock()).isEqualTo(StockFilter.ALL);
    assertThat(query.minPrice()).isNull();
    assertThat(query.maxPrice()).isNull();
    assertThat(query.sort()).isNull();
    assertThat(query.descending()).isFalse();
    assertThat(query.page()).isEqualTo(1);
    assertThat(query.size()).isEqualTo(10);
  }

  @Test
  void readsEveryAdminParameter() {
    CatalogQuery query =
        CatalogQuery.of(" amox ", "low", "1.50", "9", "unitPrice", "desc", "3", "25");

    assertThat(query.search()).isEqualTo("amox");
    assertThat(query.stock()).isEqualTo(StockFilter.LOW);
    assertThat(query.minPrice()).isEqualByComparingTo("1.50");
    assertThat(query.maxPrice()).isEqualByComparingTo("9");
    assertThat(query.sort()).isEqualTo(SortColumn.UNIT_PRICE);
    assertThat(query.descending()).isTrue();
    assertThat(query.page()).isEqualTo(3);
    assertThat(query.size()).isEqualTo(25);
  }

  @Test
  void rejectsSortColumnsOutsideTheAllowList() {
    assertThat(CatalogQuery.of(null, null, null, null, "createdAt", null, null, null).sort())
        .isNull();
    assertThat(CatalogQuery.of(null, null, null, null, "id; drop table items", null, null, null)
            .sort())
        .isNull();
    assertThat(CatalogQuery.of(null, null, null, null, "quantityOnHand", null, null, null).sort())
        .isEqualTo(SortColumn.QUANTITY_ON_HAND);
  }

  @Test
  void fallsBackWhenValuesAreMalformed() {
    CatalogQuery query = CatalogQuery.of(null, "plenty", "abc", "-2", null, "sideways", "0", "7");

    assertThat(query.stock()).isEqualTo(StockFilter.ALL);
    assertThat(query.minPrice()).isNull();
    assertThat(query.maxPrice()).isNull();
    assertThat(query.descending()).isFalse();
    assertThat(query.page()).isEqualTo(1);
    assertThat(query.size()).isEqualTo(10);
  }

  @Test
  void nonNumericPageAndSizeUseDefaults() {
    CatalogQuery query = CatalogQuery.of(null, null, null, null, null, null, "next", "many");

    assertThat(query.page()).isEqualTo(1);
    assertThat(query.size()).isEqualTo(10);
  }
}

package com.ndeanka.inventory.item.services;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.ndeanka.inventory.PostgresTestConfig;
import com.ndeanka.inventory.item.dtos.CatalogQuery;
import com.ndeanka.inventory.item.dtos.ItemPage;
import com.ndeanka.inventory.item.dtos.ItemResponse;
import com.ndeanka.inventory.item.entities.Item;
import com.ndeanka.inventory.item.repositories.ItemRepository;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.context.ActiveProfiles;

@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import(PostgresTestConfig.class)
@ActiveProfiles("test")
class ItemCatalogQueryTest {

  @Autowired
  private ItemRepository repository;

  private ItemServiceImpl service;

  @BeforeEach
  void seed() {
    service = new ItemServiceImpl(repository);
    repository.saveAndFlush(Item.create("AMX-500", "Amoxicillin 500mg", 120, new BigDecimal("4.50"), "seed"));
    repository.saveAndFlush(Item.create("IBU-200", "Ibuprofen 200mg", 3, new BigDecimal("1.25"), "seed"));
    repository.saveAndFlush(Item.create("PCM-500", "Paracetamol 500mg", 0, new BigDecimal("0.80"), "seed"));
    repository.saveAndFlush(Item.create("DISC-10%", "100% discount_pack", 5, new BigDecimal("9.99"), "seed"));
  }

  private List<String> skus(CatalogQuery query) {
    return service.list(query).items().stream().map(ItemResponse::sku).toList();
  }

  private static CatalogQuery query(String q, String stock, String min, String max, String sort) {
    return CatalogQuery.of(q, stock, min, max, sort, "asc", null, null);
  }

  @Test
  void searchMatchesSkuOrNameCaseInsensitively() {
    assertThat(skus(query("AMOX", null, null, null, "sku"))).containsExactly("AMX-500");
    assertThat(skus(query("500MG", null, null, null, "sku")))
        .containsExactly("AMX-500", "PCM-500");
  }

  @Test
  void searchTreatsLikeWildcardsAsLiterals() {
    assertThat(skus(query("%", null, null, null, "sku"))).containsExactly("DISC-10%");
    assertThat(skus(query("_", null, null, null, "sku"))).containsExactly("DISC-10%");
  }

  @Test
  void stockBucketsPartitionTheCatalog() {
    assertThat(skus(query(null, "in", null, null, "sku")))
        .containsExactly("AMX-500", "DISC-10%", "IBU-200");
    assertThat(skus(query(null, "low", null, null, "sku")))
        .containsExactly("DISC-10%", "IBU-200");
    assertThat(skus(query(null, "out", null, null, "sku"))).containsExactly("PCM-500");
  }

  @Test
  void priceRangeIsInclusive() {
    assertThat(skus(query(null, null, "1.25", "4.50", "sku")))
        .containsExactly("AMX-500", "IBU-200");
  }

  @Test
  void sortsByRequestedColumnAndDirection() {
    assertThat(skus(CatalogQuery.of(null, null, null, null, "unitPrice", "desc", null, null)))
        .containsExactly("DISC-10%", "AMX-500", "IBU-200", "PCM-500");
  }

  @Test
  void pagesAreStableAndReportTheTotal() {
    CatalogQuery first = CatalogQuery.of(null, null, null, null, "sku", "asc", "1", "5");
    ItemPage page = service.list(first);
    assertThat(page.total()).isEqualTo(4);
    assertThat(page.items()).hasSize(4);

    ItemPage pastTheEnd =
        service.list(CatalogQuery.of(null, null, null, null, "sku", "asc", "9", "5"));
    assertThat(pastTheEnd.page()).isEqualTo(1);
    assertThat(pastTheEnd.items()).hasSize(4);
  }

  @Test
  void skuIsUniqueInTheDatabase() {
    assertThatThrownBy(
        () -> repository.saveAndFlush(Item.create("AMX-500", "Duplicate", 1, BigDecimal.ONE, "seed")))
        .isInstanceOf(DataIntegrityViolationException.class);
  }

  @Test
  void deletedItemsLeaveTheCatalogAndFreeTheirSku() {
    Item gone =
        repository.findAll().stream()
            .filter(item -> item.getSku().equals("AMX-500"))
            .findFirst()
            .orElseThrow();
    gone.delete("tester");
    repository.saveAndFlush(gone);

    assertThat(skus(query("AMX", null, null, null, "sku"))).isEmpty();
    assertThat(service.list(query(null, null, null, null, "sku")).total()).isEqualTo(3);

    repository.saveAndFlush(Item.create("AMX-500", "Amoxicillin v2", 1, BigDecimal.ONE, "seed"));
    assertThat(skus(query("AMX", null, null, null, "sku"))).containsExactly("AMX-500");
  }

  @Test
  void versionAdvancesOnEveryUpdate() {
    Item item = repository.findAll().getFirst();
    long before = item.getVersion();

    item.update(item.getSku(), item.getName(), item.getQuantityOnHand() + 1, item.getUnitPrice(), "tester");
    Item saved = repository.saveAndFlush(item);

    assertThat(saved.getVersion()).isEqualTo(before + 1);
  }
}

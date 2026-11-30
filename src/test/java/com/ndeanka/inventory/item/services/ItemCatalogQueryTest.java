package com.ndeanka.inventory.item.services;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.ndeanka.inventory.AbstractPostgresIT;
import com.ndeanka.inventory.config.TenancyConfig;
import com.ndeanka.inventory.item.dtos.CatalogQuery;
import com.ndeanka.inventory.item.dtos.ItemPage;
import com.ndeanka.inventory.item.dtos.ItemResponse;
import com.ndeanka.inventory.item.entities.Item;
import com.ndeanka.inventory.item.repositories.ItemRepository;
import com.ndeanka.inventory.item.repositories.StockMovementRepository;
import com.ndeanka.inventory.tenancy.AccessChecker;
import com.ndeanka.inventory.tenancy.TenantContext;
import com.ndeanka.inventory.tenancy.TenantContextHolder;
import com.ndeanka.inventory.tenancy.entities.MembershipRole;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.transaction.AfterTransaction;
import org.springframework.test.context.transaction.BeforeTransaction;

@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import(TenancyConfig.class)
@ActiveProfiles("test")
class ItemCatalogQueryTest extends AbstractPostgresIT {

  private static final UUID ORGANIZATION = UUID.fromString("11111111-1111-4111-8111-111111111111");
  private static final UUID USER = UUID.fromString("22222222-2222-4222-8222-222222222222");

  @Autowired private ItemRepository repository;
  @Autowired private StockMovementRepository movements;
  @Autowired private TenantContextHolder tenants;

  private ItemServiceImpl service;

  @BeforeTransaction
  public void bindOrganization() {
    tenants.set(new TenantContext(ORGANIZATION, USER, MembershipRole.OWNER));
  }

  @AfterTransaction
  public void unbindOrganization() {
    tenants.clear();
  }

  @BeforeEach
  void seed() {
    service = new ItemServiceImpl(repository, movements, tenants, new AccessChecker(tenants));
    repository.saveAndFlush(item("AMX-500", "Amoxicillin 500mg", 120, "4.50"));
    repository.saveAndFlush(item("IBU-200", "Ibuprofen 200mg", 3, "1.25"));
    repository.saveAndFlush(item("PCM-500", "Paracetamol 500mg", 0, "0.80"));
    repository.saveAndFlush(item("DISC-10%", "100% discount_pack", 5, "9.99"));
  }

  private static Item item(String sku, String name, int quantity, String price) {
    return Item.create(ORGANIZATION, sku, name, quantity, new BigDecimal(price), "seed");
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
    ItemPage page = service.list(CatalogQuery.of(null, null, null, null, "sku", "asc", "1", "5"));
    assertThat(page.total()).isEqualTo(4);
    assertThat(page.items()).hasSize(4);

    ItemPage pastTheEnd =
        service.list(CatalogQuery.of(null, null, null, null, "sku", "asc", "9", "5"));
    assertThat(pastTheEnd.page()).isEqualTo(1);
    assertThat(pastTheEnd.items()).hasSize(4);
  }

  @Test
  void skuIsUniqueWithinAnOrganization() {
    assertThatThrownBy(
            () -> repository.saveAndFlush(item("AMX-500", "Duplicate", 1, "1.00")))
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

    repository.saveAndFlush(item("AMX-500", "Amoxicillin v2", 1, "1.00"));
    assertThat(skus(query("AMX", null, null, null, "sku"))).containsExactly("AMX-500");
  }

  @Test
  void versionAdvancesOnEveryUpdate() {
    Item item = repository.findAll().getFirst();
    long before = item.getVersion();

    item.update(
        item.getSku(), item.getName(), item.getQuantityOnHand() + 1, item.getUnitPrice(), "tester");
    Item saved = repository.saveAndFlush(item);

    assertThat(saved.getVersion()).isEqualTo(before + 1);
  }
}

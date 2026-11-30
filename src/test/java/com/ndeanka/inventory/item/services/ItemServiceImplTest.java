package com.ndeanka.inventory.item.services;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.ndeanka.inventory.common.ConflictException;
import com.ndeanka.inventory.item.dtos.CatalogQuery;
import com.ndeanka.inventory.item.dtos.CreateItemRequest;
import com.ndeanka.inventory.item.dtos.ItemPage;
import com.ndeanka.inventory.item.dtos.ItemResponse;
import com.ndeanka.inventory.item.dtos.UpdateItemRequest;
import com.ndeanka.inventory.item.entities.Item;
import com.ndeanka.inventory.item.entities.StockMovement;
import com.ndeanka.inventory.item.entities.StockMovementReason;
import com.ndeanka.inventory.item.repositories.ItemRepository;
import com.ndeanka.inventory.item.repositories.StockMovementRepository;
import com.ndeanka.inventory.tenancy.AccessChecker;
import com.ndeanka.inventory.tenancy.TenantContext;
import com.ndeanka.inventory.tenancy.TenantContextHolder;
import com.ndeanka.inventory.tenancy.entities.MembershipRole;
import java.math.BigDecimal;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.ArgumentMatchers;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class ItemServiceImplTest {

  private static final String ACTOR = "tester";
  private static final UUID ORGANIZATION = UUID.fromString("11111111-1111-4111-8111-111111111111");

  @Mock private ItemRepository repository;
  @Mock private StockMovementRepository movements;

  private TenantContextHolder tenants;
  private ItemServiceImpl service;

  @BeforeEach
  void setUp() {
    tenants = new TenantContextHolder();
    tenants.set(new TenantContext(ORGANIZATION, UUID.randomUUID(), MembershipRole.OWNER));
    service = new ItemServiceImpl(repository, movements, tenants, new AccessChecker(tenants));
  }

  @AfterEach
  void tearDown() {
    tenants.clear();
  }

  private static Item persisted(String sku, long version) {
    Item item = Item.create(ORGANIZATION, sku, "Name", 2, new BigDecimal("3.00"), "seed");
    ReflectionTestUtils.setField(item, "id", UUID.randomUUID());
    ReflectionTestUtils.setField(item, "version", version);
    return item;
  }

  @Test
  void createNormalizesSkuAndPersists() {
    when(repository.existsBySkuAndOrganizationIdAndDeletedAtIsNull("SKU-100", ORGANIZATION))
        .thenReturn(false);
    when(repository.saveAndFlush(any(Item.class))).thenAnswer(inv -> inv.getArgument(0));

    ItemResponse response =
        service.create(
            new CreateItemRequest(" sku-100 ", " Amoxicillin ", 5, new BigDecimal("2.00")), ACTOR);

    assertThat(response.sku()).isEqualTo("SKU-100");
    assertThat(response.name()).isEqualTo("Amoxicillin");

    ArgumentCaptor<Item> captor = ArgumentCaptor.forClass(Item.class);
    verify(repository).saveAndFlush(captor.capture());
    assertThat(captor.getValue().getSku()).isEqualTo("SKU-100");
    assertThat(captor.getValue().getOrganizationId()).isEqualTo(ORGANIZATION);
  }

  @Test
  void createRecordsAnOpeningStockMovement() {
    when(repository.existsBySkuAndOrganizationIdAndDeletedAtIsNull("SKU-OPEN", ORGANIZATION))
        .thenReturn(false);
    when(repository.saveAndFlush(any(Item.class))).thenAnswer(inv -> inv.getArgument(0));

    service.create(new CreateItemRequest("SKU-OPEN", "Name", 5, new BigDecimal("1.00")), ACTOR);

    ArgumentCaptor<StockMovement> captor = ArgumentCaptor.forClass(StockMovement.class);
    verify(movements).save(captor.capture());
    assertThat(captor.getValue().getReason()).isEqualTo(StockMovementReason.OPENING);
    assertThat(captor.getValue().getDelta()).isEqualTo(5);
    assertThat(captor.getValue().getQuantityAfter()).isEqualTo(5);
  }

  @Test
  void createUppercasesSkuIndependentOfTheDefaultLocale() {
    Locale previous = Locale.getDefault();
    Locale.setDefault(Locale.forLanguageTag("tr-TR"));
    try {
      when(repository.existsBySkuAndOrganizationIdAndDeletedAtIsNull("ITEM-I", ORGANIZATION))
          .thenReturn(false);
      when(repository.saveAndFlush(any(Item.class))).thenAnswer(inv -> inv.getArgument(0));

      ItemResponse response =
          service.create(new CreateItemRequest("item-i", "Name", 1, new BigDecimal("1.00")), ACTOR);

      assertThat(response.sku()).isEqualTo("ITEM-I");
    } finally {
      Locale.setDefault(previous);
    }
  }

  @Test
  void createRejectsDuplicateSku() {
    when(repository.existsBySkuAndOrganizationIdAndDeletedAtIsNull("SKU-100", ORGANIZATION))
        .thenReturn(true);

    assertThatThrownBy(
            () ->
                service.create(
                    new CreateItemRequest("SKU-100", "X", 1, new BigDecimal("1.00")), ACTOR))
        .isInstanceOf(ConflictException.class);
  }

  @Test
  void createStampsTheActor() {
    when(repository.existsBySkuAndOrganizationIdAndDeletedAtIsNull("SKU-1", ORGANIZATION))
        .thenReturn(false);
    when(repository.saveAndFlush(any(Item.class))).thenAnswer(inv -> inv.getArgument(0));

    service.create(new CreateItemRequest("sku-1", "Name", 1, new BigDecimal("1.00")), ACTOR);

    ArgumentCaptor<Item> captor = ArgumentCaptor.forClass(Item.class);
    verify(repository).saveAndFlush(captor.capture());
    assertThat(captor.getValue().getCreatedBy()).isEqualTo(ACTOR);
    assertThat(captor.getValue().getUpdatedBy()).isEqualTo(ACTOR);
  }

  @Test
  void updateNormalizesSku() {
    Item existing = persisted("OLD", 3);
    UUID id = existing.getId();
    when(repository.findByIdAndOrganizationIdAndDeletedAtIsNull(id, ORGANIZATION))
        .thenReturn(Optional.of(existing));
    when(repository.existsBySkuAndOrganizationIdAndIdNotAndDeletedAtIsNull("NEW", ORGANIZATION, id))
        .thenReturn(false);
    when(repository.saveAndFlush(any(Item.class))).thenAnswer(inv -> inv.getArgument(0));

    ItemResponse response =
        service.update(
            id, new UpdateItemRequest(" new ", "Renamed", 8, new BigDecimal("4.50"), 3L), ACTOR);

    assertThat(response.sku()).isEqualTo("NEW");
    assertThat(response.name()).isEqualTo("Renamed");
    assertThat(response.quantityOnHand()).isEqualTo(8);
    assertThat(existing.getUnitPrice()).isEqualByComparingTo("4.50");
  }

  @Test
  void updateRecordsAStockAdjustmentWhenQuantityChanges() {
    Item existing = persisted("ADJ-1", 0);
    UUID id = existing.getId();
    when(repository.findByIdAndOrganizationIdAndDeletedAtIsNull(id, ORGANIZATION))
        .thenReturn(Optional.of(existing));
    when(repository.existsBySkuAndOrganizationIdAndIdNotAndDeletedAtIsNull("ADJ-1", ORGANIZATION, id))
        .thenReturn(false);
    when(repository.saveAndFlush(any(Item.class))).thenAnswer(inv -> inv.getArgument(0));

    service.update(id, new UpdateItemRequest("ADJ-1", "Name", 8, new BigDecimal("3.00"), 0L), ACTOR);

    ArgumentCaptor<StockMovement> captor = ArgumentCaptor.forClass(StockMovement.class);
    verify(movements).save(captor.capture());
    assertThat(captor.getValue().getDelta()).isEqualTo(6);
    assertThat(captor.getValue().getQuantityAfter()).isEqualTo(8);
    assertThat(captor.getValue().getReason()).isEqualTo(StockMovementReason.ADJUSTMENT);
  }

  @Test
  void staffCanAdjustQuantityWithoutEditingDetails() {
    tenants.set(new TenantContext(ORGANIZATION, UUID.randomUUID(), MembershipRole.STAFF));
    Item existing = persisted("KEEP", 0);
    UUID id = existing.getId();
    when(repository.findByIdAndOrganizationIdAndDeletedAtIsNull(id, ORGANIZATION))
        .thenReturn(Optional.of(existing));
    when(repository.saveAndFlush(any(Item.class))).thenAnswer(inv -> inv.getArgument(0));

    service.update(id, new UpdateItemRequest("KEEP", "Name", 9, new BigDecimal("3.00"), 0L), ACTOR);

    assertThat(existing.getQuantityOnHand()).isEqualTo(9);
  }

  @Test
  void staffCannotChangeItemDetails() {
    tenants.set(new TenantContext(ORGANIZATION, UUID.randomUUID(), MembershipRole.STAFF));
    Item existing = persisted("KEEP", 0);
    UUID id = existing.getId();
    when(repository.findByIdAndOrganizationIdAndDeletedAtIsNull(id, ORGANIZATION))
        .thenReturn(Optional.of(existing));

    assertThatThrownBy(
            () ->
                service.update(
                    id,
                    new UpdateItemRequest("KEEP", "Renamed", 9, new BigDecimal("3.00"), 0L),
                    ACTOR))
        .isInstanceOf(AccessDeniedException.class);
    verify(repository, never()).saveAndFlush(any(Item.class));
  }

  @Test
  void updateRejectsSkuOwnedByAnotherItem() {
    Item existing = persisted("OLD", 0);
    UUID id = existing.getId();
    when(repository.findByIdAndOrganizationIdAndDeletedAtIsNull(id, ORGANIZATION))
        .thenReturn(Optional.of(existing));
    when(repository.existsBySkuAndOrganizationIdAndIdNotAndDeletedAtIsNull("TAKEN", ORGANIZATION, id))
        .thenReturn(true);

    assertThatThrownBy(
            () ->
                service.update(
                    id, new UpdateItemRequest("taken", "Name", 2, new BigDecimal("3.00"), 0L), ACTOR))
        .isInstanceOf(ConflictException.class);
  }

  @Test
  void updateRejectsAStaleVersion() {
    Item existing = persisted("OLD", 4);
    UUID id = existing.getId();
    when(repository.findByIdAndOrganizationIdAndDeletedAtIsNull(id, ORGANIZATION))
        .thenReturn(Optional.of(existing));

    assertThatThrownBy(
            () ->
                service.update(
                    id, new UpdateItemRequest("OLD", "Name", 2, new BigDecimal("3.00"), 3L), ACTOR))
        .isInstanceOf(ConflictException.class)
        .hasMessageContaining("changed by someone else");
    verify(repository, never()).saveAndFlush(any(Item.class));
  }

  @Test
  void listReturnsRequestedPageWithTotal() {
    Item item = persisted("SKU-1", 0);
    when(repository.findAll(ArgumentMatchers.<Specification<Item>>any(), any(Pageable.class)))
        .thenReturn(new PageImpl<>(List.of(item), PageRequest.of(1, 5), 6));

    ItemPage page =
        service.list(CatalogQuery.of("amox", "low", null, null, "name", "desc", "2", "5"));

    assertThat(page.items()).extracting(ItemResponse::sku).containsExactly("SKU-1");
    assertThat(page.page()).isEqualTo(2);
    assertThat(page.size()).isEqualTo(5);
    assertThat(page.total()).isEqualTo(6);

    ArgumentCaptor<Pageable> pageable = ArgumentCaptor.forClass(Pageable.class);
    verify(repository).findAll(ArgumentMatchers.<Specification<Item>>any(), pageable.capture());
    assertThat(pageable.getValue().getPageNumber()).isEqualTo(1);
    assertThat(pageable.getValue().getPageSize()).isEqualTo(5);
    assertThat(pageable.getValue().getSort().toList())
        .extracting(order -> order.getProperty() + ":" + order.getDirection())
        .containsExactly("name:DESC", "createdAt:DESC", "id:ASC");
  }

  @Test
  void listDefaultsToNewestFirst() {
    when(repository.findAll(ArgumentMatchers.<Specification<Item>>any(), any(Pageable.class)))
        .thenReturn(new PageImpl<>(List.of(), PageRequest.of(0, 10), 0));

    service.list(CatalogQuery.of(null, null, null, null, null, null, null, null));

    ArgumentCaptor<Pageable> pageable = ArgumentCaptor.forClass(Pageable.class);
    verify(repository).findAll(ArgumentMatchers.<Specification<Item>>any(), pageable.capture());
    assertThat(pageable.getValue().getSort().toList())
        .extracting(order -> order.getProperty() + ":" + order.getDirection())
        .containsExactly("createdAt:DESC", "id:ASC");
  }

  @Test
  void listClampsPagePastTheEndToTheLastPage() {
    Item first = persisted("SKU-1", 0);
    Item second = persisted("SKU-2", 0);
    when(repository.findAll(ArgumentMatchers.<Specification<Item>>any(), any(Pageable.class)))
        .thenReturn(new PageImpl<>(List.of(), PageRequest.of(9, 10), 12))
        .thenReturn(new PageImpl<>(List.of(first, second), PageRequest.of(1, 10), 12));

    ItemPage page = service.list(CatalogQuery.of(null, null, null, null, null, null, "10", null));

    assertThat(page.page()).isEqualTo(2);
    assertThat(page.total()).isEqualTo(12);
    assertThat(page.items()).hasSize(2);
  }

  @Test
  void deleteSoftDeletesAndRecordsTheActor() {
    Item existing = persisted("GONE", 0);
    when(repository.findByIdAndOrganizationIdAndDeletedAtIsNull(existing.getId(), ORGANIZATION))
        .thenReturn(Optional.of(existing));

    service.delete(existing.getId(), ACTOR);

    assertThat(existing.isDeleted()).isTrue();
    assertThat(existing.getDeletedBy()).isEqualTo(ACTOR);
    verify(repository, never()).deleteById(any());
  }

  @Test
  void deleteRejectsAnUnknownItem() {
    when(repository.findByIdAndOrganizationIdAndDeletedAtIsNull(any(), any()))
        .thenReturn(Optional.empty());

    assertThatThrownBy(() -> service.delete(UUID.randomUUID(), ACTOR))
        .hasMessageContaining("Item not found");
  }

  @Test
  void getByIdRequiresExistingItem() {
    when(repository.findByIdAndOrganizationIdAndDeletedAtIsNull(any(), any()))
        .thenReturn(Optional.empty());

    assertThatThrownBy(() -> service.getById(UUID.randomUUID()))
        .hasMessageContaining("Item not found");
  }
}

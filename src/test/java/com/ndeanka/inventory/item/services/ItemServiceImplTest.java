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
import com.ndeanka.inventory.item.repositories.ItemRepository;
import java.math.BigDecimal;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.ArgumentMatchers;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class ItemServiceImplTest {

  @Mock
  private ItemRepository repository;

  @InjectMocks
  private ItemServiceImpl service;

  private static Item persisted(String sku, long version) {
    Item item = new Item(sku, "Name", 2, new BigDecimal("3.00"));
    ReflectionTestUtils.setField(item, "id", UUID.randomUUID());
    ReflectionTestUtils.setField(item, "version", version);
    return item;
  }

  @Test
  void createNormalizesSkuAndPersists() {
    when(repository.existsBySku("SKU-100")).thenReturn(false);
    when(repository.saveAndFlush(any(Item.class))).thenAnswer(inv -> inv.getArgument(0));

    ItemResponse response = service.create(
        new CreateItemRequest(" sku-100 ", " Amoxicillin ", 5, new BigDecimal("2.00")));

    assertThat(response.sku()).isEqualTo("SKU-100");
    assertThat(response.name()).isEqualTo("Amoxicillin");

    ArgumentCaptor<Item> captor = ArgumentCaptor.forClass(Item.class);
    verify(repository).saveAndFlush(captor.capture());
    assertThat(captor.getValue().getSku()).isEqualTo("SKU-100");
  }

  @Test
  void createUppercasesSkuIndependentOfTheDefaultLocale() {
    Locale previous = Locale.getDefault();
    Locale.setDefault(Locale.forLanguageTag("tr-TR"));
    try {
      when(repository.existsBySku("ITEM-I")).thenReturn(false);
      when(repository.saveAndFlush(any(Item.class))).thenAnswer(inv -> inv.getArgument(0));

      ItemResponse response =
          service.create(new CreateItemRequest("item-i", "Name", 1, new BigDecimal("1.00")));

      assertThat(response.sku()).isEqualTo("ITEM-I");
    } finally {
      Locale.setDefault(previous);
    }
  }

  @Test
  void createRejectsDuplicateSku() {
    when(repository.existsBySku("SKU-100")).thenReturn(true);

    assertThatThrownBy(
        () -> service.create(
            new CreateItemRequest("SKU-100", "X", 1, new BigDecimal("1.00"))))
        .isInstanceOf(ConflictException.class);
  }

  @Test
  void updateNormalizesSku() {
    Item existing = persisted("OLD", 3);
    UUID id = existing.getId();
    when(repository.findById(id)).thenReturn(Optional.of(existing));
    when(repository.existsBySkuAndIdNot("NEW", id)).thenReturn(false);
    when(repository.saveAndFlush(any(Item.class))).thenAnswer(inv -> inv.getArgument(0));

    ItemResponse response = service.update(
        id, new UpdateItemRequest(" new ", "Renamed", 8, new BigDecimal("4.50"), 3L));

    assertThat(response.sku()).isEqualTo("NEW");
    assertThat(response.name()).isEqualTo("Renamed");
    assertThat(response.quantityOnHand()).isEqualTo(8);
    assertThat(existing.getUnitPrice()).isEqualByComparingTo("4.50");
  }

  @Test
  void updateRejectsSkuOwnedByAnotherItem() {
    Item existing = persisted("OLD", 0);
    UUID id = existing.getId();
    when(repository.findById(id)).thenReturn(Optional.of(existing));
    when(repository.existsBySkuAndIdNot("TAKEN", id)).thenReturn(true);

    assertThatThrownBy(
        () -> service.update(
            id, new UpdateItemRequest("taken", "Name", 2, new BigDecimal("3.00"), 0L)))
        .isInstanceOf(ConflictException.class);
  }

  @Test
  void updateRejectsAStaleVersion() {
    Item existing = persisted("OLD", 4);
    UUID id = existing.getId();
    when(repository.findById(id)).thenReturn(Optional.of(existing));

    assertThatThrownBy(
        () -> service.update(
            id, new UpdateItemRequest("OLD", "Name", 2, new BigDecimal("3.00"), 3L)))
        .isInstanceOf(ConflictException.class)
        .hasMessageContaining("changed by someone else");
    verify(repository, never()).saveAndFlush(any(Item.class));
  }

  @Test
  void listReturnsRequestedPageWithTotal() {
    Item item = new Item("SKU-1", "Amoxicillin", 3, new BigDecimal("2.00"));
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
    Item first = new Item("SKU-1", "Amoxicillin", 3, new BigDecimal("2.00"));
    Item second = new Item("SKU-2", "Ibuprofen", 4, new BigDecimal("1.00"));
    when(repository.findAll(ArgumentMatchers.<Specification<Item>>any(), any(Pageable.class)))
        .thenReturn(new PageImpl<>(List.of(), PageRequest.of(9, 10), 12))
        .thenReturn(new PageImpl<>(List.of(first, second), PageRequest.of(1, 10), 12));

    ItemPage page =
        service.list(CatalogQuery.of(null, null, null, null, null, null, "10", null));

    assertThat(page.page()).isEqualTo(2);
    assertThat(page.total()).isEqualTo(12);
    assertThat(page.items()).hasSize(2);
  }

  @Test
  void getByIdRequiresExistingItem() {
    when(repository.findById(any())).thenReturn(Optional.empty());

    assertThatThrownBy(() -> service.getById(java.util.UUID.randomUUID()))
        .hasMessageContaining("Item not found");
  }
}

package com.ndeanka.inventory.item;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.ndeanka.inventory.common.ConflictException;
import java.math.BigDecimal;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class ItemServiceTest {

  @Mock private ItemRepository repository;

  @InjectMocks private ItemService service;

  @Test
  void createNormalizesSkuAndPersists() {
    when(repository.existsBySku("SKU-100")).thenReturn(false);
    when(repository.save(any(Item.class))).thenAnswer(inv -> inv.getArgument(0));

    ItemResponse response =
        service.create(
            new CreateItemRequest(" sku-100 ", " Amoxicillin ", 5, new BigDecimal("2.00")));

    assertThat(response.sku()).isEqualTo("SKU-100");
    assertThat(response.name()).isEqualTo("Amoxicillin");

    ArgumentCaptor<Item> captor = ArgumentCaptor.forClass(Item.class);
    verify(repository).save(captor.capture());
    assertThat(captor.getValue().getSku()).isEqualTo("SKU-100");
  }

  @Test
  void createRejectsDuplicateSku() {
    when(repository.existsBySku("SKU-100")).thenReturn(true);

    assertThatThrownBy(
            () ->
                service.create(
                    new CreateItemRequest("SKU-100", "X", 1, new BigDecimal("1.00"))))
        .isInstanceOf(ConflictException.class);
  }

  @Test
  void getByIdRequiresExistingItem() {
    when(repository.findById(any())).thenReturn(Optional.empty());

    assertThatThrownBy(() -> service.getById(java.util.UUID.randomUUID()))
        .hasMessageContaining("Item not found");
  }
}

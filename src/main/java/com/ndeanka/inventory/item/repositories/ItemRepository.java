package com.ndeanka.inventory.item.repositories;

import com.ndeanka.inventory.item.entities.Item;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface ItemRepository
    extends JpaRepository<Item, UUID>, JpaSpecificationExecutor<Item> {

  boolean existsBySku(String sku);

  boolean existsBySkuAndIdNot(String sku, UUID id);
}

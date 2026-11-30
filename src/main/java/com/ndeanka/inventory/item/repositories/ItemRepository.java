package com.ndeanka.inventory.item.repositories;

import com.ndeanka.inventory.item.entities.Item;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface ItemRepository extends JpaRepository<Item, UUID>, JpaSpecificationExecutor<Item> {

  Optional<Item> findByIdAndOrganizationIdAndDeletedAtIsNull(UUID id, UUID organizationId);

  boolean existsBySkuAndOrganizationIdAndDeletedAtIsNull(String sku, UUID organizationId);

  boolean existsBySkuAndOrganizationIdAndIdNotAndDeletedAtIsNull(
      String sku, UUID organizationId, UUID id);
}

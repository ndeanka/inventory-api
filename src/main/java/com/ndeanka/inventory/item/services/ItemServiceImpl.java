package com.ndeanka.inventory.item.services;

import com.ndeanka.inventory.common.ConflictException;
import com.ndeanka.inventory.common.ResourceNotFoundException;
import com.ndeanka.inventory.item.dtos.CatalogQuery;
import com.ndeanka.inventory.item.dtos.CreateItemRequest;
import com.ndeanka.inventory.item.dtos.ItemPage;
import com.ndeanka.inventory.item.dtos.ItemResponse;
import com.ndeanka.inventory.item.dtos.UpdateItemRequest;
import com.ndeanka.inventory.item.entities.Item;
import com.ndeanka.inventory.item.entities.StockMovement;
import com.ndeanka.inventory.item.entities.StockMovementReason;
import com.ndeanka.inventory.item.repositories.ItemRepository;
import com.ndeanka.inventory.item.repositories.ItemSpecifications;
import com.ndeanka.inventory.item.repositories.StockMovementRepository;
import com.ndeanka.inventory.tenancy.AccessChecker;
import com.ndeanka.inventory.tenancy.Permission;
import com.ndeanka.inventory.tenancy.TenantContextHolder;
import java.math.BigDecimal;
import java.util.Locale;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class ItemServiceImpl implements ItemService {

  static final String CACHE_ITEMS = "items";
  static final String ITEM_CACHE_KEY =
      "@tenantContextHolder.requireOrganizationId().toString() + ':' + #id.toString()";

  private final ItemRepository items;
  private final StockMovementRepository movements;
  private final TenantContextHolder tenants;
  private final AccessChecker access;

  @Override
  @Transactional(readOnly = true)
  @PreAuthorize("@access.can('ITEM_READ')")
  public ItemPage list(CatalogQuery query) {
    UUID organizationId = tenants.requireOrganizationId();
    Specification<Item> spec = ItemSpecifications.matching(query, organizationId);
    Page<Item> result = items.findAll(spec, pageable(query));
    if (result.getTotalPages() > 0 && query.page() > result.getTotalPages()) {
      query = query.onPage(result.getTotalPages());
      result = items.findAll(spec, pageable(query));
    }
    return new ItemPage(
        result.getContent().stream().map(ItemResponse::from).toList(),
        query.page(),
        query.size(),
        result.getTotalElements());
  }

  /** Stable ordering: the chosen column, then newest first, then id so pages never overlap. */
  private static Pageable pageable(CatalogQuery query) {
    Sort tiebreak = Sort.by(Sort.Order.desc("createdAt"), Sort.Order.asc("id"));
    Sort sort = tiebreak;
    if (query.sort() != null) {
      Sort.Order chosen =
          query.descending()
              ? Sort.Order.desc(query.sort().property())
              : Sort.Order.asc(query.sort().property());
      sort = Sort.by(chosen).and(tiebreak);
    }
    return PageRequest.of(query.page() - 1, query.size(), sort);
  }

  @Override
  @Transactional(readOnly = true)
  @PreAuthorize("@access.can('ITEM_READ')")
  @Cacheable(cacheNames = CACHE_ITEMS, key = ITEM_CACHE_KEY)
  public ItemResponse getById(UUID id) {
    return ItemResponse.from(require(id));
  }

  @Override
  @Transactional
  @PreAuthorize("@access.can('ITEM_WRITE')")
  public ItemResponse create(CreateItemRequest request, String actor) {
    UUID organizationId = tenants.requireOrganizationId();
    String sku = normalizeSku(request.sku());
    if (items.existsBySkuAndOrganizationIdAndDeletedAtIsNull(sku, organizationId)) {
      throw new ConflictException("SKU already exists: " + sku);
    }
    Item saved =
        items.saveAndFlush(
            Item.create(
                organizationId,
                sku,
                request.name().trim(),
                request.quantityOnHand(),
                request.unitPrice(),
                actor));
    movements.save(
        StockMovement.of(
            organizationId,
            saved.getId(),
            saved.getQuantityOnHand(),
            saved.getQuantityOnHand(),
            StockMovementReason.OPENING,
            actor));
    return ItemResponse.from(saved);
  }

  @Override
  @Transactional
  @PreAuthorize("@access.can('ITEM_WRITE') or @access.can('STOCK_ADJUST')")
  @CacheEvict(cacheNames = CACHE_ITEMS, key = ITEM_CACHE_KEY)
  public ItemResponse update(UUID id, UpdateItemRequest request, String actor) {
    UUID organizationId = tenants.requireOrganizationId();
    Item item = require(id);
    if (item.getVersion() != request.version()) {
      throw new ConflictException("Item was changed by someone else. Reload and try again.");
    }
    String sku = normalizeSku(request.sku());
    String name = request.name().trim();
    if (editsDetails(item, sku, name, request.unitPrice())) {
      access.require(Permission.ITEM_WRITE);
    }
    if (items.existsBySkuAndOrganizationIdAndIdNotAndDeletedAtIsNull(sku, organizationId, id)) {
      throw new ConflictException("SKU already exists: " + sku);
    }
    int previousQuantity = item.getQuantityOnHand();
    item.update(sku, name, request.quantityOnHand(), request.unitPrice(), actor);
    Item saved = items.saveAndFlush(item);
    if (saved.getQuantityOnHand() != previousQuantity) {
      movements.save(
          StockMovement.of(
              organizationId,
              saved.getId(),
              saved.getQuantityOnHand() - previousQuantity,
              saved.getQuantityOnHand(),
              StockMovementReason.ADJUSTMENT,
              actor));
    }
    return ItemResponse.from(saved);
  }

  @Override
  @Transactional
  @PreAuthorize("@access.can('ITEM_WRITE')")
  @CacheEvict(cacheNames = CACHE_ITEMS, key = ITEM_CACHE_KEY)
  public void delete(UUID id, String actor) {
    require(id).delete(actor);
  }

  /** Quantity is excluded: stock adjustments need only {@code STOCK_ADJUST}. */
  private static boolean editsDetails(Item item, String sku, String name, BigDecimal unitPrice) {
    return !item.getSku().equals(sku)
        || !item.getName().equals(name)
        || item.getUnitPrice().compareTo(unitPrice) != 0;
  }

  private static String normalizeSku(String sku) {
    return sku.trim().toUpperCase(Locale.ROOT);
  }

  private Item require(UUID id) {
    return items
        .findByIdAndOrganizationIdAndDeletedAtIsNull(id, tenants.requireOrganizationId())
        .orElseThrow(() -> new ResourceNotFoundException("Item not found: " + id));
  }
}

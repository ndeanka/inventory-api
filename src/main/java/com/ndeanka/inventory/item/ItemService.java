package com.ndeanka.inventory.item;

import com.ndeanka.inventory.common.ConflictException;
import com.ndeanka.inventory.common.ResourceNotFoundException;
import java.util.Locale;
import java.util.UUID;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ItemService {

  static final String CACHE_ITEMS = "items";

  private final ItemRepository items;

  public ItemService(ItemRepository items) {
    this.items = items;
  }

  /** Returns the requested catalog page, clamped to the last page when the request overshoots. */
  @Transactional(readOnly = true)
  public ItemPage list(CatalogQuery query) {
    Specification<Item> spec = ItemSpecifications.matching(query);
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

  @Transactional(readOnly = true)
  @Cacheable(cacheNames = CACHE_ITEMS, key = "#id")
  public ItemResponse getById(UUID id) {
    return ItemResponse.from(require(id));
  }

  @Transactional
  public ItemResponse create(CreateItemRequest request) {
    String sku = normalizeSku(request.sku());
    if (items.existsBySku(sku)) {
      throw new ConflictException("SKU already exists: " + sku);
    }
    Item item = new Item(sku, request.name().trim(), request.quantityOnHand(), request.unitPrice());
    return ItemResponse.from(items.saveAndFlush(item));
  }

  @Transactional
  @CacheEvict(cacheNames = CACHE_ITEMS, key = "#id")
  public ItemResponse update(UUID id, UpdateItemRequest request) {
    Item item = require(id);
    if (item.getVersion() != request.version()) {
      throw new ConflictException("Item was changed by someone else. Reload and try again.");
    }
    String sku = normalizeSku(request.sku());
    if (items.existsBySkuAndIdNot(sku, id)) {
      throw new ConflictException("SKU already exists: " + sku);
    }
    item.changeSku(sku);
    item.rename(request.name().trim());
    item.adjustStock(request.quantityOnHand());
    item.reprice(request.unitPrice());
    return ItemResponse.from(items.saveAndFlush(item));
  }

  @Transactional
  @CacheEvict(cacheNames = CACHE_ITEMS, key = "#id")
  public void delete(UUID id) {
    if (!items.existsById(id)) {
      throw new ResourceNotFoundException("Item not found: " + id);
    }
    items.deleteById(id);
  }

  private static String normalizeSku(String sku) {
    return sku.trim().toUpperCase(Locale.ROOT);
  }

  private Item require(UUID id) {
    return items
        .findById(id)
        .orElseThrow(() -> new ResourceNotFoundException("Item not found: " + id));
  }
}

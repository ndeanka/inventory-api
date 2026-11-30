package com.ndeanka.inventory.item.services;

import com.ndeanka.inventory.common.ConflictException;
import com.ndeanka.inventory.common.ResourceNotFoundException;
import com.ndeanka.inventory.item.dtos.CatalogQuery;
import com.ndeanka.inventory.item.dtos.CreateItemRequest;
import com.ndeanka.inventory.item.dtos.ItemPage;
import com.ndeanka.inventory.item.dtos.ItemResponse;
import com.ndeanka.inventory.item.dtos.UpdateItemRequest;
import com.ndeanka.inventory.item.entities.Item;
import com.ndeanka.inventory.item.repositories.ItemRepository;
import com.ndeanka.inventory.item.repositories.ItemSpecifications;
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
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class ItemServiceImpl implements ItemService {

  static final String CACHE_ITEMS = "items";

  private final ItemRepository items;

  @Override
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

  @Override
  @Transactional(readOnly = true)
  @Cacheable(cacheNames = CACHE_ITEMS, key = "#id")
  public ItemResponse getById(UUID id) {
    return ItemResponse.from(require(id));
  }

  @Override
  @Transactional
  public ItemResponse create(CreateItemRequest request) {
    String sku = normalizeSku(request.sku());
    if (items.existsBySku(sku)) {
      throw new ConflictException("SKU already exists: " + sku);
    }
    Item item = new Item(sku, request.name().trim(), request.quantityOnHand(), request.unitPrice());
    return ItemResponse.from(items.saveAndFlush(item));
  }

  @Override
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

  @Override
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

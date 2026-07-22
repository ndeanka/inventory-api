package com.ndeanka.inventory.item;

import com.ndeanka.inventory.common.ConflictException;
import com.ndeanka.inventory.common.ResourceNotFoundException;
import java.util.List;
import java.util.UUID;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ItemService {

  static final String CACHE_ITEMS = "items";

  private final ItemRepository items;

  public ItemService(ItemRepository items) {
    this.items = items;
  }

  @Transactional(readOnly = true)
  public List<ItemResponse> list() {
    return items.findAll().stream().map(ItemResponse::from).toList();
  }

  @Transactional(readOnly = true)
  @Cacheable(cacheNames = CACHE_ITEMS, key = "#id")
  public ItemResponse getById(UUID id) {
    return ItemResponse.from(require(id));
  }

  @Transactional
  @CacheEvict(cacheNames = CACHE_ITEMS, allEntries = true)
  public ItemResponse create(CreateItemRequest request) {
    String sku = request.sku().trim().toUpperCase();
    if (items.existsBySku(sku)) {
      throw new ConflictException("SKU already exists: " + sku);
    }
    Item item =
        new Item(sku, request.name().trim(), request.quantityOnHand(), request.unitPrice());
    return ItemResponse.from(items.save(item));
  }

  @Transactional
  @CacheEvict(cacheNames = CACHE_ITEMS, key = "#id")
  public ItemResponse update(UUID id, UpdateItemRequest request) {
    Item item = require(id);
    item.rename(request.name().trim());
    item.adjustStock(request.quantityOnHand());
    item.reprice(request.unitPrice());
    return ItemResponse.from(items.save(item));
  }

  @Transactional
  @CacheEvict(cacheNames = CACHE_ITEMS, key = "#id")
  public void delete(UUID id) {
    if (!items.existsById(id)) {
      throw new ResourceNotFoundException("Item not found: " + id);
    }
    items.deleteById(id);
  }

  private Item require(UUID id) {
    return items
        .findById(id)
        .orElseThrow(() -> new ResourceNotFoundException("Item not found: " + id));
  }
}

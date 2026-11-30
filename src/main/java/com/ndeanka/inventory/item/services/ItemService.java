package com.ndeanka.inventory.item.services;

import com.ndeanka.inventory.item.dtos.CatalogQuery;
import com.ndeanka.inventory.item.dtos.CreateItemRequest;
import com.ndeanka.inventory.item.dtos.ItemPage;
import com.ndeanka.inventory.item.dtos.ItemResponse;
import com.ndeanka.inventory.item.dtos.UpdateItemRequest;
import java.util.UUID;

public interface ItemService {

  /** Returns the requested catalog page, clamped to the last page when the request overshoots. */
  ItemPage list(CatalogQuery query);

  ItemResponse getById(UUID id);

  ItemResponse create(CreateItemRequest request, String actor);

  /** Rejects a stale {@code request.version()} or a SKU owned by another item with a conflict. */
  ItemResponse update(UUID id, UpdateItemRequest request, String actor);

  /** Soft delete: the row stays for audit and its SKU becomes available again. */
  void delete(UUID id, String actor);
}

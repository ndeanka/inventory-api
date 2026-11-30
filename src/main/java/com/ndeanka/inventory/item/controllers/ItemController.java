package com.ndeanka.inventory.item.controllers;

import com.ndeanka.inventory.item.dtos.CatalogQuery;
import com.ndeanka.inventory.item.dtos.CreateItemRequest;
import com.ndeanka.inventory.item.dtos.ItemPage;
import com.ndeanka.inventory.item.dtos.ItemResponse;
import com.ndeanka.inventory.item.dtos.UpdateItemRequest;
import com.ndeanka.inventory.item.services.ItemService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.net.URI;
import java.security.Principal;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/items")
@Tag(name = "Items", description = "Inventory catalog")
public class ItemController {

  private final ItemService items;

  @GetMapping
  @Operation(
      summary = "Search, filter, sort and page the catalog",
      description = "Unknown or invalid parameter values fall back to defaults.")
  public ItemPage list(
      @RequestParam(required = false) String q,
      @RequestParam(required = false) String stock,
      @RequestParam(required = false) String min,
      @RequestParam(required = false) String max,
      @RequestParam(required = false) String sort,
      @RequestParam(required = false) String dir,
      @RequestParam(required = false) String page,
      @RequestParam(required = false) String size) {
    return items.list(CatalogQuery.of(q, stock, min, max, sort, dir, page, size));
  }

  @GetMapping("/{id}")
  @Operation(summary = "Get an item by id")
  public ItemResponse get(@PathVariable UUID id) {
    return items.getById(id);
  }

  @PostMapping
  @Operation(summary = "Create an item; 409 when the SKU exists")
  public ResponseEntity<ItemResponse> create(
      @Valid @RequestBody CreateItemRequest request, Principal principal) {
    ItemResponse created = items.create(request, principal.getName());
    return ResponseEntity.created(URI.create("/api/v1/items/" + created.id())).body(created);
  }

  @PatchMapping("/{id}")
  @Operation(summary = "Update an item; 409 on a duplicate SKU or stale version")
  public ItemResponse update(
      @PathVariable UUID id,
      @Valid @RequestBody UpdateItemRequest request,
      Principal principal) {
    return items.update(id, request, principal.getName());
  }

  @DeleteMapping("/{id}")
  @Operation(summary = "Delete an item")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  public void delete(@PathVariable UUID id, Principal principal) {
    items.delete(id, principal.getName());
  }
}

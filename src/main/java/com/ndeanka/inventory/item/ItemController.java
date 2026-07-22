package com.ndeanka.inventory.item;

import jakarta.validation.Valid;
import java.net.URI;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/items")
public class ItemController {

  private final ItemService items;

  public ItemController(ItemService items) {
    this.items = items;
  }

  @GetMapping
  public List<ItemResponse> list() {
    return items.list();
  }

  @GetMapping("/{id}")
  public ItemResponse get(@PathVariable UUID id) {
    return items.getById(id);
  }

  @PostMapping
  public ResponseEntity<ItemResponse> create(@Valid @RequestBody CreateItemRequest request) {
    ItemResponse created = items.create(request);
    return ResponseEntity.created(URI.create("/api/v1/items/" + created.id())).body(created);
  }

  @PutMapping("/{id}")
  public ItemResponse update(
      @PathVariable UUID id, @Valid @RequestBody UpdateItemRequest request) {
    return items.update(id, request);
  }

  @DeleteMapping("/{id}")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  public void delete(@PathVariable UUID id) {
    items.delete(id);
  }
}

package com.ndeanka.inventory.item.dtos;

import java.util.List;

/** One page of the catalog; {@code page} is 1-based and {@code total} counts all matches. */
public record ItemPage(List<ItemResponse> items, int page, int size, long total) {
}

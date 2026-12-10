package com.commercecore.diaz.catalog.application;

import com.commercecore.diaz.catalog.domain.Product;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record SimpleProductSearchPage(List<Item> items, int offset, int limit, boolean hasNext) {
    public SimpleProductSearchPage {
        items = List.copyOf(items);
    }

    public record Item(UUID productId, String sku, String name, String brand, Product.Status status,
                       UUID categoryId, String categoryName, List<UUID> secondaryCategoryIds,
                       Instant createdAt, Instant updatedAt, long version) {
        public Item {
            secondaryCategoryIds = List.copyOf(secondaryCategoryIds);
        }
    }
}

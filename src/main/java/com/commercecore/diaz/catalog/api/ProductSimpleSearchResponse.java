package com.commercecore.diaz.catalog.api;

import com.commercecore.diaz.catalog.application.SimpleProductSearchPage;
import com.commercecore.diaz.catalog.domain.Product;
import com.fasterxml.jackson.annotation.JsonInclude;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record ProductSimpleSearchResponse(List<Item> items, int offset, int limit, boolean hasNext) {
    static ProductSimpleSearchResponse from(SimpleProductSearchPage page) {
        return new ProductSimpleSearchResponse(page.items().stream().map(Item::from).toList(),
                page.offset(), page.limit(), page.hasNext());
    }

    public record Item(UUID productId, String sku, String name, @JsonInclude(JsonInclude.Include.NON_NULL) String brand,
                       Product.Status status, UUID categoryId, String categoryName, List<UUID> secondaryCategoryIds,
                       Instant createdAt, Instant updatedAt, long version) {
        static Item from(SimpleProductSearchPage.Item item) {
            return new Item(item.productId(), item.sku(), item.name(), item.brand(), item.status(),
                    item.categoryId(), item.categoryName(), item.secondaryCategoryIds(),
                    item.createdAt(), item.updatedAt(), item.version());
        }
    }
}

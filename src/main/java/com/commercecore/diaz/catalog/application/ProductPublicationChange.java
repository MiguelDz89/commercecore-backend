package com.commercecore.diaz.catalog.application;

import com.commercecore.diaz.catalog.domain.Product;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Explicit publication action and optimistic versions for the selected products. */
public record ProductPublicationChange(Action action, String reason, List<Item> items) {
    public enum Conflict {
        PRODUCT_NOT_ACTIVE, ALREADY_PUBLISHED, NEVER_PUBLISHED, REPUBLISH_REQUIRED,
        ALREADY_UNPUBLISHED, VERSION_CONFLICT, CONCURRENT_MODIFICATION
    }

    public enum Action {
        PUBLISH, UNPUBLISH, REPUBLISH;

        public Optional<Conflict> conflict(Product.Status status, boolean published, boolean everPublished) {
            if (status == null) throw new IllegalArgumentException("Product status is required");
            if (status != Product.Status.ACTIVE) return Optional.of(Conflict.PRODUCT_NOT_ACTIVE);
            return switch (this) {
                case PUBLISH -> published ? Optional.of(Conflict.ALREADY_PUBLISHED)
                        : everPublished ? Optional.of(Conflict.REPUBLISH_REQUIRED) : Optional.empty();
                case UNPUBLISH -> !everPublished ? Optional.of(Conflict.NEVER_PUBLISHED)
                        : published ? Optional.empty() : Optional.of(Conflict.ALREADY_UNPUBLISHED);
                case REPUBLISH -> !everPublished ? Optional.of(Conflict.NEVER_PUBLISHED)
                        : published ? Optional.of(Conflict.ALREADY_PUBLISHED) : Optional.empty();
            };
        }
    }

    public record Item(UUID productId, long version) {
        public Item {
            if (productId == null || version < 0) throw new IllegalArgumentException("Invalid product or version");
        }
    }

    public ProductPublicationChange {
        if (action == null || items == null || items.isEmpty()) throw new IllegalArgumentException("Action and products are required");
        var ids = new HashSet<UUID>();
        for (Item item : items) {
            if (item == null || !ids.add(item.productId())) throw new IllegalArgumentException("Invalid or duplicate product");
        }
        items = List.copyOf(items);
        if (reason != null) {
            reason = reason.strip();
            if (reason.codePointCount(0, reason.length()) > 500 || reason.indexOf('\0') >= 0)
                throw new IllegalArgumentException("Invalid reason");
        }
        if (action != Action.PUBLISH && (reason == null || reason.isEmpty()))
            throw new IllegalArgumentException("A reason is required");
    }
}

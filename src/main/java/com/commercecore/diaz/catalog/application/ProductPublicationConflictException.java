package com.commercecore.diaz.catalog.application;

import java.util.List;
import java.util.UUID;

public final class ProductPublicationConflictException extends ProductConflictException {
    public record Conflict(UUID productId, ProductPublicationChange.Conflict code) { }

    private final List<Conflict> conflicts;

    public ProductPublicationConflictException(List<Conflict> conflicts) {
        super("Product publication conflicts with the current state");
        this.conflicts = List.copyOf(conflicts);
    }

    public List<Conflict> conflicts() {
        return conflicts;
    }
}

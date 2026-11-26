package com.commercecore.diaz.catalog.application;

import static org.junit.jupiter.api.Assertions.*;
import com.commercecore.diaz.catalog.domain.Product;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ProductPublicationChangeTest {
    @Test
    void checksAllActionsAndValidPublicationHistories() {
        var a = ProductPublicationChange.Action.values();
        assertEquals(Optional.empty(), a[0].conflict(Product.Status.ACTIVE, false, false));
        assertEquals(Optional.of(ProductPublicationChange.Conflict.ALREADY_PUBLISHED), a[0].conflict(Product.Status.ACTIVE, true, true));
        assertEquals(Optional.of(ProductPublicationChange.Conflict.REPUBLISH_REQUIRED), a[0].conflict(Product.Status.ACTIVE, false, true));
        assertEquals(Optional.of(ProductPublicationChange.Conflict.NEVER_PUBLISHED), a[1].conflict(Product.Status.ACTIVE, false, false));
        assertEquals(Optional.empty(), a[1].conflict(Product.Status.ACTIVE, true, true));
        assertEquals(Optional.of(ProductPublicationChange.Conflict.ALREADY_UNPUBLISHED), a[1].conflict(Product.Status.ACTIVE, false, true));
        assertEquals(Optional.of(ProductPublicationChange.Conflict.NEVER_PUBLISHED), a[2].conflict(Product.Status.ACTIVE, false, false));
        assertEquals(Optional.of(ProductPublicationChange.Conflict.ALREADY_PUBLISHED), a[2].conflict(Product.Status.ACTIVE, true, true));
        assertEquals(Optional.empty(), a[2].conflict(Product.Status.ACTIVE, false, true));
        for (var action : a) for (var status : Product.Status.values())
            if (status != Product.Status.ACTIVE)
                assertEquals(Optional.of(ProductPublicationChange.Conflict.PRODUCT_NOT_ACTIVE), action.conflict(status, false, true));
    }

    @Test
    void validatesSelectionAndReason() {
        var id = UUID.randomUUID();
        var item = new ProductPublicationChange.Item(id, 0);
        assertEquals("motivo", new ProductPublicationChange(ProductPublicationChange.Action.UNPUBLISH, " motivo ", List.of(item)).reason());
        assertEquals(500, new ProductPublicationChange(ProductPublicationChange.Action.REPUBLISH, "a".repeat(500), List.of(item)).reason().length());
        assertThrows(IllegalArgumentException.class, () -> new ProductPublicationChange(ProductPublicationChange.Action.PUBLISH, "a".repeat(501), List.of(item)));
        assertThrows(IllegalArgumentException.class, () -> new ProductPublicationChange(ProductPublicationChange.Action.UNPUBLISH, " ", List.of(item)));
        assertThrows(IllegalArgumentException.class, () -> new ProductPublicationChange(ProductPublicationChange.Action.REPUBLISH, null, List.of(item)));
        assertThrows(IllegalArgumentException.class, () -> new ProductPublicationChange(null, null, List.of(item)));
        assertThrows(IllegalArgumentException.class, () -> new ProductPublicationChange(ProductPublicationChange.Action.PUBLISH, null, List.of()));
        assertThrows(IllegalArgumentException.class, () -> new ProductPublicationChange(ProductPublicationChange.Action.PUBLISH, null, List.of(item, new ProductPublicationChange.Item(id, 1))));
        assertThrows(IllegalArgumentException.class, () -> new ProductPublicationChange.Item(null, 0));
        assertThrows(IllegalArgumentException.class, () -> new ProductPublicationChange.Item(id, -1));
        assertEquals(2, new ProductPublicationChange(ProductPublicationChange.Action.PUBLISH, null, List.of(item, new ProductPublicationChange.Item(UUID.randomUUID(), 1))).items().size());
    }
}

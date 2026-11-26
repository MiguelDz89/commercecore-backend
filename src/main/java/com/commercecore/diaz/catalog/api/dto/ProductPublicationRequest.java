package com.commercecore.diaz.catalog.api.dto;

import com.commercecore.diaz.catalog.application.ProductPublicationChange.Action;
import java.util.List;
import java.util.UUID;
import org.eclipse.microprofile.openapi.annotations.media.Schema;

@Schema(requiredProperties = {"action", "version"}, additionalProperties = Schema.False.class)
public record ProductPublicationRequest(Action action, @Schema(minimum = "0") long version,
        @Schema(nullable = true, maxLength = 500, description = "Obligatorio para UNPUBLISH y REPUBLISH") String reason) {
    @Schema(name = "ProductPublicationBatchRequest", requiredProperties = {"action", "items"}, additionalProperties = Schema.False.class)
    public record Batch(Action action, @Schema(nullable = true, maxLength = 500) String reason,
            @Schema(minItems = 1) List<Item> items) { }
    @Schema(name = "ProductPublicationBatchItem", requiredProperties = {"productId", "version"}, additionalProperties = Schema.False.class)
    public record Item(@Schema(format = "uuid") UUID productId, @Schema(minimum = "0") long version) { }
}

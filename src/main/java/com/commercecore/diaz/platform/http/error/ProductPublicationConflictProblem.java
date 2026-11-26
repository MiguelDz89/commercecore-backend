package com.commercecore.diaz.platform.http.error;

import com.commercecore.diaz.catalog.application.ProductPublicationChange;
import com.fasterxml.jackson.annotation.JsonUnwrapped;
import java.util.List;
import java.util.UUID;
import org.eclipse.microprofile.openapi.annotations.media.Schema;

@Schema(allOf = ProblemDetails.class, requiredProperties = "conflicts")
public record ProductPublicationConflictProblem(@JsonUnwrapped @Schema(hidden = true) ProblemDetails problem,
        @Schema(minItems = 1) List<Conflict> conflicts) {
    @Schema(name = "ProductPublicationConflict", requiredProperties = {"productId", "code"})
    public record Conflict(@Schema(format = "uuid") UUID productId, ProductPublicationChange.Conflict code) { }
}

package com.commercecore.diaz.platform.http.error;

import com.fasterxml.jackson.annotation.JsonUnwrapped;
import org.eclipse.microprofile.openapi.annotations.media.Schema;

@Schema(allOf = ProblemDetails.class, requiredProperties = {"code", "maxAllowed", "requestedCount"})
public record ProductBatchLimitProblem(
        @JsonUnwrapped @Schema(hidden = true) ProblemDetails problem,
        Code code,
        @Schema(minimum = "1") int maxAllowed,
        @Schema(minimum = "1") int requestedCount) {
    public enum Code { BATCH_LIMIT_EXCEEDED }
}

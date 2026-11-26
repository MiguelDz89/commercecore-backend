package com.commercecore.diaz.platform.http.error;

import java.util.UUID;
import org.eclipse.microprofile.openapi.annotations.media.Schema;

@Schema(requiredProperties={"type","title","status","detail","instance","correlationId","message"})
public record ProblemDetails(
        @Schema(format="uri-reference") String type,
        String title,
        int status,
        String detail,
        @Schema(nullable=true,format="uri-reference") String instance,
        @Schema(format="uuid") String correlationId,
        String message) {
    public ProblemDetails(String type, String title, int status, String detail, String instance, String correlationId) {
        this(type, title, status, detail, instance, correlationId, detail);
    }

    static ProblemDetails authenticationRequired(String instance) {
        return new ProblemDetails("about:blank", "Autenticación requerida", 401, "Se requiere un token válido.",
                instance, UUID.randomUUID().toString());
    }
}

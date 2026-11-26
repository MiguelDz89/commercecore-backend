package com.commercecore.diaz.catalog.api;

import com.commercecore.diaz.catalog.application.CatalogSettingsAdministration;
import com.commercecore.diaz.catalog.application.CatalogSettingsPatch;
import com.commercecore.diaz.catalog.application.CatalogSettingsQuery.Settings;
import com.commercecore.diaz.platform.http.error.ProblemDetails;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.ObjectReader;
import io.quarkus.security.Authenticated;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.PATCH;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import java.util.Set;
import java.util.UUID;
import org.eclipse.microprofile.openapi.annotations.Operation;
import org.eclipse.microprofile.openapi.annotations.enums.SchemaType;
import org.eclipse.microprofile.openapi.annotations.media.Content;
import org.eclipse.microprofile.openapi.annotations.media.Schema;
import org.eclipse.microprofile.openapi.annotations.parameters.Parameter;
import org.eclipse.microprofile.openapi.annotations.parameters.RequestBody;
import org.eclipse.microprofile.openapi.annotations.responses.APIResponse;
import org.eclipse.microprofile.openapi.annotations.security.SecurityRequirement;

@Path("/api/v1/tenants/{tenantId}/catalog-settings")
@Authenticated
@Produces(MediaType.APPLICATION_JSON)
@SecurityRequirement(name = "bearerAuth")
public class CatalogSettingsResource {
    private static final String PROBLEM_JSON = "application/problem+json";
    private static final Set<String> PATCH_FIELDS = Set.of("version", "reason", "maxBatchStatusChanges",
            "maxBatchPublish", "maxBatchUnpublish", "maxBatchRepublish");

    public record SettingsResponse(boolean fractionalQuantitiesEnabled, int maxBatchStatusChanges,
                                   int maxBatchPublish, int maxBatchUnpublish, int maxBatchRepublish,
                                   boolean presentationModeEnabled, long version) {
        static SettingsResponse from(Settings settings) {
            var limits = settings.limits();
            return new SettingsResponse(settings.fractionalQuantitiesEnabled(), limits.maxBatchStatusChanges(),
                    limits.maxBatchPublish(), limits.maxBatchUnpublish(), limits.maxBatchRepublish(),
                    settings.presentationModeEnabled(), settings.version());
        }
    }

    public record UpdateReceipt(@Schema(format = "uuid") UUID correlationId) { }

    @Schema(requiredProperties = {"version", "reason"}, additionalProperties = Schema.False.class)
    public record PatchRequest(@Schema(minimum = "0") long version,
                               @Schema(minLength = 1, maxLength = 500) String reason,
                               @Schema(minimum = "1") Integer maxBatchStatusChanges,
                               @Schema(minimum = "1") Integer maxBatchPublish,
                               @Schema(minimum = "1") Integer maxBatchUnpublish,
                               @Schema(minimum = "1") Integer maxBatchRepublish) { }

    private final CatalogSettingsAdministration settings;
    private final ObjectReader patchReader;

    public CatalogSettingsResource(CatalogSettingsAdministration settings, ObjectMapper mapper) {
        this.settings = settings;
        patchReader = mapper.reader().with(DeserializationFeature.FAIL_ON_TRAILING_TOKENS,
                DeserializationFeature.FAIL_ON_READING_DUP_TREE_KEY);
    }

    @GET
    @Operation(summary = "Consultar configuración de catálogo", description = "Requiere CATALOG_SETTINGS_READ.")
    @APIResponse(responseCode = "200", description = "Configuración actual",
            content = @Content(schema = @Schema(implementation = SettingsResponse.class)))
    @APIResponse(responseCode = "400", description = "Solicitud inválida",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ProblemDetails.class)))
    @APIResponse(responseCode = "401", description = "Bearer ausente o inválido",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ProblemDetails.class)))
    @APIResponse(responseCode = "404", description = "Configuración no disponible",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ProblemDetails.class)))
    public SettingsResponse get(@Parameter(schema = @Schema(type = SchemaType.STRING, format = "uuid"))
                                @PathParam("tenantId") String tenantId) {
        return SettingsResponse.from(settings.get(tenantId(tenantId)));
    }

    @PATCH
    @Consumes(MediaType.APPLICATION_JSON)
    @Operation(summary = "Actualizar límites de catálogo",
            description = "Requiere ser administrador activo de la empresa y tener CATALOG_SETTINGS_UPDATE. "
                    + "Debe enviar al menos un límite junto con la versión y el motivo.")
    @RequestBody(required = true, content = @Content(schema = @Schema(implementation = PatchRequest.class)))
    @APIResponse(responseCode = "200", description = "Comprobante de actualización",
            content = @Content(schema = @Schema(implementation = UpdateReceipt.class)))
    @APIResponse(responseCode = "400", description = "Solicitud inválida",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ProblemDetails.class)))
    @APIResponse(responseCode = "401", description = "Bearer ausente o inválido",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ProblemDetails.class)))
    @APIResponse(responseCode = "404", description = "Configuración no disponible",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ProblemDetails.class)))
    @APIResponse(responseCode = "409", description = "Versión obsoleta, ausencia de cambios o conflicto concurrente",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ProblemDetails.class)))
    public UpdateReceipt patch(@Parameter(schema = @Schema(type = SchemaType.STRING, format = "uuid"))
                               @PathParam("tenantId") String tenantId, String json) {
        JsonNode body = readPatch(json);
        var version = body.path("version");
        if (!version.isIntegralNumber() || !version.canConvertToLong()) {
            throw new IllegalArgumentException("Invalid version");
        }
        var reason = body.path("reason");
        if (!reason.isTextual()) throw new IllegalArgumentException("A reason is required");
        var patch = new CatalogSettingsPatch(version.longValue(), reason.textValue(),
                limit(body, "maxBatchStatusChanges"), limit(body, "maxBatchPublish"),
                limit(body, "maxBatchUnpublish"), limit(body, "maxBatchRepublish"));
        return new UpdateReceipt(settings.patch(tenantId(tenantId), patch));
    }

    private static UUID tenantId(String value) {
        UUID id = UUID.fromString(value);
        if (!id.toString().equalsIgnoreCase(value)) throw new IllegalArgumentException("Invalid tenant identifier");
        return id;
    }

    private JsonNode readPatch(String json) {
        if (json == null) throw new IllegalArgumentException("Invalid request");
        try {
            JsonNode body = patchReader.readTree(json);
            if (body == null || !body.isObject()) throw new IllegalArgumentException("Invalid request");
            body.fieldNames().forEachRemaining(field -> {
                if (!PATCH_FIELDS.contains(field)) throw new IllegalArgumentException("Unknown request field");
            });
            return body;
        } catch (JsonProcessingException error) {
            throw new IllegalArgumentException("Invalid request", error);
        }
    }

    private static Integer limit(JsonNode body, String field) {
        JsonNode value = body.get(field);
        if (value == null) return null;
        if (!value.isIntegralNumber() || !value.canConvertToInt()) throw new IllegalArgumentException("Invalid limit");
        return value.intValue();
    }
}

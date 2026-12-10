package com.commercecore.diaz.catalog.api;

import com.commercecore.diaz.catalog.application.SimpleProductSearchQuery;
import com.commercecore.diaz.catalog.application.SimpleProductSearchService;
import com.commercecore.diaz.platform.http.error.ProblemDetails;
import io.quarkus.security.Authenticated;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.Context;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.core.UriInfo;
import org.eclipse.microprofile.openapi.annotations.Operation;
import org.eclipse.microprofile.openapi.annotations.enums.ParameterIn;
import org.eclipse.microprofile.openapi.annotations.enums.SchemaType;
import org.eclipse.microprofile.openapi.annotations.media.Content;
import org.eclipse.microprofile.openapi.annotations.media.Schema;
import org.eclipse.microprofile.openapi.annotations.parameters.Parameter;
import org.eclipse.microprofile.openapi.annotations.responses.APIResponse;
import org.eclipse.microprofile.openapi.annotations.security.SecurityRequirement;

@Path("/api/v1/tenants/{tenantId}/products/simple-search")
@Authenticated
@Produces(MediaType.APPLICATION_JSON)
@SecurityRequirement(name = "bearerAuth")
public class ProductSimpleSearchResource {
    private final SimpleProductSearchService search;

    public ProductSimpleSearchResource(SimpleProductSearchService search) {
        this.search = search;
    }

    @GET
    @Operation(summary = "Buscar productos SIMPLE; PRODUCT_READ")
    @Parameter(name = "q", in = ParameterIn.QUERY, description = "Subcadena literal de SKU, nombre, marca o descripción",
            schema = @Schema(type = SchemaType.STRING))
    @Parameter(name = "categoryId", in = ParameterIn.QUERY, schema = @Schema(format = "uuid"))
    @Parameter(name = "brand", in = ParameterIn.QUERY, description = "Marca exacta normalizada",
            schema = @Schema(type = SchemaType.STRING))
    @Parameter(name = "status", in = ParameterIn.QUERY, description = "Estado DF-030. Omisión excluye ARCHIVED",
            schema = @Schema(type = SchemaType.STRING, enumeration = {"DRAFT", "PENDING_RECEIPT", "ACTIVE", "INACTIVE", "ARCHIVED"}))
    @Parameter(name = "createdFrom", in = ParameterIn.QUERY, schema = @Schema(format = "date-time"))
    @Parameter(name = "createdBefore", in = ParameterIn.QUERY, schema = @Schema(format = "date-time"))
    @Parameter(name = "updatedFrom", in = ParameterIn.QUERY, schema = @Schema(format = "date-time"))
    @Parameter(name = "updatedBefore", in = ParameterIn.QUERY, schema = @Schema(format = "date-time"))
    @Parameter(name = "sort", in = ParameterIn.QUERY, schema = @Schema(type = SchemaType.STRING,
            enumeration = {"sku", "name", "category", "updatedAt"}, defaultValue = "name"))
    @Parameter(name = "direction", in = ParameterIn.QUERY, schema = @Schema(type = SchemaType.STRING,
            enumeration = {"asc", "desc"}, defaultValue = "asc"))
    @Parameter(name = "offset", in = ParameterIn.QUERY, schema = @Schema(minimum = "0", defaultValue = "0", implementation = Integer.class))
    @Parameter(name = "limit", in = ParameterIn.QUERY, schema = @Schema(enumeration = {"20","50","100"}, defaultValue = "20", implementation = Integer.class))
    @APIResponse(responseCode = "200", description = "Página SIMPLE", content = @Content(schema = @Schema(implementation = ProductSimpleSearchResponse.class)))
    @APIResponse(responseCode = "400", description = "Datos inválidos", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetails.class)))
    @APIResponse(responseCode = "401", description = "Bearer requerido", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetails.class)))
    @APIResponse(responseCode = "404", description = "Recurso no disponible", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetails.class)))
    @APIResponse(responseCode = "500", description = "Error interno", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetails.class)))
    @APIResponse(responseCode = "503", description = "Dependencia no disponible", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetails.class)))
    public Response list(
            @Parameter(name = "tenantId", in = ParameterIn.PATH, required = true,
                    schema = @Schema(type = SchemaType.STRING, format = "uuid"))
            @PathParam("tenantId") String tenant, @Context UriInfo uri) {
        var page = search.search(SimpleProductSearchQuery.uuid(tenant), uri.getQueryParameters());
        return Response.ok(ProductSimpleSearchResponse.from(page))
                .header("Cache-Control", "private, no-store").build();
    }
}

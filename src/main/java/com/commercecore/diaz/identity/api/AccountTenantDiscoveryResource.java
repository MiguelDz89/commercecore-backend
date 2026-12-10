package com.commercecore.diaz.identity.api;

import com.commercecore.diaz.identity.api.dto.AccountTenantPageResponse;
import com.commercecore.diaz.identity.application.AccountTenantDiscovery;
import com.commercecore.diaz.platform.http.error.ProblemDetails;
import io.quarkus.security.Authenticated;
import jakarta.ws.rs.ForbiddenException;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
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

@Path("/api/v1/accounts/me/tenants")
@Authenticated
@Produces(MediaType.APPLICATION_JSON)
@SecurityRequirement(name = "bearerAuth")
public class AccountTenantDiscoveryResource {
    private final AccountTenantDiscovery discovery;

    public AccountTenantDiscoveryResource(AccountTenantDiscovery discovery) {
        this.discovery = discovery;
    }

    @GET
    @Operation(summary = "Listar empresas propias con membresía activa")
    @Parameter(name = "offset", in = ParameterIn.QUERY,
            schema = @Schema(type = SchemaType.INTEGER, format = "int32", minimum = "0", defaultValue = "0"))
    @Parameter(name = "limit", in = ParameterIn.QUERY,
            schema = @Schema(type = SchemaType.INTEGER, minimum = "1", maximum = "100", defaultValue = "20"))
    @APIResponse(responseCode = "200", description = "Página de empresas propias",
            content = @Content(schema = @Schema(implementation = AccountTenantPageResponse.class)))
    @APIResponse(responseCode = "400", description = "Paginación inválida",
            content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetails.class)))
    @APIResponse(responseCode = "401", description = "Bearer requerido",
            content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetails.class)))
    @APIResponse(responseCode = "403", description = "Cuenta local no elegible",
            content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetails.class)))
    @APIResponse(responseCode = "500", description = "Error interno",
            content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetails.class)))
    @APIResponse(responseCode = "503", description = "Dependencia temporalmente no disponible",
            content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetails.class)))
    public Response list(@Context UriInfo uri) {
        try {
            var page = discovery.list(uri.getQueryParameters());
            return Response.ok(AccountTenantPageResponse.from(page))
                    .header("Cache-Control", "private, no-store").build();
        } catch (AccountTenantDiscovery.AccountUnavailable error) {
            throw new ForbiddenException();
        }
    }
}

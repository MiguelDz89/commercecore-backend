package com.commercecore.diaz.catalog.attribute;

import static com.commercecore.diaz.catalog.attribute.AttributeJson.*;
import static com.commercecore.diaz.catalog.attribute.Attributes.*;

import com.commercecore.diaz.platform.http.error.ProblemDetails;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.quarkus.arc.properties.IfBuildProperty;
import io.quarkus.security.Authenticated;
import jakarta.ws.rs.*;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import java.util.List;
import java.util.UUID;
import java.util.function.Function;
import org.eclipse.microprofile.openapi.annotations.Operation;
import org.eclipse.microprofile.openapi.annotations.enums.SchemaType;
import org.eclipse.microprofile.openapi.annotations.media.Content;
import org.eclipse.microprofile.openapi.annotations.media.Schema;
import org.eclipse.microprofile.openapi.annotations.parameters.Parameter;
import org.eclipse.microprofile.openapi.annotations.parameters.RequestBody;
import org.eclipse.microprofile.openapi.annotations.responses.APIResponse;
import org.eclipse.microprofile.openapi.annotations.security.SecurityRequirement;

@Path("/api/v1/tenants/{tenantId}")
@Authenticated
@IfBuildProperty(name = "commercecore.hu010.candidate", stringValue = "true")
@Produces(MediaType.APPLICATION_JSON)
@SecurityRequirement(name = "bearerAuth")
@APIResponse(responseCode = "400", description = "Solicitud inválida", content = @Content(
        mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetails.class)))
@APIResponse(responseCode = "401", description = "Bearer requerido", content = @Content(
        mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetails.class)))
@APIResponse(responseCode = "404", description = "Recurso no disponible", content = @Content(
        mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetails.class)))
@APIResponse(responseCode = "409", description = "Conflicto con el estado actual", content = @Content(
        mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetails.class)))
@APIResponse(responseCode = "500", description = "Error interno", content = @Content(
        mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetails.class)))
public class AttributeResource {
    private static final String ATTRIBUTES = "/attributes";
    private static final String ATTRIBUTE = ATTRIBUTES + "/{attributeId}";
    private static final String OPTIONS = ATTRIBUTE + "/options";
    private static final String OPTION = OPTIONS + "/{optionId}";
    private static final String ASSOCIATIONS = ATTRIBUTE + "/categories";
    private static final String ASSOCIATION = ASSOCIATIONS + "/{categoryId}";
    private static final String PRODUCT = "/products/{productId}/attributes";
    private final AttributeService service;
    private final AttributeJson json;

    public AttributeResource(AttributeService service, ObjectMapper mapper) {
        this.service = service;
        json = new AttributeJson(mapper);
    }

    @GET @Path(ATTRIBUTES)
    @Operation(summary = "Listar definiciones con ATTRIBUTE_READ")
    @APIResponse(responseCode = "200", description = "Página de definiciones", content = @Content(
            mediaType = MediaType.APPLICATION_JSON, schema = @Schema(implementation = DefinitionPage.class)))
    public DefinitionPage definitions(@PathParam("tenantId") String tenant,
            @QueryParam("offset") @DefaultValue("0") int offset, @QueryParam("limit") @DefaultValue("20") int limit) {
        pagination(offset, limit);
        return new DefinitionPage(service.definitions(uuid(tenant), offset, limit).stream()
                .map(DefinitionResponse::from).toList(), offset, limit);
    }

    @GET @Path(ATTRIBUTE)
    @Operation(summary = "Consultar una definición con ATTRIBUTE_READ")
    @APIResponse(responseCode = "200", description = "Definición", content = @Content(
            mediaType = MediaType.APPLICATION_JSON, schema = @Schema(implementation = DefinitionResponse.class)))
    public DefinitionResponse definition(@PathParam("tenantId") String tenant, @PathParam("attributeId") String attribute) {
        return DefinitionResponse.from(service.definition(uuid(tenant), uuid(attribute)));
    }

    @POST @Path(ATTRIBUTES) @Consumes(MediaType.APPLICATION_JSON)
    @Operation(summary = "Crear una definición con ATTRIBUTE_CREATE")
    @RequestBody(required = true, content = @Content(schema = @Schema(implementation = CreateDefinition.class)))
    @APIResponse(responseCode = "201", description = "Definición creada", content = @Content(
            mediaType = MediaType.APPLICATION_JSON, schema = @Schema(implementation = DefinitionMutation.class)))
    public Response create(@PathParam("tenantId") String tenant, String body) {
        var p = json.object(body, "code", "type", "name", "description", "unit", "presentationOrder");
        var metadata = new Metadata(string(p.get("name")), nullableString(p.get("description")),
                nullableString(p.get("unit")), order(p.get("presentationOrder")), false, false);
        var result = service.create(uuid(tenant), string(p.get("code")), AttributeValue.Type.valueOf(string(p.get("type"))),
                metadata);
        return Response.status(Response.Status.CREATED).entity(DefinitionMutation.from(result)).build();
    }

    @PATCH @Path(ATTRIBUTE) @Consumes(MediaType.APPLICATION_JSON)
    @Operation(summary = "Editar metadatos con ATTRIBUTE_UPDATE")
    @APIResponse(responseCode = "200", description = "Definición editada", content = @Content(
            mediaType = MediaType.APPLICATION_JSON, schema = @Schema(implementation = DefinitionMutation.class)))
    @RequestBody(required = true, content = @Content(schema = @Schema(implementation = EditDefinition.class)))
    public DefinitionMutation edit(@PathParam("tenantId") String tenant, @PathParam("attributeId") String attribute,
                                   String body) {
        var p = json.object(body, "version", "name", "description", "unit", "presentationOrder",
                "publicVisible", "publicFilter");
        if (p.size() <= 1) throw invalid();
        var metadata = new MetadataPatch(field(p, "name", AttributeJson::string),
                field(p, "description", AttributeJson::nullableString), field(p, "unit", AttributeJson::nullableString),
                field(p, "presentationOrder", AttributeJson::order), field(p, "publicVisible", AttributeJson::bool),
                field(p, "publicFilter", AttributeJson::bool));
        return DefinitionMutation.from(service.edit(uuid(tenant), uuid(attribute), version(p.get("version")), metadata, null));
    }

    @POST @Path(ATTRIBUTE + "/deactivation") @Consumes(MediaType.APPLICATION_JSON)
    @Operation(summary = "Inactivar una definición con ATTRIBUTE_UPDATE")
    @APIResponse(responseCode = "200", description = "Definición inactivada", content = @Content(
            mediaType = MediaType.APPLICATION_JSON, schema = @Schema(implementation = DefinitionMutation.class)))
    @RequestBody(required = true, content = @Content(schema = @Schema(implementation = VersionRequest.class)))
    public DefinitionMutation deactivate(@PathParam("tenantId") String tenant,
            @PathParam("attributeId") String attribute, String body) {
        return transition(tenant, attribute, body, Status.INACTIVE);
    }

    @POST @Path(ATTRIBUTE + "/reactivation") @Consumes(MediaType.APPLICATION_JSON)
    @Operation(summary = "Reactivar una definición con ATTRIBUTE_UPDATE")
    @APIResponse(responseCode = "200", description = "Definición reactivada", content = @Content(
            mediaType = MediaType.APPLICATION_JSON, schema = @Schema(implementation = DefinitionMutation.class)))
    @RequestBody(required = true, content = @Content(schema = @Schema(implementation = VersionRequest.class)))
    public DefinitionMutation reactivate(@PathParam("tenantId") String tenant,
            @PathParam("attributeId") String attribute, String body) {
        return transition(tenant, attribute, body, Status.ACTIVE);
    }

    @DELETE @Path(ATTRIBUTE)
    @Operation(summary = "Eliminar una definición con ATTRIBUTE_DELETE")
    @APIResponse(responseCode = "204", description = "Definición eliminada")
    public void delete(@PathParam("tenantId") String tenant, @PathParam("attributeId") String attribute,
                       @QueryParam("version") @Parameter(required = true,
                               schema = @Schema(type = SchemaType.INTEGER, format = "int64", minimum = "0"))
                       String requestedVersion) {
        service.edit(uuid(tenant), uuid(attribute), version(requestedVersion), null, Status.DELETED);
    }

    @GET @Path(OPTIONS)
    @Operation(summary = "Listar opciones con ATTRIBUTE_READ")
    @APIResponse(responseCode = "200", description = "Página de opciones", content = @Content(
            mediaType = MediaType.APPLICATION_JSON, schema = @Schema(implementation = OptionPage.class)))
    public OptionPage options(@PathParam("tenantId") String tenant, @PathParam("attributeId") String attribute,
            @QueryParam("offset") @DefaultValue("0") int offset, @QueryParam("limit") @DefaultValue("20") int limit) {
        pagination(offset, limit);
        return new OptionPage(service.options(uuid(tenant), uuid(attribute), offset, limit).stream()
                .map(OptionResponse::from).toList(), offset, limit);
    }

    @GET @Path(OPTION)
    @Operation(summary = "Consultar una opción con ATTRIBUTE_READ")
    @APIResponse(responseCode = "200", description = "Opción", content = @Content(
            mediaType = MediaType.APPLICATION_JSON, schema = @Schema(implementation = OptionResponse.class)))
    public OptionResponse option(@PathParam("tenantId") String tenant, @PathParam("attributeId") String attribute,
                                 @PathParam("optionId") String option) {
        return OptionResponse.from(service.option(uuid(tenant), uuid(attribute), uuid(option)));
    }

    @POST @Path(OPTIONS) @Consumes(MediaType.APPLICATION_JSON)
    @Operation(summary = "Crear una opción con ATTRIBUTE_UPDATE")
    @RequestBody(required = true, content = @Content(schema = @Schema(implementation = CreateOption.class)))
    @APIResponse(responseCode = "201", description = "Opción creada", content = @Content(
            mediaType = MediaType.APPLICATION_JSON, schema = @Schema(implementation = OptionMutation.class)))
    public Response createOption(@PathParam("tenantId") String tenant, @PathParam("attributeId") String attribute,
                                 String body) {
        var p = json.object(body, "version", "label", "presentationOrder");
        var result = service.writeOption(uuid(tenant), uuid(attribute), null, version(p.get("version")),
                new Field<>(string(p.get("label"))), field(p, "presentationOrder", AttributeJson::order), null);
        return Response.status(Response.Status.CREATED).entity(OptionMutation.from(result)).build();
    }

    @PATCH @Path(OPTION) @Consumes(MediaType.APPLICATION_JSON)
    @Operation(summary = "Editar una opción con ATTRIBUTE_UPDATE")
    @APIResponse(responseCode = "200", description = "Opción editada", content = @Content(
            mediaType = MediaType.APPLICATION_JSON, schema = @Schema(implementation = OptionMutation.class)))
    @RequestBody(required = true, content = @Content(schema = @Schema(implementation = EditOption.class)))
    public OptionMutation editOption(@PathParam("tenantId") String tenant, @PathParam("attributeId") String attribute,
                                     @PathParam("optionId") String option, String body) {
        var p = json.object(body, "version", "label", "presentationOrder");
        if (p.size() <= 1) throw invalid();
        return OptionMutation.from(service.writeOption(uuid(tenant), uuid(attribute), uuid(option),
                version(p.get("version")), field(p, "label", AttributeJson::string),
                field(p, "presentationOrder", AttributeJson::order), null));
    }

    @POST @Path(OPTION + "/deactivation") @Consumes(MediaType.APPLICATION_JSON)
    @Operation(summary = "Inactivar una opción con ATTRIBUTE_UPDATE")
    @APIResponse(responseCode = "200", description = "Opción inactivada", content = @Content(
            mediaType = MediaType.APPLICATION_JSON, schema = @Schema(implementation = OptionMutation.class)))
    @RequestBody(required = true, content = @Content(schema = @Schema(implementation = VersionRequest.class)))
    public OptionMutation deactivateOption(@PathParam("tenantId") String tenant, @PathParam("attributeId") String attribute,
                                           @PathParam("optionId") String option, String body) {
        return optionTransition(tenant, attribute, option, body, Status.INACTIVE);
    }

    @POST @Path(OPTION + "/reactivation") @Consumes(MediaType.APPLICATION_JSON)
    @Operation(summary = "Reactivar una opción con ATTRIBUTE_UPDATE")
    @APIResponse(responseCode = "200", description = "Opción reactivada", content = @Content(
            mediaType = MediaType.APPLICATION_JSON, schema = @Schema(implementation = OptionMutation.class)))
    @RequestBody(required = true, content = @Content(schema = @Schema(implementation = VersionRequest.class)))
    public OptionMutation reactivateOption(@PathParam("tenantId") String tenant, @PathParam("attributeId") String attribute,
                                           @PathParam("optionId") String option, String body) {
        return optionTransition(tenant, attribute, option, body, Status.ACTIVE);
    }

    @DELETE @Path(OPTION)
    @Operation(summary = "Eliminar una opción sin uso histórico con ATTRIBUTE_DELETE")
    @APIResponse(responseCode = "204", description = "Opción eliminada")
    public void deleteOption(@PathParam("tenantId") String tenant, @PathParam("attributeId") String attribute,
                             @PathParam("optionId") String option,
                             @QueryParam("version") @Parameter(required = true,
                                     schema = @Schema(type = SchemaType.INTEGER, format = "int64", minimum = "0"))
                             String requestedVersion) {
        service.writeOption(uuid(tenant), uuid(attribute), uuid(option), version(requestedVersion),
                null, null, Status.DELETED);
    }

    @GET @Path(ASSOCIATIONS)
    @Operation(summary = "Listar asociaciones vigentes con ATTRIBUTE_READ")
    @APIResponse(responseCode = "200", description = "Página de asociaciones", content = @Content(
            mediaType = MediaType.APPLICATION_JSON, schema = @Schema(implementation = AssociationPage.class)))
    public AssociationPage associations(@PathParam("tenantId") String tenant, @PathParam("attributeId") String attribute,
            @QueryParam("offset") @DefaultValue("0") int offset, @QueryParam("limit") @DefaultValue("20") int limit) {
        pagination(offset, limit);
        return new AssociationPage(service.associations(uuid(tenant), uuid(attribute), offset, limit), offset, limit);
    }

    @PUT @Path(ASSOCIATION) @Consumes(MediaType.APPLICATION_JSON)
    @Operation(summary = "Asociar una categoría con ATTRIBUTE_UPDATE")
    @APIResponse(responseCode = "200", description = "Asociación guardada", content = @Content(
            mediaType = MediaType.APPLICATION_JSON, schema = @Schema(implementation = AssociationMutation.class)))
    @RequestBody(required = true, content = @Content(schema = @Schema(implementation = AssociationRequest.class)))
    public AssociationMutation associate(@PathParam("tenantId") String tenant, @PathParam("attributeId") String attribute,
                                        @PathParam("categoryId") String category, String body) {
        var p = json.object(body, "version", "required");
        return AssociationMutation.from(service.writeAssociation(uuid(tenant), uuid(attribute), uuid(category),
                version(p.get("version")), bool(p.get("required"))));
    }

    @DELETE @Path(ASSOCIATION)
    @Operation(summary = "Retirar una asociación con ATTRIBUTE_UPDATE")
    @APIResponse(responseCode = "204", description = "Asociación retirada")
    public void removeAssociation(@PathParam("tenantId") String tenant, @PathParam("attributeId") String attribute,
                                  @PathParam("categoryId") String category,
                                  @QueryParam("version") @Parameter(required = true,
                                          schema = @Schema(type = SchemaType.INTEGER, format = "int64", minimum = "0"))
                                  String requestedVersion) {
        service.writeAssociation(uuid(tenant), uuid(attribute), uuid(category), version(requestedVersion), null);
    }

    @GET @Path(PRODUCT)
    @Operation(summary = "Consultar características y opciones aplicables con PRODUCT_READ")
    @APIResponse(responseCode = "200", description = "Características vigentes y opciones aplicables", content = @Content(
            mediaType = MediaType.APPLICATION_JSON, schema = @Schema(implementation = CharacteristicResponse.class)))
    public CharacteristicResponse characteristics(@PathParam("tenantId") String tenant, @PathParam("productId") String product) {
        return new CharacteristicResponse(service.characteristics(uuid(tenant), uuid(product)).stream()
                .map(CharacteristicItem::from).toList());
    }

    @PATCH @Path(PRODUCT) @Consumes(MediaType.APPLICATION_JSON)
    @Operation(summary = "Modificar valores tipados en un único lote con PRODUCT_UPDATE",
            description = "Cada atributo omitido conserva su revisión. Un valor nulo o un conjunto múltiple vacío retira la revisión vigente.")
    @APIResponse(responseCode = "200", description = "Versión del producto y revisiones del lote", content = @Content(
            mediaType = MediaType.APPLICATION_JSON, schema = @Schema(implementation = ValueMutation.class)))
    @RequestBody(required = true, content = @Content(schema = @Schema(implementation = ValueRequest.class)))
    public ValueMutation writeValues(@PathParam("tenantId") String tenant, @PathParam("productId") String product, String body) {
        var command = valueCommand(json.object(body, "expectedVersion", "changes"));
        return ValueMutation.from(service.writeValues(uuid(tenant), uuid(product), command.version(), command.changes()));
    }

    private DefinitionMutation transition(String tenant, String attribute, String body, Status status) {
        return DefinitionMutation.from(service.edit(uuid(tenant), uuid(attribute),
                version(json.object(body, "version").get("version")), null, status));
    }

    private OptionMutation optionTransition(String tenant, String attribute, String option, String body, Status status) {
        return OptionMutation.from(service.writeOption(uuid(tenant), uuid(attribute), uuid(option),
                version(json.object(body, "version").get("version")), null, null, status));
    }

    private static <T> Field<T> field(JsonNode node, String field, Function<JsonNode, T> parse) {
        return node.has(field) ? new Field<>(parse.apply(node.get(field))) : null;
    }

    private static void pagination(int offset, int limit) {
        if (offset < 0 || limit < 1 || limit > 100) throw invalid();
    }

    @Schema(requiredProperties = {"code", "type", "name"}, additionalProperties = Schema.False.class)
    public record CreateDefinition(@Schema(pattern = "^[a-z][a-z0-9_-]{0,79}$") String code,
                                   AttributeValue.Type type, @Schema(maxLength = 140) String name,
                                   @Schema(nullable = true) String description,
                                   @Schema(nullable = true, pattern = "^[A-Z][A-Z0-9_]{0,31}$") String unit,
                                   @Schema(nullable = true, minimum = "0") Integer presentationOrder) {}

    @Schema(requiredProperties = "version", minProperties = 2, additionalProperties = Schema.False.class)
    public record EditDefinition(@Schema(minimum = "0") long version, @Schema(maxLength = 140) String name,
                                 @Schema(nullable = true) String description,
                                 @Schema(nullable = true, pattern = "^[A-Z][A-Z0-9_]{0,31}$") String unit,
                                 @Schema(nullable = true, minimum = "0") Integer presentationOrder,
                                 Boolean publicVisible, Boolean publicFilter) {}

    @Schema(requiredProperties = {"version", "label"}, additionalProperties = Schema.False.class)
    public record CreateOption(@Schema(minimum = "0") long version,
                               @Schema(description = "Etiqueta de hasta 140 caracteres después de recortar espacios.") String label,
                               @Schema(minimum = "0", nullable = true) Integer presentationOrder) {}

    @Schema(requiredProperties = "version", minProperties = 2, additionalProperties = Schema.False.class)
    public record EditOption(@Schema(minimum = "0") long version,
                             @Schema(description = "Etiqueta de hasta 140 caracteres después de recortar espacios.") String label,
                             @Schema(minimum = "0", nullable = true) Integer presentationOrder) {}

    @Schema(requiredProperties = "version", additionalProperties = Schema.False.class)
    public record VersionRequest(@Schema(minimum = "0") long version) {}

    @Schema(requiredProperties = {"version", "required"}, additionalProperties = Schema.False.class)
    public record AssociationRequest(@Schema(minimum = "0") long version, boolean required) {}

    @Schema(name = "Metadata", requiredProperties = {"name", "description", "unit", "order", "publicVisible", "publicFilter"})
    public record MetadataResponse(String name, @Schema(nullable = true) String description,
                                   @Schema(nullable = true) String unit, @Schema(nullable = true, minimum = "0") Integer order,
                                   boolean publicVisible, boolean publicFilter) {
        static MetadataResponse from(Metadata metadata) {
            return new MetadataResponse(metadata.name(), metadata.description(), metadata.unit(), metadata.order(),
                    metadata.publicVisible(), metadata.publicFilter());
        }
    }

    @Schema(name = "Definition", requiredProperties = {"id", "code", "type", "metadata", "status", "version"})
    public record DefinitionResponse(UUID id, String code, AttributeValue.Type type, MetadataResponse metadata,
                                     Status status, long version) {
        static DefinitionResponse from(Definition definition) {
            return new DefinitionResponse(definition.id(), definition.code(), definition.type(),
                    MetadataResponse.from(definition.metadata()), definition.status(), definition.version());
        }
    }

    @Schema(name = "Option", requiredProperties = {"id", "label", "order", "status"})
    public record OptionResponse(UUID id, String label, @Schema(nullable = true, minimum = "0") Integer order,
                                 Status status) {
        static OptionResponse from(Option option) {
            return new OptionResponse(option.id(), option.label(), option.order(), option.status());
        }
    }

    public record DefinitionPage(List<DefinitionResponse> items, int offset, int limit) {}
    public record OptionPage(List<OptionResponse> items, int offset, int limit) {}
    public record AssociationPage(List<Association> items, int offset, int limit) {}

    public record DefinitionMutation(DefinitionResponse definition, long version, UUID correlationId) {
        static DefinitionMutation from(Mutation<Definition> m) {
            return new DefinitionMutation(DefinitionResponse.from(m.result()), m.version(), m.correlationId());
        }
    }

    public record OptionMutation(OptionResponse option, long version, UUID correlationId) {
        static OptionMutation from(Mutation<Option> m) {
            return new OptionMutation(OptionResponse.from(m.result()), m.version(), m.correlationId());
        }
    }

    public record AssociationMutation(Association association, long version, UUID correlationId) {
        static AssociationMutation from(Mutation<Association> m) {
            return new AssociationMutation(m.result(), m.version(), m.correlationId());
        }
    }

    @Schema(name = "Revision", requiredProperties = {"attributeId", "revisionId"})
    public record RevisionResponse(UUID attributeId, @Schema(nullable = true) UUID revisionId) {
        static RevisionResponse from(Revision revision) {
            return new RevisionResponse(revision.attributeId(), revision.revisionId());
        }
    }

    @Schema(requiredProperties = {"version", "revisions", "correlationId"})
    public record ValueMutation(long version, List<RevisionResponse> revisions, UUID correlationId) {
        static ValueMutation from(Mutation<ValueResult> m) {
            return new ValueMutation(m.version(), m.result().revisions().stream().map(RevisionResponse::from).toList(),
                    m.correlationId());
        }
    }

    @Schema(requiredProperties = "items")
    public record CharacteristicResponse(List<CharacteristicItem> items) {}

    @Schema(requiredProperties = {"attributeId", "code", "name", "unit", "type", "status", "required", "current", "options"})
    public record CharacteristicItem(UUID attributeId, String code, String name, @Schema(nullable = true) String unit,
                                     AttributeValue.Type type, Status status, boolean required,
                                     @Schema(nullable = true) Current current, List<OptionResponse> options) {
        static CharacteristicItem from(Characteristic item) {
            return new CharacteristicItem(item.attributeId(), item.code(), item.name(), item.unit(), item.type(), item.status(),
                    item.required(), AttributeJson.current(item.current()),
                    item.options().stream().map(OptionResponse::from).toList());
        }
    }
}

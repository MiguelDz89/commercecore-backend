package com.commercecore.diaz.identity;

import static io.restassured.RestAssured.given;
import static org.junit.jupiter.api.Assertions.*;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.BooleanNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import io.quarkus.test.common.QuarkusTestResource;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.junit.TestProfile;
import io.restassured.response.Response;
import io.restassured.specification.RequestSpecification;
import jakarta.inject.Inject;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.junit.jupiter.api.Test;

@QuarkusTest
@TestProfile(Hu010R2Profile.class)
@QuarkusTestResource(value = Hu010R2Database.class, restrictToAnnotatedClass = true)
@QuarkusTestResource(value = KeycloakRealmResource.class, restrictToAnnotatedClass = true)
class Hu010R2HttpTest {
    private static final List<String> ALL_PERMISSIONS = List.of(
            "ATTRIBUTE_READ", "ATTRIBUTE_CREATE", "ATTRIBUTE_UPDATE", "ATTRIBUTE_DELETE", "PRODUCT_READ", "PRODUCT_UPDATE");

    @Inject ObjectMapper json;
    @ConfigProperty(name = "quarkus.oidc.auth-server-url") String issuer;

    @Test
    void isolatedRouteRequiresOidcAndCreatesDefinitionOnV10() throws Exception {
        Actor actor = actor(KeycloakRealmResource.MEMBER);
        Tenant tenant = tenant(actor, ALL_PERMISSIONS);
        given().get(tenant.attributes()).then().statusCode(401);
        var result = ok(auth(actor).body("""
                {"code":"length","type":"INTEGER","name":"Length","description":null,"unit":null,"presentationOrder":null}
                """).post(tenant.attributes()), 201);
        UUID attribute = id(result.path("definition"), "id");
        assertEquals("ACTIVE", result.at("/definition/status").asText());
        assertEquals(0, result.path("version").asInt(-1));
        assertFalse(result.at("/definition/metadata/publicVisible").asBoolean(true));
        assertFalse(result.at("/definition/metadata/publicFilter").asBoolean(true));
        var definition = ok(auth(actor).get(tenant.attribute(attribute)), 200);
        assertEquals(attribute, id(definition, "id"));
        for (String field : List.of("description", "unit", "order")) {
            assertTrue(definition.path("metadata").path(field).isNull(), field);
        }
        UUID selection = definition(tenant, "color", "SINGLE_SELECT");
        String longLabel = "A".repeat(140);
        var option = ok(auth(actor).body(json.createObjectNode().put("version", 0)
                        .put("label", " " + longLabel + " ").putNull("presentationOrder").toString())
                .post(tenant.attribute(selection) + "/options"), 201).path("option");
        assertEquals(longLabel, option.path("label").asText());
        assertTrue(option.path("order").isNull());

        UUID category = category(tenant, null, "ACTIVE");
        UUID product = product(tenant, category, "DRAFT");
        associate(tenant, attribute, category, 0, false);
        assertTrue(items(tenant, product).get(attribute).path("current").isNull());
        var write = command(0);
        add(write, attribute, "INTEGER", "9223372036854775807");
        var unknownBodyProperty = write.deepCopy().put("unexpected", true);
        problem(patchValues(tenant, product, unknownBodyProperty), 400);
        var unknownChangeProperty = write.deepCopy();
        ((ObjectNode) unknownChangeProperty.at("/changes/0")).put("unexpected", true);
        problem(patchValues(tenant, product, unknownChangeProperty), 400);
        var assigned = ok(patchValues(tenant, product, write), 200);
        var revision = id(assigned.at("/revisions/0"), "revisionId");
        var current = items(tenant, product).get(attribute).path("current");
        assertEquals(revision, id(current, "revisionId"));
        assertEquals("9223372036854775807", current.path("value").asText());
        var withdraw = command(1);
        add(withdraw, attribute, "INTEGER", null);
        assertTrue(ok(patchValues(tenant, product, withdraw), 200).at("/revisions/0/revisionId").isNull());
        assertTrue(items(tenant, product).get(attribute).path("current").isNull());

        var openapi = ok(given().accept("application/json").get("/q/openapi"), 200);
        String evidenceDir = System.getProperty("commercecore.hu010.openapi.evidence-dir");
        if (evidenceDir != null) {
            var evidence = Path.of(evidenceDir);
            Files.createDirectories(evidence);
            Files.writeString(evidence.resolve("served-openapi.json"), openapi.toPrettyString());
        }
        assertOpenApiRoutes(openapi);

        var characteristic = responseSchema(openapi, "/api/v1/tenants/{tenantId}/products/{productId}/attributes",
                "get", "200");
        var characteristicItem = referencedSchema(openapi, characteristic.at("/properties/items/items"));
        assertRequired(characteristicItem, "current");
        var currentUnion = nullableReference(openapi, characteristicItem.at("/properties/current"));
        assertEquals(openapi.at("/components/schemas/Current"), currentUnion);

        var mutation = responseSchema(openapi, "/api/v1/tenants/{tenantId}/products/{productId}/attributes", "patch", "200");
        var revisionItem = referencedSchema(openapi, mutation.at("/properties/revisions/items"));
        assertRequired(revisionItem, "revisionId");
        var revisionId = nullableReference(openapi, revisionItem.at("/properties/revisionId"));
        assertEquals("string", revisionId.path("type").asText());
        assertEquals("uuid", revisionId.path("format").asText());

        var schemas = openapi.at("/components/schemas");
        for (String field : List.of("description", "unit")) {
            assertNullableType(schemas.at("/CreateDefinition/properties/" + field), "string");
            assertNullableType(schemas.at("/Metadata/properties/" + field), "string");
            assertRequired(schemas.path("Metadata"), field);
        }
        assertNullableType(schemas.at("/CreateDefinition/properties/presentationOrder"), "integer");
        assertNullableType(schemas.at("/Metadata/properties/order"), "integer");
        assertNullableType(schemas.at("/Option/properties/order"), "integer");
        assertRequired(schemas.path("Metadata"), "order");
        assertRequired(schemas.path("Option"), "order");
        assertEquals(schemas.path("Metadata"), referencedSchema(openapi,
                schemas.at("/Definition/properties/metadata")));
        assertEquals(schemas.path("Option"), referencedSchema(openapi, characteristicItem.at("/properties/options/items")));
        assertEquals(schemas.path("ValueChange"), referencedSchema(openapi,
                schemas.at("/ValueRequest/properties/changes/items")));
        assertOpenApiValue(schemas, "Text", "string");
        assertOpenApiValue(schemas, "Integer", "string");
        assertOpenApiValue(schemas, "Decimal", "string");
        assertOpenApiValue(schemas, "Boolean", "boolean");
        assertOpenApiValue(schemas, "Date", "string");
        assertOpenApiValue(schemas, "Single", "string");
        assertOpenApiValue(schemas, "Multi", "array");
        var item = schemas.at("/Hu010MultiChange/properties/value/items");
        var itemRef = item.path("$ref").asText();
        var itemSchema = itemRef.startsWith("#/components/schemas/") ? openapi.at(itemRef.substring(1)) : item;
        assertEquals("uuid", itemSchema.path("format").asText(), itemSchema::toString);
        assertEquals("uuid", schemas.at("/Hu010SingleChange/properties/value/format").asText());
        assertEquals("date", schemas.at("/Hu010DateChange/properties/value/format").asText());
        assertEquals(7, schemas.at("/ValueChange/oneOf").size());
        assertEquals(7, currentUnion.path("oneOf").size());
        assertEquals("#/components/schemas/Hu010IntegerChange",
                schemas.at("/ValueChange/discriminator/mapping/INTEGER").asText());
        assertEquals("#/components/schemas/Hu010IntegerCurrent", currentUnion.at("/discriminator/mapping/INTEGER").asText());
        assertEquals("string", schemas.at("/Hu010IntegerCurrent/properties/value/type").asText());
        assertEquals("string", schemas.at("/Hu010DecimalCurrent/properties/value/type").asText());
        assertEquals("boolean", schemas.at("/Hu010BooleanCurrent/properties/value/type").asText());
        assertEquals("array", schemas.at("/Hu010MultiCurrent/properties/value/type").asText());
    }

    @Test
    void typedBatchUsesOneVersionAndPreservesExactValuesAndOmittedRevisions() throws Exception {
        Tenant t = tenant(actor(KeycloakRealmResource.MEMBER), ALL_PERMISSIONS);
        UUID category = category(t, null, "ACTIVE");
        UUID product = product(t, category, "DRAFT");
        var types = new LinkedHashMap<String, UUID>();
        var values = new LinkedHashMap<String, Object>();
        values.put("TEXT", "Temperatura");
        values.put("INTEGER", "-9223372036854775808");
        values.put("DECIMAL", "999999999999.999999");
        values.put("BOOLEAN", true);
        values.put("DATE", "2024-02-29");
        for (String type : List.of("TEXT", "INTEGER", "DECIMAL", "BOOLEAN", "DATE", "SINGLE_SELECT", "MULTI_SELECT")) {
            UUID attr = definition(t, type.toLowerCase(java.util.Locale.ROOT), type);
            types.put(type, attr);
            long v = associate(t, attr, category, 0, false);
            if (type.equals("SINGLE_SELECT")) {
                values.put(type, option(t, attr, v, "Única"));
            } else if (type.equals("MULTI_SELECT")) {
                values.put(type, List.of(option(t, attr, v, "A"), option(t, attr, v + 1, "B")));
            }
        }
        var command = command(0);
        values.forEach((type, value) -> add(command, types.get(type), type, value));
        var first = ok(patchValues(t, product, command), 200);
        assertEquals(1, first.path("version").asInt());
        assertEquals(7, first.path("revisions").size());
        UUID correlation = id(first, "correlationId");
        var projected = items(t, product);
        assertEquals(7, projected.size());
        for (String type : values.keySet()) {
            var item = projected.get(types.get(type));
            var current = item.path("current");
            assertEquals(type, item.path("type").asText());
            assertFalse(item.path("required").asBoolean());
            assertNotNull(UUID.fromString(current.path("revisionId").asText()));
            assertNotNull(Instant.parse(current.path("recordedAt").asText()));
            if (type.equals("MULTI_SELECT")) {
                assertEquals(Set.copyOf((List<?>) values.get(type)),
                        Set.of(UUID.fromString(current.path("value").get(0).asText()),
                                UUID.fromString(current.path("value").get(1).asText())));
            } else {
                assertEquals(json.valueToTree(values.get(type)), current.path("value"));
            }
        }
        UUID originalDecimal = id(projected.get(types.get("DECIMAL")).path("current"), "revisionId");
        var second = command(1);
        add(second, types.get("INTEGER"), "INTEGER", "9223372036854775807");
        add(second, types.get("BOOLEAN"), "BOOLEAN", null);
        add(second, types.get("MULTI_SELECT"), "MULTI_SELECT", List.of());
        var updated = ok(patchValues(t, product, second), 200);
        assertEquals(2, updated.path("version").asInt());
        assertTrue(updated.at("/revisions/1/revisionId").isNull());
        assertTrue(updated.at("/revisions/2/revisionId").isNull());
        var after = items(t, product);
        assertEquals(originalDecimal, id(after.get(types.get("DECIMAL")).path("current"), "revisionId"));
        assertEquals("9223372036854775807", after.get(types.get("INTEGER")).at("/current/value").asText());
        assertTrue(after.get(types.get("BOOLEAN")).path("current").isNull());
        assertTrue(after.get(types.get("MULTI_SELECT")).path("current").isNull());
        assertEquals(8, count("SELECT count(*) FROM product_attribute_value WHERE tenant_id=? AND product_id=?", t.id(), product));
        assertEquals(3, count("SELECT count(*) FROM product_attribute_value WHERE tenant_id=? AND product_id=? AND ended_at IS NOT NULL",
                t.id(), product));
        try (var runtime = Hu010R2Database.runtime()) {
            assertEquals(5, count(runtime, "SELECT count(*) FROM hu010_r2_current_value WHERE tenant_id=? AND product_id=?",
                    t.id(), product));
            assertEquals(0, count(runtime, "SELECT count(*) FROM hu010_r2_current_option WHERE tenant_id=?", t.id()));
        }
        assertEquals(7, count("""
                SELECT count(*) FROM audit_event WHERE tenant_id=? AND actor_user_id=? AND entity_id=?
                AND correlation_id=? AND action='PRODUCT_ATTRIBUTE_ASSIGNED' AND outcome='SUCCESS'
                AND actor_context->>'authority'='TENANT_PERMISSION' AND actor_context->>'permission'='PRODUCT_UPDATE'
                AND occurred_at IS NOT NULL AND before_data->'current'='null'::jsonb AND after_data->'current' <> 'null'::jsonb
                """, t.id(), t.actor().id(), product, correlation.toString()));
        assertEquals(2, count("""
                SELECT count(*) FROM audit_event WHERE tenant_id=? AND entity_id=? AND correlation_id=?
                AND action='PRODUCT_ATTRIBUTE_WITHDRAWN' AND before_data->'current' <> 'null'::jsonb
                AND after_data->'current'='null'::jsonb
                """, t.id(), product, id(updated, "correlationId").toString()));
    }

    @Test
    void rejectsInvalidJsonTypesAndNullsWithoutChangingState() throws Exception {
        Tenant t = tenant(actor(KeycloakRealmResource.MEMBER), ALL_PERMISSIONS);
        UUID category = category(t, null, "ACTIVE");
        UUID product = product(t, category, "INACTIVE");
        UUID attribute = definition(t, "typed", "INTEGER");
        associate(t, attribute, category, 0, false);
        UUID other = UUID.randomUUID();
        String entry = "{\"attributeId\":\"%s\",\"type\":\"%s\",\"value\":%s}";
        for (String change : List.of(
                entry.formatted(attribute, "INTEGER", "1"),
                entry.formatted(attribute, "INTEGER", "\"9223372036854775808\""),
                entry.formatted(attribute, "INTEGER", "\"-9223372036854775809\""),
                entry.formatted(attribute, "INTEGER", "\"1e2\""),
                entry.formatted(attribute, "DECIMAL", "\"NaN\""),
                entry.formatted(attribute, "DECIMAL", "\"Infinity\""),
                entry.formatted(attribute, "DECIMAL", "\"1.0000000\""),
                entry.formatted(attribute, "DECIMAL", "\"1000000000000.0\""),
                entry.formatted(attribute, "BOOLEAN", "\"false\""),
                entry.formatted(attribute, "BOOLEAN", "true"),
                entry.formatted(attribute, "TEXT", "\"  \""),
                entry.formatted(attribute, "DATE", "\"2023-02-29\""),
                entry.formatted(attribute, "DATE", "\"0000-01-01\""),
                entry.formatted(attribute, "SINGLE_SELECT", "\"1-1-1-1-1\""),
                entry.formatted(attribute, "MULTI_SELECT", "[\"" + other + "\",\"" + other + "\"]"),
                entry.formatted(attribute, "MULTI_SELECT", "[null]"),
                "{\"attributeId\":\"" + attribute + "\",\"type\":\"INTEGER\"}",
                "{\"attributeId\":\"" + attribute + "\",\"type\":\"INTEGER\",\"value\":null,\"value\":\"1\"}",
                entry.formatted(attribute, "INTEGER", "\"1\"") + "," + entry.formatted(attribute, "INTEGER", "\"2\""),
                "")) {
            problem(auth(t.actor()).body("{\"expectedVersion\":0,\"changes\":[" + change + "]}")
                    .patch(t.productAttributes(product)), 400);
        }
        problem(auth(t.actor()).body("{\"expectedVersion\":0,\"changes\":[]}{}").patch(t.productAttributes(product)), 400);
        problem(auth(t.actor()).body("{\"code\":\"invalid\",\"name\":\"Invalid\",\"type\":\"BOOLEAN\",\"unit\":\"M\"}")
                .post(t.attributes()), 400);
        problem(auth(t.actor()).body("{\"version\":1,\"type\":\"DECIMAL\"}").patch(t.attribute(attribute)), 400);
        problem(auth(t.actor()).body("{\"version\":1,\"code\":\"other\"}").patch(t.attribute(attribute)), 400);
        problem(auth(t.actor()).body("{\"version\":1,\"publicFilter\":true}").patch(t.attribute(attribute)), 400);
        assertEquals(0, count("SELECT version FROM product WHERE tenant_id=? AND product_id=?", t.id(), product));
        assertEquals(0, count("SELECT count(*) FROM product_attribute_value WHERE tenant_id=?", t.id()));
        assertEquals(0, count("SELECT count(*) FROM audit_event WHERE tenant_id=? AND entity_id=?", t.id(), product));
    }

    @Test
    void optionsKeepHistoricalUsageAndOnlyAllowUnselectedActiveOptionsForNewAssignments() throws Exception {
        Tenant t = tenant(actor(KeycloakRealmResource.MEMBER), ALL_PERMISSIONS);
        UUID category = category(t, null, "ACTIVE");
        UUID product = product(t, category, "DRAFT");
        UUID attribute = definition(t, "choice", "MULTI_SELECT");
        UUID foreignAttribute = definition(t, "another", "SINGLE_SELECT");
        UUID foreignOption = option(t, foreignAttribute, 0, "Foreign");
        long v = associate(t, attribute, category, 0, false);
        UUID a = option(t, attribute, v++, " Acábado ");
        problem(auth(t.actor()).body("{\"version\":" + v + ",\"label\":\"ACÁBADO\"}")
                .post(t.attribute(attribute) + "/options"), 409);
        UUID b = option(t, attribute, v++, "Acabado");
        String route = t.attribute(attribute) + "/options/" + a;
        assertEquals("Acábado", ok(auth(t.actor()).get(route), 200).path("label").asText());
        var assign = command(0);
        add(assign, attribute, "MULTI_SELECT", List.of(a));
        ok(patchValues(t, product, assign), 200);
        var deactivated = ok(auth(t.actor()).body("{\"version\":" + v++ + "}").post(route + "/deactivation"), 200);
        assertEquals("INACTIVE", deactivated.at("/option/status").asText());
        var retain = command(1);
        add(retain, attribute, "MULTI_SELECT", List.of(a, b));
        ok(patchValues(t, product, retain), 200);
        var edited = ok(auth(t.actor()).body("{\"version\":" + v++ + ",\"label\":\"Otro\"}").patch(route), 200);
        assertEquals("Otro", edited.at("/option/label").asText());
        assertEquals("INACTIVE", edited.at("/option/status").asText());
        problem(auth(t.actor()).queryParam("version", v).delete(route), 409);
        var withdraw = command(2);
        add(withdraw, attribute, "MULTI_SELECT", List.of());
        ok(patchValues(t, product, withdraw), 200);
        var reselect = command(3);
        add(reselect, attribute, "MULTI_SELECT", List.of(a));
        problem(patchValues(t, product, reselect), 409);
        var cross = command(999);
        add(cross, attribute, "MULTI_SELECT", List.of(foreignOption));
        problem(patchValues(t, product, cross), 404);
        problem(auth(t.actor()).queryParam("version", v).delete(route), 409);
        UUID unused = option(t, attribute, v++, "Libre");
        auth(t.actor()).queryParam("version", v++).delete(t.attribute(attribute) + "/options/" + unused)
                .then().statusCode(204);
        problem(auth(t.actor()).get(t.attribute(attribute) + "/options/" + unused), 404);
        assertEquals(v, count("SELECT version FROM attribute_definition WHERE tenant_id=? AND attribute_id=?", t.id(), attribute));
        assertEquals(2, count("SELECT count(*) FROM product_attribute_value WHERE tenant_id=? AND attribute_id=?", t.id(), attribute));
        assertEquals(3, count("SELECT version FROM product WHERE tenant_id=? AND product_id=?", t.id(), product));
    }

    @Test
    void effectiveClassificationAndActiveGuardUseTheFinalStateInTheSameTransaction() throws Exception {
        Tenant t = tenant(actor(KeycloakRealmResource.MEMBER), ALL_PERMISSIONS);
        UUID root = category(t, null, "ACTIVE");
        UUID child = category(t, root, "ACTIVE");
        UUID leaf = category(t, child, "ACTIVE");
        UUID secondaryRoot = category(t, null, "INACTIVE");
        UUID secondaryLeaf = category(t, secondaryRoot, "ACTIVE");
        UUID product = product(t, leaf, "ACTIVE");
        try (var c = Hu010R2Database.inspect()) {
            exec(c, "INSERT INTO product_secondary_category(tenant_id,product_id,category_id) VALUES (?,?,?)",
                    t.id(), product, secondaryLeaf);
        }
        UUID primary = definition(t, "mandatory", "TEXT");
        UUID secondary = definition(t, "secondary", "TEXT");
        UUID inactive = definition(t, "inactive", "TEXT");
        UUID deleted = definition(t, "deleted-root", "TEXT");
        associate(t, primary, child, 0, false);
        problem(association(t, primary, root, 1, true), 409);
        assertEquals(1, count("SELECT version FROM attribute_definition WHERE tenant_id=? AND attribute_id=?", t.id(), primary));
        var initial = command(0);
        add(initial, primary, "TEXT", "assigned");
        ok(patchValues(t, product, initial), 200);
        associate(t, primary, root, 1, true);
        associate(t, primary, secondaryRoot, 2, true);
        associate(t, secondary, secondaryRoot, 0, true);
        ok(auth(t.actor()).body("{\"version\":0}").post(t.attribute(inactive) + "/deactivation"), 200);
        associate(t, inactive, root, 1, true);
        problem(auth(t.actor()).body("{\"version\":2}").post(t.attribute(inactive) + "/reactivation"), 409);
        UUID deletedCategory = category(t, null, "ACTIVE");
        associate(t, deleted, deletedCategory, 0, false);
        try (var c = Hu010R2Database.inspect()) {
            exec(c, "INSERT INTO product_secondary_category(tenant_id,product_id,category_id) VALUES (?,?,?)",
                    t.id(), product, deletedCategory);
            exec(c, "UPDATE category SET status='DELETED' WHERE tenant_id=? AND category_id=?", t.id(), deletedCategory);
        }
        var effective = items(t, product);
        assertEquals(Set.of(primary, secondary, inactive), effective.keySet());
        assertTrue(effective.get(primary).path("required").asBoolean());
        assertFalse(effective.get(secondary).path("required").asBoolean(true));
        assertFalse(effective.get(inactive).path("required").asBoolean(true));
        assertEquals("INACTIVE", effective.get(inactive).path("status").asText());
        var withdraw = command(1);
        add(withdraw, primary, "TEXT", null);
        problem(patchValues(t, product, withdraw), 409);
        UUID revision = id(effective.get(primary).path("current"), "revisionId");
        assertEquals(revision, id(items(t, product).get(primary).path("current"), "revisionId"));
        assertEquals(0, count("SELECT count(*) FROM product_attribute_value WHERE tenant_id=? AND ended_at IS NOT NULL", t.id()));
        assertEquals(1, count("SELECT count(*) FROM audit_event WHERE tenant_id=? AND entity_id=?", t.id(), product));
        auth(t.actor()).queryParam("version", 3).delete(t.attribute(primary) + "/categories/" + root).then().statusCode(204);
        auth(t.actor()).queryParam("version", 4).delete(t.attribute(primary) + "/categories/" + child).then().statusCode(204);
        problem(auth(t.actor()).queryParam("version", 5).delete(t.attribute(primary) + "/categories/" + secondaryRoot), 409);
        assertEquals(5, count("SELECT version FROM attribute_definition WHERE tenant_id=? AND attribute_id=?", t.id(), primary));
        ok(patchValues(t, product, withdraw), 200);
        auth(t.actor()).queryParam("version", 5).delete(t.attribute(primary) + "/categories/" + secondaryRoot).then().statusCode(204);
        assertFalse(items(t, product).containsKey(primary));
        assertEquals(1, count("SELECT count(*) FROM product_attribute_value WHERE tenant_id=? AND ended_at IS NOT NULL", t.id()));
        assertEquals(1, count("SELECT count(*) FROM audit_event WHERE tenant_id=? AND action='ATTRIBUTE_DEFINITION_DEACTIVATED'",
                t.id()));
        assertEquals(0, count("SELECT count(*) FROM audit_event WHERE tenant_id=? AND action='ATTRIBUTE_DEFINITION_REACTIVATED'",
                t.id()));
    }

    @Test
    void definitionDeletionReservesCodeAndKeepsArchivedValuesWithAdministrativeSnapshots() throws Exception {
        Tenant t = tenant(actor(KeycloakRealmResource.MEMBER), ALL_PERMISSIONS);
        UUID category = category(t, null, "ACTIVE");
        UUID product = product(t, category, "DRAFT");
        UUID attr = definition(t, "reserved", "TEXT");
        JsonNode edited = ok(auth(t.actor()).body("""
                {"version":0,"name":"Public metadata","description":"Published description","presentationOrder":2,
                 "publicVisible":true,"publicFilter":true}
                """).patch(t.attribute(attr)), 200);
        assertEquals("Public metadata", edited.at("/definition/metadata/name").asText());
        assertTrue(edited.at("/definition/metadata/publicFilter").asBoolean());
        assertEquals(1, count("""
                SELECT count(*) FROM audit_event WHERE tenant_id=? AND entity_id=? AND correlation_id=?
                  AND actor_user_id=? AND before_data->'metadata'->>'name'='reserved'
                  AND after_data->'metadata'->>'name'='Public metadata'
                """, t.id(), attr, id(edited, "correlationId").toString(), t.actor().id()));
        var assign = command(0);
        add(assign, attr, "TEXT", "first");
        problem(patchValues(t, product, assign), 409);
        associate(t, attr, category, 1, false);
        ok(patchValues(t, product, assign), 200);
        problem(auth(t.actor()).queryParam("version", 2).delete(t.attribute(attr)), 409);
        try (var c = Hu010R2Database.inspect()) {
            exec(c, "UPDATE product SET status='ARCHIVED' WHERE tenant_id=? AND product_id=?", t.id(), product);
        }
        auth(t.actor()).queryParam("version", 2).delete(t.attribute(attr) + "/categories/" + category).then().statusCode(204);
        auth(t.actor()).queryParam("version", 3).delete(t.attribute(attr)).then().statusCode(204);
        problem(auth(t.actor()).get(t.attribute(attr)), 404);
        problem(auth(t.actor()).body("{\"version\":4}").post(t.attribute(attr) + "/reactivation"), 409);
        problem(auth(t.actor()).body("{\"code\":\"reserved\",\"name\":\"Still reserved\",\"type\":\"TEXT\"}")
                .post(t.attributes()), 409);
        assertEquals(1, count("SELECT count(*) FROM product_attribute_value WHERE tenant_id=? AND product_id=? AND ended_at IS NULL",
                t.id(), product));
        assertEquals(1, count("""
                SELECT count(*) FROM audit_event WHERE tenant_id=? AND entity_id=? AND action='ATTRIBUTE_DEFINITION_DELETED'
                  AND before_data->>'status'='ACTIVE' AND after_data->>'status'='DELETED'
                """, t.id(), attr));
        var page = ok(auth(t.actor()).queryParam("offset", 0).queryParam("limit", 1).get(t.attributes()), 200);
        assertEquals(0, page.path("items").size());
        problem(auth(t.actor()).queryParam("limit", 101).get(t.attributes()), 400);
    }

    @Test
    void distinctTenantPermissionsDoNotLeakExistenceOrGrantRolesAutomatically() throws Exception {
        Actor owner = actor(KeycloakRealmResource.MEMBER);
        Actor productOnly = actor(KeycloakRealmResource.OTHER);
        Actor createOnly = actor(KeycloakRealmResource.TENANT);
        Actor platform = actor(KeycloakRealmResource.ADMIN);
        Actor adminOnly = actor(KeycloakRealmResource.ONBOARD_TARGET);
        assertEquals(0, count("SELECT count(*) FROM role_permission WHERE permission_code LIKE 'ATTRIBUTE_%' AND role_id IN "
                + "(SELECT role_id FROM app_role WHERE code='TENANT_ADMIN')"));
        Tenant t = tenant(owner, ALL_PERMISSIONS);
        Tenant alien = tenant(owner, ALL_PERMISSIONS);
        UUID category = category(t, null, "ACTIVE");
        UUID product = product(t, category, "DRAFT");
        UUID otherCategory = category(alien, null, "ACTIVE");
        UUID otherProduct = product(alien, otherCategory, "DRAFT");
        UUID attr = definition(t, "same", "TEXT");
        UUID foreign = definition(alien, "same", "TEXT");
        associate(t, attr, category, 0, false);
        try (var c = Hu010R2Database.inspect()) {
            grant(c, t.id(), UUID.randomUUID(), productOnly, List.of("PRODUCT_READ", "PRODUCT_UPDATE"));
            grant(c, t.id(), UUID.randomUUID(), createOnly, List.of("ATTRIBUTE_CREATE"));
            c.setAutoCommit(false);
            grant(c, t.id(), UUID.randomUUID(), "TENANT_ADMIN", adminOnly, List.of("TENANT_READ", "TENANT_MANAGE", "USER_MANAGE"));
            c.commit();
        }
        var item = ok(auth(productOnly).get(t.productAttributes(product)), 200).at("/items/0");
        assertEquals(attr, id(item, "attributeId"));
        problem(auth(productOnly).get(t.attributes()), 404);
        problem(auth(productOnly).get(t.attribute(attr)), 404);
        var update = command(0);
        add(update, attr, "TEXT", "assigned");
        ok(auth(productOnly).body(update.toString()).patch(t.productAttributes(product)), 200);
        problem(auth(productOnly).body("{\"version\":1,\"name\":\"edited\"}").patch(t.attribute(attr)), 404);
        problem(auth(productOnly).get(alien.productAttributes(otherProduct)), 404);
        problem(auth(platform).get(t.attributes()), 404);
        problem(auth(adminOnly).get(t.attributes()), 404);
        var onlyCreate = new Tenant(t.id(), t.role(), createOnly);
        var created = create(onlyCreate, "unique", "TEXT", "same");
        problem(auth(createOnly).get(t.attribute(id(created, "definition", "id"))), 404);
        problem(auth(createOnly).queryParam("version", 0).delete(t.attribute(id(created, "definition", "id"))), 404);
        var patch = "{\"version\":99,\"name\":\"Hidden\"}";
        problem(auth(owner).body(patch).patch(t.attribute(foreign)), 404);
        problem(auth(owner).body(patch).patch(t.attribute(UUID.randomUUID())), 404);
        problem(association(t, attr, otherCategory, 99, true), 404);
        var cross = command(987);
        add(cross, foreign, "TEXT", "other");
        problem(patchValues(t, product, cross), 404);
        problem(patchValues(t, otherProduct, update), 404);
        assertEquals(0, count("SELECT count(*) FROM role_permission WHERE permission_code LIKE 'ATTRIBUTE_%' AND role_id IN "
                + "(SELECT role_id FROM app_role WHERE code='TENANT_ADMIN')"));
    }

    @Test
    void runtimeCanOnlyReadLiveStorageAndInvokePublicWriterSignatures() throws Exception {
        try (var c = Hu010R2Database.runtime()) {
            assertEquals(1, count(c, """
                    SELECT count(*) WHERE current_user='commercecore_runtime'
                    AND NOT pg_has_role(current_user,'commercecore_owner','MEMBER')
                    AND has_function_privilege(current_user,'public.hu010_write_values(uuid,uuid,bigint,jsonb)','EXECUTE')
                    """));
            for (String table : List.of("attribute_definition", "attribute_option", "category_attribute",
                    "product_attribute_value", "product_attribute_value_option", "hu010_r2_definition", "hu010_r2_option",
                    "hu010_r2_association", "hu010_r2_current_value", "hu010_r2_current_option")) {
                boolean projection = table.startsWith("hu010_r2_");
                assertEquals(projection ? 1 : 0,
                        count(c, "SELECT count(*) WHERE has_table_privilege(current_user, ?, 'SELECT')", "public." + table));
                if (!projection) {
                    assertEquals("42501", assertThrows(SQLException.class,
                            () -> exec(c, "SELECT * FROM public." + table)).getSQLState());
                }
                String rejectedDelete = assertThrows(SQLException.class,
                        () -> exec(c, "DELETE FROM public." + table + " WHERE false")).getSQLState();
                assertEquals(table.equals("hu010_r2_current_option") ? "55000" : "42501", rejectedDelete);
                assertEquals(0, count(c, """
                        SELECT count(*) WHERE has_table_privilege(current_user, ?, 'INSERT')
                        OR has_any_column_privilege(current_user, ?, 'UPDATE')
                        OR has_table_privilege(current_user, ?, 'DELETE')
                        """, "public." + table, "public." + table, "public." + table));
            }
            for (String table : List.of("attribute_definition_legacy", "product_attribute_value_legacy", "attribute_legacy_option_use")) {
                assertEquals("42501", assertThrows(SQLException.class,
                        () -> exec(c, "SELECT * FROM public." + table)).getSQLState());
            }
            assertEquals(0, count(c, """
                    SELECT count(*) FROM pg_namespace WHERE nspname='hu010_stage'
                    AND has_schema_privilege(current_user, oid, 'USAGE')
                    """));
            for (String signature : List.of("public.hu010_write_value(uuid,uuid,bigint,uuid,text,uuid[])",
                    "public.hu010_definition_for_write(uuid,uuid,bigint)",
                    "public.hu010_apply_value_changes(uuid,uuid,bigint,jsonb)")) {
                assertEquals(0, count(c, "SELECT count(*) WHERE has_function_privilege(current_user, ?, 'EXECUTE')", signature));
            }
        }
    }

    @Test
    void postgresAuditFailureAfterEarlierBatchEventRevertsHistoryAndProductCas() throws Exception {
        Tenant t = tenant(actor(KeycloakRealmResource.MEMBER), ALL_PERMISSIONS);
        UUID category = category(t, null, "ACTIVE");
        UUID product = product(t, category, "DRAFT");
        UUID a = definition(t, "audit-a", "TEXT");
        UUID b = definition(t, "audit-b", "TEXT");
        associate(t, a, category, 0, false);
        associate(t, b, category, 0, false);
        var initial = command(0);
        add(initial, a, "TEXT", "original");
        ok(patchValues(t, product, initial), 200);
        UUID before = id(items(t, product).get(a).path("current"), "revisionId");
        try (var fixture = Hu010R2Database.inspect()) {
            exec(fixture, """
                    ALTER TABLE audit_event ADD CONSTRAINT hu010_r2_fixture_audit_failure CHECK (
                        entity_id <> '%s'::uuid OR after_data->>'attributeId' IS DISTINCT FROM '%s') NOT VALID
                    """.formatted(product, b));
        }
        try {
            var combined = command(1);
            add(combined, a, "TEXT", "edited");
            add(combined, b, "TEXT", "must fail");
            problem(patchValues(t, product, combined), 500);
        } finally {
            try (var fixture = Hu010R2Database.inspect()) {
                exec(fixture, "ALTER TABLE audit_event DROP CONSTRAINT hu010_r2_fixture_audit_failure");
            }
        }
        assertEquals(1, count("SELECT version FROM product WHERE tenant_id=? AND product_id=?", t.id(), product));
        assertEquals(1, count("SELECT count(*) FROM product_attribute_value WHERE tenant_id=? AND product_id=?", t.id(), product));
        assertEquals(before, id(items(t, product).get(a).path("current"), "revisionId"));
        assertTrue(items(t, product).get(b).path("current").isNull());
        assertEquals(1, count("SELECT count(*) FROM audit_event WHERE tenant_id=? AND entity_id=?", t.id(), product));
        var valid = command(1);
        add(valid, a, "TEXT", "valid retry");
        assertEquals(2, ok(patchValues(t, product, valid), 200).path("version").asInt());
    }

    @Test
    void sameProductVersionAndDuplicateDefinitionEachHaveOneWinnerUnderCatalogLock() throws Exception {
        Tenant t = tenant(actor(KeycloakRealmResource.MEMBER), ALL_PERMISSIONS);
        UUID category = category(t, null, "ACTIVE");
        UUID product = product(t, category, "DRAFT");
        UUID attribute = definition(t, "serial", "TEXT");
        associate(t, attribute, category, 0, false);
        var first = command(0);
        var second = command(0);
        add(first, attribute, "TEXT", "first");
        add(second, attribute, "TEXT", "second");
        try (var holder = Hu010R2Database.inspect(); var pool = Executors.newVirtualThreadPerTaskExecutor()) {
            int blocker = lock(holder, t.id());
            var a = pool.submit(() -> patchValues(t, product, first));
            var b = pool.submit(() -> patchValues(t, product, second));
            try {
                waitBlocked(blocker, 2);
            } finally {
                holder.commit();
            }
            var ar = a.get(10, TimeUnit.SECONDS);
            var br = b.get(10, TimeUnit.SECONDS);
            assertEquals(Set.of(200, 409), Set.of(ar.statusCode(), br.statusCode()));
            problem(ar.statusCode() == 409 ? ar : br, 409);
            assertEquals(1, count("SELECT version FROM product WHERE tenant_id=? AND product_id=?", t.id(), product));
            assertEquals(1, count("SELECT count(*) FROM product_attribute_value WHERE tenant_id=? AND product_id=?", t.id(), product));
            assertEquals(1, count("SELECT count(*) FROM audit_event WHERE tenant_id=? AND entity_id=?", t.id(), product));
            blocker = lock(holder, t.id());
            var c = pool.submit(() -> auth(t.actor()).body("{\"code\":\"race\",\"type\":\"TEXT\",\"name\":\"First\"}")
                    .post(t.attributes()));
            var d = pool.submit(() -> auth(t.actor()).body("{\"code\":\"race\",\"type\":\"TEXT\",\"name\":\"Second\"}")
                    .post(t.attributes()));
            try {
                waitBlocked(blocker, 2);
            } finally {
                holder.commit();
            }
            var cr = c.get(10, TimeUnit.SECONDS);
            var dr = d.get(10, TimeUnit.SECONDS);
            assertEquals(Set.of(201, 409), Set.of(cr.statusCode(), dr.statusCode()));
            problem(cr.statusCode() == 409 ? cr : dr, 409);
            assertEquals(1, count("SELECT count(*) FROM attribute_definition WHERE tenant_id=? AND code='race'", t.id()));
        }
    }

    @Test
    void concurrentUsePreventsOptionDeletionAndPreservesTheHistoricalUse() throws Exception {
        Tenant t = tenant(actor(KeycloakRealmResource.MEMBER), ALL_PERMISSIONS);
        UUID category = category(t, null, "ACTIVE");
        UUID product = product(t, category, "DRAFT");
        UUID attribute = definition(t, "option-race", "SINGLE_SELECT");
        associate(t, attribute, category, 0, false);
        UUID option = option(t, attribute, 1, "Use");
        var command = command(0);
        add(command, attribute, "SINGLE_SELECT", option);
        try (var holder = Hu010R2Database.runtime(); var pool = Executors.newVirtualThreadPerTaskExecutor()) {
            int blocker = lock(holder, t.id());
            exec(holder, "SELECT * FROM public.hu010_write_values(?,?,0,CAST(? AS jsonb))", t.id(), product,
                    "[{\"attributeId\":\"" + attribute + "\",\"optionIds\":[\"" + option + "\"]}]");
            var deletion = pool.submit(() -> auth(t.actor()).queryParam("version", 2)
                    .delete(t.attribute(attribute) + "/options/" + option));
            try {
                waitBlocked(blocker, 1);
            } finally {
                holder.commit();
            }
            problem(deletion.get(10, TimeUnit.SECONDS), 409);
        }
        assertEquals(2, count("SELECT version FROM attribute_definition WHERE tenant_id=? AND attribute_id=?", t.id(), attribute));
        assertEquals(1, count("SELECT count(*) FROM product_attribute_value WHERE tenant_id=? AND single_option_id=?", t.id(), option));
        assertEquals(0, count("SELECT count(*) FROM audit_event WHERE tenant_id=? AND action='ATTRIBUTE_OPTION_DELETED'", t.id()));
    }

    @Test
    void revocationDuringWaitDeniesReauthorizationAndOtherTenantKeepsProgress() throws Exception {
        Actor actor = actor(KeycloakRealmResource.MEMBER);
        Tenant t = tenant(actor, ALL_PERMISSIONS);
        Tenant unrelated = tenant(actor, ALL_PERMISSIONS);
        UUID attribute = definition(t, "revocation", "TEXT");
        UUID other = definition(unrelated, "progress", "TEXT");
        final String update = "{\"version\":0,\"name\":\"Updated\"}";
        try (var holder = Hu010R2Database.inspect(); var pool = Executors.newVirtualThreadPerTaskExecutor()) {
            int blocker = lock(holder, t.id());
            var waiting = pool.submit(() -> auth(actor).body(update).patch(t.attribute(attribute)));
            try {
                waitBlocked(blocker, 1);
                assertEquals(200, pool.submit(() -> auth(actor).body(update).patch(unrelated.attribute(other)))
                        .get(2, TimeUnit.SECONDS).statusCode());
                try (var inspector = Hu010R2Database.inspect()) {
                    exec(inspector, "DELETE FROM role_permission WHERE tenant_id=? AND role_id=? AND permission_code='ATTRIBUTE_UPDATE'",
                            t.id(), t.role());
                }
                var denied = pool.submit(() -> auth(actor).body(update).patch(t.attribute(attribute)));
                problem(denied.get(2, TimeUnit.SECONDS), 404);
                try (var inspector = Hu010R2Database.inspect()) {
                    assertEquals(1, blocked(inspector, blocker));
                }
            } finally {
                holder.commit();
            }
            problem(waiting.get(10, TimeUnit.SECONDS), 404);
        }
        assertEquals(0, count("SELECT version FROM attribute_definition WHERE tenant_id=? AND attribute_id=?", t.id(), attribute));
        assertEquals(1, count("SELECT version FROM attribute_definition WHERE tenant_id=? AND attribute_id=?", unrelated.id(), other));
        assertEquals(0, count("SELECT count(*) FROM audit_event WHERE tenant_id=? AND action='ATTRIBUTE_DEFINITION_UPDATED'", t.id()));
    }

    private Tenant tenant(Actor actor, List<String> permissions) throws SQLException {
        UUID tenant = UUID.randomUUID();
        UUID role = UUID.randomUUID();
        try (var c = Hu010R2Database.inspect()) {
            c.setAutoCommit(false);
            exec(c, "INSERT INTO tenant(tenant_id,slug,legal_name,display_name) VALUES (?,?,'Fixture','Fixture')",
                    tenant, "attr-" + tenant);
            exec(c, "INSERT INTO tenant_catalog_settings(tenant_id) VALUES (?)", tenant);
            grant(c, tenant, role, actor, permissions);
            c.commit();
        }
        return new Tenant(tenant, role, actor);
    }

    private static void grant(Connection c, UUID tenant, UUID role, Actor actor, List<String> permissions) throws SQLException {
        grant(c, tenant, role, "FIXTURE_" + role, actor, permissions);
    }

    private static void grant(Connection c, UUID tenant, UUID role, String roleCode, Actor actor,
                              List<String> permissions) throws SQLException {
        UUID member = UUID.randomUUID();
        exec(c, "INSERT INTO app_role(tenant_id,role_id,code,name) VALUES (?,?,?,'Fixture')", tenant, role, roleCode);
        exec(c, "INSERT INTO tenant_membership(tenant_id,membership_id,user_id) VALUES (?,?,?)", tenant, member, actor.id());
        for (String permission : permissions) {
            exec(c, "INSERT INTO role_permission(tenant_id,role_id,permission_code) VALUES (?,?,?)", tenant, role, permission);
        }
        exec(c, "INSERT INTO membership_role(tenant_id,membership_id,role_id) VALUES (?,?,?)", tenant, member, role);
    }

    private JsonNode create(Tenant tenant, String code, String type, String name) throws Exception {
        return ok(auth(tenant.actor()).body(json.createObjectNode().put("code", code).put("type", type)
                .put("name", name).toString()).post(tenant.attributes()), 201);
    }

    private UUID definition(Tenant tenant, String code, String type) throws Exception {
        return id(create(tenant, code, type, code), "definition", "id");
    }

    private UUID option(Tenant t, UUID attribute, long version, String label) throws Exception {
        var response = auth(t.actor()).body(json.createObjectNode().put("version", version).put("label", label).toString())
                .post(t.attribute(attribute) + "/options");
        return id(ok(response, 201), "option", "id");
    }

    private long associate(Tenant t, UUID attribute, UUID category, long version, boolean required) throws Exception {
        return ok(association(t, attribute, category, version, required), 200).path("version").asLong();
    }

    private Response association(Tenant t, UUID attribute, UUID category, long version, boolean required) {
        return auth(t.actor()).body(json.createObjectNode().put("version", version).put("required", required).toString())
                .put(t.attribute(attribute) + "/categories/" + category);
    }

    private UUID category(Tenant t, UUID parent, String status) throws SQLException {
        UUID id = UUID.randomUUID();
        try (var c = Hu010R2Database.inspect()) {
            exec(c, "INSERT INTO category(tenant_id,category_id,code,name,status,parent_category_id) VALUES (?,?,?,?,?,?)",
                    t.id(), id, "C" + id.toString().replace("-", ""), "Fixture " + id, status, parent);
        }
        return id;
    }

    private UUID product(Tenant t, UUID category, String status) throws SQLException {
        UUID id = UUID.randomUUID();
        try (var c = Hu010R2Database.inspect()) {
            exec(c, "INSERT INTO product(tenant_id,product_id,category_id,sku,name,status) VALUES (?,?,?,?,'Fixture',?)",
                    t.id(), id, category, "P" + id.toString().replace("-", ""), status);
        }
        return id;
    }

    private ObjectNode command(long version) {
        var command = json.createObjectNode().put("expectedVersion", version);
        command.putArray("changes");
        return command;
    }

    private void add(ObjectNode command, UUID attribute, String type, Object value) {
        command.withArray("changes").addObject().put("attributeId", attribute.toString()).put("type", type)
                .set("value", json.valueToTree(value));
    }

    private Response patchValues(Tenant t, UUID product, ObjectNode body) {
        return auth(t.actor()).body(body.toString()).patch(t.productAttributes(product));
    }

    private Map<UUID, JsonNode> items(Tenant t, UUID product) throws Exception {
        var items = new LinkedHashMap<UUID, JsonNode>();
        for (JsonNode row : ok(auth(t.actor()).get(t.productAttributes(product)), 200).path("items")) {
            assertNull(items.put(id(row, "attributeId"), row), "Duplicate effective attribute");
        }
        return items;
    }

    private void problem(Response response, int status) throws Exception {
        var problem = ok(response, status);
        assertTrue(response.getContentType().startsWith("application/problem+json"));
        assertEquals(status, problem.path("status").asInt());
        assertFalse(problem.path("title").asText().isBlank());
        assertNotNull(UUID.fromString(problem.path("correlationId").asText()));
        assertFalse(response.asString().contains("hu010_"));
        assertFalse(response.asString().contains("SQLSTATE"));
    }

    private static void assertOpenApiRoutes(JsonNode openapi) {
        String attributes = "/api/v1/tenants/{tenantId}/attributes";
        String attribute = attributes + "/{attributeId}";
        String options = attribute + "/options";
        String option = options + "/{optionId}";
        String associations = attribute + "/categories";
        String association = associations + "/{categoryId}";
        String product = "/api/v1/tenants/{tenantId}/products/{productId}/attributes";
        var expected = List.of(
                new OperationContract(attributes, "get", "200", "DefinitionPage", null),
                new OperationContract(attributes, "post", "201", "DefinitionMutation", "CreateDefinition"),
                new OperationContract(attribute, "get", "200", "Definition", null),
                new OperationContract(attribute, "patch", "200", "DefinitionMutation", "EditDefinition"),
                new OperationContract(attribute, "delete", "204", null, null),
                new OperationContract(attribute + "/deactivation", "post", "200", "DefinitionMutation", "VersionRequest"),
                new OperationContract(attribute + "/reactivation", "post", "200", "DefinitionMutation", "VersionRequest"),
                new OperationContract(options, "get", "200", "OptionPage", null),
                new OperationContract(options, "post", "201", "OptionMutation", "CreateOption"),
                new OperationContract(option, "get", "200", "Option", null),
                new OperationContract(option, "patch", "200", "OptionMutation", "EditOption"),
                new OperationContract(option, "delete", "204", null, null),
                new OperationContract(option + "/deactivation", "post", "200", "OptionMutation", "VersionRequest"),
                new OperationContract(option + "/reactivation", "post", "200", "OptionMutation", "VersionRequest"),
                new OperationContract(associations, "get", "200", "AssociationPage", null),
                new OperationContract(association, "put", "200", "AssociationMutation", "AssociationRequest"),
                new OperationContract(association, "delete", "204", null, null),
                new OperationContract(product, "get", "200", "CharacteristicResponse", null),
                new OperationContract(product, "patch", "200", "ValueMutation", "ValueRequest"));

        for (OperationContract contract : expected) {
            String label = contract.method() + " " + contract.path();
            var operation = openapi.path("paths").path(contract.path()).path(contract.method());
            var responses = operation.path("responses");
            assertEquals(List.of(contract.status()), responses.properties().stream().map(Map.Entry::getKey)
                    .filter(code -> code.startsWith("2")).toList(), label);
            var success = responses.path(contract.status());
            if (contract.responseSchema() == null) {
                assertTrue(success.path("content").isMissingNode(), label);
                var version = operation.path("parameters").valueStream()
                        .filter(parameter -> "version".equals(parameter.path("name").asText())).findFirst().orElseThrow();
                assertEquals("query", version.path("in").asText(), label);
                assertTrue(version.path("required").asBoolean(), label);
                assertEquals("int64", version.at("/schema/format").asText(), label);
                assertEquals(0, version.at("/schema/minimum").asInt(-1), label);
            } else {
                var schema = success.at("/content/application~1json/schema");
                assertEquals("#/components/schemas/" + contract.responseSchema(), schema.path("$ref").asText(), label);
                referencedSchema(openapi, schema);
            }
            if (contract.requestSchema() != null) {
                var request = operation.path("requestBody");
                assertTrue(request.path("required").asBoolean(), label);
                var schema = request.at("/content/application~1json/schema");
                assertEquals("#/components/schemas/" + contract.requestSchema(), schema.path("$ref").asText(), label);
                assertEquals(BooleanNode.FALSE, referencedSchema(openapi, schema).path("additionalProperties"), label);
            }
        }
        assertEquals(2, openapi.at("/components/schemas/EditDefinition/minProperties").asInt());
        assertEquals(2, openapi.at("/components/schemas/EditOption/minProperties").asInt());
    }

    private static JsonNode responseSchema(JsonNode openapi, String path, String method, String status) {
        return referencedSchema(openapi, openapi.path("paths").path(path).path(method).path("responses").path(status)
                .at("/content/application~1json/schema"));
    }

    private static JsonNode referencedSchema(JsonNode openapi, JsonNode reference) {
        var pointer = reference.path("$ref").asText();
        assertTrue(pointer.startsWith("#/components/schemas/"), reference::toString);
        var schema = openapi.at(pointer.substring(1));
        assertTrue(schema.isObject(), pointer);
        return schema;
    }

    private static JsonNode nullableReference(JsonNode openapi, JsonNode schema) {
        if (schema.path("nullable").asBoolean()) return referencedSchema(openapi, schema);
        var alternatives = schema.path("anyOf");
        assertEquals(2, alternatives.size(), schema::toString);
        assertEquals(1, alternatives.valueStream().filter(item -> "null".equals(item.path("type").asText())).count());
        return referencedSchema(openapi, alternatives.valueStream().filter(item -> item.has("$ref"))
                .findFirst().orElseThrow());
    }

    private static void assertOpenApiValue(JsonNode schemas, String name, String type) {
        JsonNode variant = schemas.path("Hu010" + name + "Change");
        assertFalse(variant.isMissingNode(), () -> name + " missing in " + schemas.properties().stream()
                .map(Map.Entry::getKey).toList());
        assertEquals(BooleanNode.FALSE, variant.path("additionalProperties"), name);
        assertNullableType(variant.at("/properties/value"), type);
        assertRequired(variant, "value");
    }

    private static void assertRequired(JsonNode schema, String name) {
        assertTrue(schema.path("required").valueStream().anyMatch(key -> key.asText().equals(name)), name);
    }

    private static void assertNullableType(JsonNode value, String type) {
        if (value.path("type").isArray()) {
            var types = Set.copyOf(value.path("type").valueStream().map(JsonNode::asText).toList());
            assertEquals(Set.of(type, "null"), types);
        } else {
            assertEquals(type, value.path("type").asText(), value::toString);
            assertTrue(value.path("nullable").asBoolean(), value::toString);
        }
    }

    private record OperationContract(String path, String method, String status, String responseSchema, String requestSchema) {}

    private int count(String sql, Object... params) throws SQLException {
        try (var c = Hu010R2Database.inspect()) {
            return count(c, sql, params);
        }
    }

    private static int count(Connection c, String sql, Object... params) throws SQLException {
        try (var q = c.prepareStatement(sql)) {
            for (int i = 0; i < params.length; i++) q.setObject(i + 1, params[i]);
            try (var row = q.executeQuery()) {
                assertTrue(row.next());
                return row.getInt(1);
            }
        }
    }

    private static int lock(Connection holder, UUID tenant) throws SQLException {
        holder.setAutoCommit(false);
        exec(holder, "SELECT pg_advisory_xact_lock(hashtextextended('commercecore:catalog:category:' || ?,0))",
                tenant.toString());
        return count(holder, "SELECT pg_backend_pid()");
    }

    private static void waitBlocked(int blocker, int expected) throws Exception {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(2);
        try (var c = Hu010R2Database.inspect()) {
            do {
                if (blocked(c, blocker) == expected) return;
                Thread.sleep(10);
            } while (System.nanoTime() < deadline);
            fail("Expected " + expected + " PostgreSQL sessions blocked on the Catalog advisory lock; observed "
                    + blocked(c, blocker));
        }
    }

    private static int blocked(Connection c, int blocker) throws SQLException {
        return count(c, """
                SELECT count(*) FROM pg_locks WHERE locktype='advisory' AND NOT granted AND ?=ANY(pg_blocking_pids(pid))
                """, blocker);
    }

    private Actor actor(String username) throws Exception {
        String credentials = "grant_type=password&client_id=commercecore-api&username=" + encode(username)
                + "&password=" + encode(KeycloakRealmResource.PASSWORD);
        var request = HttpRequest.newBuilder(URI.create(issuer + "/protocol/openid-connect/token"))
                .header("Content-Type", "application/x-www-form-urlencoded")
                .POST(HttpRequest.BodyPublishers.ofString(credentials)).build();
        var result = HttpClient.newHttpClient().send(request, HttpResponse.BodyHandlers.ofString());
        assertEquals(200, result.statusCode());
        String token = json.readTree(result.body()).path("access_token").asText();
        var response = auth(token).get("/test-only-platform-authorization/account");
        assertEquals(200, response.statusCode());
        return new Actor(UUID.fromString(response.asString()), token);
    }

    private static String encode(String value) { return URLEncoder.encode(value, StandardCharsets.UTF_8); }

    private static RequestSpecification auth(Actor actor) { return auth(actor.token()); }

    private static RequestSpecification auth(String token) {
        return given().auth().oauth2(token).contentType("application/json");
    }

    private JsonNode ok(Response response, int status) throws Exception {
        assertEquals(status, response.statusCode(), response::asString);
        return json.readTree(response.asString());
    }

    private static UUID id(JsonNode node, String field) { return UUID.fromString(node.path(field).asText()); }

    private static UUID id(JsonNode node, String parent, String field) { return id(node.path(parent), field); }

    private static void exec(Connection c, String sql, Object... args) throws SQLException {
        try (var q = c.prepareStatement(sql)) {
            for (int i = 0; i < args.length; i++) q.setObject(i + 1, args[i]);
            q.execute();
        }
    }

    record Actor(UUID id, String token) {}

    record Tenant(UUID id, UUID role, Actor actor) {
        String path() { return "/api/v1/tenants/" + id; }
        String attributes() { return path() + "/attributes"; }
        String attribute(UUID attribute) { return attributes() + "/" + attribute; }
        String productAttributes(UUID product) { return path() + "/products/" + product + "/attributes"; }
    }
}

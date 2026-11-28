package com.commercecore.diaz.identity;

import com.commercecore.diaz.audit.application.AuditEventWriter;
import com.commercecore.diaz.audit.application.AuditOrigin;
import com.commercecore.diaz.audit.application.ProductCommercialHistoryQuery;
import com.commercecore.diaz.audit.infrastructure.http.AuditAddressFixture;
import com.commercecore.diaz.audit.support.P1AuditDatabaseResource;
import com.commercecore.diaz.audit.support.P1AuditFixtures;
import com.commercecore.diaz.audit.support.P1AuditTestProfile;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.quarkus.narayana.jta.QuarkusTransaction;
import io.quarkus.test.common.QuarkusTestResource;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.junit.TestProfile;
import io.restassured.specification.RequestSpecification;
import jakarta.inject.Inject;
import jakarta.transaction.TransactionRequiredException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.sql.SQLException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import javax.sql.DataSource;
import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.junit.jupiter.api.Test;

import static io.restassured.RestAssured.given;
import static org.junit.jupiter.api.Assertions.*;

@QuarkusTest
@TestProfile(P1AuditTestProfile.class)
@QuarkusTestResource(value = P1AuditDatabaseResource.class, restrictToAnnotatedClass = true)
@QuarkusTestResource(value = KeycloakRealmResource.class, restrictToAnnotatedClass = true)
class P1CentralAuditHttpTest {
    @ConfigProperty(name = "quarkus.oidc.auth-server-url") String issuer;
    @Inject P1AuditFixtures fixtures;
    @Inject DataSource runtime;
    @Inject AuditEventWriter writer;
    @Inject AuditAddressFixture addressFixture;
    @Inject ProductCommercialHistoryQuery history;
    @Inject ObjectMapper json;

    @Test
    void catalogAndIdentityRecordersUseVerifiedContextAndRealRuntimeGrants() throws Exception {
        String operator = token(KeycloakRealmResource.MEMBER);
        UUID actor = provision(operator);
        UUID tenant = tenant();
        membership(tenant, actor, true, List.of("CATEGORY_CREATE", "CATEGORY_UPDATE", "PRODUCT_CREATE", "PRODUCT_UPDATE",
                "PRODUCT_PRICE_UPDATE", "PRODUCT_PRICE_TIER_READ", "PRODUCT_COST_UPDATE", "PRODUCT_COST_READ",
                "CATALOG_SETTINGS_UPDATE", "PURCHASE_EXCHANGE_RATE_UPDATE"));

        UUID target = provision(token(KeycloakRealmResource.OTHER));
        UUID invited = UUID.fromString(auth(operator).body(Map.of("accountId", target))
                .post(path(tenant) + "/memberships").then().statusCode(201).extract().path("membershipId"));
        var invite = event(invited, "MEMBERSHIP_INVITED");
        assertContext(invite, tenant, actor, "identity", "TENANT_PERMISSION", "USER_MANAGE");
        assertEquals(target.toString(), invite.after().path("relatedEntityId").asText());
        auth(token(KeycloakRealmResource.OTHER)).post(path(tenant) + "/memberships/" + invited + "/acceptance")
                .then().statusCode(200);
        assertContext(event(invited, "MEMBERSHIP_ACTIVATED"), tenant, target, "identity", "OWN_MEMBERSHIP", null);

        String spoof = "203.0.113.17";
        Instant before = Instant.now();
        UUID category = UUID.fromString(auth(operator).header("X-Forwarded-For", spoof)
                .header("CF-Connecting-IP", spoof).header("X-Correlation-ID", "client-chosen")
                .body(Map.of("code", "CAT", "name", "Categoría", "description", "Ficha pública"))
                .post(path(tenant) + "/categories").then().statusCode(201).extract().path("categoryId"));
        var added = event(category, "CATEGORY_CREATED");
        assertContext(added, tenant, actor, "catalog", "TENANT_PERMISSION", "CATEGORY_CREATE");
        assertEquals("127.0.0.1", added.ip());
        assertFalse(added.time().toInstant().isBefore(before.minusMillis(1)));
        assertFalse(added.time().toInstant().isAfter(Instant.now()));
        assertNotEquals("client-chosen", added.correlation().toString());
        assertEquals("Categoría", added.after().path("name").asText());
        auth(operator).body(Map.of("version", 0, "name", "Nueva categoría")).patch(path(tenant) + "/categories/" + category)
                .then().statusCode(200);
        assertEquals("Categoría", event(category, "CATEGORY_UPDATED").before().path("name").asText());

        String syntheticJwt = "eyJhbGciOiJIUzI1NiJ9.eyJleGFtcGxlIjp0cnVlfQ.synthetic-signature";
        UUID product = UUID.fromString(auth(operator)
                .body(Map.of("categoryId", category, "baseUnit", "UNIT", "sku", "P1-AUDIT", "name", "Producto",
                        "description", "Ficha password=\"clave de prueba\" con " + syntheticJwt))
                .post(path(tenant) + "/products").then().statusCode(201).extract().path("productId"));
        var created = event(product, "PRODUCT_CREATED");
        assertContext(created, tenant, actor, "catalog", "TENANT_PERMISSION", "PRODUCT_CREATE");
        assertTrue(created.after().path("description").asText().contains("[REDACTED]"));
        assertFalse(created.after().toString().contains(syntheticJwt));
        assertFalse(created.after().toString().contains("clave de prueba"));
        assertFalse(created.after().toString().contains(operator));
        assertFalse(created.context().toString().contains(operator));

        String prices = path(tenant) + "/products/" + product + "/prices";
        auth(operator).body("{\"version\":0,\"retailPrice\":17.50,\"tiers\":[{\"minimumQuantity\":2,\"unitPrice\":16.50}]}")
                .put(prices + "/sale").then().statusCode(204);
        auth(operator).body("{\"version\":1,\"cost\":7.25}").put(prices + "/cost").then().statusCode(204);
        var sale = event(product, "PRODUCT_SALE_PRICES_UPDATED");
        var cost = event(product, "PRODUCT_COST_UPDATED");
        assertContext(sale, tenant, actor, "catalog", "TENANT_PERMISSION", "PRODUCT_PRICE_UPDATE");
        assertContext(cost, tenant, actor, "catalog", "TENANT_PERMISSION", "PRODUCT_COST_UPDATE");
        assertEquals(17.50, sale.after().path("retailPrice").asDouble());
        assertEquals(7.25, cost.after().path("cost").asDouble());
        assertNotEquals(sale.correlation(), cost.correlation());
        assertTrue(QuarkusTransaction.requiringNew().call(() -> history.hasPriceHistory(tenant, product)));
        assertFalse(QuarkusTransaction.requiringNew().call(() -> history.hasPriceHistory(UUID.randomUUID(), product)));

        var settings = auth(operator).body("{\"version\":0,\"maxBatchPublish\":27,\"reason\":\"Nueva política\"}")
                .patch(path(tenant) + "/catalog-settings").then().statusCode(200).extract();
        var changed = event(tenant, "CATALOG_SETTINGS_UPDATED");
        assertContext(changed, tenant, actor, "catalog", "TENANT_PERMISSION", "CATALOG_SETTINGS_UPDATE");
        assertEquals(settings.path("correlationId"), changed.correlation().toString());
        assertEquals(100, changed.before().path("maxBatchPublish").asInt());
        assertEquals(27, changed.after().path("maxBatchPublish").asInt());
        assertEquals("Nueva política", changed.after().path("reason").asText());

        try (var connection = runtime.getConnection(); var sql = connection.createStatement()) {
            try (var row = sql.executeQuery("SELECT current_user")) {
                assertTrue(row.next());
                assertEquals("commercecore_runtime", row.getString(1));
            }
            assertEquals("42501", assertThrows(SQLException.class,
                    () -> sql.executeQuery("SELECT before_data FROM audit_event")).getSQLState());
        }
    }

    @Test
    void platformAuthorizationHasTenantResourceScopeWithoutPretendingToBeAMember() throws Exception {
        String platform = token(KeycloakRealmResource.ADMIN);
        UUID actor = provision(platform);
        UUID tenant = tenant();
        UUID target = provision(token(KeycloakRealmResource.ONBOARD_TARGET));
        UUID member = membership(tenant, target, false, List.of());
        auth(platform).put("/api/v1/platform/tenants/" + tenant + "/administrators/" + member)
                .then().statusCode(204);
        assertContext(event(member, "ROLE_ASSIGNED"), tenant, actor, "identity", "PLATFORM", "PLATFORM_SUPER_ADMIN");
        assertEquals(0, count("SELECT count(*) FROM tenant_membership WHERE tenant_id=? AND user_id=?", tenant, actor));
        assertEquals(1, count("""
                SELECT count(*) FROM membership_role mr JOIN app_role r USING (tenant_id,role_id)
                WHERE mr.tenant_id=? AND mr.membership_id=? AND r.code='TENANT_ADMIN'
                """, tenant, member));
    }

    @Test
    void writerEnforcesContextMandatoryTransactionIpLiteralAndSecretRedaction() throws Exception {
        UUID id = UUID.randomUUID();
        var origin = AuditOrigin.system(AuditOrigin.Module.PLATFORM);
        var system = new AuditEventWriter.Event(null, null, origin, "SYSTEM_TASK", id, "SYSTEM_TASK_COMPLETED",
                null, json.readTree("{\"nested\":{\"apiKey\":\"unpublished-secret-fixture\",\"label\":\"kept\"}}"), null);
        RuntimeException failure = assertThrows(RuntimeException.class, () -> writer.write(system));
        assertInstanceOf(TransactionRequiredException.class, failure.getCause());
        assertEquals(0, count("SELECT count(*) FROM audit_event WHERE entity_id=?", id));
        assertThrows(IllegalArgumentException.class, () -> new AuditEventWriter.Event(
                null, UUID.randomUUID(), origin, "SYSTEM_TASK", id, "INVALID", null, null, null));
        assertThrows(IllegalArgumentException.class, () -> new AuditEventWriter.Event(null, UUID.randomUUID(),
                AuditOrigin.tenant(AuditOrigin.Module.CATALOG, "PRODUCT_CREATE"), "PRODUCT", id,
                "PRODUCT_CREATED", null, null, null));
        assertThrows(IllegalArgumentException.class, () -> new AuditEventWriter.Event(null, null,
                AuditOrigin.platform(AuditOrigin.Module.PLATFORM), "SYSTEM_TASK", id, "INVALID", null, null, null));

        addressFixture.writeFromLiteral("2001:db8::a", system);
        var recorded = event(id, "SYSTEM_TASK_COMPLETED");
        assertNull(recorded.tenant());
        assertNull(recorded.actor());
        assertEquals("SYSTEM", recorded.context().path("actorKind").asText());
        assertEquals("GLOBAL", recorded.context().path("scope").asText());
        assertEquals("platform", recorded.module());
        assertEquals("2001:db8::a", recorded.ip());
        assertEquals("[REDACTED]", recorded.after().path("nested").path("apiKey").asText());
        assertEquals("kept", recorded.after().path("nested").path("label").asText());

        for (String invalid : List.of("127.0.0.1:80", "198.51.100.3/24", "localhost", "[::1]:443", "fe80::1%1")) {
            UUID absent = UUID.randomUUID();
            addressFixture.writeFromLiteral(invalid, new AuditEventWriter.Event(null, null, origin,
                    "SYSTEM_TASK", absent, "SYSTEM_TASK_COMPLETED", null, null, null));
            assertNull(event(absent, "SYSTEM_TASK_COMPLETED").ip());
        }
        UUID noHttp = UUID.randomUUID();
        QuarkusTransaction.requiringNew().run(() -> writer.write(new AuditEventWriter.Event(null, null, origin,
                "SYSTEM_TASK", noHttp, "SYSTEM_TASK_COMPLETED", null, null, null)));
        assertNull(event(noHttp, "SYSTEM_TASK_COMPLETED").ip());
    }

    @Test
    void authorizedOnboardingSucceedsWhileDirectAccountLockRemainsDenied() throws Exception {
        String platform = token(KeycloakRealmResource.ADMIN);
        UUID actor = provision(platform);
        UUID target = provision(token(KeycloakRealmResource.ONBOARD_TARGET));
        try (var connection = runtime.getConnection(); var sql = connection.prepareStatement(
                "SELECT user_id FROM user_account WHERE user_id IN (?,?) ORDER BY user_id FOR UPDATE")) {
            sql.setObject(1, actor);
            sql.setObject(2, target);
            assertEquals("42501", assertThrows(SQLException.class, sql::executeQuery).getSQLState());
        }
        String slug = "allowed-onboarding-" + UUID.randomUUID();
        var request = onboarding(slug, target);
        Instant start = Instant.now();
        var created = auth(platform).body(request).post("/api/v1/platform/tenants").then().statusCode(201).extract();
        UUID tenant = UUID.fromString(created.path("tenantId"));
        UUID member = UUID.fromString(created.path("initialMembershipId"));
        assertEquals(slug, created.path("slug"));
        assertOnboarding(tenant, slug, member, actor, target, start);
        auth(platform).body(request).post("/api/v1/platform/tenants").then().statusCode(409);
        assertEquals(1, count("SELECT count(*) FROM tenant WHERE slug=?", slug));
        assertEquals(4, count("SELECT count(*) FROM audit_event WHERE tenant_id=?", tenant));
        assertEquals("commercecore_runtime", valueFromFixture(
                "SELECT pg_get_userbyid(grantee)::text FROM pg_proc p CROSS JOIN LATERAL aclexplode(p.proacl) "
                + "WHERE p.oid='public.identity_lock_accounts(uuid,uuid)'::regprocedure AND pg_get_userbyid(grantee)='commercecore_runtime'"));
    }

    @Test
    void onboardingRechecksEligibilityAfterWaitingOnAnAccountUpdate() throws Exception {
        String platform = token(KeycloakRealmResource.ADMIN);
        UUID actor = provision(platform);
        String member = token(KeycloakRealmResource.ONBOARD_TARGET);
        UUID target = provision(member);
        var tables = onboardingCounts();
        String unauthorizedSlug = "denied-onboarding-" + UUID.randomUUID();
        auth(member).body(onboarding(unauthorizedSlug, target)).post("/api/v1/platform/tenants")
                .then().statusCode(403);
        auth(platform).body(onboarding(unauthorizedSlug, UUID.randomUUID())).post("/api/v1/platform/tenants")
                .then().statusCode(403);

        var executor = Executors.newSingleThreadExecutor();
        try (var fixture = fixtures.open()) {
            fixture.setAutoCommit(false);
            int blocker;
            try (var sql = fixture.createStatement(); var result = sql.executeQuery("SELECT pg_backend_pid()")) {
                assertTrue(result.next());
                blocker = result.getInt(1);
            }
            execute(fixture, "UPDATE user_account SET status='DISABLED' WHERE user_id=?", target);
            String slug = "revalidate-onboarding-" + UUID.randomUUID();
            var waiter = executor.submit(() -> auth(platform).body(onboarding(slug, target))
                    .post("/api/v1/platform/tenants").statusCode());
            long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(8);
            boolean observed = false;
            do {
                observed = count("""
                        SELECT count(*) FROM pg_locks WHERE NOT granted AND ? = ANY(pg_blocking_pids(pid))
                        """, blocker) > 0;
                if (!observed) Thread.sleep(25);
            } while (!observed && !waiter.isDone() && System.nanoTime() < deadline);
            assertTrue(observed, "Authorized onboarding must wait on the target account row");
            assertFalse(waiter.isDone());
            fixture.commit();
            assertEquals(403, waiter.get(15, TimeUnit.SECONDS));
            assertEquals("DISABLED", valueFromFixture("SELECT status FROM user_account WHERE user_id=?", target));
            assertEquals("ACTIVE", valueFromFixture("SELECT status FROM user_account WHERE user_id=?", actor));
            assertEquals(tables, onboardingCounts());
        } finally {
            executor.shutdownNow();
            execute("UPDATE user_account SET status='ACTIVE' WHERE user_id=?", target);
        }
    }

    @Test
    void lateAuditFailureRollsBackAllOnboardingWritesAndTheSameRequestCanSucceed() throws Exception {
        String platform = token(KeycloakRealmResource.ADMIN);
        UUID actor = provision(platform);
        UUID target = provision(token(KeycloakRealmResource.ONBOARD_TARGET));
        String slug = "rollback-onboarding-" + UUID.randomUUID();
        var before = onboardingCounts();
        String actorBefore = valueFromFixture("SELECT to_jsonb(u)::text FROM user_account u WHERE user_id=?", actor);
        String targetBefore = valueFromFixture("SELECT to_jsonb(u)::text FROM user_account u WHERE user_id=?", target);
        // The final event is inserted after three prior events and all the business writes.
        execute("""
                ALTER TABLE audit_event ADD CONSTRAINT p12_r1_reject_last_onboarding_audit
                CHECK (actor_user_id IS DISTINCT FROM '%s' OR action <> 'TENANT_CREATED') NOT VALID
                """.formatted(actor));
        try {
            auth(platform).body(onboarding(slug, target)).post("/api/v1/platform/tenants")
                    .then().statusCode(500);
            assertEquals(0, count("SELECT count(*) FROM tenant WHERE slug=?", slug));
            assertEquals(before, onboardingCounts(), "All business writes and the prior success audits must roll back");
            assertEquals(actorBefore, valueFromFixture("SELECT to_jsonb(u)::text FROM user_account u WHERE user_id=?", actor));
            assertEquals(targetBefore, valueFromFixture("SELECT to_jsonb(u)::text FROM user_account u WHERE user_id=?", target));
        } finally {
            execute("ALTER TABLE audit_event DROP CONSTRAINT p12_r1_reject_last_onboarding_audit");
        }
        Instant start = Instant.now();
        var created = auth(platform).body(onboarding(slug, target))
                .post("/api/v1/platform/tenants").then().statusCode(201).extract();
        assertOnboarding(UUID.fromString(created.path("tenantId")), slug,
                UUID.fromString(created.path("initialMembershipId")), actor, target, start);
    }

    private static Map<String, ?> onboarding(String slug, UUID target) {
        return Map.of("slug", slug, "legalName", "Fixture", "displayName", "Fixture",
                "timeZone", "America/Lima", "initialAdministratorAccountId", target, "commercialProfiles", List.of(),
                "maxBatchPublish", 27);
    }

    private List<Integer> onboardingCounts() throws SQLException {
        return List.of(count("SELECT count(*) FROM tenant"), count("SELECT count(*) FROM tenant_catalog_settings"),
                count("SELECT count(*) FROM app_role"), count("SELECT count(*) FROM role_permission"),
                count("SELECT count(*) FROM tenant_membership"), count("SELECT count(*) FROM membership_role"),
                count("SELECT count(*) FROM audit_event"));
    }

    private void assertOnboarding(UUID tenant, String slug, UUID member, UUID actor, UUID target, Instant start)
            throws Exception {
        assertEquals(1, count("SELECT count(*) FROM tenant WHERE tenant_id=? AND slug=? AND status='ACTIVE'", tenant, slug));
        assertEquals(1, count("SELECT count(*) FROM tenant_catalog_settings WHERE tenant_id=? AND max_batch_publish=27", tenant));
        assertEquals(1, count("SELECT count(*) FROM tenant_membership WHERE tenant_id=? AND membership_id=? AND user_id=? AND status='ACTIVE'",
                tenant, member, target));
        assertEquals(1, count("SELECT count(*) FROM app_role WHERE tenant_id=?", tenant));
        assertEquals(1, count("""
                SELECT count(*) FROM membership_role mr JOIN app_role r USING (tenant_id,role_id)
                WHERE mr.tenant_id=? AND mr.membership_id=? AND r.code='TENANT_ADMIN'
                """, tenant, member));
        assertEquals("TENANT_MANAGE,TENANT_READ,USER_MANAGE", valueFromFixture("""
                SELECT string_agg(permission_code, ',' ORDER BY permission_code)
                FROM role_permission WHERE tenant_id=?
                """, tenant));
        UUID role = UUID.fromString(valueFromFixture("SELECT role_id::text FROM app_role WHERE tenant_id=?", tenant));
        var audits = List.of(event(role, "ROLE_CREATED"), event(member, "MEMBERSHIP_BOOTSTRAPPED"),
                event(member, "ROLE_ASSIGNED"), event(tenant, "TENANT_CREATED"));
        assertEquals(4, count("SELECT count(*) FROM audit_event WHERE tenant_id=?", tenant));
        assertEquals(role.toString(), audits.get(2).after().path("relatedEntityId").asText());
        assertEquals(target.toString(), audits.get(1).after().path("relatedEntityId").asText());
        for (var audit : audits) {
            assertContext(audit, tenant, actor, "onboarding", "PLATFORM", "PLATFORM_SUPER_ADMIN");
            assertEquals(audits.getFirst().correlation(), audit.correlation());
            assertFalse(audit.time().toInstant().isBefore(start.minusMillis(1)));
            assertFalse(audit.time().toInstant().isAfter(Instant.now()));
        }
    }

    private String valueFromFixture(String sql, Object... args) throws SQLException {
        try (var connection = fixtures.open(); var query = connection.prepareStatement(sql)) {
            for (int i = 0; i < args.length; i++) query.setObject(i + 1, args[i]);
            try (var result = query.executeQuery()) {
                assertTrue(result.next());
                String value = result.getString(1);
                assertFalse(result.next());
                return value;
            }
        }
    }

    private UUID tenant() throws SQLException {
        UUID tenant = UUID.randomUUID();
        execute("INSERT INTO tenant(tenant_id,slug,legal_name,display_name) VALUES (?,?,'P1.2','P1.2')",
                tenant, "audit-" + tenant);
        execute("INSERT INTO tenant_catalog_settings(tenant_id) VALUES (?)", tenant);
        try (var connection = fixtures.open()) {
            connection.setAutoCommit(false);
            UUID administrator = UUID.randomUUID();
            execute(connection, "INSERT INTO app_role(tenant_id,role_id,code,name) VALUES (?,?,'TENANT_ADMIN','TENANT_ADMIN')",
                    tenant, administrator);
            for (String permission : List.of("TENANT_READ", "TENANT_MANAGE", "USER_MANAGE")) {
                execute(connection, "INSERT INTO role_permission(tenant_id,role_id,permission_code) VALUES (?,?,?)",
                        tenant, administrator, permission);
            }
            connection.commit();
        }
        return tenant;
    }

    private UUID membership(UUID tenant, UUID actor, boolean admin, List<String> permissions) throws SQLException {
        UUID member = UUID.randomUUID();
        execute("INSERT INTO tenant_membership(tenant_id,membership_id,user_id) VALUES (?,?,?)", tenant, member, actor);
        if (admin) execute("""
                INSERT INTO membership_role(tenant_id,membership_id,role_id)
                SELECT tenant_id,?,role_id FROM app_role WHERE tenant_id=? AND code='TENANT_ADMIN'
                """, member, tenant);
        if (!permissions.isEmpty()) {
            UUID role = UUID.randomUUID();
            execute("INSERT INTO app_role(tenant_id,role_id,code,name) VALUES (?,?,'AUDIT_FIXTURE','Audit fixture')", tenant, role);
            for (String p : permissions) execute("INSERT INTO role_permission(tenant_id,role_id,permission_code) VALUES (?,?,?)",
                    tenant, role, p);
            execute("INSERT INTO membership_role(tenant_id,membership_id,role_id) VALUES (?,?,?)", tenant, member, role);
        }
        return member;
    }

    private AuditRow event(UUID entity, String action) throws Exception {
        try (var c = fixtures.open(); var q = c.prepareStatement("""
                SELECT tenant_id,actor_user_id,source_module,outcome,actor_context::text,host(source_ip),
                       correlation_id,occurred_at,before_data::text,after_data::text
                FROM audit_event WHERE entity_id=? AND action=?
                """)) {
            q.setObject(1, entity);
            q.setString(2, action);
            try (var row = q.executeQuery()) {
                assertTrue(row.next(), "Missing audit for " + action);
                assertEquals("SUCCESS", row.getString(4));
                var event = new AuditRow(row.getObject(1, UUID.class), row.getObject(2, UUID.class),
                        row.getString(3), json.readTree(row.getString(5)), row.getString(6),
                        UUID.fromString(row.getString(7)), row.getObject(8, OffsetDateTime.class),
                        readJson(row.getString(9)), readJson(row.getString(10)));
                assertFalse(row.next(), "Duplicate audit for " + action);
                return event;
            }
        }
    }

    private JsonNode readJson(String value) throws Exception {
        return value == null ? null : json.readTree(value);
    }

    private static void assertContext(AuditRow row, UUID tenant, UUID actor, String module, String authority, String permission) {
        assertEquals(tenant, row.tenant());
        assertEquals(actor, row.actor());
        assertEquals(module, row.module());
        assertEquals(1, row.context().path("schemaVersion").asInt());
        assertEquals("HUMAN", row.context().path("actorKind").asText());
        assertEquals("TENANT", row.context().path("scope").asText());
        assertEquals(authority, row.context().path("authority").asText());
        assertEquals(permission, row.context().path("permission").asText(null));
    }

    private int count(String sql, Object... args) throws SQLException {
        try (var c = fixtures.open(); var q = c.prepareStatement(sql)) {
            for (int i = 0; i < args.length; i++) q.setObject(i + 1, args[i]);
            try (var result = q.executeQuery()) {
                assertTrue(result.next());
                return result.getInt(1);
            }
        }
    }

    private void execute(String sql, Object... args) throws SQLException {
        try (var c = fixtures.open()) {
            execute(c, sql, args);
        }
    }

    private static void execute(java.sql.Connection c, String sql, Object... args) throws SQLException {
        try (var q = c.prepareStatement(sql)) {
            for (int i = 0; i < args.length; i++) q.setObject(i + 1, args[i]);
            q.executeUpdate();
        }
    }

    private UUID provision(String token) {
        return UUID.fromString(auth(token).get("/test-only-platform-authorization/account").then()
                .statusCode(200).extract().asString());
    }

    private String token(String user) throws Exception {
        String body = "grant_type=password&client_id=commercecore-api&username=" + encode(user)
                + "&password=" + encode(KeycloakRealmResource.PASSWORD);
        var request = HttpRequest.newBuilder(URI.create(issuer + "/protocol/openid-connect/token"))
                .header("Content-Type", "application/x-www-form-urlencoded")
                .POST(HttpRequest.BodyPublishers.ofString(body)).build();
        var response = HttpClient.newHttpClient().send(request, HttpResponse.BodyHandlers.ofString());
        assertEquals(200, response.statusCode());
        return json.readTree(response.body()).path("access_token").asText();
    }

    private static String encode(String value) { return URLEncoder.encode(value, StandardCharsets.UTF_8); }
    private static String path(UUID tenant) { return "/api/v1/tenants/" + tenant; }

    private static RequestSpecification auth(String token) {
        return given().auth().oauth2(token).contentType("application/json");
    }

    private record AuditRow(UUID tenant, UUID actor, String module, JsonNode context, String ip,
                            UUID correlation, OffsetDateTime time, JsonNode before, JsonNode after) {}
}

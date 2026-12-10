package com.commercecore.diaz.identity;

import com.commercecore.diaz.audit.support.P1AuditDatabaseResource;
import com.commercecore.diaz.audit.support.P1AuditFixtures;
import com.commercecore.diaz.audit.support.P1AuditTestProfile;
import com.commercecore.diaz.platform.database.ReadOnlySnapshot;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.quarkus.test.common.QuarkusTestResource;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.junit.TestProfile;
import io.restassured.response.Response;
import jakarta.inject.Inject;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.Duration;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import javax.sql.DataSource;
import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.junit.jupiter.api.Test;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.is;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

@QuarkusTest
@TestProfile(P1AuditTestProfile.class)
@QuarkusTestResource(value = P1AuditDatabaseResource.class, restrictToAnnotatedClass = true)
@QuarkusTestResource(value = KeycloakRealmResource.class, restrictToAnnotatedClass = true)
class AccountTenantDiscoveryHttpTest {
    private static final String PATH = "/api/v1/accounts/me/tenants";
    private static final String PROVISIONING = "/api/v1/accounts/me/provisioning";

    @ConfigProperty(name = "quarkus.oidc.auth-server-url")
    String issuer;
    @Inject P1AuditFixtures fixtures;
    @Inject DataSource runtime;
    @Inject ReadOnlySnapshot snapshot;

    @Test
    void appliesAuthenticationAndAccountPrecedenceWithoutChangingProvisioning() throws Exception {
        String invalid = PATH + "?offset=secret-marker&limit=0";
        given().get(invalid).then().statusCode(401).header("WWW-Authenticate", containsString("Bearer"));
        given().auth().oauth2("invalid-token").get(invalid).then().statusCode(401)
                .header("WWW-Authenticate", containsString("Bearer"));
        String caller = token(KeycloakRealmResource.PROVISION_ONLY);
        long before = count("SELECT count(*) FROM user_account");
        assertProblem(get(caller, invalid), 403);
        assertEquals(before, count("SELECT count(*) FROM user_account"));

        UUID account = provision(caller);
        change("UPDATE user_account SET status='DISABLED' WHERE user_id=?", account);
        assertProblem(get(caller, invalid), 403);
        assertEquals(account, provision(caller));
        assertEquals(1, count("SELECT count(*) FROM user_account WHERE user_id=? AND status='DISABLED'", account));
        assertEquals(0, count("SELECT count(*) FROM tenant_membership WHERE user_id=?", account));
        change("UPDATE user_account SET status='ACTIVE' WHERE user_id=?", account);
        assertProblem(get(caller, invalid), 400);
        get(caller, PATH).then().statusCode(200).body("items.size()", is(0)).body("hasNext", is(false));

        String platform = token(KeycloakRealmResource.ADMIN);
        provision(platform);
        get(platform, PATH).then().statusCode(200).body("items.size()", is(0));
    }

    @Test
    void filtersBeforePagingAndOrdersByApprovedUnicodeKeyAndUuid() throws Exception {
        String caller = token(KeycloakRealmResource.TENANT);
        UUID account = provision(caller);
        UUID other = provision(token(KeycloakRealmResource.OTHER));
        UUID firstTie = UUID.fromString("10000000-0000-0000-0000-000000000001");
        UUID secondTie = UUID.fromString("10000000-0000-0000-0000-000000000002");
        UUID secondStreet = company(account, UUID.fromString("20000000-0000-0000-0000-000000000002"),
                "Straße", "ACTIVE", "ACTIVE");
        UUID firstStreet = company(account, UUID.fromString("20000000-0000-0000-0000-000000000001"),
                "STRASSE", "ACTIVE", "ACTIVE");
        company(account, secondTie, "CAFÉ", "ACTIVE", "ACTIVE");
        String original = " \t\nCafe\u0301\r\f\u000B ";
        company(account, firstTie, original, "ACTIVE", "ACTIVE");
        UUID cafe = company(account, UUID.randomUUID(), "Cafe", "ACTIVE", "ACTIVE");
        UUID doubleSpace = company(account, UUID.randomUUID(), "A  B", "ACTIVE", "ACTIVE");
        UUID singleSpace = company(account, UUID.randomUUID(), "A B", "ACTIVE", "ACTIVE");
        company(account, UUID.randomUUID(), "000", "SUSPENDED", "ACTIVE");
        company(account, UUID.randomUUID(), "001", "CLOSED", "ACTIVE");
        company(account, UUID.randomUUID(), "002", "ACTIVE", "INVITED");
        company(account, UUID.randomUUID(), "003", "ACTIVE", "SUSPENDED");
        company(other, UUID.randomUUID(), "004", "ACTIVE", "ACTIVE");
        assertEquals(0, count("""
                SELECT count(*) FROM membership_role r JOIN tenant_membership m
                ON m.tenant_id=r.tenant_id AND m.membership_id=r.membership_id WHERE m.user_id=?
                """, account));

        var full = get(caller, PATH).then().statusCode(200).header("Cache-Control", "private, no-store")
                .body("offset", is(0)).body("limit", is(20)).body("hasNext", is(false)).extract().jsonPath();
        assertEquals(Set.of("items", "offset", "limit", "hasNext"), full.getMap("$").keySet());
        assertEquals(Set.of("tenantId", "displayName"), full.getMap("items[0]").keySet());
        var expected = List.of(doubleSpace, singleSpace, cafe, firstTie, secondTie, firstStreet, secondStreet)
                .stream().map(UUID::toString).toList();
        assertEquals(expected, full.getList("items.tenantId"));
        assertEquals(original, full.getString("items[3].displayName"));
        assertEquals(expected, get(caller, PATH).jsonPath().getList("items.tenantId"));
        get(caller, PATH + "?limit=1").then().statusCode(200).body("hasNext", is(true))
                .body("items[0].tenantId", is(doubleSpace.toString()));
        get(caller, PATH + "?offset=3&limit=2").then().statusCode(200).body("hasNext", is(true))
                .body("items.tenantId", is(expected.subList(3, 5)));
        get(caller, PATH + "?offset=6&limit=1").then().statusCode(200).body("hasNext", is(false))
                .body("items.tenantId", is(expected.subList(6, 7)));
        get(caller, PATH + "?offset=2147483647&limit=100").then().statusCode(200)
                .body("items.size()", is(0)).body("hasNext", is(false));
        for (String params : List.of("limit=0", "limit=101", "limit=1.5", "limit=", "limit=2147483648",
                "offset=-1", "offset=2147483648", "offset=%2B1", "offset=0&offset=1", "limit=1&limit=2")) {
            assertProblem(get(caller, PATH + "?" + params), 400);
        }
    }

    @Test
    void servesApprovedOpenApi() throws Exception {
        String served = given().accept("application/json").get("/q/openapi")
                .then().statusCode(200).extract().asString();
        String evidence = System.getProperty("h5.openapi.evidence");
        if (evidence != null) {
            java.nio.file.Files.writeString(java.nio.file.Path.of(evidence), served,
                    java.nio.file.StandardOpenOption.CREATE_NEW);
        }
        var spec = new ObjectMapper().readTree(served);
        var operation = spec.path("paths").path(PATH).path("get");
        assertTrue(operation.isObject());
        assertEquals("bearer", spec.path("components").path("securitySchemes").path("bearerAuth").path("scheme").asText());
        assertTrue(operation.path("security").get(0).has("bearerAuth"));
        var params = new java.util.HashMap<String, com.fasterxml.jackson.databind.JsonNode>();
        for (var parameter : operation.path("parameters")) {
            var node = resolve(spec, parameter);
            assertEquals("query", node.path("in").asText());
            params.put(node.path("name").asText(), resolve(spec, node.path("schema")));
        }
        assertEquals(Set.of("offset", "limit"), params.keySet());
        assertEquals("integer", params.get("offset").path("type").asText());
        assertEquals("integer", params.get("limit").path("type").asText());
        assertEquals(0, params.get("offset").path("minimum").asInt(-1));
        assertEquals(0, params.get("offset").path("default").asInt(-1));
        assertEquals(1, params.get("limit").path("minimum").asInt());
        assertEquals(100, params.get("limit").path("maximum").asInt());
        assertEquals(20, params.get("limit").path("default").asInt());
        for (String code : List.of("400", "401", "403", "500", "503")) {
            assertTrue(operation.path("responses").path(code).path("content").has("application/problem+json"));
        }
        var page = resolve(spec, operation.path("responses").path("200").path("content")
                .path("application/json").path("schema"));
        var item = resolve(spec, page.path("properties").path("items").path("items"));
        assertEquals(Set.of("items", "offset", "limit", "hasNext"), propertyNames(page));
        assertEquals(Set.of("tenantId", "displayName"), propertyNames(item));
        assertEquals("uuid", resolve(spec, item.path("properties").path("tenantId")).path("format").asText());
    }

    @Test
    void observesAllSixInvalidationOrdersAndReevaluatesTheNextRequest() throws Exception {
        String caller = token(KeycloakRealmResource.MEMBER);
        UUID account = provision(caller);
        for (var cause : Invalidator.values()) {
            for (boolean afterSnapshot : List.of(false, true)) {
                UUID tenant = company(account, UUID.randomUUID(), "Visible in old snapshot", "ACTIVE", "ACTIVE");
                try (var writer = fixtures.open()) {
                    if (afterSnapshot) {
                        writer.setAutoCommit(false);
                        int blocker = lockProjection(writer);
                        try (var worker = Executors.newSingleThreadExecutor()) {
                            var pending = worker.submit(() -> get(caller, PATH));
                            try {
                                awaitRuntimeReader(blocker);
                                invalidate(cause, writer, tenant, account);
                                execute(writer, "UPDATE tenant SET display_name='Changed after snapshot' WHERE tenant_id=?", tenant);
                                writer.commit();
                                pending.get(10, TimeUnit.SECONDS).then().statusCode(200)
                                        .body("items.size()", is(1)).body("items[0].tenantId", is(tenant.toString()))
                                        .body("items[0].displayName", is("Visible in old snapshot"));
                            } finally {
                                writer.rollback();
                                pending.cancel(true);
                            }
                        }
                    } else {
                        invalidate(cause, writer, tenant, account);
                    }
                    var reevaluated = get(caller, PATH);
                    if (cause == Invalidator.ACCOUNT) assertProblem(reevaluated, 403);
                    else reevaluated.then().statusCode(200).body("items.size()", is(0));
                } finally {
                    change("UPDATE user_account SET status='ACTIVE' WHERE user_id=?", account);
                    change("DELETE FROM tenant_membership WHERE tenant_id=? AND user_id=?", tenant, account);
                }
            }
        }
    }

    @Test
    void failsClosedOnRealSqlCancellationAndConnectionLossAndRecovers() throws Exception {
        String caller = token(KeycloakRealmResource.ONBOARD_TARGET);
        UUID account = provision(caller);
        UUID tenant = company(account, UUID.randomUUID(), "secret-marker", "ACTIVE", "ACTIVE");
        for (boolean terminate : List.of(false, true)) {
            try (var blocker = fixtures.open(); var control = fixtures.open()) {
                blocker.setAutoCommit(false);
                int pid = lockProjection(blocker);
                try (var worker = Executors.newSingleThreadExecutor()) {
                    var request = worker.submit(() -> get(caller, PATH));
                    try {
                        int reader = awaitRuntimeReader(pid);
                        try (var statement = control.prepareStatement(terminate
                                ? "SELECT pg_terminate_backend(?)" : "SELECT pg_cancel_backend(?)")) {
                            statement.setInt(1, reader);
                            try (var rows = statement.executeQuery()) {
                                assertTrue(rows.next() && rows.getBoolean(1));
                            }
                        }
                        assertProblem(request.get(10, TimeUnit.SECONDS), terminate ? 503 : 500);
                    } finally {
                        blocker.rollback();
                        request.cancel(true);
                    }
                }
            }
            get(caller, PATH).then().statusCode(200).body("items[0].tenantId", is(tenant.toString()));
        }
    }

    @Test
    void verifiesRuntimeSchemaPrivilegesReadOnlyRollbackAndPoolReset() throws Exception {
        try (var connection = runtime.getConnection(); var statement = connection.createStatement();
             var rows = statement.executeQuery("""
                     SELECT current_user, current_setting('server_version_num')::int,
                         current_setting('server_encoding'),
                         has_table_privilege('tenant', 'SELECT') AND has_table_privilege('user_account', 'SELECT')
                         AND has_table_privilege('tenant_membership', 'SELECT'),
                         EXISTS (SELECT FROM pg_class WHERE oid IN ('tenant'::regclass,
                            'user_account'::regclass, 'tenant_membership'::regclass)
                            AND pg_has_role(current_user, relowner, 'USAGE'))
                     """)) {
            assertTrue(rows.next());
            assertEquals("commercecore_runtime", rows.getString(1));
            assertTrue(rows.getInt(2) >= 180000);
            assertEquals("UTF8", rows.getString(3));
            assertTrue(rows.getBoolean(4));
            assertFalse(rows.getBoolean(5));
        }
        try (var c = fixtures.open(); var statement = c.createStatement();
             var rows = statement.executeQuery("SELECT version FROM flyway_schema_history WHERE success ORDER BY installed_rank")) {
            var versions = new java.util.ArrayList<String>();
            while (rows.next()) versions.add(rows.getString(1));
            assertEquals(List.of("1", "2", "3", "4", "5", "6", "7", "8"), versions);
        }
        assertEquals(List.of("repeatable read", "on", "4s", "3s"), snapshot.read(this::transactionSettings));
        var error = assertThrows(IllegalStateException.class, () -> snapshot.read(() -> {
            try (var connection = runtime.getConnection()) {
                execute(connection, "UPDATE tenant SET display_name='forbidden' WHERE false");
                fail("Snapshot accepted an UPDATE");
                return null;
            } catch (SQLException e) {
                throw new IllegalStateException(e);
            }
        }));
        assertEquals("25006", ((SQLException) error.getCause()).getSQLState());
        assertEquals(List.of("read committed", "off", "0", "0"), transactionSettings());
    }

    private List<String> transactionSettings() {
        try (var c = runtime.getConnection(); var s = c.createStatement(); var r = s.executeQuery("""
                SELECT current_setting('transaction_isolation'), current_setting('transaction_read_only'),
                       current_setting('statement_timeout'), current_setting('lock_timeout')
                """)) {
            assertTrue(r.next());
            return List.of(r.getString(1), r.getString(2), r.getString(3), r.getString(4));
        } catch (SQLException e) {
            throw new IllegalStateException(e);
        }
    }

    private int lockProjection(Connection writer) throws SQLException {
        try (var s = writer.createStatement()) {
            s.execute("LOCK TABLE tenant IN ACCESS EXCLUSIVE MODE");
            try (var rows = s.executeQuery("SELECT pg_backend_pid()")) {
                assertTrue(rows.next());
                return rows.getInt(1);
            }
        }
    }

    private int awaitRuntimeReader(int blocker) throws Exception {
        long deadline = System.nanoTime() + Duration.ofMillis(2400).toNanos();
        try (var c = fixtures.open(); var q = c.prepareStatement("""
                SELECT l.pid FROM pg_locks l JOIN pg_stat_activity a ON a.pid = l.pid
                WHERE l.relation = 'tenant'::regclass AND NOT l.granted AND l.mode = 'AccessShareLock'
                  AND a.usename = 'commercecore_runtime' AND a.datname = current_database()
                  AND ? = ANY(pg_blocking_pids(l.pid))
                """)) {
            q.setInt(1, blocker);
            do {
                try (var rows = q.executeQuery()) {
                    if (rows.next()) return rows.getInt(1);
                }
                TimeUnit.MILLISECONDS.sleep(15);
            } while (System.nanoTime() < deadline);
        }
        throw new AssertionError("Expected observed runtime wait on the projection after the account read");
    }

    private static void invalidate(Invalidator cause, Connection writer, UUID tenant, UUID account) throws SQLException {
        switch (cause) {
            case ACCOUNT -> execute(writer, "UPDATE user_account SET status='DISABLED' WHERE user_id=?", account);
            case MEMBERSHIP -> execute(writer, "UPDATE tenant_membership SET status='SUSPENDED' WHERE tenant_id=? AND user_id=?", tenant, account);
            case TENANT -> execute(writer, "UPDATE tenant SET status='SUSPENDED' WHERE tenant_id=?", tenant);
        }
    }

    private enum Invalidator { ACCOUNT, MEMBERSHIP, TENANT }

    private UUID company(UUID account, UUID tenant, String name, String status, String membership) throws SQLException {
        try (var c = fixtures.open()) {
            execute(c, "INSERT INTO tenant(tenant_id,slug,legal_name,display_name,status) VALUES (?,?,'Fixture',?,?)",
                    tenant, "h5-" + tenant, name, status);
            execute(c, "INSERT INTO tenant_membership(tenant_id,user_id,status) VALUES (?,?,?)", tenant, account, membership);
        }
        return tenant;
    }

    private void change(String sql, Object... values) throws SQLException {
        try (var c = fixtures.open()) { execute(c, sql, values); }
    }

    private static void execute(Connection c, String sql, Object... args) throws SQLException {
        try (var s = c.prepareStatement(sql)) {
            for (int i = 0; i < args.length; i++) s.setObject(i + 1, args[i]);
            s.executeUpdate();
        }
    }

    private long count(String sql, Object... args) throws SQLException {
        try (var c = fixtures.open(); var s = c.prepareStatement(sql)) {
            for (int i = 0; i < args.length; i++) s.setObject(i + 1, args[i]);
            try (var r = s.executeQuery()) {
                assertTrue(r.next());
                return r.getLong(1);
            }
        }
    }

    private static Response get(String token, String path) {
        return given().auth().oauth2(token).get(path);
    }

    private static UUID provision(String token) {
        return UUID.fromString(given().auth().oauth2(token).post(PROVISIONING)
                .then().statusCode(200).extract().path("accountId"));
    }

    private String token(String username) throws Exception {
        String form = "grant_type=password&client_id=commercecore-api&username=" + encode(username)
                + "&password=" + encode(KeycloakRealmResource.PASSWORD);
        var request = HttpRequest.newBuilder(URI.create(issuer + "/protocol/openid-connect/token"))
                .timeout(Duration.ofSeconds(10)).header("Content-Type", "application/x-www-form-urlencoded")
                .POST(HttpRequest.BodyPublishers.ofString(form)).build();
        var response = HttpClient.newHttpClient().send(request, HttpResponse.BodyHandlers.ofString());
        assertEquals(200, response.statusCode());
        return new ObjectMapper().readTree(response.body()).path("access_token").asText();
    }

    private static String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }

    private static void assertProblem(Response response, int status) {
        String body = response.then().statusCode(status).contentType("application/problem+json")
                .body("status", is(status)).extract().asString();
        assertFalse(body.contains("secret-marker") || body.contains("SELECT") || body.contains("57P01"));
    }

    private static com.fasterxml.jackson.databind.JsonNode resolve(com.fasterxml.jackson.databind.JsonNode spec,
                                                                  com.fasterxml.jackson.databind.JsonNode node) {
        return node.has("$ref") ? spec.at(node.get("$ref").asText().substring(1)) : node;
    }

    private static Set<String> propertyNames(com.fasterxml.jackson.databind.JsonNode schema) {
        var keys = new java.util.HashSet<String>();
        schema.path("properties").fieldNames().forEachRemaining(keys::add);
        return keys;
    }
}

package com.commercecore.diaz.catalog.infrastructure.persistence;

import com.commercecore.diaz.platform.database.DatabaseStartup;
import com.commercecore.diaz.identity.domain.ActorId;
import com.commercecore.diaz.identity.infrastructure.persistence.JdbcTenantPermissionLookup;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.FlywayException;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.postgresql.ds.PGSimpleDataSource;
import org.postgresql.util.PSQLException;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.utility.DockerImageName;

import static org.junit.jupiter.api.Assertions.*;

class Hu010CandidateTest {
    private static final String ADMIN = "hu010_bootstrap";
    private static final String OWNER = "commercecore_owner";
    private static final String MIGRATOR = "commercecore_migrator";
    private static final String RUNTIME = "commercecore_runtime";
    private static final String WRITER = "hu010_fixture_writer";
    private static final String ADMIN_SECRET = UUID.randomUUID().toString();
    private static final String MIGRATOR_SECRET = UUID.randomUUID().toString();
    private static final String RUNTIME_SECRET = UUID.randomUUID().toString();
    private static final String WRITER_SECRET = UUID.randomUUID().toString();
    private static final String LOCATION = "classpath:db/hu010-candidate";
    private static final ObjectMapper JSON = new ObjectMapper();

    private static final String CREATE = "public.hu010_create_definition(uuid,uuid,text,text,text,text,text,integer,boolean,boolean)";
    private static final String EDIT = "public.hu010_edit_definition(uuid,uuid,bigint,text,text,text,integer,boolean,boolean,text)";
    private static final String OPTION = "public.hu010_write_option(uuid,uuid,bigint,uuid,text,integer,text,boolean)";
    private static final String ASSOCIATION = "public.hu010_write_association(uuid,uuid,bigint,uuid,boolean)";
    private static final String VALUE = "public.hu010_write_value(uuid,uuid,bigint,uuid,text,uuid[])";
    private static final String VALUES = "public.hu010_write_values(uuid,uuid,bigint,jsonb)";
    private static final String VALUE_STEP = "public.hu010_apply_value_changes(uuid,uuid,bigint,jsonb)";
    private static final String DEFINITION_GUARD = "public.hu010_definition_for_write(uuid,uuid,bigint)";

    private static GenericContainer<?> postgres;

    @BeforeAll
    static void startDisposablePostgres() throws SQLException {
        postgres = new GenericContainer<>(DockerImageName.parse("postgres:18"))
                .withEnv("POSTGRES_DB", "hu010_control")
                .withEnv("POSTGRES_USER", ADMIN)
                .withEnv("POSTGRES_PASSWORD", ADMIN_SECRET)
                .withExposedPorts(5432)
                .waitingFor(Wait.forLogMessage(".*database system is ready to accept connections.*\\s", 2))
                .withStartupTimeout(Duration.ofSeconds(75));
        postgres.start();
        DatabaseStartup.provision(url("hu010_control"), ADMIN, ADMIN_SECRET, MIGRATOR_SECRET, RUNTIME_SECRET);
        try (var c = admin("hu010_control")) {
            execute(c, "CREATE ROLE " + WRITER + " LOGIN NOINHERIT PASSWORD '" + WRITER_SECRET + "'");
            System.out.println("HU-010.1 PostgreSQL=" + scalar(c, "SHOW server_version")
                    + " Flyway=" + Flyway.class.getPackage().getImplementationVersion());
        }
    }

    @AfterAll
    static void dispose() {
        if (postgres != null) postgres.close();
    }

    private static String url(String db) {
        assertTrue(List.of("localhost", "127.0.0.1").contains(postgres.getHost()));
        assertTrue(db.matches("hu010_[a-z0-9]+"));
        return "jdbc:postgresql://" + postgres.getHost() + ":" + postgres.getMappedPort(5432) + "/" + db
                + "?connectTimeout=5&socketTimeout=20";
    }

    private static String database() throws SQLException {
        String db = "hu010_" + UUID.randomUUID().toString().replace("-", "");
        try (var c = admin("hu010_control")) {
            execute(c, "CREATE DATABASE " + db);
        }
        try (var c = admin(db)) {
            execute(c, "ALTER SCHEMA public OWNER TO " + OWNER);
        }
        return db;
    }

    private static Connection admin(String db) throws SQLException {
        return DriverManager.getConnection(url(db), ADMIN, ADMIN_SECRET);
    }

    private static Connection owner(String db) throws SQLException {
        var c = DriverManager.getConnection(url(db), MIGRATOR, MIGRATOR_SECRET);
        execute(c, "SET ROLE " + OWNER);
        return c;
    }

    private static Connection runtime(String db) throws SQLException {
        return DriverManager.getConnection(url(db), RUNTIME, RUNTIME_SECRET);
    }

    private static Connection writer(String db) throws SQLException {
        return DriverManager.getConnection(url(db), WRITER, WRITER_SECRET);
    }

    private static Flyway ordinary(String db) {
        return DatabaseStartup.migrator(url(db), MIGRATOR_SECRET);
    }

    private static Flyway candidate(String db) {
        return candidate(db, "9");
    }

    private static Flyway candidate(String db, String target) {
        return Flyway.configure().dataSource(url(db), MIGRATOR, MIGRATOR_SECRET)
                .locations(DatabaseStartup.LOCATION, LOCATION).target(target).initSql("SET ROLE " + OWNER)
                .validateOnMigrate(true).cleanDisabled(true).load();
    }

    private static void grantTemporaryWriter(String db) throws SQLException {
        grantTemporaryWriter(db, false);
    }

    private static void grantTemporaryWriter(String db, boolean batch) throws SQLException {
        try (var c = owner(db)) {
            execute(c, "GRANT USAGE ON SCHEMA public TO " + WRITER);
            for (String function : List.of(CREATE, EDIT, OPTION, ASSOCIATION, VALUE)) {
                execute(c, "GRANT EXECUTE ON FUNCTION " + function + " TO " + WRITER);
            }
            if (batch) execute(c, "GRANT EXECUTE ON FUNCTION " + VALUES + " TO " + WRITER);
        }
    }

    @Test
    void cleanInstallAndOrdinaryStartupKeepCandidateApart() throws Exception {
        String live = database();
        String proposed = database();
        assertNull(getClass().getClassLoader().getResource("db/migration/V9__typed_catalog_attributes.sql"));
        assertNotNull(getClass().getClassLoader().getResource("db/hu010-candidate/V9__typed_catalog_attributes.sql"));
        int installed = DatabaseStartup.startAfterMigration(ordinary(live), () -> {
            try (var c = runtime(live)) {
                assertNull(scalar(c, "SELECT to_regclass('public.attribute_definition_legacy')"));
                assertEquals(RUNTIME, scalar(c, "SELECT current_user"));
            }
            try (var c = owner(live)) {
                return ((Number) scalar(c, "SELECT count(*) FROM flyway_schema_history WHERE version IS NOT NULL")).intValue();
            }
        });
        assertEquals(8, installed);
        assertEquals(0, DatabaseStartup.migrateAndValidate(ordinary(live)).migrationsExecuted);
        assertEquals(9, DatabaseStartup.migrateAndValidate(candidate(proposed)).migrationsExecuted);
        assertEquals(0, DatabaseStartup.migrateAndValidate(candidate(proposed)).migrationsExecuted);
        try (var c = admin(proposed)) {
            assertEquals(8L, scalar(c, """
                    SELECT count(*) FROM pg_tables WHERE schemaname='public' AND tablename IN
                        ('attribute_definition','attribute_option','category_attribute','product_attribute_value',
                         'product_attribute_value_option','attribute_definition_legacy','product_attribute_value_legacy',
                         'attribute_legacy_option_use')
                    """));
        }
    }

    @Test
    void compatibleAndExplicitMappingsPreserveLegacyAndVariantUsage() throws Exception {
        String db = database();
        assertEquals(8, ordinary(db).migrate().migrationsExecuted);
        Fixture f;
        UUID integer;
        UUID decimal;
        UUID single;
        UUID multi;
        UUID red = UUID.randomUUID();
        UUID small = UUID.randomUUID();
        UUID large = UUID.randomUUID();
        UUID variant;
        try (var c = owner(db)) {
            f = fixture(c);
            UUID plain = legacy(c, f, "description", "TEXT", null, "\"Text compatible\"");
            assertNotNull(plain);
            legacy(c, f, "flag", "BOOLEAN", null, "false");
            legacy(c, f, "date", "DATE", null, "\"2024-02-29\"");
            integer = legacy(c, f, "integer", "NUMBER", null, "-9223372036854775808");
            decimal = legacy(c, f, "decimal", "NUMBER", null, "999999999999.999999");
            single = legacy(c, f, "color", "OPTION", "[\"red\"]", "\"red\"");
            multi = legacy(c, f, "sizes", "OPTION", "[\"S\",\"L\"]", "[\"S\",\"L\"]");
            variant = variant(c, f);
            execute(c, "INSERT INTO product_attribute_value VALUES (?,?,?,?::jsonb)", f.tenant(), variant, single, "\"red\"");
            var mappings = JSON.createArrayNode();
            mapping(mappings, f, integer, "NUMBER", "INTEGER");
            mapping(mappings, f, decimal, "NUMBER", "DECIMAL");
            var singleMap = mapping(mappings, f, single, "OPTION", "SINGLE_SELECT");
            optionMap(singleMap.putArray("options"), "red", red, "Rojo");
            singleMap.putArray("archive_variants").add(variant.toString());
            var multiOptions = mapping(mappings, f, multi, "OPTION", "MULTI_SELECT").putArray("options");
            optionMap(multiOptions, "S", small, "Corto");
            optionMap(multiOptions, "L", large, "Largo");
            stage(c, db, mappings, false, false);
        }
        assertEquals(1, DatabaseStartup.migrateAndValidate(candidate(db)).migrationsExecuted);
        assertEquals(0, DatabaseStartup.migrateAndValidate(candidate(db)).migrationsExecuted);
        try (var c = admin(db)) {
            assertEquals(7L, scalar(c, "SELECT count(*) FROM attribute_definition"));
            assertEquals(8L, scalar(c, "SELECT count(*) FROM product_attribute_value_legacy"));
            assertEquals(7L, scalar(c, "SELECT count(*) FROM product_attribute_value"));
            assertEquals(2L, scalar(c, "SELECT count(*) FROM product_attribute_value_option"));
            assertEquals(Long.MIN_VALUE, scalar(c, "SELECT integer_value FROM product_attribute_value WHERE attribute_id=?", integer));
            assertEquals("999999999999.999999", scalar(c, "SELECT decimal_value::text FROM product_attribute_value WHERE attribute_id=?", decimal));
            assertEquals(false, scalar(c, "SELECT unit_snapshot_known FROM product_attribute_value WHERE attribute_id=?", integer));
            assertEquals(red, scalar(c, "SELECT option_id FROM attribute_legacy_option_use WHERE product_id=?", variant));
            assertEquals("grande", scalar(c, "SELECT variant_attributes->>'size' FROM product WHERE product_id=?", variant));
            assertEquals("\"red\"", scalar(c, "SELECT value_json::text FROM product_attribute_value_legacy WHERE product_id=?", variant));
            assertEquals(7L, scalar(c, "SELECT count(*) FROM attribute_definition JOIN attribute_definition_legacy USING (tenant_id,attribute_id)"));
            assertEquals(7L, scalar(c, """
                    SELECT count(*) FROM product_attribute_value
                    WHERE value_id=md5('hu010-v4:' || tenant_id || '/' || product_id || '/' || attribute_id)::uuid
                    """));
        }
        grantTemporaryWriter(db);
        try (var c = writer(db)) {
            expectState("P0001", () -> option(c, f, single, 0, red, "Rojo", "DELETED", false));
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"missing-map", "duplicate-code", "invalid-json", "scope", "active", "foreign-map",
            "surplus-map", "source-hash", "mapping-hash", "variant", "duplicate-selection", "invalid-mapping-field", "column-acl"})
    void incompatibilityAbortsAndPreservesV8(String problem) throws Exception {
        String db = database();
        ordinary(db).migrate();
        String expected;
        try (var c = owner(db)) {
            Fixture f = fixture(c);
            var maps = JSON.createArrayNode();
            switch (problem) {
                case "missing-map" -> legacy(c, f, "unmapped", "NUMBER", null, "1");
                case "duplicate-code" -> {
                    legacy(c, f, "duplicate", "TEXT", null, "\"x\"");
                    execute(c, "INSERT INTO attribute_definition(tenant_id,code,name,data_type) VALUES (?,'duplicate','Global','TEXT')", f.tenant());
                }
                case "invalid-json" -> legacy(c, f, "invalid", "TEXT", null, "null");
                case "scope" -> execute(c, "INSERT INTO attribute_definition(tenant_id,code,name,data_type,required) VALUES (?,'scope','Global','TEXT',true)", f.tenant());
                case "active" -> {
                    UUID a = legacy(c, f, "required", "TEXT", null, null);
                    execute(c, "UPDATE attribute_definition SET required=true WHERE attribute_id=?", a);
                    execute(c, "UPDATE product SET status='ACTIVE' WHERE product_id=?", f.product());
                }
                case "foreign-map" -> mapping(maps, f, UUID.randomUUID(), "NUMBER", "INTEGER");
                case "surplus-map" -> mapping(maps, f, legacy(c, f, "extra", "TEXT", null, "\"x\""), "TEXT", "TEXT");
                case "source-hash", "mapping-hash" -> mapping(maps, f, legacy(c, f, "hash", "NUMBER", null, "1"), "NUMBER", "INTEGER");
                case "variant" -> execute(c, "INSERT INTO product_attribute_value VALUES (?,?,?,'\"x\"')",
                        f.tenant(), variant(c, f), legacy(c, f, "variant", "TEXT", null, null));
                case "duplicate-selection" -> {
                    UUID a = legacy(c, f, "duplicate", "OPTION", "[\"a\"]", "[\"a\",\"a\"]");
                    optionMap(mapping(maps, f, a, "OPTION", "MULTI_SELECT").putArray("options"), "a", UUID.randomUUID(), "A");
                }
                case "invalid-mapping-field" -> mapping(maps, f, UUID.randomUUID(), "NUMBER", "INTEGER")
                        .put("attribute_id", "malformed-fixture-uuid");
                case "column-acl" -> mapping(maps, f, legacy(c, f, "acl", "NUMBER", null, "1"), "NUMBER", "INTEGER");
                default -> throw new AssertionError(problem);
            }
            if (!maps.isEmpty()) stage(c, db, maps, problem.equals("source-hash"), problem.equals("mapping-hash"));
            if (problem.equals("column-acl")) {
                execute(c, "GRANT UPDATE (mappings) ON hu010_stage.approved_batch TO " + RUNTIME);
                assertEquals(false, scalar(c, "SELECT has_table_privilege(?, 'hu010_stage.approved_batch', 'UPDATE')", RUNTIME));
                assertEquals(true, scalar(c, "SELECT has_column_privilege(?, 'hu010_stage.approved_batch', 'mappings', 'UPDATE')", RUNTIME));
            }
            expected = sourceHash(c);
        }
        var failure = assertThrows(FlywayException.class, () -> candidate(db).migrate());
        assertTrue(failure.getMessage().contains("HU-010.1"), failure.getMessage());
        switch (problem) {
            case "column-acl" -> assertTrue(failure.getMessage().contains("staging ownership or ACL is incompatible"));
            case "invalid-mapping-field" -> {
                assertTrue(failure.getMessage().contains("count=1"));
                assertTrue(failure.getMessage().contains("reason=invalid or missing mapping field"));
                assertFalse(failure.getMessage().contains("malformed-fixture-uuid"));
            }
            case "duplicate-selection" -> assertTrue(failure.getMessage().contains("reason=duplicate key, label or option selection"));
            case "invalid-json" -> assertTrue(failure.getMessage().contains("incompatible value mapping count=1"));
            default -> { }
        }
        try (var c = owner(db)) {
            assertEquals(expected, sourceHash(c));
            assertNull(scalar(c, "SELECT to_regclass('public.attribute_definition_legacy')"));
            assertEquals(0L, scalar(c, "SELECT count(*) FROM flyway_schema_history WHERE version='9'"));
            if (problem.endsWith("hash") || problem.endsWith("map") && !problem.equals("missing-map")
                    || List.of("duplicate-selection","invalid-mapping-field","column-acl").contains(problem)) {
                assertEquals(1L, scalar(c, "SELECT count(*) FROM hu010_stage.approved_batch"));
            }
        }
        ordinary(db).validate();
        if (problem.equals("mapping-hash")) {
            try (var c = owner(db)) {
                execute(c, """
                        UPDATE hu010_stage.approved_batch
                         SET mapping_sha256=encode(sha256(convert_to(mappings::text,'UTF8')),'hex')
                        """);
            }
            assertEquals(1, DatabaseStartup.migrateAndValidate(candidate(db)).migrationsExecuted);
            assertEquals(0, candidate(db).migrate().migrationsExecuted);
        }
    }

    @Test
    void valueWritersShareCatalogLockAndUsePostLockTime() throws Exception {
        String db = database();
        candidate(db).migrate();
        grantTemporaryWriter(db);
        Fixture one, two;
        try (var c = owner(db)) {
            one = fixture(c);
            two = fixture(c);
        }
        try (var pool = Executors.newVirtualThreadPerTaskExecutor();
             var first = writer(db); var waiter = writer(db); var independent = writer(db);
             var observer = admin(db)) {
            UUID attr = definition(first, one, "serial-value", "TEXT", null);
            first.setAutoCommit(false);
            waiter.setAutoCommit(false);
            var oldTimestamp = scalar(waiter, "SELECT transaction_timestamp()");
            int waiterPid = (int) scalar(waiter, "SELECT pg_backend_pid()");
            int firstPid = (int) scalar(first, "SELECT pg_backend_pid()");
            UUID original = value(first, one, 0, attr, "first");
            var later = pool.submit(() -> value(waiter, one, 1, attr, "second"));
            awaitBlocking(observer, waiterPid, firstPid, "advisory");
            definition(independent, two, "serial-value", "TEXT", null);
            first.commit();
            UUID second = later.get(8, TimeUnit.SECONDS);
            waiter.commit();
            assertEquals(true, scalar(observer, """
                    SELECT a.ended_at = b.recorded_at AND b.recorded_at > a.recorded_at
                       AND a.recorded_at > ?::timestamptz
                    FROM product_attribute_value a CROSS JOIN product_attribute_value b
                    WHERE a.value_id=? AND b.value_id=? AND b.ended_at IS NULL
                    """, oldTimestamp, original, second));

            UUID rolledBack = value(first, one, 2, attr, "rollback");
            var afterRollback = pool.submit(() -> value(waiter, one, 2, attr, "winner"));
            awaitBlocking(observer, waiterPid, firstPid, "advisory");
            first.rollback();
            UUID winner = afterRollback.get(8, TimeUnit.SECONDS);
            waiter.commit();
            assertEquals(0L, scalar(observer, "SELECT count(*) FROM product_attribute_value WHERE value_id=?", rolledBack));
            assertEquals(winner, scalar(observer,
                    "SELECT value_id FROM product_attribute_value WHERE tenant_id=? AND ended_at IS NULL", one.tenant()));
            assertEquals(3L, scalar(observer, "SELECT version FROM product WHERE tenant_id=? AND product_id=?",
                    one.tenant(), one.product()));
            expectState("P0001", () -> value(first, one, 2, attr, "stale"));
            first.rollback();

            UUID committed = value(first, one, 3, attr, "committed winner");
            var afterCommit = pool.submit(() -> {
                var failure = assertThrows(SQLException.class, () -> value(waiter, one, 3, attr, "obsolete contender"));
                assertEquals("P0001", failure.getSQLState());
                assertTrue(failure.getMessage().contains("product version/state conflict"));
                waiter.rollback();
                return null;
            });
            awaitBlocking(observer, waiterPid, firstPid, "advisory");
            first.commit();
            afterCommit.get(8, TimeUnit.SECONDS);
            assertEquals(committed, scalar(observer, """
                    SELECT value_id FROM product_attribute_value
                    WHERE tenant_id=? AND product_id=? AND attribute_id=? AND ended_at IS NULL
                    """, one.tenant(), one.product(), attr));
            assertEquals(4L, scalar(observer, """
                    SELECT count(*) FROM product_attribute_value WHERE tenant_id=? AND product_id=? AND attribute_id=?
                    """, one.tenant(), one.product(), attr));
            assertEquals(0L, scalar(observer, """
                    SELECT count(*) FROM product_attribute_value WHERE tenant_id=? AND text_value='obsolete contender'
                    """, one.tenant()));
            assertEquals(4L, scalar(observer, "SELECT version FROM product WHERE tenant_id=? AND product_id=?",
                    one.tenant(), one.product()));

            definition(first, one, "duplicate", "TEXT", null);
            var duplicate = pool.submit(() -> {
                expectState("23505", () -> definition(waiter, one, "duplicate", "TEXT", null));
                waiter.rollback();
                return null;
            });
            awaitBlocking(observer, waiterPid, firstPid, "advisory");
            first.commit();
            duplicate.get(8, TimeUnit.SECONDS);

            UUID select = definition(independent, one, "select-race", "SINGLE_SELECT", null);
            UUID choice = UUID.randomUUID();
            assertEquals(1, option(independent, one, select, 0, choice, "Available", "ACTIVE", true));
            value(first, one, 4, select, null, choice);
            var retire = pool.submit(() -> {
                expectState("P0001", () -> option(waiter, one, select, 1, choice, "Available", "DELETED", false));
                waiter.rollback();
                return null;
            });
            awaitBlocking(observer, waiterPid, firstPid, "advisory");
            first.commit();
            retire.get(8, TimeUnit.SECONDS);
            assertEquals("ACTIVE", scalar(observer, "SELECT status FROM attribute_option WHERE option_id=?", choice));
            assertEquals(choice, scalar(observer, """
                    SELECT single_option_id FROM product_attribute_value
                    WHERE tenant_id=? AND attribute_id=? AND ended_at IS NULL
                    """, one.tenant(), select));
        }
    }

    @Test
    void protectedStagingCannotChangeDuringCut() throws Exception {
        String db = database();
        ordinary(db).migrate();
        try (var c = owner(db)) {
            var f = fixture(c);
            UUID id = legacy(c, f, "mapped", "NUMBER", null, "3");
            var mappings = JSON.createArrayNode();
            mapping(mappings, f, id, "NUMBER", "INTEGER");
            stage(c, db, mappings, false, false);
        }
        try (var pool = Executors.newVirtualThreadPerTaskExecutor();
             var lockHolder = owner(db); var updater = owner(db); var observer = admin(db)) {
            lockHolder.setAutoCommit(false);
            execute(lockHolder, "LOCK TABLE public.product_attribute_value IN ACCESS SHARE MODE");
            int holderPid = (int) scalar(lockHolder, "SELECT pg_backend_pid()");
            int updaterPid = (int) scalar(updater, "SELECT pg_backend_pid()");
            var migration = pool.submit(() -> candidate(db).migrate());
            int migrationPid = awaitPid(observer, """
                    SELECT coalesce(min(pid),0) FROM pg_stat_activity WHERE ?=ANY(pg_blocking_pids(pid))
                    AND query LIKE '%RENAME TO product_attribute_value_legacy%'
                    """, holderPid);
            var modification = pool.submit(() -> {
                execute(updater, "UPDATE hu010_stage.approved_batch SET approval='fixture-post-cut'");
                return null;
            });
            awaitBlocking(observer, updaterPid, migrationPid, "relation");
            lockHolder.commit();
            assertEquals(1, migration.get(12, TimeUnit.SECONDS).migrationsExecuted);
            modification.get(8, TimeUnit.SECONDS);
            assertEquals("fixture-post-cut", scalar(observer, "SELECT approval FROM hu010_stage.approved_batch"));
            assertEquals(3L, scalar(observer, "SELECT integer_value FROM public.product_attribute_value"));
        }
    }

    private static int awaitPid(Connection c, String sql, Object... args) throws Exception {
        long deadline = System.nanoTime() + Duration.ofSeconds(2).toNanos();
        do {
            int pid = (int) scalar(c, sql, args);
            if (pid != 0) return pid;
            TimeUnit.MILLISECONDS.sleep(10);
        } while (System.nanoTime() < deadline);
        return fail("Expected observable PostgreSQL lock contention");
    }

    private static void awaitBlocking(Connection observer, int waiter, int owner, String lockType) throws Exception {
        awaitPid(observer, """
                SELECT coalesce(min(pid),0) FROM pg_locks
                 WHERE pid=? AND ?=ANY(pg_blocking_pids(pid)) AND locktype=? AND NOT granted
                """, waiter, owner, lockType);
    }

    @Test
    void finiteExactTypedValuesAndPhysicalGuards() throws Exception {
        String db = database();
        candidate(db).migrate();
        grantTemporaryWriter(db);
        try (var c = owner(db); var w = writer(db)) {
            Fixture f = fixture(c);
            Fixture other = fixture(c);
            UUID text = definition(w, f, "title", "TEXT", null);
            UUID integer = definition(w, f, "integer", "INTEGER", "CM");
            UUID decimal = definition(w, f, "decimal", "DECIMAL", null);
            UUID bool = definition(w, f, "bool", "BOOLEAN", null);
            UUID date = definition(w, f, "date", "DATE", null);
            UUID single = definition(w, f, "pick", "SINGLE_SELECT", null);
            UUID multi = definition(w, f, "many", "MULTI_SELECT", null);
            UUID foreign = definition(w, other, "title", "SINGLE_SELECT", null);
            UUID a = UUID.randomUUID();
            UUID b = UUID.randomUUID();
            UUID external = UUID.randomUUID();
            assertEquals(1, option(w, f, single, 0, a, " Ázul ", "ACTIVE", true));
            expectState("23505", () -> option(w, f, single, 1, UUID.randomUUID(), "áZUL", "ACTIVE", true));
            assertEquals(2, option(w, f, single, 1, UUID.randomUUID(), "Azul", "ACTIVE", true));
            assertEquals(1, option(w, f, multi, 0, b, "M", "ACTIVE", true));
            assertEquals(1, option(w, other, foreign, 0, external, "M", "ACTIVE", true));
            expectState("23514", () -> option(w, f, text, 0, UUID.randomUUID(), "Malformed", "ACTIVE", true));
            expectState("23514", () -> definition(w, f, "Invalid", "TEXT", null));
            expectState("23514", () -> definition(w, f, "unit", "TEXT", "CM"));
            expectState("23505", () -> definition(w, f, "title", "TEXT", null));
            expectState("23514", () -> scalar(w, "SELECT public.hu010_create_definition(?,?,'order','Name',NULL,'TEXT',NULL,-1,false,false)",
                    f.tenant(), UUID.randomUUID()));
            expectState("23514", () -> scalar(w, "SELECT public.hu010_create_definition(?,?,'flag','Name',NULL,'TEXT',NULL,NULL,false,true)",
                    f.tenant(), UUID.randomUUID()));
            expectState("23514", () -> scalar(w, "SELECT public.hu010_create_definition(?,?,'empty','   ',NULL,'TEXT',NULL,NULL,false,false)",
                    f.tenant(), UUID.randomUUID()));
            expectState("P0001", () -> value(w, f, 0, foreign, null, external));
            expectState("P0001", () -> value(w, f, 0, multi, null, a));
            expectState("22023", () -> value(w, f, 0, multi, null, b, b));
            expectState("22023", () -> value(w, f, 0, text, "  "));
            for (String invalid : List.of("9223372036854775808", "-9223372036854775809")) {
                expectState("22003", () -> value(w, f, 0, integer, invalid));
            }
            for (String invalid : List.of("0.0000001", "0.0000000", "1000000000000", "NaN", "Infinity", "-Infinity", "1e3", "1,2")) {
                expectState("22023", () -> value(w, f, 0, decimal, invalid));
            }
            expectState("22008", () -> value(w, f, 0, date, "2023-02-29"));
            expectState("22023", () -> value(w, f, 0, date, "infinity"));
            value(w, f, 0, text, "exact text");
            value(w, f, 1, integer, "9223372036854775807");
            value(w, f, 2, integer, "-9223372036854775808");
            value(w, f, 3, integer, "0");
            value(w, f, 4, decimal, "999999999999.999999");
            value(w, f, 5, decimal, "-999999999999.999999");
            value(w, f, 6, decimal, "0");
            value(w, f, 7, bool, "false");
            value(w, f, 8, date, "2024-02-29");
            value(w, f, 9, single, null, a);
            UUID full = value(w, f, 10, multi, null, b);
            UUID unused = UUID.randomUUID();
            option(w, f, multi, 1, unused, "Never used", "ACTIVE", true);
            option(w, f, multi, 2, unused, "Never used", "DELETED", false);
            option(w, f, multi, 3, b, "M", "INACTIVE", false);
            value(w, f, 11, multi, null, b); // retained while live
            assertNull(scalar(w, "SELECT public.hu010_write_value(?,?,12,?,NULL,ARRAY[]::uuid[])", f.tenant(), f.product(), multi));
            expectState("P0001", () -> value(w, f, 13, multi, null, b)); // historical does not make it selectable
            expectState("P0001", () -> option(w, f, multi, 4, b, "M", "DELETED", false));
            expectState("P0001", () -> edit(w, f, integer, 0, "INACTIVE", "M"));
            expectState("P0001", () -> edit(w, f, integer, 0, "DELETED", "CM"));
            assertEquals(1, edit(w, f, integer, 0, "INACTIVE", "CM"));
            expectState("P0001", () -> edit(w, f, integer, 1, "DELETED", "CM"));
            expectState("P0001", () -> value(w, f, 13, integer, "5"));
            assertEquals(13L, scalar(c, "SELECT version FROM product WHERE product_id=?", f.product()));
            assertEquals("CM", scalar(c, "SELECT unit_code_snapshot FROM product_attribute_value WHERE attribute_id=? AND ended_at IS NULL", integer));
            assertEquals(0L, scalar(c, "SELECT integer_value FROM product_attribute_value WHERE attribute_id=? AND ended_at IS NULL", integer));
            assertEquals("0.000000", scalar(c, "SELECT decimal_value::text FROM product_attribute_value WHERE attribute_id=? AND ended_at IS NULL", decimal));
            assertEquals(false, scalar(c, "SELECT boolean_value FROM product_attribute_value WHERE attribute_id=?", bool));
            assertEquals(b, scalar(c, "SELECT option_id FROM product_attribute_value_option WHERE value_id=?", full));
            assertEquals(0L, scalar(c, "SELECT count(*) FROM product_attribute_value WHERE attribute_id=? AND ended_at IS NULL", multi));
            assertEquals(2L, scalar(c, "SELECT count(*) FROM product_attribute_value WHERE attribute_id=? AND ended_at IS NOT NULL", multi));

            UUID variant = variant(c, f);
            expectState("P0001", () -> scalar(w, "SELECT public.hu010_write_value(?,?,0,?,'x',NULL)", f.tenant(), variant, text));
            expectState("23503", () -> execute(c, """
                    INSERT INTO product_attribute_value(tenant_id,product_id,attribute_id,data_type,product_structure_type,text_value,recorded_at)
                    VALUES (?,?,?,'TEXT','SIMPLE','x',clock_timestamp())
                    """, f.tenant(), variant, text));
            expectState("23514", () -> execute(c, """
                    INSERT INTO product_attribute_value(tenant_id,product_id,attribute_id,data_type,product_structure_type,date_value,recorded_at)
                    VALUES (?,?,?,'DATE','SIMPLE','infinity',clock_timestamp())
                    """, f.tenant(), f.product(), date));
            expectState("23514", () -> execute(c, """
                    INSERT INTO product_attribute_value(tenant_id,product_id,attribute_id,data_type,product_structure_type,recorded_at)
                    VALUES (?,?,?,'MULTI_SELECT','SIMPLE',clock_timestamp())
                    """, f.tenant(), f.product(), multi));
            expectState("23503", () -> execute(c, """
                    INSERT INTO product_attribute_value_option(tenant_id,value_id,attribute_id,option_id) VALUES (?,?,?,?)
                    """, f.tenant(), full, multi, a));
            execute(c, "UPDATE product SET status='ARCHIVED' WHERE product_id=?", f.product());
            assertEquals(2, edit(w, f, integer, 1, "DELETED", "CM"));
            expectState("P0001", () -> edit(w, f, integer, 2, "ACTIVE", "CM"));
            expectState("23505", () -> definition(w, f, "integer", "INTEGER", null));
            expectState("23001", () -> execute(c, "DELETE FROM product WHERE product_id=?", f.product()));
        }
    }

    @Test
    void associationHistoryAndPrivilegesAreEnforced() throws Exception {
        String db = database();
        ordinary(db).migrate();
        Fixture f;
        Fixture other;
        try (var c = owner(db)) {
            f = fixture(c);
            other = fixture(c);
            stage(c, db, JSON.createArrayNode(), false, false);
        }
        candidate(db).migrate();
        grantTemporaryWriter(db);
        try (var c = owner(db); var w = writer(db); var r = runtime(db)) {
            UUID id = definition(w, f, "setting", "TEXT", null);
            expectState("23503", () -> scalar(w, "SELECT public.hu010_write_association(?,?,0,?,true)", f.tenant(), id, other.category()));
            assertEquals(1L, scalar(w, "SELECT public.hu010_write_association(?,?,0,?,true)", f.tenant(), id, f.category()));
            expectState("P0001", () -> edit(w, f, id, 1, "DELETED", null));
            assertEquals(2L, scalar(w, "SELECT public.hu010_write_association(?,?,1,?,false)", f.tenant(), id, f.category()));
            assertEquals(3L, scalar(w, "SELECT public.hu010_write_association(?,?,2,?,NULL)", f.tenant(), id, f.category()));
            assertEquals(2L, scalar(c, "SELECT count(*) FROM category_attribute WHERE attribute_id=? AND ended_at IS NOT NULL", id));
            assertEquals(4, edit(w, f, id, 3, "DELETED", null));
            for (var connection : List.of(r, w)) {
                for (String sql : List.of("INSERT INTO attribute_definition DEFAULT VALUES",
                        "UPDATE attribute_definition SET code='different'",
                        "UPDATE attribute_definition SET data_type='DATE'",
                        "UPDATE product_attribute_value SET text_value='different'",
                        "UPDATE product_attribute_value_option SET option_id=gen_random_uuid()",
                        "DELETE FROM product_attribute_value", "TRUNCATE category_attribute",
                        "ALTER TABLE attribute_definition ADD COLUMN unwelcome integer",
                        "SET ROLE " + OWNER, "SELECT * FROM hu010_stage.approved_batch",
                        "SELECT * FROM product_attribute_value_legacy", "SELECT public.hu010_parse_integer('0')")) {
                    expectState("42501", () -> execute(connection, sql));
                }
            }
            expectState("42501", () -> definition(r, f, "denied", "TEXT", null));
            assertEquals(0L, scalar(c, """
                    SELECT count(*) FROM pg_proc p JOIN pg_namespace n ON n.oid=p.pronamespace
                    CROSS JOIN LATERAL aclexplode(coalesce(p.proacl,acldefault('f',p.proowner))) a
                    WHERE n.nspname='public' AND p.proname LIKE 'hu010_%' AND a.grantee=0 AND a.privilege_type='EXECUTE'
                    """));
            assertEquals(false, scalar(c, "SELECT pg_has_role(?,?,'MEMBER')", RUNTIME, OWNER));
            assertEquals(false, scalar(c, "SELECT pg_has_role(?,?,'MEMBER')", WRITER, OWNER));
            assertEquals(0L, scalar(c, """
                    SELECT count(*) FROM pg_proc p JOIN pg_namespace n ON n.oid=p.pronamespace
                    WHERE n.nspname='public' AND p.proname LIKE 'hu010_%' AND has_function_privilege(?,p.oid,'EXECUTE')
                    """, RUNTIME));
            assertEquals(0L, scalar(c, """
                    SELECT count(*) FROM pg_proc p JOIN pg_namespace n ON n.oid=p.pronamespace
                    WHERE n.nspname='public' AND p.proname LIKE 'hu010_%' AND p.prosecdef
                      AND (pg_get_userbyid(p.proowner) <> ? OR NOT ('search_path=pg_catalog, pg_temp'=ANY(p.proconfig)))
                    """, OWNER));
            assertEquals(4L, scalar(c, """
                    SELECT count(*) FROM permission WHERE permission_code IN
                     ('ATTRIBUTE_READ','ATTRIBUTE_CREATE','ATTRIBUTE_UPDATE','ATTRIBUTE_DELETE')
                    """));
            assertEquals(0L, scalar(c, "SELECT count(*) FROM role_permission WHERE permission_code LIKE 'ATTRIBUTE_%'"));
            UUID user = UUID.randomUUID();
            UUID member = UUID.randomUUID();
            UUID administrator = UUID.randomUUID();
            UUID custom = UUID.randomUUID();
            c.setAutoCommit(false);
            execute(c, "INSERT INTO user_account(user_id,oidc_issuer,oidc_subject) VALUES (?,'test-issuer','test-subject')", user);
            execute(c, "INSERT INTO tenant_membership(tenant_id,membership_id,user_id) VALUES (?,?,?)", f.tenant(), member, user);
            execute(c, "INSERT INTO app_role(tenant_id,role_id,code,name) VALUES (?,?,'TENANT_ADMIN','Administrator'),(?,?,'CUSTOM','Custom')",
                    f.tenant(), administrator, f.tenant(), custom);
            assertEquals(0L, scalar(c, "SELECT count(*) FROM role_permission WHERE tenant_id=? AND role_id=?", f.tenant(), administrator));
            for (String permission : List.of("TENANT_READ", "TENANT_MANAGE", "USER_MANAGE")) {
                execute(c, "INSERT INTO role_permission VALUES (?,?,?)", f.tenant(), administrator, permission);
            }
            execute(c, "INSERT INTO membership_role VALUES (?,?,?)", f.tenant(), member, administrator);
            c.commit();
            var ds = new PGSimpleDataSource();
            ds.setURL(url(db)); ds.setUser(RUNTIME); ds.setPassword(RUNTIME_SECRET);
            var lookup = new JdbcTenantPermissionLookup(ds);
            ActorId actor = new ActorId("test-issuer", "test-subject");
            assertTrue(lookup.hasPermissionAsAdministrator(actor, f.tenant(), "TENANT_MANAGE"));
            assertFalse(lookup.hasPermission(actor, f.tenant(), "ATTRIBUTE_READ"));
            execute(c, "INSERT INTO role_permission VALUES (?,?,'ATTRIBUTE_READ')", f.tenant(), custom);
            execute(c, "INSERT INTO membership_role VALUES (?,?,?)", f.tenant(), member, custom);
            c.commit();
            assertTrue(lookup.hasPermission(actor, f.tenant(), "ATTRIBUTE_READ"));
            assertFalse(lookup.hasPermission(actor, f.tenant(), "ATTRIBUTE_UPDATE"));
            assertFalse(lookup.hasPermission(actor, other.tenant(), "ATTRIBUTE_READ"));
            assertEquals(3L, scalar(c, "SELECT count(*) FROM role_permission WHERE role_id=?", administrator));
        }
    }

    @Test
    void r1InstallsCleanlyAndUpgradesV9WithoutRewritingData() throws Exception {
        assertNull(getClass().getClassLoader().getResource("db/migration/V10__attribute_atomic_mutations.sql"));
        assertNotNull(getClass().getClassLoader().getResource("db/hu010-candidate/V10__attribute_atomic_mutations.sql"));
        String clean = database();
        assertEquals(10, DatabaseStartup.migrateAndValidate(candidate(clean, "10")).migrationsExecuted);
        assertEquals(0, DatabaseStartup.migrateAndValidate(candidate(clean, "10")).migrationsExecuted);

        String upgrade = database();
        assertEquals(8, ordinary(upgrade).migrate().migrationsExecuted);
        Fixture f;
        UUID attribute;
        try (var c = owner(upgrade)) {
            f = fixture(c);
            attribute = legacy(c, f, "existing", "TEXT", null, "\"legacy text\"");
        }
        assertEquals(1, DatabaseStartup.migrateAndValidate(candidate(upgrade)).migrationsExecuted);
        grantTemporaryWriter(upgrade);
        UUID revision;
        try (var w = writer(upgrade)) {
            revision = value(w, f, 0, attribute, "V9 revision");
        }
        try (var c = owner(upgrade)) {
            var historyBefore = scalar(c, """
                    SELECT jsonb_agg(to_jsonb(v) ORDER BY v.value_id)::text FROM product_attribute_value v
                    """);
            var previousChecksums = scalar(c, """
                    SELECT array_agg(checksum ORDER BY installed_rank)::text FROM flyway_schema_history
                    """);
            assertEquals(1, DatabaseStartup.migrateAndValidate(candidate(upgrade, "10")).migrationsExecuted);
            assertEquals(0, DatabaseStartup.migrateAndValidate(candidate(upgrade, "10")).migrationsExecuted);
            assertEquals(previousChecksums, scalar(c, """
                    SELECT array_agg(checksum ORDER BY installed_rank)::text FROM flyway_schema_history WHERE version<>'10'
                    """));
            assertEquals(historyBefore, scalar(c, """
                    SELECT jsonb_agg(to_jsonb(v) ORDER BY v.value_id)::text FROM product_attribute_value v
                    """));
            assertEquals("\"legacy text\"", scalar(c, "SELECT value_json::text FROM product_attribute_value_legacy"));
            assertEquals(1L, productVersion(c, f));
            assertEquals(revision, liveRevision(c, f, attribute));
            assertTrue((Boolean) scalar(c, "SELECT has_function_privilege(?,?,'EXECUTE')", WRITER, VALUE));
            assertFalse((Boolean) scalar(c, "SELECT has_function_privilege(?,?,'EXECUTE')", WRITER, VALUES));
        }
        grantTemporaryWriter(upgrade, true);
        try (var w = writer(upgrade)) {
            assertNotEquals(revision, batch(w, f, 1, scalarChange(attribute, "V10 revision")).get(attribute));
        }
    }

    @Test
    void r1WritesMixedBatchWithOneCasAndPreservesOmittedRevision() throws Exception {
        String db = r1Database();
        try (var c = owner(db); var w = writer(db)) {
            Fixture f = fixture(c);
            UUID assign = definition(w, f, "assign", "TEXT", null);
            UUID retire = definition(w, f, "retire", "TEXT", null);
            UUID leave = definition(w, f, "leave", "TEXT", null);
            Map<UUID, UUID> previous = batch(w, f, 0, scalarChange(assign, "same text"),
                    scalarChange(retire, "live"), scalarChange(leave, "keep"));
            execute(c, "CREATE TABLE hu010_fixture_product_updates(old_version bigint,new_version bigint)");
            execute(c, """
                    CREATE FUNCTION public.hu010_fixture_count_product_update() RETURNS trigger LANGUAGE plpgsql AS $$
                    BEGIN
                        INSERT INTO public.hu010_fixture_product_updates VALUES (OLD.version,NEW.version);
                        RETURN NEW;
                    END $$
                    """);
            execute(c, """
                    CREATE TRIGGER hu010_fixture_product_update AFTER UPDATE OF version ON product
                    FOR EACH ROW EXECUTE FUNCTION public.hu010_fixture_count_product_update()
                    """);
            expectDiagnostic("22023", "EMPTY_CHANGES", () -> batch(w, f, 1));
            assertEquals(0L, scalar(c, "SELECT count(*) FROM hu010_fixture_product_updates"));

            Map<UUID, UUID> revisions = batch(w, f, 1, scalarChange(retire, null), scalarChange(assign, "same text"));
            assertEquals(2, revisions.size());
            assertTrue(revisions.containsKey(retire));
            assertNull(revisions.get(retire));
            assertFalse(revisions.containsKey(leave));
            assertNotEquals(previous.get(assign), revisions.get(assign));
            assertEquals(revisions.get(assign), liveRevision(c, f, assign));
            assertEquals(previous.get(leave), liveRevision(c, f, leave));
            assertEquals(2L, productVersion(c, f));
            assertEquals(1L, scalar(c, "SELECT count(*) FROM hu010_fixture_product_updates"));
            assertEquals("1/2", scalar(c, "SELECT old_version || '/' || new_version FROM hu010_fixture_product_updates"));
            assertEquals(true, scalar(c, """
                    SELECT old.ended_at = p.updated_at AND retiring.ended_at = p.updated_at
                       AND replacement.recorded_at = p.updated_at AND old.ended_at > old.recorded_at
                       AND retiring.ended_at > retiring.recorded_at
                    FROM product p, product_attribute_value old, product_attribute_value retiring,
                         product_attribute_value replacement
                    WHERE (p.tenant_id,p.product_id)=(?,?) AND old.value_id=? AND retiring.value_id=? AND replacement.value_id=?
                    """, f.tenant(), f.product(), previous.get(assign), previous.get(retire), revisions.get(assign)));
            expectDiagnostic("CC101", "VALUE_MISSING", () -> batch(w, f, 2, scalarChange(retire, null)));
            assertEquals(2L, productVersion(c, f));
            assertEquals(4L, scalar(c, "SELECT count(*) FROM product_attribute_value"));

            assertNull(value(w, f, 2, assign, null));
            assertEquals(3L, productVersion(c, f));
            assertEquals(2L, scalar(c, "SELECT count(*) FROM hu010_fixture_product_updates"));
            expectDiagnostic("CC102", "PRODUCT_VERSION", () -> value(w, f, 2, leave, "obsolete"));
        }
    }

    @Test
    void r1RollsBackPriorWritesOnRealLaterSqlFailureAndFailedCas() throws Exception {
        String db = r1Database();
        try (var c = owner(db); var w = writer(db)) {
            Fixture f = fixture(c);
            UUID first = definition(w, f, new UUID(0, 1), "first", "MULTI_SELECT", null);
            UUID second = definition(w, f, new UUID(0, 2), "second", "TEXT", null);
            UUID oldOption = UUID.randomUUID();
            UUID newOption = UUID.randomUUID();
            option(w, f, first, 0, oldOption, "old", "ACTIVE", true);
            option(w, f, first, 1, newOption, "new", "ACTIVE", true);
            var original = batch(w, f, 0, optionsChange(first, oldOption), scalarChange(second, "keep this"));
            execute(c, """
                    CREATE FUNCTION public.hu010_fixture_late_failure() RETURNS trigger LANGUAGE plpgsql AS $$
                    BEGIN
                        IF NOT EXISTS (SELECT 1 FROM public.product_attribute_value v
                            JOIN public.product_attribute_value_option o USING (tenant_id,value_id)
                            WHERE (v.tenant_id,v.product_id)=(NEW.tenant_id,NEW.product_id)
                              AND v.recorded_at=NEW.recorded_at AND v.ended_at IS NULL) THEN
                            RAISE EXCEPTION 'An earlier new value and its member were expected';
                        END IF;
                        RAISE EXCEPTION USING ERRCODE='P7501', MESSAGE='Synthetic downstream SQL failure';
                    END $$
                    """);
            execute(c, """
                    CREATE TRIGGER hu010_fixture_fail_late BEFORE INSERT ON product_attribute_value
                    FOR EACH ROW WHEN (NEW.text_value='reject-second') EXECUTE FUNCTION public.hu010_fixture_late_failure()
                    """);
            expectState("P7501", () -> batch(w, f, 1, scalarChange(second, "reject-second"), optionsChange(first, newOption)));
            assertEquals(original.get(first), liveRevision(c, f, first));
            assertEquals(original.get(second), liveRevision(c, f, second));
            assertEquals(oldOption, scalar(c, "SELECT option_id FROM product_attribute_value_option"));
            assertEquals(1L, productVersion(c, f));
            assertEquals(2L, scalar(c, "SELECT count(*) FROM product_attribute_value"));

            execute(c, """
                    CREATE FUNCTION public.hu010_fixture_suppress_cas() RETURNS trigger LANGUAGE plpgsql AS $$
                    BEGIN RETURN NULL; END $$
                    """);
            execute(c, """
                    CREATE TRIGGER hu010_fixture_suppress_cas BEFORE UPDATE OF version ON product
                    FOR EACH ROW EXECUTE FUNCTION public.hu010_fixture_suppress_cas()
                    """);
            expectDiagnostic("CC106", "PRODUCT_CAS", () -> batch(w, f, 1, optionsChange(first, newOption), scalarChange(second, null)));
            assertEquals(original.get(first), liveRevision(c, f, first));
            assertEquals(original.get(second), liveRevision(c, f, second));
            assertEquals(oldOption, scalar(c, "SELECT option_id FROM product_attribute_value_option"));
            assertEquals(1L, productVersion(c, f));
            assertEquals(2L, scalar(c, "SELECT count(*) FROM product_attribute_value"));
        }
    }

    @Test
    void r1DiagnosesTenantScopeProductStatesAndInvalidChanges() throws Exception {
        String db = r1Database();
        try (var c = owner(db); var w = writer(db)) {
            Fixture f = fixture(c);
            Fixture other = fixture(c);
            UUID text = definition(w, f, "text", "TEXT", null);
            UUID foreign = definition(w, other, "foreign", "TEXT", null);
            UUID selection = definition(w, f, "selection", "MULTI_SELECT", null);
            UUID anotherSelection = definition(w, f, "another-selection", "SINGLE_SELECT", null);
            UUID active = UUID.randomUUID();
            UUID deleted = UUID.randomUUID();
            UUID wrongAttribute = UUID.randomUUID();
            option(w, f, selection, 0, active, "active", "ACTIVE", true);
            option(w, f, selection, 1, deleted, "deleted", "ACTIVE", true);
            option(w, f, selection, 2, deleted, "deleted", "DELETED", false);
            option(w, f, anotherSelection, 0, wrongAttribute, "elsewhere", "ACTIVE", true);

            var wrongProduct = new Fixture(f.tenant(), f.category(), other.product());
            expectDiagnostic("22023", "DUPLICATE_ATTRIBUTE", () -> batch(w, wrongProduct, 0,
                    scalarChange(text, "a"), scalarChange(text, "b").put("attributeId", text.toString().toUpperCase(java.util.Locale.ROOT))));
            expectDiagnostic("CC101", "PRODUCT_MISSING", () -> batch(w, wrongProduct, 0, scalarChange(text, "x")));
            expectDiagnostic("CC101", "DEFINITION_MISSING", () -> batch(w, f, 0, scalarChange(foreign, "x")));
            expectDiagnostic("CC102", "PRODUCT_VERSION", () -> batch(w, f, 1, scalarChange(text, "x")));
            expectDiagnostic("22023", "CHANGE_SHAPE", () -> batch(w, f, 0, scalarChange(text, "x").put("scalar", 1)));
            expectDiagnostic("22023", "CHANGE_SHAPE", () -> batch(w, f, 0, JSON.createObjectNode().put("attributeId", text.toString())));
            expectState("22023", () -> batch(w, f, -1, scalarChange(text, "x")));
            expectState("22023", () -> batchPayload(w, f, null, JSON.createArrayNode().add(scalarChange(text, "x"))));
            expectDiagnostic("22023", "OPTION_SHAPE", () -> batch(w, f, 0,
                    JSON.createObjectNode().put("attributeId", selection.toString()).set("optionIds", JSON.createArrayNode().addNull())));
            expectDiagnostic("22023", "DUPLICATE_OPTION", () -> batch(w, f, 0, optionsChange(selection, active, active)));
            expectDiagnostic("CC105", "SELECTION_OPTION_MISSING", () -> batch(w, f, 0, optionsChange(selection, wrongAttribute)));
            expectDiagnostic("CC105", "SELECTION_OPTION_DELETED", () -> batch(w, f, 0, optionsChange(selection, deleted)));
            expectDiagnostic("22023", "VALUE_SHAPE", () -> batch(w, f, 0, optionsChange(anotherSelection)));
            assertEquals(0L, productVersion(c, f));
            assertEquals(0L, scalar(c, "SELECT count(*) FROM product_attribute_value"));

            var variantProduct = new Fixture(f.tenant(), f.category(), variant(c, f));
            expectDiagnostic("CC103", "PRODUCT_VARIANT", () -> batch(w, variantProduct, 0, scalarChange(text, "x")));
            execute(c, "UPDATE product SET status='ARCHIVED' WHERE product_id=?", f.product());
            expectDiagnostic("CC103", "PRODUCT_ARCHIVED", () -> batch(w, f, 0, scalarChange(text, "x")));
            assertEquals("grande", scalar(c, "SELECT variant_attributes->>'size' FROM product WHERE product_id=?", variantProduct.product()));
        }
    }

    @Test
    void r1RetainsSevenTypedValuesAndOneMonotonicInstant() throws Exception {
        String db = r1Database();
        try (var c = owner(db); var w = writer(db)) {
            Fixture f = fixture(c);
            UUID text = definition(w, f, "t", "TEXT", null);
            UUID integer = definition(w, f, "i", "INTEGER", "CM");
            UUID decimal = definition(w, f, "d", "DECIMAL", "KG");
            UUID flag = definition(w, f, "b", "BOOLEAN", null);
            UUID date = definition(w, f, "day", "DATE", null);
            UUID single = definition(w, f, "single", "SINGLE_SELECT", null);
            UUID multi = definition(w, f, "multi", "MULTI_SELECT", null);
            UUID singleChoice = UUID.randomUUID();
            UUID multiChoice = UUID.randomUUID();
            UUID anotherChoice = UUID.randomUUID();
            option(w, f, single, 0, singleChoice, "Single", "ACTIVE", true);
            option(w, f, multi, 0, multiChoice, "One", "ACTIVE", true);
            option(w, f, multi, 1, anotherChoice, "Two", "ACTIVE", true);
            var originals = batch(w, f, 0, scalarChange(text, "é".repeat(2000)),
                    scalarChange(integer, "-9223372036854775808"), scalarChange(decimal, "999999999999.999999"),
                    scalarChange(flag, "false"), scalarChange(date, "2024-02-29"),
                    optionsChange(single, singleChoice), optionsChange(multi, anotherChoice, multiChoice));
            assertEquals(7, originals.size());
            assertEquals(2000, scalar(c, "SELECT char_length(text_value) FROM product_attribute_value WHERE value_id=?", originals.get(text)));
            assertEquals(Long.MIN_VALUE, scalar(c, "SELECT integer_value FROM product_attribute_value WHERE value_id=?", originals.get(integer)));
            assertEquals("999999999999.999999", scalar(c, "SELECT decimal_value::text FROM product_attribute_value WHERE value_id=?", originals.get(decimal)));
            assertEquals(false, scalar(c, "SELECT boolean_value FROM product_attribute_value WHERE value_id=?", originals.get(flag)));
            assertEquals("2024-02-29", scalar(c, "SELECT date_value::text FROM product_attribute_value WHERE value_id=?", originals.get(date)));
            assertEquals(singleChoice, scalar(c, "SELECT single_option_id FROM product_attribute_value WHERE value_id=?", originals.get(single)));
            assertEquals(2L, scalar(c, "SELECT count(*) FROM product_attribute_value_option WHERE value_id=?", originals.get(multi)));
            assertEquals("CM/true", scalar(c, "SELECT unit_code_snapshot || '/' || unit_snapshot_known FROM product_attribute_value WHERE value_id=?",
                    originals.get(integer)));
            assertEquals("KG/true", scalar(c, "SELECT unit_code_snapshot || '/' || unit_snapshot_known FROM product_attribute_value WHERE value_id=?",
                    originals.get(decimal)));
            expectState("22003", () -> batch(w, f, 1, scalarChange(integer, "9223372036854775808")));
            expectState("22023", () -> batch(w, f, 1, scalarChange(decimal, "0.0000000")));
            expectState("22023", () -> batch(w, f, 1, scalarChange(decimal, "1e3")));
            expectState("22023", () -> batch(w, f, 1, scalarChange(text, "x".repeat(2001))));
            expectState("22023", () -> batch(w, f, 1, scalarChange(flag, "TRUE")));
            expectState("22008", () -> batch(w, f, 1, scalarChange(date, "2023-02-29")));
            expectState("22023", () -> batch(w, f, 1, scalarChange(date, "infinity")));

            option(w, f, single, 1, singleChoice, "Single", "INACTIVE", false);
            option(w, f, multi, 2, multiChoice, "One", "INACTIVE", false);
            edit(w, f, decimal, 0, "INACTIVE", "KG");
            expectDiagnostic("CC103", "DEFINITION_INACTIVE", () -> batch(w, f, 1, scalarChange(decimal, "1")));
            execute(c, "UPDATE product_attribute_value SET recorded_at='2099-01-01Z' WHERE value_id=?", originals.get(multi));
            var next = batch(w, f, 1, optionsChange(single, singleChoice), optionsChange(multi, multiChoice), scalarChange(decimal, null));
            assertEquals(3, next.size());
            assertEquals(2L, productVersion(c, f));
            assertEquals(true, scalar(c, """
                    SELECT count(*)=5 AND count(DISTINCT stamp)=1 AND min(stamp)='2099-01-01Z'::timestamptz + interval '1 microsecond'
                    FROM (SELECT recorded_at AS stamp FROM product_attribute_value WHERE value_id IN (?,?)
                          UNION ALL SELECT ended_at FROM product_attribute_value WHERE value_id IN (?,?,?)) s
                    """, next.get(single), next.get(multi), originals.get(single), originals.get(multi), originals.get(decimal)));
            assertEquals(multiChoice, scalar(c, "SELECT option_id FROM product_attribute_value_option WHERE value_id=?", next.get(multi)));
            assertEquals(2L, scalar(c, "SELECT count(*) FROM product_attribute_value_option WHERE value_id=?", originals.get(multi)));
            assertNull(batch(w, f, 2, optionsChange(multi)).get(multi));
            expectDiagnostic("CC105", "SELECTION_OPTION_INACTIVE", () -> batch(w, f, 3, optionsChange(multi, multiChoice)));
            assertEquals(3L, productVersion(c, f));
            assertEquals(originals.get(integer), liveRevision(c, f, integer));
        }
    }

    @Test
    void r1DefinitionOptionAssociationDiagnosticsKeepNativeConstraints() throws Exception {
        String db = r1Database();
        try (var c = owner(db); var w = writer(db)) {
            Fixture f = fixture(c);
            Fixture other = fixture(c);
            UUID integer = definition(w, f, "integer", "INTEGER", "CM");
            UUID selection = definition(w, f, "selection", "SINGLE_SELECT", null);
            UUID choice = UUID.randomUUID();
            UUID missing = UUID.randomUUID();
            option(w, f, selection, 0, choice, " Choice ", "ACTIVE", true);
            assertConstraint("23505", "attribute_definition_tenant_id_code_key", () -> definition(w, f, "integer", "INTEGER", null));
            assertConstraint("23505", "uq_hu010_option_label", () -> option(w, f, selection, 1, missing, "choice", "ACTIVE", true));
            assertConstraint("23503", "category_attribute_tenant_id_category_id_fkey", () -> association(w, f, integer, 0, other.category(), true));
            expectDiagnostic("CC101", "DEFINITION_MISSING", () -> edit(w, f, missing, 0, "ACTIVE", null));
            expectDiagnostic("CC102", "DEFINITION_VERSION", () -> option(w, f, selection, 0, missing, "anything", "ACTIVE", true));
            expectDiagnostic("CC101", "OPTION_MISSING", () -> option(w, f, selection, 1, missing, "anything", "INACTIVE", false));
            expectDiagnostic("CC101", "ASSOCIATION_MISSING", () -> association(w, f, integer, 0, f.category(), null));
            assertEquals(1L, association(w, f, integer, 0, f.category(), true));
            expectDiagnostic("CC104", "DEFINITION_LIVE_REFERENCES", () -> edit(w, f, integer, 1, "DELETED", "CM"));
            assertEquals(2L, association(w, f, integer, 1, f.category(), null));
            execute(c, "UPDATE category SET status='DELETED' WHERE (tenant_id,category_id)=(?,?)", f.tenant(), f.category());
            expectDiagnostic("CC103", "CATEGORY_DELETED", () -> association(w, f, integer, 2, f.category(), true));
            batch(w, f, 0, scalarChange(integer, "1"), optionsChange(selection, choice));
            expectDiagnostic("CC104", "UNIT_HISTORY", () -> edit(w, f, integer, 2, "INACTIVE", "M"));
            expectDiagnostic("CC104", "OPTION_HISTORY", () -> option(w, f, selection, 1, choice, "Choice", "DELETED", false));
            assertEquals(2L, scalar(c, "SELECT version FROM attribute_definition WHERE attribute_id=?", integer));
            assertEquals(1L, scalar(c, "SELECT version FROM attribute_definition WHERE attribute_id=?", selection));
            UUID deletable = definition(w, f, "deletable", "TEXT", null);
            edit(w, f, deletable, 0, "DELETED", null);
            expectDiagnostic("CC103", "DEFINITION_DELETED", () -> edit(w, f, deletable, 1, "ACTIVE", null));
        }
    }

    @Test
    void r1ConcurrentBatchesSeeCommitAndRollbackUnderTheCatalogLock() throws Exception {
        String db = r1Database();
        Fixture one;
        Fixture two;
        try (var c = owner(db)) {
            one = fixture(c);
            two = fixture(c);
        }
        try (var pool = Executors.newVirtualThreadPerTaskExecutor(); var first = writer(db); var waiter = writer(db);
             var independent = writer(db); var observer = admin(db)) {
            UUID a = definition(first, one, "a", "TEXT", null);
            UUID b = definition(first, one, "b", "TEXT", null);
            UUID other = definition(independent, two, "a", "TEXT", null);
            first.setAutoCommit(false);
            waiter.setAutoCommit(false);
            int firstPid = (int) scalar(first, "SELECT pg_backend_pid()");
            int waiterPid = (int) scalar(waiter, "SELECT pg_backend_pid()");
            var committed = batch(first, one, 0, scalarChange(a, "winner"), scalarChange(b, "winner"));
            var stale = pool.submit(() -> {
                expectDiagnostic("CC102", "PRODUCT_VERSION", () -> batch(waiter, one, 0, scalarChange(a, "stale"), scalarChange(b, "stale")));
                waiter.rollback();
                return null;
            });
            awaitBlocking(observer, waiterPid, firstPid, "advisory");
            assertNotNull(batch(independent, two, 0, scalarChange(other, "independent")).get(other));
            assertEquals(1L, productVersion(observer, two));
            assertEquals(0L, productVersion(observer, one));
            assertFalse(stale.isDone());
            first.commit();
            stale.get(8, TimeUnit.SECONDS);
            assertEquals(1L, productVersion(observer, one));
            assertEquals(committed.get(a), liveRevision(observer, one, a));
            assertEquals(committed.get(b), liveRevision(observer, one, b));

            var abandoned = batch(first, one, 1, scalarChange(a, "rolled back"), scalarChange(b, "rolled back"));
            var proceeds = pool.submit(() -> batch(waiter, one, 1, scalarChange(a, "after rollback"), scalarChange(b, "after rollback")));
            awaitBlocking(observer, waiterPid, firstPid, "advisory");
            var waitedUntil = scalar(observer, "SELECT clock_timestamp()");
            first.rollback();
            var afterRollback = proceeds.get(8, TimeUnit.SECONDS);
            waiter.commit();
            assertEquals(2L, productVersion(observer, one));
            assertEquals(0L, scalar(observer, "SELECT count(*) FROM product_attribute_value WHERE value_id IN (?,?)",
                    abandoned.get(a), abandoned.get(b)));
            assertEquals(true, scalar(observer, """
                    SELECT count(*)=2 AND count(DISTINCT recorded_at)=1 AND min(recorded_at)>?::timestamptz
                    FROM product_attribute_value WHERE value_id IN (?,?) AND ended_at IS NULL
                    """, waitedUntil, afterRollback.get(a), afterRollback.get(b)));

            batch(first, one, 2, scalarChange(a, "held"), scalarChange(b, "held"));
            execute(waiter, "SET LOCAL lock_timeout='8s'");
            long started = System.nanoTime();
            var timedOut = pool.submit(() -> {
                expectState("55P03", () -> batch(waiter, one, 2, scalarChange(a, "never written")));
                waiter.rollback();
                return null;
            });
            awaitBlocking(observer, waiterPid, firstPid, "advisory");
            timedOut.get(6, TimeUnit.SECONDS);
            assertTrue(System.nanoTime() - started >= Duration.ofSeconds(2).toNanos());
            first.rollback();
            execute(waiter, "SET LOCAL lock_timeout='8s'");
            batch(waiter, one, 2, scalarChange(a, "after timeout"));
            assertEquals("8s", scalar(waiter, "SHOW lock_timeout"));
            waiter.commit();

            independent.setTransactionIsolation(Connection.TRANSACTION_REPEATABLE_READ);
            expectState("22023", () -> batch(independent, one, 3, scalarChange(a, "wrong isolation")));
            assertEquals(3L, productVersion(observer, one));
        }
    }

    @Test
    void r1AclAllowsOnlyTemporaryEntrypointsAndDeniesInternalWrites() throws Exception {
        String db = database();
        String inherited = "hu010_fixture_inherited";
        ordinary(db).migrate();
        Fixture f;
        try (var c = owner(db)) {
            f = fixture(c);
            stage(c, db, JSON.createArrayNode(), false, false);
        }
        candidate(db, "10").migrate();
        try (var c = admin(db)) {
            assertEquals(0L, scalar(c, """
                    SELECT count(*) FROM pg_proc p JOIN pg_namespace n ON n.oid=p.pronamespace
                    CROSS JOIN LATERAL aclexplode(coalesce(p.proacl,acldefault('f',p.proowner))) a
                    WHERE n.nspname='public' AND p.proname LIKE 'hu010_%' AND a.grantee=0 AND a.privilege_type='EXECUTE'
                    """));
            assertEquals(0L, scalar(c, """
                    SELECT count(*) FROM pg_proc p JOIN pg_namespace n ON n.oid=p.pronamespace
                    WHERE n.nspname='public' AND p.proname LIKE 'hu010_%'
                       AND (has_function_privilege(?,p.oid,'EXECUTE') OR has_function_privilege(?,p.oid,'EXECUTE'))
                    """, RUNTIME, WRITER));
            assertEquals(0L, scalar(c, """
                    SELECT count(*) FROM pg_proc p JOIN pg_namespace n ON n.oid=p.pronamespace
                    WHERE n.nspname='public' AND p.proname LIKE 'hu010_%'
                      AND (pg_get_userbyid(p.proowner) <> ? OR ('search_path=pg_catalog, pg_temp'=ANY(p.proconfig)) IS DISTINCT FROM TRUE)
                    """, OWNER));
            for (String role : List.of(RUNTIME, WRITER)) {
                assertFalse((Boolean) scalar(c, "SELECT pg_has_role(?,?,'MEMBER')", role, OWNER));
            }
            execute(c, "CREATE ROLE " + inherited + " NOLOGIN");
            execute(c, "GRANT " + WRITER + " TO " + inherited + " WITH INHERIT TRUE");
        }
        grantTemporaryWriter(db, true);
        try (var w = writer(db); var runtime = runtime(db); var member = admin(db)) {
            execute(member, "SET ROLE " + inherited);
            UUID attr = definition(w, f, "allowed", "TEXT", null);
            expectState("42501", () -> batch(runtime, f, 0, scalarChange(attr, "denied")));
            expectState("42501", () -> value(runtime, f, 0, attr, "denied"));
            assertNotNull(batch(member, f, 0, scalarChange(attr, "inherited public entrypoint")).get(attr));
            for (Connection login : List.of(w, runtime, member)) {
                assertFalse((Boolean) scalar(login, "SELECT has_function_privilege(current_user,?,'EXECUTE')", VALUE_STEP));
                assertFalse((Boolean) scalar(login, "SELECT has_function_privilege(current_user,?,'EXECUTE')", DEFINITION_GUARD));
                expectState("42501", () -> scalar(login, "SELECT public.hu010_apply_value_changes(?,?,1,'[]'::jsonb)", f.tenant(), f.product()));
                expectState("42501", () -> scalar(login, "SELECT public.hu010_definition_for_write(?,?,0)", f.tenant(), attr));
                expectState("42501", () -> scalar(login, "SELECT public.hu010_parse_integer('1')"));
                expectState("42501", () -> scalar(login, "SELECT public.hu010_lock_catalog(?)", f.tenant()));
                for (String table : List.of("attribute_definition", "attribute_option", "category_attribute",
                        "product_attribute_value", "product_attribute_value_option", "product_attribute_value_legacy",
                        "attribute_definition_legacy", "attribute_legacy_option_use")) {
                    assertFalse((Boolean) scalar(login, "SELECT has_table_privilege(current_user,?,'SELECT,INSERT,UPDATE,DELETE,TRUNCATE,REFERENCES,TRIGGER')", "public." + table));
                    assertFalse((Boolean) scalar(login, "SELECT has_any_column_privilege(current_user,?,'SELECT,INSERT,UPDATE,REFERENCES')", "public." + table));
                    expectState("42501", () -> execute(login, "DELETE FROM public." + table + " WHERE false"));
                }
                expectState("42501", () -> execute(login, "SELECT * FROM hu010_stage.approved_batch"));
                expectState("42501", () -> execute(login, "SELECT * FROM product_attribute_value_legacy"));
            }
        }
    }

    private static String r1Database() throws SQLException {
        String db = database();
        candidate(db, "10").migrate();
        grantTemporaryWriter(db, true);
        return db;
    }

    private static ObjectNode scalarChange(UUID attribute, String value) {
        return JSON.createObjectNode().put("attributeId", attribute.toString()).put("scalar", value);
    }

    private static ObjectNode optionsChange(UUID attribute, UUID... options) {
        var entry = JSON.createObjectNode().put("attributeId", attribute.toString());
        var ids = entry.putArray("optionIds");
        for (UUID option : options) ids.add(option.toString());
        return entry;
    }

    private static Map<UUID, UUID> batch(Connection c, Fixture f, long expectedVersion, ObjectNode... entries) throws SQLException {
        var payload = JSON.createArrayNode();
        for (ObjectNode entry : entries) payload.add(entry);
        return batchPayload(c, f, expectedVersion, payload);
    }

    private static Map<UUID, UUID> batchPayload(Connection c, Fixture f, Long expectedVersion, ArrayNode payload) throws SQLException {
        var revisions = new LinkedHashMap<UUID, UUID>();
        try (var s = statement(c, "SELECT version,attribute_id,revision_id FROM public.hu010_write_values(?,?,?,?::jsonb)",
                f.tenant(), f.product(), expectedVersion, payload.toString()); var r = s.executeQuery()) {
            while (r.next()) {
                assertEquals(expectedVersion + 1, r.getLong("version"));
                UUID attribute = r.getObject("attribute_id", UUID.class);
                assertFalse(revisions.containsKey(attribute));
                revisions.put(attribute, r.getObject("revision_id", UUID.class));
            }
        }
        assertEquals(payload.size(), revisions.size());
        return revisions;
    }

    private static Object productVersion(Connection c, Fixture f) throws SQLException {
        return scalar(c, "SELECT version FROM product WHERE (tenant_id,product_id)=(?,?)", f.tenant(), f.product());
    }

    private static Object liveRevision(Connection c, Fixture f, UUID id) throws SQLException {
        return scalar(c, "SELECT value_id FROM product_attribute_value WHERE (tenant_id,product_id,attribute_id)=(?,?,?) AND ended_at IS NULL",
                f.tenant(), f.product(), id);
    }

    private static Object association(Connection c, Fixture f, UUID id, long version, UUID category, Boolean required) throws SQLException {
        return scalar(c, "SELECT public.hu010_write_association(?,?,?,?,?)", f.tenant(), id, version, category, required);
    }

    private static void expectDiagnostic(String state, String detail, Executable action) {
        var failure = assertThrows(PSQLException.class, action);
        assertEquals(state, failure.getSQLState(), failure::getMessage);
        assertEquals(detail, failure.getServerErrorMessage().getDetail());
    }

    private static void assertConstraint(String state, String constraint, Executable action) {
        var failure = assertThrows(PSQLException.class, action);
        assertEquals(state, failure.getSQLState(), failure::getMessage);
        assertEquals(constraint, failure.getServerErrorMessage().getConstraint());
    }

    private static UUID definition(Connection c, Fixture f, String code, String type, String unit) throws SQLException {
        return definition(c, f, UUID.randomUUID(), code, type, unit);
    }

    private static UUID definition(Connection c, Fixture f, UUID id, String code, String type, String unit) throws SQLException {
        return (UUID) scalar(c, "SELECT public.hu010_create_definition(?,?,?, 'Repeated name',NULL,?,?,NULL,false,false)",
                f.tenant(), id, code, type, unit);
    }

    private static long edit(Connection c, Fixture f, UUID id, long version, String status, String unit) throws SQLException {
        return (Long) scalar(c, "SELECT public.hu010_edit_definition(?,?,?,'Repeated name',NULL,?,NULL,false,false,?)",
                f.tenant(), id, version, unit, status);
    }

    private static UUID value(Connection c, Fixture f, long version, UUID id, String raw, UUID... options) throws SQLException {
        java.sql.Array arr = options.length == 0 ? null : c.createArrayOf("uuid", options);
        try { return (UUID) scalar(c, "SELECT public.hu010_write_value(?,?,?, ?,?,?::uuid[])",
                f.tenant(), f.product(), version, id, raw, arr); }
        finally { if (arr != null) arr.free(); }
    }

    private static ObjectNode mapping(ArrayNode dest, Fixture f, UUID id, String oldType, String type) {
        return dest.addObject().put("tenant_id", f.tenant().toString()).put("attribute_id", id.toString())
                .put("legacy_type", oldType).put("target_type", type);
    }

    private static void optionMap(ArrayNode dest, String old, UUID id, String label) {
        dest.addObject().put("legacy", old).put("option_id", id.toString()).put("label", label);
    }

    private static String sourceHash(Connection c) throws SQLException {
        return (String) scalar(c, """
                SELECT encode(sha256(convert_to(jsonb_build_array(
                    (SELECT coalesce(jsonb_agg(jsonb_build_array(tenant_id,attribute_id,category_id,code,name,data_type,required,options_json,
                        extract(epoch FROM created_at))
                        ORDER BY tenant_id,attribute_id),'[]') FROM public.attribute_definition),
                    (SELECT coalesce(jsonb_agg(jsonb_build_array(tenant_id,product_id,attribute_id,value_json)
                        ORDER BY tenant_id,product_id,attribute_id),'[]') FROM public.product_attribute_value),
                    (SELECT coalesce(jsonb_agg(jsonb_build_array(tenant_id,category_id,parent_category_id,status)
                        ORDER BY tenant_id,category_id),'[]') FROM public.category),
                    (SELECT coalesce(jsonb_agg(jsonb_build_array(tenant_id,product_id,category_id,structure_type,status,variant_attributes)
                        ORDER BY tenant_id,product_id),'[]') FROM public.product),
                    (SELECT coalesce(jsonb_agg(jsonb_build_array(tenant_id,product_id,category_id)
                        ORDER BY tenant_id,product_id,category_id),'[]') FROM public.product_secondary_category)
                )::text,'UTF8')),'hex')
                """);
    }

    private static void stage(Connection c, String db, ArrayNode mapping, boolean badSource, boolean badMap) throws SQLException {
        try (var provisioning = admin(db)) {
            execute(provisioning, "CREATE SCHEMA hu010_stage AUTHORIZATION " + OWNER);
        }
        execute(c, "REVOKE ALL ON SCHEMA hu010_stage FROM PUBLIC");
        execute(c, """
                CREATE TABLE hu010_stage.approved_batch (
                    destination text NOT NULL, source_version integer NOT NULL, format_version integer NOT NULL,
                    batch_id uuid PRIMARY KEY, approval text NOT NULL, source_sha256 text NOT NULL,
                    mapping_sha256 text NOT NULL, mappings jsonb NOT NULL)
                """);
        String document = mapping.toString();
        String mapHash = (String) scalar(c, "SELECT encode(sha256(convert_to(?::jsonb::text,'UTF8')),'hex')", document);
        execute(c, """
                INSERT INTO hu010_stage.approved_batch VALUES (?,8,1,?,'fixture-only',?,?,?::jsonb)
                """, db + "/public", UUID.randomUUID(), badSource ? "0".repeat(64) : sourceHash(c),
                badMap ? "0".repeat(64) : mapHash, document);
    }

    private static Fixture fixture(Connection c) throws SQLException {
        var f = new Fixture(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID());
        execute(c, "INSERT INTO tenant(tenant_id,slug,legal_name,display_name) VALUES (?,?,'Fixture','Fixture')",
                f.tenant(), "fixture-" + f.tenant());
        execute(c, "INSERT INTO category(tenant_id,category_id,code,name) VALUES (?,?,'fixture','Fixture')", f.tenant(), f.category());
        execute(c, "INSERT INTO product(tenant_id,product_id,category_id,sku,name) VALUES (?,?,?,'FIXTURE','Fixture')",
                f.tenant(), f.product(), f.category());
        return f;
    }

    private static UUID variant(Connection c, Fixture f) throws SQLException {
        UUID parent = UUID.randomUUID();
        UUID child = UUID.randomUUID();
        execute(c, "INSERT INTO product(tenant_id,product_id,category_id,name,structure_type) VALUES (?,?,?,'Variable','VARIABLE')",
                f.tenant(), parent, f.category());
        execute(c, """
                INSERT INTO product(tenant_id,product_id,category_id,sku,name,structure_type,parent_id,variant_attributes)
                VALUES (?,?,?,'VARIANT','Variant','VARIANT',?,'{"size":"grande"}')
                """, f.tenant(), child, f.category(), parent);
        return child;
    }

    private static UUID legacy(Connection c, Fixture f, String code, String type, String options, String value) throws SQLException {
        UUID id = UUID.randomUUID();
        execute(c, "INSERT INTO attribute_definition(tenant_id,attribute_id,category_id,code,name,data_type,options_json)"
                + " VALUES (?,?,?,?,?,?,?::jsonb)", f.tenant(), id, f.category(), code, "Fixture", type, options);
        if (value != null) execute(c, "INSERT INTO product_attribute_value VALUES (?,?,?,?::jsonb)", f.tenant(), f.product(), id, value);
        return id;
    }

    private record Fixture(UUID tenant, UUID category, UUID product) {}

    private static PreparedStatement statement(Connection c, String sql, Object... args) throws SQLException {
        var statement = c.prepareStatement(sql);
        for (int i = 0; i < args.length; i++) statement.setObject(i + 1, args[i]);
        statement.setQueryTimeout(12);
        return statement;
    }

    private static Object scalar(Connection c, String sql, Object... args) throws SQLException {
        try (var s = statement(c, sql, args); var r = s.executeQuery()) {
            assertTrue(r.next(), sql);
            return r.getObject(1);
        }
    }

    private static void execute(Connection c, String sql, Object... args) throws SQLException {
        try (var s = statement(c, sql, args)) {
            s.execute();
        }
    }

    private static long option(Connection c, Fixture f, UUID id, long version, UUID opt, String label, String status, boolean create) throws SQLException {
        return (Long) scalar(c, "SELECT public.hu010_write_option(?,?,?,?,?,NULL,?,?)", f.tenant(), id, version, opt, label, status, create);
    }

    private static void expectState(String expected, org.junit.jupiter.api.function.Executable action) {
        assertEquals(expected, assertThrows(SQLException.class, action).getSQLState());
    }
}

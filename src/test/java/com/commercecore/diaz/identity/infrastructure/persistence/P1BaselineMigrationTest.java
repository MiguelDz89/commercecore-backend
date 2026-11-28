package com.commercecore.diaz.identity.infrastructure.persistence;

import com.commercecore.diaz.platform.database.DatabaseStartup;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;

import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.exception.FlywayValidateException;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.lifecycle.Startables;
import org.testcontainers.utility.DockerImageName;

import static org.junit.jupiter.api.Assertions.*;

class P1BaselineMigrationTest {
    private static final String OWNER = "commercecore_owner";
    private static final String MIGRATOR = "commercecore_migrator";
    private static final String RUNTIME = "commercecore_runtime";
    private static final String ADMIN = "p1_fixture_admin";
    private static final String DATABASE = "p1_ephemeral_only";
    private static final String ADMIN_SECRET = UUID.randomUUID().toString();
    private static final String MIGRATOR_SECRET = UUID.randomUUID().toString();
    private static final String RUNTIME_SECRET = UUID.randomUUID().toString();
    private static final Duration TIMEOUT = Duration.ofSeconds(15);

    private static GenericContainer<?> historical;
    private static GenericContainer<?> candidate;
    private static Flyway historyFlyway;
    private static Flyway candidateFlyway;

    @BeforeAll
    static void installBothSchemas() throws SQLException {
        historical = database();
        candidate = database();
        Startables.deepStart(Stream.of(historical, candidate)).join();
        assertNotEquals(historical.getContainerId(), candidate.getContainerId());
        assertNotEquals(url(historical), url(candidate));

        // Only the disposable bootstrap administrator provisions login roles.
        // The Flyway login can assume the owner but has no CREATEROLE.
        DatabaseStartup.provision(url(candidate), ADMIN, ADMIN_SECRET, MIGRATOR_SECRET, RUNTIME_SECRET);
        DatabaseStartup.provision(url(historical), ADMIN, ADMIN_SECRET, MIGRATOR_SECRET, RUNTIME_SECRET);

        historyFlyway = Flyway.configure().dataSource(url(historical), MIGRATOR, MIGRATOR_SECRET)
                .initSql("SET ROLE " + OWNER).locations("classpath:db/p1-history").load();
        candidateFlyway = Flyway.configure().dataSource(url(candidate), MIGRATOR, MIGRATOR_SECRET)
                .locations(DatabaseStartup.LOCATION).initSql("SET ROLE commercecore_owner").target("6")
                .ignoreMigrationPatterns("*:future", "*:pending").load();
        assertEquals(13, historyFlyway.migrate().migrationsExecuted);
        assertEquals(6, DatabaseStartup.migrateAndValidate(candidateFlyway).migrationsExecuted);
        try (var c = admin(candidate)) {
            assertEquals(0L, scalar(c, "SELECT count(*) FROM role_permission"));
        }
    }

    @AfterAll
    static void releaseDatabases() {
        try {
            if (candidate != null) candidate.close();
        } finally {
            if (historical != null) historical.close();
        }
    }

    private static GenericContainer<?> database() {
        return new GenericContainer<>(DockerImageName.parse("postgres:18"))
                .withEnv("POSTGRES_DB", DATABASE)
                .withEnv("POSTGRES_USER", ADMIN)
                .withEnv("POSTGRES_PASSWORD", ADMIN_SECRET)
                .withExposedPorts(5432)
                .waitingFor(Wait.forLogMessage(".*database system is ready to accept connections.*\\s", 2));
    }

    private static String url(GenericContainer<?> database) {
        assertTrue(List.of("localhost", "127.0.0.1").contains(database.getHost()),
                "P1.1 requires local disposable Testcontainers");
        return "jdbc:postgresql://" + database.getHost() + ":" + database.getMappedPort(5432)
                + "/" + DATABASE + "?connectTimeout=5&socketTimeout=20";
    }

    private static Connection admin(GenericContainer<?> database) throws SQLException {
        return DriverManager.getConnection(url(database), ADMIN, ADMIN_SECRET);
    }

    private static Connection runtime() throws SQLException {
        return DriverManager.getConnection(url(candidate), RUNTIME, RUNTIME_SECRET);
    }

    @Test
    void categoryUpgradeRejectsIncompatibleDataAndPreservesCompatibleRows() throws SQLException {
        try(var upgrade=database()) {
            upgrade.start();
            String jdbc=url(upgrade);
            DatabaseStartup.provision(jdbc,ADMIN,ADMIN_SECRET,MIGRATOR_SECRET,RUNTIME_SECRET);
            Flyway v6=Flyway.configure().dataSource(jdbc,MIGRATOR,MIGRATOR_SECRET)
                    .locations(DatabaseStartup.LOCATION).initSql("SET ROLE " + OWNER).target("6")
                    .ignoreMigrationPatterns("*:future","*:pending").load();
            assertEquals(6,v6.migrate().migrationsExecuted);
            var tenant=new TenantFixture(UUID.randomUUID(),UUID.randomUUID());
            var root=UUID.randomUUID();
            var duplicate=UUID.randomUUID();
            try(var c=admin(upgrade)) {
                seedTenant(c,tenant);
                execute(c,"INSERT INTO category(category_id,tenant_id,code,name,status) VALUES (?,?,'A','Árbol','INACTIVE')",
                        root,tenant.tenant());
                execute(c,"INSERT INTO category(category_id,tenant_id,code,name) VALUES (?,?,'B','ÁRBOL')",
                        duplicate,tenant.tenant());
                Flyway v7=Flyway.configure().dataSource(jdbc,MIGRATOR,MIGRATOR_SECRET)
                        .locations(DatabaseStartup.LOCATION).initSql("SET ROLE " + OWNER).target("7")
                        .ignoreMigrationPatterns("*:future","*:pending").load();
                assertThrows(org.flywaydb.core.api.FlywayException.class, v7::migrate);
                assertEquals(2L,scalar(c,"SELECT count(*) FROM category"));
                assertEquals(0L,scalar(c,"SELECT count(*) FROM information_schema.columns WHERE table_name='category' AND column_name='version'"));
                execute(c,"UPDATE category SET name='Arbol' WHERE category_id=?",duplicate);
                assertEquals(1,DatabaseStartup.migrateAndValidate(v7).migrationsExecuted);
                assertEquals(1L,scalar(c,"SELECT count(*) FROM category WHERE status='INACTIVE' AND version=0 AND presentation_order IS NULL"));
                assertEquals(2L,scalar(c,"SELECT count(*) FROM category"));
                assertEquals(29L,scalar(c,"SELECT count(*) FROM permission"));
                assertEquals(0L,scalar(c,"SELECT count(*) FROM role_permission"));
            }
            try(var c=DriverManager.getConnection(jdbc,RUNTIME,RUNTIME_SECRET)) {
                assertSqlState("42501",() -> execute(c,"UPDATE category SET code='OTHER' WHERE category_id=?",root));
                assertSqlState("42501",() -> execute(c,"DELETE FROM category WHERE category_id=?",root));
                assertEquals(2L,scalar(c,"SELECT count(*) FROM category"));
            }
        }
    }

    @Test
    void simpleProductUpgradeRejectsMalformedSkuAndPreservesLegacyRows() throws SQLException {
        try(var upgrade=database()) {
            upgrade.start();
            String jdbc=url(upgrade);
            DatabaseStartup.provision(jdbc,ADMIN,ADMIN_SECRET,MIGRATOR_SECRET,RUNTIME_SECRET);
            var v7=Flyway.configure().dataSource(jdbc,MIGRATOR,MIGRATOR_SECRET)
                    .locations(DatabaseStartup.LOCATION).initSql("SET ROLE " + OWNER).target("7")
                    .ignoreMigrationPatterns("*:future","*:pending").load();
            assertEquals(7,v7.migrate().migrationsExecuted);
            var tenant=new TenantFixture(UUID.randomUUID(),UUID.randomUUID());
            UUID category=UUID.randomUUID(),legacy=UUID.randomUUID(),bad=UUID.randomUUID(),composite=UUID.randomUUID();
            var latest=DatabaseStartup.migrator(jdbc,MIGRATOR_SECRET);
            try(var c=admin(upgrade)) {
                seedTenant(c,tenant);
                execute(c,"INSERT INTO category (tenant_id,category_id,code,name) VALUES (?,?,'A','Fixture')",tenant.tenant(),category);
                execute(c,"""
                        INSERT INTO product(tenant_id,product_id,category_id,sku,name,version,base_unit,status,structure_type)
                        VALUES (?,?,?,'casco-001','Fixture',4,'CM','ARCHIVED','SIMPLE'),
                               (?,?,?,'A--B','Incompatible',0,'UNIT','DRAFT','SIMPLE'),
                               (?,?,?,'LEGACY_COMPOSITE','Composite',0,'UNIT','DRAFT','COMPOSITE')
                        """,tenant.tenant(),legacy,category,tenant.tenant(),bad,category,tenant.tenant(),composite,category);
                var failure=assertThrows(org.flywaydb.core.api.FlywayException.class,latest::migrate);
                assertTrue(failure.getMessage().contains(bad.toString()));
                assertEquals(3L,scalar(c,"SELECT count(*) FROM product"));
                assertEquals(0L,scalar(c,"SELECT count(*) FROM information_schema.columns WHERE table_name='product' AND column_name='brand'"));
                execute(c,"DELETE FROM product WHERE product_id=?",bad);
                assertEquals(1,DatabaseStartup.migrateAndValidate(latest).migrationsExecuted);
                assertEquals(1L,scalar(c,"SELECT count(*) FROM product WHERE sku='casco-001' AND version=4 AND base_unit='CM' AND status='ARCHIVED' AND brand IS NULL"));
                assertEquals(1L,scalar(c,"SELECT count(*) FROM product WHERE sku='LEGACY_COMPOSITE' AND brand IS NULL"));
                assertEquals(29L,scalar(c,"SELECT count(*) FROM permission"));
            }
            try(var c=DriverManager.getConnection(jdbc,RUNTIME,RUNTIME_SECRET)) {
                assertSqlState("23505",() -> execute(c,"INSERT INTO product(tenant_id,category_id,sku,name) VALUES (?,?,'CASCO-001','Duplicate')",tenant.tenant(),category));
                assertSqlState("23514",() -> execute(c,"INSERT INTO product(tenant_id,category_id,sku,name) VALUES (?,?,'A--B','Invalid')",tenant.tenant(),category));
            }
        }
    }

    @Test
    void flywayValidatesBothSequencesAndFindsNoPendingWork() throws SQLException {
        historyFlyway.validate();
        candidateFlyway.validate();
        assertEquals(0, historyFlyway.migrate().migrationsExecuted);
        assertEquals(0, DatabaseStartup.migrateAndValidate(candidateFlyway).migrationsExecuted);
        var incompatible = DatabaseStartup.migrator(url(historical), MIGRATOR_SECRET);
        assertThrows(FlywayValidateException.class, () -> DatabaseStartup.startAfterMigration(incompatible, () -> {
            fail("Incompatible Flyway history must stop the application launch");
            return null;
        }));
        historyFlyway.validate();
        try (var c = admin(candidate)) {
            System.out.println("P1.1 PostgreSQL=" + scalar(c, "SHOW server_version")
                    + ", Flyway artifact=" + new java.io.File(
                            Flyway.class.getProtectionDomain().getCodeSource().getLocation().getPath()).getName());
        }
    }

    @Test
    void catalogsMatchExceptForTheExplicitP1Delta() throws SQLException {
        try (var a = admin(historical); var b = admin(candidate)) {
            Map<String, String> oldSchema = metadata(a);
            Map<String, String> newSchema = metadata(b);
            var delta = new TreeMap<String, String>();
            newSchema.entrySet().removeIf(entry -> {
                if (oldSchema.containsKey(entry.getKey())) return false;
                delta.put(entry.getKey(), entry.getValue());
                return true;
            });
            // Approved Audit changes to existing columns. Keep every other descriptor unchanged.
            assertEquals("uuid|true||", oldSchema.put("column/audit_event/tenant_id", "uuid|false||"));
            assertEquals("character varying(100)|false||",
                    oldSchema.put("column/audit_event/correlation_id", "character varying(100)|true||"));
            var changed = new TreeMap<String, String>();
            oldSchema.forEach((key, expected) -> {
                String actual = newSchema.get(key);
                if (!expected.equals(actual)) changed.put(key, expected + " => " + actual);
            });
            assertTrue(changed.isEmpty(), () -> "Unexpected differences in existing objects: " + changed);
            assertEquals(EXPECTED_ADDITIONS.stream().sorted().toList(), new ArrayList<>(delta.keySet()));
            assertEquals("jsonb|true||", delta.get("column/audit_event/actor_context"));
            assertEquals("inet|false||", delta.get("column/audit_event/source_ip"));
            assertEquals("character varying(32)|true||", delta.get("column/audit_event/source_module"));
            assertEquals("character varying(24)|true||", delta.get("column/audit_event/outcome"));
            assertEquals("numeric(18,6)|true||", delta.get("column/rate_revision/value"));
            assertTrue(delta.get("constraint/rate_day/fk_rate_day_current_revision")
                    .endsWith("DEFERRABLE INITIALLY DEFERRED"));
            assertEquals(rows(a, "SELECT permission_code, description FROM permission ORDER BY 1"),
                    rows(b, "SELECT permission_code, description FROM permission ORDER BY 1"));
            assertEquals(25L, scalar(b, "SELECT count(*) FROM permission"));
            System.out.println("P1.1 catalog descriptors with legacy parity=" + oldSchema.size()
                    + ", approved additions=" + delta.size());
        }
    }

    private static final List<String> EXPECTED_ADDITIONS = List.of(
            "table/rate_day", "table/rate_revision",
            "column/audit_event/actor_context", "column/audit_event/source_ip",
            "column/audit_event/source_module", "column/audit_event/outcome",
            "column/rate_day/tenant_id", "column/rate_day/rate_day_id", "column/rate_day/rate_date",
            "column/rate_day/source_currency", "column/rate_day/target_currency", "column/rate_day/rate_type",
            "column/rate_day/current_revision_id", "column/rate_day/version",
            "column/rate_revision/tenant_id", "column/rate_revision/rate_day_id", "column/rate_revision/revision_id",
            "column/rate_revision/revision_number", "column/rate_revision/value", "column/rate_revision/actor_id",
            "column/rate_revision/created_at", "column/rate_revision/source_rate_day_id",
            "column/rate_revision/source_revision_id",
            "constraint/audit_event/ck_audit_actor_context", "constraint/audit_event/ck_audit_source_ip_host",
            "constraint/audit_event/ck_audit_nonblank_fields", "constraint/audit_event/ck_audit_source_module",
            "constraint/audit_event/ck_audit_success_outcome",
            "constraint/rate_day/rate_day_pkey", "constraint/rate_day/rate_day_tenant_id_fkey",
            "constraint/rate_day/uq_rate_day_identity", "constraint/rate_day/ck_rate_day_currency",
            "constraint/rate_day/ck_rate_day_type", "constraint/rate_day/ck_rate_day_version",
            "constraint/rate_day/fk_rate_day_current_revision",
            "constraint/rate_day/validate_rate_day_initial_revision",
            "constraint/rate_revision/rate_revision_pkey", "constraint/rate_revision/rate_revision_actor_id_fkey",
            "constraint/rate_revision/fk_rate_revision_day", "constraint/rate_revision/uq_rate_revision_number",
            "constraint/rate_revision/ck_rate_revision_number", "constraint/rate_revision/ck_rate_revision_value",
            "constraint/rate_revision/ck_rate_revision_source_pair", "constraint/rate_revision/fk_rate_revision_source",
            "constraint/rate_revision/validate_rate_revision_reached",
            "index/rate_day/rate_day_pkey", "index/rate_day/uq_rate_day_identity",
            "index/rate_revision/rate_revision_pkey", "index/rate_revision/uq_rate_revision_number",
            "trigger/audit_event/protect_audit_event_mutation", "trigger/audit_event/protect_audit_event_truncate",
            "trigger/rate_day/protect_rate_day_transition", "trigger/rate_day/validate_rate_day_initial_revision",
            "trigger/rate_revision/validate_rate_revision_reached", "trigger/rate_revision/protect_rate_revision_append_only",
            "trigger/rate_revision/protect_rate_revision_truncate",
            "function/reject_history_mutation()", "function/guard_rate_day_transition()",
            "function/check_initial_rate_revision()", "function/check_rate_revision_reached()",
            "function/identity_lock_accounts(uuid, uuid)");

    private static Map<String, String> metadata(Connection c) throws SQLException {
        var descriptors = new TreeMap<String, String>();
        try (var s = c.createStatement(); var rs = s.executeQuery("""
                WITH tables AS (
                    SELECT c.oid, c.relname, c.relpersistence, c.relrowsecurity, c.relforcerowsecurity
                    FROM pg_class c JOIN pg_namespace n ON n.oid = c.relnamespace
                    WHERE n.nspname='public' AND c.relkind='r' AND c.relname <> 'flyway_schema_history'
                )
                SELECT 'table/' || relname AS object, concat(relpersistence, '|', relrowsecurity, '|', relforcerowsecurity)
                FROM tables
                UNION ALL
                SELECT 'column/' || t.relname || '/' || a.attname,
                    concat(format_type(a.atttypid, a.atttypmod), '|', a.attnotnull::text, '|',
                        pg_get_expr(d.adbin, d.adrelid), '|', a.attgenerated)
                FROM tables t JOIN pg_attribute a ON a.attrelid=t.oid
                LEFT JOIN pg_attrdef d ON d.adrelid=t.oid AND d.adnum=a.attnum
                WHERE a.attnum>0 AND NOT a.attisdropped
                UNION ALL
                SELECT 'constraint/' || t.relname || '/' || con.conname, pg_get_constraintdef(con.oid)
                FROM tables t JOIN pg_constraint con ON con.conrelid=t.oid
                WHERE con.contype <> 'n' -- NOT NULL is already compared through pg_attribute.
                UNION ALL
                SELECT 'index/' || t.relname || '/' || idx.relname, pg_get_indexdef(idx.oid)
                FROM tables t JOIN pg_index i ON i.indrelid=t.oid JOIN pg_class idx ON idx.oid=i.indexrelid
                UNION ALL
                SELECT 'trigger/' || t.relname || '/' || tg.tgname, concat(pg_get_triggerdef(tg.oid), '|', tg.tgenabled)
                FROM tables t JOIN pg_trigger tg ON tg.tgrelid=t.oid WHERE NOT tg.tgisinternal
                UNION ALL
                SELECT 'function/' || p.proname || '(' || oidvectortypes(p.proargtypes) || ')', pg_get_functiondef(p.oid)
                FROM pg_proc p JOIN pg_namespace n ON n.oid=p.pronamespace
                WHERE n.nspname='public' AND p.prokind IN ('f','p')
                """)) {
            while (rs.next()) assertNull(descriptors.put(rs.getString(1), rs.getString(2)), rs.getString(1));
        }
        return descriptors;
    }

    private static Object scalar(Connection c, String sql, Object... values) throws SQLException {
        return rows(c, sql, values).getFirst().getFirst();
    }

    private static List<List<Object>> rows(Connection c, String sql, Object... values) throws SQLException {
        try (var s = c.prepareStatement(sql)) {
            bind(s, values);
            try (var rs = s.executeQuery()) {
                List<List<Object>> result = new ArrayList<>();
                while (rs.next()) {
                    List<Object> row = new ArrayList<>();
                    for (int i = 1; i <= rs.getMetaData().getColumnCount(); i++) row.add(rs.getObject(i));
                    result.add(row);
                }
                return result;
            }
        }
    }

    private static int execute(Connection c, String sql, Object... values) throws SQLException {
        try (var s = c.prepareStatement(sql)) {
            bind(s, values);
            return s.executeUpdate();
        }
    }

    private static void bind(java.sql.PreparedStatement s, Object[] values) throws SQLException {
        for (int i = 0; i < values.length; i++) s.setObject(i + 1, values[i]);
    }

    @Test
    void accountLockExposesOnlyTheApprovedCapabilityAndKeepsAccountDataIntact() throws SQLException {
        var first = newTenant().actor();
        var second = newTenant().actor();
        var missing = UUID.randomUUID();
        var expected = Stream.of(first, second).sorted(java.util.Comparator.comparing(UUID::toString)).toList();
        try (var a = admin(candidate); var r = runtime()) {
            var original = rows(a, "SELECT to_jsonb(u)::text FROM user_account u WHERE user_id IN (?,?) ORDER BY user_id",
                    first, second);
            assertEquals(expected, lockAccounts(r, expected.getLast(), expected.getFirst()));
            assertEquals(List.of(first), lockAccounts(r, first, first));
            assertEquals(List.of(first), lockAccounts(r, missing, first));
            assertEquals(List.of(), lockAccounts(r, missing, UUID.randomUUID()));
            // SQL IN ignores a NULL member. The application still requires a real target.
            assertEquals(List.of(first), lockAccounts(r, first, null));
            assertEquals(List.of(), lockAccounts(r, null, null));
            assertSqlState("22P02", () -> rows(r,
                    "SELECT user_id FROM public.identity_lock_accounts(CAST(? AS uuid),CAST(? AS uuid))",
                    "invalid-uuid", first));
            assertEquals(original, rows(a, "SELECT to_jsonb(u)::text FROM user_account u WHERE user_id IN (?,?) ORDER BY user_id",
                    first, second));

            assertSqlState("42501", () -> rows(r, "SELECT user_id FROM user_account WHERE user_id=? FOR UPDATE", first));
            assertSqlState("42501", () -> execute(r, "UPDATE user_account SET status='DISABLED' WHERE user_id=?", first));
            assertSqlState("42501", () -> execute(r, "DELETE FROM user_account WHERE user_id=?", first));
            assertSqlState("42501", () -> execute(r, "TRUNCATE user_account"));
            assertSqlState("42501", () -> execute(r, "ALTER FUNCTION public.identity_lock_accounts(uuid,uuid) SECURITY INVOKER"));
            assertSqlState("42501", () -> execute(r, "DROP FUNCTION public.identity_lock_accounts(uuid,uuid)"));
            assertSqlState("42501", () -> execute(r, "SET ROLE commercecore_owner"));
            assertSqlState("42501", () -> execute(r, "SET ROLE commercecore_migrator"));
            assertEquals(List.of(List.of(true, false, false, false, false, false, false, false)),
                    rows(r, """
                          SELECT has_function_privilege('public.identity_lock_accounts(uuid,uuid)','EXECUTE'),
                                 has_table_privilege('public.user_account','UPDATE'),
                                 has_any_column_privilege('public.user_account','UPDATE'),
                                 has_table_privilege('public.user_account','DELETE'),
                                 has_table_privilege('public.user_account','TRUNCATE'),
                                 pg_has_role('commercecore_owner','MEMBER'),
                                 has_schema_privilege('public','CREATE'),
                                 has_schema_privilege('pg_catalog','CREATE')
                          """));
            assertEquals(List.of(List.of(OWNER, false, true, "search_path=pg_catalog, pg_temp", "TABLE(user_id uuid)")),
                    rows(a, """
                          SELECT pg_get_userbyid(p.proowner)::text, r.rolcanlogin,
                                 p.prosecdef, array_to_string(p.proconfig, '|'), pg_get_function_result(p.oid)
                          FROM pg_proc p JOIN pg_roles r ON r.oid=p.proowner
                          WHERE p.oid='public.identity_lock_accounts(uuid,uuid)'::regprocedure
                          """));
            assertEquals(List.of(List.of(OWNER), List.of(RUNTIME)), rows(a, """
                    SELECT pg_get_userbyid(acl.grantee)::text
                    FROM pg_proc p CROSS JOIN LATERAL aclexplode(p.proacl) acl
                    WHERE p.oid='public.identity_lock_accounts(uuid,uuid)'::regprocedure
                      AND acl.privilege_type='EXECUTE'
                    ORDER BY 1
                    """));
            assertEquals(false, scalar(r, """
                    SELECT has_function_privilege('public.identity_lock_accounts(uuid,uuid)','EXECUTE WITH GRANT OPTION')
                    """));
            assertEquals(false, scalar(a, """
                    SELECT EXISTS (SELECT FROM pg_proc p CROSS JOIN LATERAL aclexplode(p.proacl) acl
                    WHERE p.oid='public.identity_lock_accounts(uuid,uuid)'::regprocedure AND acl.grantee=0)
                    """));
            assertEquals(List.of(List.of(15L, 11L, 0L)), rows(a, """
                    SELECT (SELECT count(*) FROM pg_trigger WHERE NOT tgisinternal),
                           count(*) FILTER (WHERE p.prokind='f'), count(*) FILTER (WHERE p.prokind='p')
                    FROM pg_proc p JOIN pg_namespace n ON n.oid=p.pronamespace
                    WHERE n.nspname='public'
                    """));
            execute(a, "CREATE ROLE p1_lock_without_grant NOLOGIN");
            try {
                execute(a, "SET ROLE p1_lock_without_grant");
                assertSqlState("42501", () -> lockAccounts(a, first, second));
            } finally {
                execute(a, "RESET ROLE");
                execute(a, "DROP ROLE p1_lock_without_grant");
            }
        }
    }

    @Test
    void accountLocksSurviveFunctionReturnUntilCommitAndRollback() throws Exception {
        var pair = Stream.of(newTenant().actor(), newTenant().actor())
                .sorted(java.util.Comparator.comparing(UUID::toString)).toList();
        var executor = Executors.newSingleThreadExecutor();
        try (var holder = runtime(); var observer = admin(candidate)) {
            holder.setAutoCommit(false);
            for (boolean commit : List.of(true, false)) {
                int blocker = (int) scalar(holder, "SELECT pg_backend_pid()");
                assertEquals(pair, lockAccounts(holder, pair.getLast(), pair.getFirst()));
                var waiter = executor.submit(() -> {
                    try (var connection = runtime()) {
                        connection.setAutoCommit(false);
                        execute(connection, "SET LOCAL lock_timeout='12s'");
                        var locked = lockAccounts(connection, pair.getFirst(), pair.getLast());
                        connection.rollback();
                        return locked;
                    }
                });
                awaitBlockedBy(observer, blocker);
                assertFalse(waiter.isDone(), "Locks must outlive the first function call");
                if (commit) holder.commit();
                else holder.rollback();
                assertEquals(pair, waiter.get(TIMEOUT.toSeconds(), TimeUnit.SECONDS));
            }
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    void accountLockAcquiresSmallerUuidBeforeWaitingForLargerUuid() throws Exception {
        var pair = Stream.of(newTenant().actor(), newTenant().actor())
                .sorted(java.util.Comparator.comparing(UUID::toString)).toList();
        var unrelated = newTenant().actor();
        var executor = Executors.newSingleThreadExecutor();
        try (var fixture = admin(candidate); var observer = admin(candidate)) {
            fixture.setAutoCommit(false);
            int blocker = (int) scalar(fixture, "SELECT pg_backend_pid()");
            rows(fixture, "SELECT user_id FROM public.user_account WHERE user_id=? FOR UPDATE", pair.getLast());
            var waiter = executor.submit(() -> {
                try (var c = runtime()) {
                    execute(c, "SET lock_timeout='12s'");
                    return lockAccounts(c, pair.getLast(), pair.getFirst());
                }
            });
            awaitBlockedBy(observer, blocker);
            assertSqlState("55P03", () -> rows(observer,
                    "SELECT user_id FROM public.user_account WHERE user_id=? FOR UPDATE NOWAIT", pair.getFirst()));
            assertEquals(unrelated, scalar(observer,
                    "SELECT user_id FROM public.user_account WHERE user_id=? FOR UPDATE NOWAIT", unrelated));
            fixture.rollback();
            assertEquals(pair, waiter.get(TIMEOUT.toSeconds(), TimeUnit.SECONDS));
        } finally {
            executor.shutdownNow();
        }
    }

    private static List<UUID> lockAccounts(Connection c, UUID first, UUID second) throws SQLException {
        return rows(c, "SELECT user_id FROM public.identity_lock_accounts(CAST(? AS uuid),CAST(? AS uuid))",
                first, second).stream().map(row -> (UUID) row.getFirst()).toList();
    }

    @Test
    void legacyRatesSnapshotsPricesAndSettingsRemainRepresentableExactly() throws SQLException {
        var ids = new TenantFixture(UUID.randomUUID(), UUID.randomUUID());
        UUID category = UUID.randomUUID(), product = UUID.randomUUID();
        String rates = "SELECT rate_date::text, rate::text FROM purchase_exchange_rate WHERE tenant_id=? ORDER BY rate_date";
        String costs = """
                SELECT cost_source_amount::text, cost_source_currency, cost_operation_date::text, cost_rate_date::text,
                    cost_exchange_rate::text, cost_recorded_by, cost_price::text, sale_price::text, sale_price_configured
                FROM product WHERE product_id=?
                """;
        String settings = "SELECT fractional_quantities_enabled, max_batch_publish, max_batch_republish FROM tenant_catalog_settings WHERE tenant_id=?";
        try (var a = admin(historical); var b = admin(candidate)) {
            for (var c : List.of(a, b)) {
                seedTenant(c, ids);
                execute(c, "INSERT INTO category(category_id,tenant_id,code,name) VALUES (?,?,'A','Fixture')",
                        category, ids.tenant());
                execute(c, """
                        INSERT INTO product(product_id,tenant_id,category_id,sku,name,sale_price,sale_price_configured,
                             cost_price,cost_source_amount,cost_source_currency,cost_operation_date,cost_rate_date,
                             cost_exchange_rate,cost_recorded_by)
                        VALUES (?,?,?,'sku-1','Fixture',12.00,true,6.25,2.00,'USD',DATE '2026-11-21',DATE '2026-11-20',3.12345678,?)
                        """, product, ids.tenant(), category, ids.actor());
                execute(c, """
                        INSERT INTO product_price_tier(tenant_id,product_id,minimum_quantity,unit_price)
                        VALUES (?,?,2.500,10.00)
                        """, ids.tenant(), product);
                execute(c, """
                        INSERT INTO purchase_exchange_rate(tenant_id,source_currency,target_currency,rate_date,rate,recorded_by)
                        VALUES (?,'USD','PEN',DATE '2026-11-19',3.1234567,?),
                               (?,'USD','PEN',DATE '2026-11-20',3.12345678,?)
                        """, ids.tenant(), ids.actor(), ids.tenant(), ids.actor());
                execute(c, """
                        INSERT INTO tenant_catalog_settings(tenant_id,fractional_quantities_enabled,max_batch_publish)
                        VALUES (?,true,37)
                        """, ids.tenant());
            }
            assertEquals(List.of(List.of("2026-11-19", "3.12345670"), List.of("2026-11-20", "3.12345678")),
                    rows(b, rates, ids.tenant()));
            assertEquals(rows(a, rates, ids.tenant()), rows(b, rates, ids.tenant()));
            assertEquals(rows(a, costs, product), rows(b, costs, product));
            assertEquals("3.12345678", rows(b, costs, product).getFirst().get(4));
            assertEquals(rows(a, settings, ids.tenant()), rows(b, settings, ids.tenant()));
            assertEquals(List.of(List.of(true, 37, 100)), rows(b, settings, ids.tenant()));
            assertEquals(List.of(List.of("2.500", "10.00")),
                    rows(b, "SELECT minimum_quantity::text, unit_price::text FROM product_price_tier WHERE product_id=?", product));
            assertEquals(0L, scalar(b, "SELECT count(*) FROM rate_day WHERE tenant_id=?", ids.tenant()));
        }
    }

    @Test
    void protectedRoleAndCrossTenantLinksKeepTheirHistoricalSemantics() throws SQLException {
        var a = newTenant();
        var b = newTenant();
        UUID role = UUID.randomUUID(), otherRole = UUID.randomUUID();
        try (var c = runtime()) {
            c.setAutoCommit(false);
            execute(c, "INSERT INTO app_role(role_id,tenant_id,code,name) VALUES (?,?,'TENANT_ADMIN','TENANT_ADMIN')", role, a.tenant());
            for (String permission : List.of("TENANT_READ", "TENANT_MANAGE", "USER_MANAGE")) {
                execute(c, "INSERT INTO role_permission(tenant_id,role_id,permission_code) VALUES (?,?,?)",
                        a.tenant(), role, permission);
            }
            c.commit();
            execute(c, "INSERT INTO app_role(role_id,tenant_id,code,name) VALUES (?,?,'ORDINARY','Ordinary')", otherRole, b.tenant());
            c.commit();
            assertSqlState("23503", () -> execute(c,
                    "INSERT INTO role_permission(tenant_id,role_id,permission_code) VALUES (?,?,'PRODUCT_READ')", a.tenant(), otherRole));
            c.rollback();
            execute(c, "INSERT INTO role_permission(tenant_id,role_id,permission_code) VALUES (?,?,'PRODUCT_READ')", a.tenant(), role);
            assertSqlState("23514", c::commit);
            c.rollback();
            assertEquals(List.of(List.of("TENANT_MANAGE"), List.of("TENANT_READ"), List.of("USER_MANAGE")),
                    rows(c, "SELECT permission_code FROM role_permission WHERE role_id=? ORDER BY 1", role));
        }
    }

    @Test
    void firstRevisionNeedsAtomicCommitAndCannotPointAcrossTenantOrDay() throws SQLException {
        var fixture = newTenant();
        var other = newTenant();
        UUID day = UUID.randomUUID(), first = UUID.randomUUID();
        try (var c = runtime()) {
            c.setAutoCommit(false);
            insertDay(c, fixture, day, first, 20, "BUY");
            insertRevision(c, fixture, day, first, 1, "3.500000");
            execute(c, "SET CONSTRAINTS ALL IMMEDIATE");
            c.commit();
            assertEquals(List.of(List.of(0L, first)), dayState(c, fixture, day));

            UUID missingDay = UUID.randomUUID();
            insertDay(c, fixture, missingDay, UUID.randomUUID(), 21, "BUY");
            assertNotNull(assertThrows(SQLException.class, c::commit).getSQLState());
            c.rollback();
            assertTrue(dayState(c, fixture, missingDay).isEmpty());

            for (var tenant : List.of(fixture, other)) {
                insertDay(c, tenant, UUID.randomUUID(), first, 22, "BUY");
                assertSqlState("23503", () -> execute(c, "SET CONSTRAINTS fk_rate_day_current_revision IMMEDIATE"));
                c.rollback();
            }
            assertSqlState("23503", () -> insertRevision(c, other, day, UUID.randomUUID(), 1, "3.5"));
            c.rollback();

            UUID wrongDay = UUID.randomUUID(), numberTwo = UUID.randomUUID();
            insertDay(c, fixture, wrongDay, numberTwo, 23, "BUY");
            insertRevision(c, fixture, wrongDay, numberTwo, 2, "3.5");
            assertSqlState("23514", c::commit);
            c.rollback();
        }
    }

    @Test
    void rateChecksSeparateExactKeysAndRejectInvalidSourcesAndValues() throws SQLException {
        var tenant = newTenant();
        var otherTenant = newTenant();
        var origin = createRate(tenant);
        try (var c = runtime()) {
            c.setAutoCommit(false);
            assertSqlState("23505", () -> insertDay(c, tenant, UUID.randomUUID(), UUID.randomUUID(), 20, "BUY"));
            c.rollback();
            assertSqlState("23514", () -> insertDay(c, tenant, UUID.randomUUID(), UUID.randomUUID(), 20, "UNKNOWN"));
            c.rollback();
            for (String invalid : List.of("NaN", "0", "-1")) {
                assertSqlState("23514", () -> insertRevision(c, tenant, origin.day(), UUID.randomUUID(), 2, invalid));
                c.rollback();
            }
            var foreign = createRate(otherTenant);
            UUID copyDay = UUID.randomUUID(), copy = UUID.randomUUID();
            insertDay(c, tenant, copyDay, copy, 21, "BUY");
            assertSqlState("23514", () -> insertRevision(c, tenant, copyDay, copy, 1, "3.5", origin.day(), null));
            c.rollback();
            insertDay(c, tenant, copyDay, copy, 21, "BUY");
            assertSqlState("23503", () -> insertRevision(c, tenant, copyDay, copy, 1, "3.5", foreign.day(), foreign.first()));
            c.rollback();
            // Structural provenance only. The copy workflow and semantic checks belong to P2.
            insertDay(c, tenant, copyDay, copy, 21, "BUY");
            insertRevision(c, tenant, copyDay, copy, 1, "3.500000", origin.day(), origin.first());
            c.commit();
            assertEquals(List.of(List.of(origin.day(), origin.first())), rows(c,
                    "SELECT source_rate_day_id,source_revision_id FROM rate_revision WHERE revision_id=?", copy));
        }
    }

    @Test
    void consecutiveCorrectionsCannotSkipRegressOrLeaveUnreachedRevisions() throws SQLException {
        var tenant = newTenant();
        var rate = createRate(tenant);
        UUID second = UUID.randomUUID(), third = UUID.randomUUID(), fourth = UUID.randomUUID();
        try (var c = runtime()) {
            c.setAutoCommit(false);
            insertRevision(c, tenant, rate.day(), third, 3, "3.52");
            assertSqlState("23514", () -> updatePointer(c, tenant, rate.day(), third, 2, 0));
            c.rollback();
            insertRevision(c, tenant, rate.day(), second, 2, "3.51");
            assertSqlState("23514", () -> execute(c, "SET CONSTRAINTS validate_rate_revision_reached IMMEDIATE"));
            c.rollback();
            insertRevision(c, tenant, rate.day(), second, 2, "3.51");
            assertSqlState("23514", c::commit);
            c.rollback();
            insertRevision(c, tenant, rate.day(), second, 2, "3.51");
            assertEquals(1, updatePointer(c, tenant, rate.day(), second, 1, 0));
            insertRevision(c, tenant, rate.day(), third, 3, "3.52");
            assertEquals(1, updatePointer(c, tenant, rate.day(), third, 2, 1));
            c.commit();
            assertSqlState("23514", () -> updatePointer(c, tenant, rate.day(), rate.first(), 1, 2));
            c.rollback();
            assertSqlState("23514", () -> updatePointer(c, tenant, rate.day(), rate.first(), 3, 2));
            c.rollback();
            insertRevision(c, tenant, rate.day(), fourth, 4, "3.500000");
            assertEquals(1, updatePointer(c, tenant, rate.day(), fourth, 3, 2));
            c.commit();
            assertEquals(List.of(List.of(3L, fourth)), dayState(c, tenant, rate.day()));
            assertEquals(List.of(List.of("3.500000"), List.of("3.510000"), List.of("3.520000"), List.of("3.500000")),
                    rows(c, "SELECT value::text FROM rate_revision WHERE rate_day_id=? ORDER BY revision_number", rate.day()));
        }
    }

    @Test
    void concurrentCorrectionSerializesAndRejectsStaleExpectedVersion() throws Exception {
        var tenant = newTenant();
        var rate = createRate(tenant);
        var executor = Executors.newSingleThreadExecutor();
        try (var first = runtime(); var observer = admin(candidate)) {
            first.setAutoCommit(false);
            int winnerPid = (int) scalar(first, "SELECT pg_backend_pid()");
            assertEquals(0L, lockDay(first, tenant, rate.day()));
            var waiting = new CountDownLatch(1);
            var loser = executor.submit(() -> {
                try (var connection = runtime()) {
                    connection.setAutoCommit(false);
                    execute(connection, "SET LOCAL lock_timeout='15s'");
                    waiting.countDown();
                    long version = lockDay(connection, tenant, rate.day());
                    connection.rollback();
                    return version;
                }
            });
            assertTrue(waiting.await(TIMEOUT.toSeconds(), TimeUnit.SECONDS));
            awaitBlockedBy(observer, winnerPid);
            UUID revision = UUID.randomUUID();
            insertRevision(first, tenant, rate.day(), revision, 2, "3.51");
            assertEquals(1, updatePointer(first, tenant, rate.day(), revision, 1, 0));
            first.commit();
            assertEquals(1L, loser.get(TIMEOUT.toSeconds(), TimeUnit.SECONDS));
            // Independently prove a stale conditional update does not mutate the winner.
            try (var c = runtime()) {
                assertEquals(0, updatePointer(c, tenant, rate.day(), rate.first(), 1, 0));
                assertEquals(List.of(List.of(1L, revision)), dayState(c, tenant, rate.day()));
                assertEquals(2L, scalar(c, "SELECT count(*) FROM rate_revision WHERE rate_day_id=?", rate.day()));
            }
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    void concurrentCreatesDoNotOverwriteTheDailyIdentity() throws Exception {
        var tenant = newTenant();
        var executor = Executors.newSingleThreadExecutor();
        try (var first = runtime(); var observer = admin(candidate)) {
            first.setAutoCommit(false);
            UUID winnerDay = UUID.randomUUID(), winnerRevision = UUID.randomUUID();
            int winnerPid = (int) scalar(first, "SELECT pg_backend_pid()");
            insertDay(first, tenant, winnerDay, winnerRevision, 20, "BUY");
            insertRevision(first, tenant, winnerDay, winnerRevision, 1, "3.5");
            var loser = executor.submit(() -> {
                try (var c = runtime()) {
                    execute(c, "SET lock_timeout='15s'");
                    return assertThrows(SQLException.class,
                            () -> insertDay(c, tenant, UUID.randomUUID(), UUID.randomUUID(), 20, "BUY")).getSQLState();
                }
            });
            awaitBlockedBy(observer, winnerPid);
            first.commit();
            assertEquals("23505", loser.get(TIMEOUT.toSeconds(), TimeUnit.SECONDS));
            assertEquals(List.of(List.of(0L, winnerRevision)), dayState(first, tenant, winnerDay));
            assertEquals(1L, scalar(first, "SELECT count(*) FROM rate_day WHERE tenant_id=?", tenant.tenant()));
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    void effectivePrivilegesDenyMutationAndTestsExerciseHistoryTriggersIndependently() throws SQLException {
        var tenant = newTenant();
        var rate = createRate(tenant);
        UUID event = UUID.randomUUID();
        try (var r = runtime(); var a = admin(candidate)) {
            execute(r, """
                    INSERT INTO audit_event(audit_id,tenant_id,actor_user_id,entity_type,entity_id,action,
                        actor_context,source_ip,source_module,outcome,correlation_id)
                    VALUES (?,?,?,'RATE_DAY',?,'RATE_DAY_CREATED',
                        '{"actorKind":"HUMAN","scope":"TENANT"}','2001:db8::1','catalog','SUCCESS',?)
                    """, event, tenant.tenant(), tenant.actor(), rate.day(), UUID.randomUUID().toString());
            execute(r, """
                    INSERT INTO audit_event(entity_type,entity_id,action,actor_context,source_module,outcome,correlation_id)
                    VALUES ('SYSTEM_TASK',?,'SYSTEM_TASK_COMPLETED','{"actorKind":"SYSTEM","scope":"GLOBAL"}','platform','SUCCESS',?)
                    """, UUID.randomUUID(), UUID.randomUUID().toString());
            assertSqlState("23514", () -> execute(r, """
                    INSERT INTO audit_event(entity_type,entity_id,action,actor_context,source_module,outcome,correlation_id)
                    VALUES ('SYSTEM_TASK',?,'SYSTEM_TASK_COMPLETED','{"actorKind":"HUMAN","scope":"TENANT"}','platform','SUCCESS','invalid')
                    """, UUID.randomUUID()));
            for (String table : List.of("rate_revision", "audit_event")) {
                String id = table.equals("rate_revision") ? "revision_id" : "audit_id";
                UUID row = table.equals("rate_revision") ? rate.first() : event;
                for (String sql : List.of("UPDATE " + table + " SET " + id + "=" + id + " WHERE " + id + "=?",
                        "DELETE FROM " + table + " WHERE " + id + "=?")) {
                    assertSqlState("42501", () -> execute(r, sql, row));
                    assertSqlState("23514", () -> execute(a, sql, row));
                }
            }
            assertSqlState("42501", () -> execute(r, "TRUNCATE audit_event"));
            assertSqlState("42501", () -> execute(r, "TRUNCATE rate_revision"));
            assertSqlState("23514", () -> execute(a, "TRUNCATE audit_event"));
            assertSqlState("23514", () -> execute(a, "TRUNCATE rate_revision CASCADE"));
            assertSqlState("42501", () -> execute(r, "UPDATE rate_day SET rate_day_id=? WHERE rate_day_id=?", UUID.randomUUID(), rate.day()));
            assertSqlState("23514", () -> execute(a, "UPDATE rate_day SET rate_day_id=? WHERE rate_day_id=?", UUID.randomUUID(), rate.day()));
            assertSqlState("42501", () -> execute(r, "SELECT source_ip FROM audit_event"));
            assertSqlState("42501", () -> execute(r, "ALTER TABLE rate_revision DISABLE TRIGGER USER"));
            assertSqlState("42501", () -> execute(r, "SET session_replication_role='replica'"));
            assertSqlState("42501", () -> execute(r, "SET ROLE commercecore_owner"));
            assertSqlState("42501", () -> execute(r, "SET ROLE commercecore_migrator"));
            assertEquals(true, scalar(a, """
                    SELECT bool_and(pg_get_userbyid(c.relowner)='commercecore_owner')
                    FROM pg_class c JOIN pg_namespace n ON n.oid=c.relnamespace
                    WHERE n.nspname='public' AND c.relkind IN ('r','i')
                    """));
            assertEquals(true, scalar(a, """
                    SELECT bool_and(pg_get_userbyid(p.proowner)='commercecore_owner')
                    FROM pg_proc p JOIN pg_namespace n ON n.oid=p.pronamespace
                    WHERE n.nspname='public'
                    """));
            assertEquals(OWNER, scalar(a, "SELECT pg_get_userbyid(nspowner)::text FROM pg_namespace WHERE nspname='public'"));
            assertEquals(List.of(List.of(false, true, false)), rows(a, """
                    SELECT pg_has_role('commercecore_migrator','commercecore_owner','USAGE'),
                           pg_has_role('commercecore_migrator','commercecore_owner','SET'),
                           pg_has_role('commercecore_runtime','commercecore_migrator','MEMBER')
                    """));
            assertEquals(List.of(List.of("commercecore_migrator", true, false, false),
                    List.of("commercecore_owner", false, false, false),
                    List.of("commercecore_runtime", true, false, false)),
                    rows(a, """
                        SELECT rolname::text,rolcanlogin,rolsuper,rolcreaterole
                        FROM pg_roles WHERE rolname LIKE 'commercecore_%' ORDER BY rolname
                        """));
            assertEquals(List.of(List.of(true, false, false, false, false, false, true, true, false, false)),
                    rows(r, """
                        SELECT has_table_privilege('rate_revision','INSERT'),
                           has_table_privilege('rate_revision','UPDATE'), has_table_privilege('rate_revision','DELETE'),
                           has_table_privilege('rate_revision','TRUNCATE'), has_table_privilege('audit_event','TRUNCATE'),
                           has_schema_privilege('public','CREATE'), has_column_privilege('rate_day','version','UPDATE'),
                           has_column_privilege('rate_day','current_revision_id','UPDATE'),
                           pg_has_role('commercecore_owner','MEMBER'),
                           has_function_privilege('reject_history_mutation()','EXECUTE')
                        """));
            assertEquals(List.of(List.of("current_revision_id"), List.of("version")),
                    rows(r, """
                        SELECT attname::text FROM pg_attribute
                        WHERE attrelid='rate_day'::regclass AND attnum > 0 AND NOT attisdropped
                          AND has_column_privilege('rate_day',attname,'UPDATE')
                        ORDER BY attname
                        """));
            assertEquals(1L, scalar(a, "SELECT count(*) FROM audit_event WHERE audit_id=?", event));
        }
    }

    private static TenantFixture newTenant() throws SQLException {
        var tenant = new TenantFixture(UUID.randomUUID(), UUID.randomUUID());
        try (var c = admin(candidate)) {
            seedTenant(c, tenant);
        }
        return tenant;
    }

    private static void seedTenant(Connection c, TenantFixture tenant) throws SQLException {
        execute(c, "INSERT INTO tenant(tenant_id,slug,legal_name,display_name) VALUES (?,?,'Fixture','Fixture')",
                tenant.tenant(), "p1-" + tenant.tenant());
        execute(c, "INSERT INTO user_account(user_id,oidc_issuer,oidc_subject) VALUES (?,'fixture',?)",
                tenant.actor(), tenant.actor().toString());
    }

    private static Rate createRate(TenantFixture tenant) throws SQLException {
        var rate = new Rate(UUID.randomUUID(), UUID.randomUUID());
        try (var c = runtime()) {
            c.setAutoCommit(false);
            insertDay(c, tenant, rate.day(), rate.first(), 20, "BUY");
            insertRevision(c, tenant, rate.day(), rate.first(), 1, "3.500000");
            c.commit();
        }
        return rate;
    }

    private static void insertDay(Connection c, TenantFixture t, UUID id, UUID pointer, int day, String type)
            throws SQLException {
        execute(c, """
                INSERT INTO rate_day(tenant_id,rate_day_id,rate_date,source_currency,target_currency,rate_type,current_revision_id)
                VALUES (?,?,make_date(2026,11,?),'USD','PEN',?,?)
                """, t.tenant(), id, day, type, pointer);
    }

    private static void insertRevision(Connection c, TenantFixture t, UUID day, UUID id, long number, String value)
            throws SQLException {
        insertRevision(c, t, day, id, number, value, null, null);
    }

    private static void insertRevision(Connection c, TenantFixture t, UUID day, UUID id, long number, String value,
                                       UUID sourceDay, UUID sourceRevision) throws SQLException {
        execute(c, """
                INSERT INTO rate_revision(tenant_id,rate_day_id,revision_id,revision_number,value,actor_id,created_at,
                    source_rate_day_id,source_revision_id) VALUES (?,?,?,?,CAST(? AS numeric),?,now(),?,?)
                """, t.tenant(), day, id, number, value, t.actor(), sourceDay, sourceRevision);
    }

    private static List<List<Object>> dayState(Connection c, TenantFixture t, UUID day) throws SQLException {
        return rows(c, "SELECT version,current_revision_id FROM rate_day WHERE tenant_id=? AND rate_day_id=?", t.tenant(), day);
    }

    private static int updatePointer(Connection c, TenantFixture t, UUID day, UUID pointer, long version, long expected)
            throws SQLException {
        return execute(c, """
                UPDATE rate_day SET current_revision_id=?, version=?
                WHERE tenant_id=? AND rate_day_id=? AND version=?
                """, pointer, version, t.tenant(), day, expected);
    }

    private static long lockDay(Connection c, TenantFixture t, UUID day) throws SQLException {
        return (long) scalar(c, "SELECT version FROM rate_day WHERE tenant_id=? AND rate_day_id=? FOR UPDATE", t.tenant(), day);
    }

    private static void awaitBlockedBy(Connection observer, int pid) throws Exception {
        long limit = System.nanoTime() + TIMEOUT.toNanos();
        do {
            if ((boolean) scalar(observer, """
                    SELECT EXISTS (SELECT FROM pg_stat_activity WHERE ?=ANY(pg_blocking_pids(pid)))
                    """, pid)) return;
            Thread.sleep(25);
        } while (System.nanoTime() < limit);
        fail("Second transaction did not wait on the candidate rate row");
    }

    private static void assertSqlState(String expected, org.junit.jupiter.api.function.Executable work) {
        assertEquals(expected, assertThrows(SQLException.class, work).getSQLState());
    }

    private record TenantFixture(UUID tenant, UUID actor) {}
    private record Rate(UUID day, UUID first) {}
}

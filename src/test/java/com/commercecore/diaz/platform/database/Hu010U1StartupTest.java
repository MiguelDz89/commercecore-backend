package com.commercecore.diaz.platform.database;

import static org.junit.jupiter.api.Assertions.*;

import com.commercecore.diaz.identity.KeycloakRealmResource;
import java.io.File;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.DriverManager;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;
import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.exception.FlywayValidateException;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.utility.DockerImageName;

@EnabledIfSystemProperty(named = "commercecore.hu010.u1.packaged", matches = "true")
class Hu010U1StartupTest {
    private static final String ADMIN = "u1_fixture_admin";
    private static final String ADMIN_SECRET = UUID.randomUUID().toString();
    private static final String MIGRATOR_SECRET = UUID.randomUUID().toString();
    private static final String RUNTIME_SECRET = UUID.randomUUID().toString();
    private static final String CONTROL = "u1_control";
    private static final Path ORDINARY = Path.of("target", "quarkus-app").toAbsolutePath();
    private static final Path INTEGRATED = Path.of("target", "hu010-integrated", "quarkus-app").toAbsolutePath();
    private static final String CANDIDATE_LOCATION = "classpath:db/hu010-candidate";
    private static final Pattern HTTP_PORT = Pattern.compile("Listening on: http://[^: ]+:(\\d+)");
    private static GenericContainer<?> postgres;

    @BeforeAll
    static void provisionTemporaryCluster() throws Exception {
        postgres = new GenericContainer<>(DockerImageName.parse("postgres:18"))
                .withEnv("POSTGRES_DB", CONTROL).withEnv("POSTGRES_USER", ADMIN)
                .withEnv("POSTGRES_PASSWORD", ADMIN_SECRET).withExposedPorts(5432)
                .waitingFor(Wait.forLogMessage(".*database system is ready to accept connections.*\\s", 2));
        postgres.start();
        assertTrue(List.of("localhost", "127.0.0.1").contains(postgres.getHost()));
        DatabaseStartup.provision(url(CONTROL), ADMIN, ADMIN_SECRET, MIGRATOR_SECRET, RUNTIME_SECRET);
    }

    @AfterAll
    static void disposeTemporaryCluster() {
        if (postgres != null) postgres.close();
    }

    @Test
    void ordinaryPackagedLauncherInstallsV8AndServesOnlyOrdinaryRoutes() throws Exception {
        var target = database("u1_ordinary");
        var keycloak = new KeycloakRealmResource();
        var log = Files.createTempFile("commercecore-u1-ordinary-", ".log");
        Process process = null;
        try {
            var oidc = keycloak.start();
            var env = Map.of("DB_JDBC_URL", target, "DB_PASSWORD", RUNTIME_SECRET,
                    "DB_MIGRATOR_PASSWORD", MIGRATOR_SECRET, "QUARKUS_HTTP_PORT", "0",
                    "QUARKUS_HTTP_HOST", "127.0.0.1",
                    "QUARKUS_OIDC_AUTH_SERVER_URL", oidc.get("quarkus.oidc.auth-server-url"),
                    "QUARKUS_OIDC_CLIENT_ID", oidc.get("quarkus.oidc.client-id"));
            process = start(operatorCommand(ORDINARY, "start"), env, log);
            int port = awaitListening(process, log);
            assertEquals(8, migrationCount(target));
            assertEquals(200, get(port, "/q/health/ready"));
            String routes = "/api/v1/tenants/" + UUID.randomUUID();
            assertEquals(401, get(port, routes + "/products"));
            assertEquals(404, get(port, routes + "/attributes"));
            assertEquals(404, get(port, routes + "/products/" + UUID.randomUUID() + "/attributes"));
        } finally {
            stopProcess(process);
            keycloak.stop();
            Files.deleteIfExists(log);
        }
    }

    @Test
    void ordinaryLauncherRejectsFutureHistoryWithoutExecutingPendingOrLaunch() throws Exception {
        for (int target : List.of(9, 10)) {
            var jdbc = database("u1_future_" + target);
            migrateCandidate(jdbc, target);
            var ordinary = DatabaseStartup.migrator(jdbc, MIGRATOR_SECRET);
            assertDoesNotThrow(ordinary::validate, "Vanilla Flyway may classify this history as ignored future");
            var before = snapshot(jdbc);
            try {
                assertThrows(FlywayValidateException.class, () -> DatabaseStartup.startAfterMigration(ordinary,
                        () -> fail("Future cut reached the ordinary launch callback")));
                assertOperatorRejected(ORDINARY, "start", jdbc, RUNTIME_SECRET, "Database startup failed");
            } finally {
                assertEquals(before, snapshot(jdbc));
            }
        }
    }

    @Test
    void ordinaryLaunchAndProvisionRejectAnUnknownNonemptyTargetItDidNotClassify() throws Exception {
        var target = database("u1_unknown");
        try (var connection = admin(target); var statement = connection.createStatement()) {
            statement.execute("CREATE TABLE public.u1_unknown_fixture(id integer)");
        }
        assertThrows(IllegalStateException.class, () -> DatabaseStartup.startAfterMigration(
                DatabaseStartup.migrator(target, MIGRATOR_SECRET), () -> fail("Unknown database reached launch")));
        assertThrows(IllegalStateException.class, () ->
                DatabaseStartup.provision(target, ADMIN, ADMIN_SECRET, MIGRATOR_SECRET, RUNTIME_SECRET));
        assertNoHistory(target);
    }

    @Test
    void ordinaryLauncherRejectsUnknownTargetWithAnEmptyOrSyntheticFlywayHistory() throws Exception {
        for (String history : List.of("empty", "SCHEMA", "BASELINE")) {
            var target = database("u1_history_" + history.toLowerCase(java.util.Locale.ROOT));
            try (var connection = admin(target); var statement = connection.createStatement()) {
                statement.execute("SET ROLE commercecore_owner");
                statement.execute("CREATE TABLE public.u1_unknown_fixture(id integer)");
                statement.execute("INSERT INTO public.u1_unknown_fixture VALUES (42)");
                statement.execute("""
                        CREATE TABLE public.flyway_schema_history (
                            installed_rank integer PRIMARY KEY, version varchar(50),
                            description varchar(200) NOT NULL, type varchar(20) NOT NULL,
                            script varchar(1000) NOT NULL, checksum integer,
                            installed_by varchar(100) NOT NULL, installed_on timestamp NOT NULL DEFAULT now(),
                            execution_time integer NOT NULL, success boolean NOT NULL
                        )
                        """);
                if (!"empty".equals(history)) {
                    try (var seed = connection.prepareStatement("""
                            INSERT INTO public.flyway_schema_history
                                (installed_rank, version, description, type, script, installed_by, execution_time, success)
                            VALUES (1, ?, 'fixture', ?, 'fixture', current_user, 0, true)
                            """)) {
                        seed.setString(1, "BASELINE".equals(history) ? "1" : null);
                        seed.setString(2, history);
                        assertEquals(1, seed.executeUpdate());
                    }
                }
            }
            var before = incompleteHistorySnapshot(target);
            assertThrows(RuntimeException.class, () -> DatabaseStartup.startAfterMigration(
                    DatabaseStartup.migrator(target, MIGRATOR_SECRET), () -> fail("Synthetic history reached launch")));
            assertEquals(before, incompleteHistorySnapshot(target), history);
            assertTrue(before.endsWith("|42|false"), history);
            System.out.printf("U1 history=%s: rejected before callback, history/foreign row unchanged, product absent%n",
                    history);
        }
    }

    @Test
    void ordinaryLauncherReusesAnInstalledV8PrefixWithoutChangingHistory() throws Exception {
        var target = database("u1_installed_v8");
        var ordinary = DatabaseStartup.migrator(target, MIGRATOR_SECRET);
        assertEquals(8, DatabaseStartup.migrateAndValidate(ordinary).migrationsExecuted);
        var before = snapshot(target);
        assertEquals("launched", DatabaseStartup.startAfterMigration(ordinary, () -> "launched"));
        assertEquals(before, snapshot(target));
    }

    @Test
    void ordinaryLauncherRejectsChecksumMismatchBeforeApplyingPendingV8() throws Exception {
        var target = database("u1_checksum");
        var throughV7 = Flyway.configure().dataSource(target, "commercecore_migrator", MIGRATOR_SECRET)
                .locations(DatabaseStartup.LOCATION).target("7").initSql("SET ROLE commercecore_owner")
                .cleanDisabled(true).load();
        assertEquals(7, throughV7.migrate().migrationsExecuted);
        try (var connection = admin(target); var statement = connection.createStatement()) {
            assertEquals(1, statement.executeUpdate(
                    "UPDATE public.flyway_schema_history SET checksum=checksum # 1 WHERE version='7'"));
        }
        var before = snapshot(target);
        assertThrows(FlywayValidateException.class, () -> DatabaseStartup.startAfterMigration(
                DatabaseStartup.migrator(target, MIGRATOR_SECRET), () -> fail("Checksum mismatch reached launch")));
        assertEquals(7, migrationCount(target));
        assertEquals(before, snapshot(target));
    }

    @Test
    void ordinaryLauncherRejectsIncompatibleRuntimeAndMigratorBeforeFirstMigration() throws Exception {
        var target = database("u1_role");
        assertOperatorRejected(ORDINARY, "start", target, UUID.randomUUID().toString(), "Database startup failed");
        var incompatible = Flyway.configure().dataSource(target, ADMIN, ADMIN_SECRET)
                .locations(DatabaseStartup.LOCATION).load();
        assertThrows(IllegalStateException.class, () -> DatabaseStartup.startAfterMigration(incompatible,
                () -> fail("Incompatible migrator reached launch")));
        assertNoHistory(target);
    }

    @Test
    void candidateLauncherAndDirectJarFailClosedEvenWithRuntimeOverrides() throws Exception {
        for (int target : List.of(8, 10)) {
            var jdbc = database("u1_candidate_" + target);
            migrateCandidate(jdbc, target);
            var before = snapshot(jdbc);
            try {
                assertOperatorRejected(INTEGRATED, "start", jdbc, RUNTIME_SECRET, "HU-010 integrated launcher blocked");
                assertOperatorRejected(INTEGRATED, "provision", jdbc, RUNTIME_SECRET,
                        "HU-010 integrated launcher blocked");
                assertRejected(List.of(java(), "-Dquarkus.profile=test", "-Dquarkus.flyway.migrate-at-start=true",
                        "-Dquarkus.flyway.clean-at-start=true", "-Dcommercecore.hu010.candidate=false", "-jar",
                        jar(INTEGRATED)), Map.of("QUARKUS_DATASOURCE_JDBC_URL", jdbc,
                        "QUARKUS_DATASOURCE_USERNAME", ADMIN, "QUARKUS_DATASOURCE_PASSWORD", ADMIN_SECRET),
                        "HU-010 integrated startup blocked");
            } finally {
                assertEquals(before, snapshot(jdbc));
            }
        }
        assertRejected(List.of(java(), "-jar", jar(INTEGRATED)), Map.of(),
                "HU-010 integrated startup blocked");
    }

    private static void assertOperatorRejected(Path bundle, String mode, String jdbc, String runtimeSecret,
                                               String expected) throws Exception {
        assertRejected(operatorCommand(bundle, mode), Map.of("DB_JDBC_URL", jdbc, "DB_PASSWORD", runtimeSecret,
                "DB_MIGRATOR_PASSWORD", MIGRATOR_SECRET, "DB_BOOTSTRAP_USERNAME", ADMIN,
                "DB_BOOTSTRAP_PASSWORD", ADMIN_SECRET), expected);
    }

    private static void assertRejected(List<String> command, Map<String, String> env, String expected) throws Exception {
        var log = Files.createTempFile("commercecore-u1-denied-", ".log");
        Process process = null;
        try {
            process = start(command, env, log);
            assertTrue(process.waitFor(25, TimeUnit.SECONDS), "The rejected process must exit");
            assertEquals(1, process.exitValue());
            assertTrue(readProcessLog(log).contains(expected), "Expected refusal in process log");
        } finally {
            stopProcess(process);
            Files.deleteIfExists(log);
        }
    }

    private static Process start(List<String> command, Map<String, String> env, Path log) throws Exception {
        var builder = new ProcessBuilder(command).redirectErrorStream(true).redirectOutput(log.toFile());
        var environment = builder.environment();
        environment.keySet().removeIf(key -> key.startsWith("DB_") || key.startsWith("QUARKUS_")
                || key.equals("JAVA_TOOL_OPTIONS") || key.equals("JDK_JAVA_OPTIONS"));
        environment.putAll(env);
        return builder.start();
    }

    private static void stopProcess(Process process) throws InterruptedException {
        if (process == null || !process.isAlive()) return;
        process.descendants().forEach(ProcessHandle::destroy);
        process.destroy();
        if (!process.waitFor(10, TimeUnit.SECONDS)) process.destroyForcibly();
    }

    private static int awaitListening(Process process, Path log) throws Exception {
        var deadline = Instant.now().plusSeconds(45);
        while (Instant.now().isBefore(deadline) && process.isAlive()) {
            var found = HTTP_PORT.matcher(readProcessLog(log));
            if (found.find()) return Integer.parseInt(found.group(1));
            Thread.sleep(100);
        }
        return fail("Ordinary packaged launcher did not bind a loopback port");
    }

    private static String readProcessLog(Path log) throws Exception {
        // Only ASCII startup markers are inspected; a Windows subprocess can use
        // its console encoding or still be writing a multibyte character.
        return Files.readString(log, StandardCharsets.ISO_8859_1);
    }

    private static int get(int port, String path) throws Exception {
        try (var http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build()) {
            return http.send(HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path))
                    .timeout(Duration.ofSeconds(5)).build(), HttpResponse.BodyHandlers.discarding()).statusCode();
        }
    }

    private static List<String> operatorCommand(Path bundle, String mode) {
        var classpath = List.of("app", "lib/main", "lib/boot").stream()
                .map(relative -> bundle.resolve(relative) + File.separator + "*").toList();
        return List.of(java(), "-cp", String.join(File.pathSeparator, classpath), DatabaseStartup.class.getName(),
                mode, jar(bundle));
    }

    private static String jar(Path bundle) {
        var path = bundle.resolve("quarkus-run.jar");
        assertTrue(Files.isRegularFile(path), "Package the ordinary and integrated artifacts first");
        return path.toString();
    }

    private static String java() {
        return Path.of(System.getProperty("java.home"), "bin", "java").toString();
    }

    private static String database(String name) throws Exception {
        assertTrue(name.matches("u1_[a-z0-9_]+"));
        try (var connection = admin(url(CONTROL)); var statement = connection.createStatement()) {
            statement.execute("CREATE DATABASE " + name);
        }
        var target = url(name);
        try (var connection = admin(target); var statement = connection.createStatement()) {
            statement.execute("ALTER SCHEMA public OWNER TO commercecore_owner");
        }
        return target;
    }

    private static String url(String name) {
        return "jdbc:postgresql://" + postgres.getHost() + ":" + postgres.getMappedPort(5432) + "/" + name
                + "?connectTimeout=5&socketTimeout=20";
    }

    private static java.sql.Connection admin(String url) throws Exception {
        return DriverManager.getConnection(url, ADMIN, ADMIN_SECRET);
    }

    private static void migrateCandidate(String jdbc, int target) {
        var migrations = Flyway.configure().dataSource(jdbc, "commercecore_migrator", MIGRATOR_SECRET)
                .locations(DatabaseStartup.LOCATION, CANDIDATE_LOCATION).target(String.valueOf(target))
                .initSql("SET ROLE commercecore_owner").cleanDisabled(true).load();
        assertEquals(target, migrations.migrate().migrationsExecuted);
        migrations.validate();
    }

    private static int migrationCount(String jdbc) throws Exception {
        try (var connection = admin(jdbc); var statement = connection.createStatement();
             var rows = statement.executeQuery("SELECT count(*) FROM public.flyway_schema_history WHERE success")) {
            assertTrue(rows.next());
            return rows.getInt(1);
        }
    }

    private static String snapshot(String jdbc) throws Exception {
        try (var connection = admin(jdbc); var statement = connection.createStatement();
             var rows = statement.executeQuery("""
                     SELECT (SELECT jsonb_agg(to_jsonb(h) ORDER BY installed_rank) FROM public.flyway_schema_history h),
                            (SELECT array_agg(c.relname ORDER BY c.relname)
                               FROM pg_catalog.pg_class c JOIN pg_catalog.pg_namespace n ON n.oid = c.relnamespace
                               WHERE n.nspname = 'public'),
                            (SELECT jsonb_agg(to_jsonb(p) ORDER BY permission_code) FROM public.permission p)
                     """)) {
            assertTrue(rows.next());
            return rows.getString(1) + rows.getString(2) + rows.getString(3);
        }
    }

    private static String incompleteHistorySnapshot(String jdbc) throws Exception {
        try (var connection = admin(jdbc); var statement = connection.createStatement();
             var rows = statement.executeQuery("""
                     SELECT coalesce((SELECT jsonb_agg(to_jsonb(h) ORDER BY installed_rank)::text
                                       FROM public.flyway_schema_history h), '[]'),
                            (SELECT id FROM public.u1_unknown_fixture),
                            pg_catalog.to_regclass('public.product') IS NOT NULL
                     """)) {
            assertTrue(rows.next());
            return rows.getString(1) + "|" + rows.getInt(2) + "|" + rows.getBoolean(3);
        }
    }

    private static void assertNoHistory(String jdbc) throws Exception {
        try (var connection = admin(jdbc); var statement = connection.createStatement();
             var row = statement.executeQuery("SELECT pg_catalog.to_regclass('public.flyway_schema_history') IS NULL")) {
            assertTrue(row.next() && row.getBoolean(1));
        }
    }
}

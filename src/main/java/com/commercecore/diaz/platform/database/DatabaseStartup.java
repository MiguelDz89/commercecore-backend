package com.commercecore.diaz.platform.database;

import java.io.IOException;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.concurrent.Callable;
import java.util.jar.JarFile;
import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.output.MigrateResult;

/** Operator entry point. The Quarkus process receives only the runtime login. */
public final class DatabaseStartup {
    public static final String LOCATION = "classpath:db/migration";
    private static final String MIGRATOR = "commercecore_migrator";
    private static final String RUNTIME = "commercecore_runtime";

    private DatabaseStartup() {
    }

    public static void main(String[] args) {
        if (DatabaseStartup.class.getResource("Hu010IntegratedMain.class") != null) {
            System.err.println("HU-010 integrated launcher blocked: V11 and U2/U3 capabilities are unavailable.");
            System.exit(1);
        }
        if (args.length != 2 || !("provision".equals(args[0]) || "start".equals(args[0]))) {
            System.err.println("Usage: DatabaseStartup provision|start <quarkus-run.jar>");
            System.exit(2);
        }
        try {
            Path jar = Path.of(args[1]);
            requireOrdinaryRunner(jar);
            String url = required("DB_JDBC_URL");
            String migratorPassword = required("DB_MIGRATOR_PASSWORD");
            String runtimePassword = required("DB_PASSWORD");
            if ("provision".equals(args[0])) {
                provision(url, required("DB_BOOTSTRAP_USERNAME"), required("DB_BOOTSTRAP_PASSWORD"),
                        migratorPassword, runtimePassword);
                return;
            }
            OrdinaryDatabaseTarget.requireRuntime(url, runtimePassword);
            int exitCode = startAfterMigration(migrator(url, migratorPassword),
                    () -> launch(jar, url, runtimePassword));
            System.exit(exitCode);
        } catch (InterruptedException failure) {
            Thread.currentThread().interrupt();
            System.exit(1);
        } catch (Exception failure) {
            // Do not print connection properties or statements containing a role password.
            System.err.println("Database startup failed (" + failure.getClass().getSimpleName() + ").");
            System.exit(1);
        }
    }

    private static void requireOrdinaryRunner(Path path) throws IOException {
        try (var jar = new JarFile(path.toFile())) {
            var manifest = jar.getManifest();
            if (manifest == null || "hu010-integrated".equals(
                    manifest.getMainAttributes().getValue("CommerceCore-Artifact"))) {
                throw new IllegalStateException("Expected an ordinary Quarkus runner.");
            }
        }
    }

    public static void provision(String url, String administrator, String administratorPassword,
            String migratorPassword, String runtimePassword) throws SQLException {
        try (var connection = DriverManager.getConnection(url, administrator, administratorPassword)) {
            OrdinaryDatabaseTarget.requireUnprovisioned(connection);
            String migratorLiteral = quotePassword(connection, migratorPassword);
            String runtimeLiteral = quotePassword(connection, runtimePassword);
            try (var statement = connection.createStatement()) {
                statement.execute("CREATE ROLE commercecore_owner NOLOGIN");
                statement.execute("CREATE ROLE commercecore_migrator LOGIN NOINHERIT PASSWORD " + migratorLiteral);
                statement.execute("CREATE ROLE commercecore_runtime LOGIN NOINHERIT PASSWORD " + runtimeLiteral);
                statement.execute("GRANT commercecore_owner TO commercecore_migrator WITH INHERIT FALSE, SET TRUE");
                statement.execute("ALTER SCHEMA public OWNER TO commercecore_owner");
            }
            connection.commit();
        }
    }

    private static String quotePassword(Connection connection, String password) throws SQLException {
        try (var statement = connection.prepareStatement("SELECT pg_catalog.quote_literal(?)")) {
            statement.setString(1, password);
            try (var row = statement.executeQuery()) {
                row.next();
                return row.getString(1);
            }
        }
    }

    public static Flyway migrator(String url, String password) {
        return Flyway.configure().dataSource(url, MIGRATOR, password)
                .locations(LOCATION).initSql("SET ROLE commercecore_owner")
                .validateOnMigrate(true).cleanDisabled(true).load();
    }

    public static MigrateResult migrateAndValidate(Flyway flyway) {
        MigrateResult result = flyway.migrate();
        flyway.validate();
        return result;
    }

    public static <T> T startAfterMigration(Flyway flyway, Callable<T> launch) throws Exception {
        OrdinaryDatabaseTarget.requireCompatibleBeforeMigration(flyway);
        migrateAndValidate(flyway);
        return launch.call();
    }

    private static int launch(Path jar, String url, String runtimePassword) throws IOException, InterruptedException {
        String java = ProcessHandle.current().info().command().orElseThrow();
        var builder = new ProcessBuilder(java, "-Dquarkus.profile=prod",
                "-Dquarkus.datasource.username=" + RUNTIME,
                "-Dquarkus.flyway.migrate-at-start=false", "-Dquarkus.flyway.validate-at-start=false",
                "-jar", jar.toAbsolutePath().toString()).inheritIO();
        var env = builder.environment();
        env.remove("DB_MIGRATOR_PASSWORD");
        env.remove("DB_BOOTSTRAP_USERNAME");
        env.remove("DB_BOOTSTRAP_PASSWORD");
        env.put("DB_USERNAME", RUNTIME);
        env.put("QUARKUS_DATASOURCE_JDBC_URL", url);
        env.put("QUARKUS_DATASOURCE_PASSWORD", runtimePassword);
        var process = builder.start();
        var onShutdown = new Thread(process::destroy);
        Runtime.getRuntime().addShutdownHook(onShutdown);
        try {
            return process.waitFor();
        } finally {
            process.destroy();
            Runtime.getRuntime().removeShutdownHook(onShutdown);
        }
    }

    private static String required(String name) {
        String value = System.getenv(name);
        if (value == null || value.isBlank()) {
            System.err.println("Missing environment variable " + name + ".");
            throw new IllegalStateException();
        }
        return value;
    }
}

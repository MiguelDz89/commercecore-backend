package com.commercecore.diaz.audit.support;

import com.commercecore.diaz.platform.database.DatabaseStartup;
import io.quarkus.test.common.QuarkusTestResourceLifecycleManager;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.utility.DockerImageName;

/** Installs the active baseline in a disposable database before starting the application. */
public class P1AuditDatabaseResource implements QuarkusTestResourceLifecycleManager {
    private static final String DATABASE = "p12_audit_ephemeral";
    private static final String INSPECTOR = "p12_fixture_admin";
    private GenericContainer<?> db;

    @Override
    public Map<String, String> start() {
        String inspectorPassword = UUID.randomUUID().toString();
        String migratorPassword = UUID.randomUUID().toString();
        String runtimePassword = UUID.randomUUID().toString();
        db = new GenericContainer<>(DockerImageName.parse("postgres:18"))
                .withEnv("POSTGRES_DB", DATABASE)
                .withEnv("POSTGRES_USER", INSPECTOR)
                .withEnv("POSTGRES_PASSWORD", inspectorPassword)
                .withExposedPorts(5432)
                .waitingFor(Wait.forLogMessage(".*database system is ready to accept connections.*\\s", 2));
        try {
            db.start();
            String host = db.getHost();
            if (!List.of("localhost", "127.0.0.1").contains(host)) {
                throw new IllegalStateException("P1.2 uses only local temporary PostgreSQL");
            }
            String url = "jdbc:postgresql://" + host + ":" + db.getMappedPort(5432) + "/" + DATABASE
                    + "?connectTimeout=5&socketTimeout=20";
            DatabaseStartup.provision(url, INSPECTOR, inspectorPassword, migratorPassword, runtimePassword);
            return DatabaseStartup.startAfterMigration(DatabaseStartup.migrator(url, migratorPassword), () -> Map.of(
                    "quarkus.datasource.jdbc.url", url,
                    "quarkus.datasource.username", "commercecore_runtime",
                    "quarkus.datasource.password", runtimePassword,
                    "p12.fixture.url", url, "p12.fixture.user", INSPECTOR, "p12.fixture.password", inspectorPassword));
        } catch (Exception error) {
            stop();
            throw new IllegalStateException("Unable to prepare isolated Flyway baseline", error);
        }
    }

    @Override
    public void stop() {
        if (db != null) db.close();
    }

    public String containerId() {
        return db.getContainerId();
    }
}

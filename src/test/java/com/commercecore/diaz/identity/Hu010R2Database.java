package com.commercecore.diaz.identity;

import com.commercecore.diaz.platform.database.DatabaseStartup;
import io.quarkus.test.common.QuarkusTestResourceLifecycleManager;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.eclipse.microprofile.config.ConfigProvider;
import org.flywaydb.core.Flyway;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.utility.DockerImageName;

public final class Hu010R2Database implements QuarkusTestResourceLifecycleManager {
    private static final String DATABASE = "hu010_r2_ephemeral";
    private static final String INSPECTOR = "hu010_r2_fixture";
    static final String RUNTIME = "commercecore_runtime";
    private GenericContainer<?> postgres;

    @Override public Map<String, String> start() {
        String inspectionSecret = UUID.randomUUID().toString();
        String migrationSecret = UUID.randomUUID().toString();
        String runtimeSecret = UUID.randomUUID().toString();
        postgres = new GenericContainer<>(DockerImageName.parse("postgres:18"))
                .withEnv("POSTGRES_DB", DATABASE).withEnv("POSTGRES_USER", INSPECTOR)
                .withEnv("POSTGRES_PASSWORD", inspectionSecret).withExposedPorts(5432)
                .waitingFor(Wait.forLogMessage(".*database system is ready to accept connections.*\\s", 2)
                        .withStartupTimeout(Duration.ofSeconds(75)));
        try {
            postgres.start();
            if (!List.of("localhost", "127.0.0.1").contains(postgres.getHost())) {
                throw new IllegalStateException("Expected local temporary PostgreSQL");
            }
            String url = "jdbc:postgresql://" + postgres.getHost() + ":" + postgres.getMappedPort(5432)
                    + "/" + DATABASE + "?connectTimeout=5&socketTimeout=20&ApplicationName=hu010-r2";
            DatabaseStartup.provision(url, INSPECTOR, inspectionSecret, migrationSecret, runtimeSecret);
            var flyway = Flyway.configure().dataSource(url, "commercecore_migrator", migrationSecret)
                    .locations(DatabaseStartup.LOCATION, "classpath:db/hu010-candidate").target("10")
                    .initSql("SET ROLE commercecore_owner").validateOnMigrate(true).cleanDisabled(true).load();
            if (flyway.migrate().migrationsExecuted != 10) throw new IllegalStateException("Expected ten isolated migrations");
            flyway.validate();
            try (var owner = DriverManager.getConnection(url, "commercecore_migrator", migrationSecret);
                 var q = owner.createStatement()) {
                q.execute("SET ROLE commercecore_owner");
                q.execute("""
                        CREATE VIEW public.hu010_r2_definition AS
                            SELECT tenant_id, attribute_id, code, data_type, name, description, unit_code, presentation_order,
                                   public_visible, public_filter, status, version
                            FROM public.attribute_definition;
                        CREATE VIEW public.hu010_r2_option AS
                            SELECT tenant_id, attribute_id, option_id, label, presentation_order, status
                            FROM public.attribute_option;
                        CREATE VIEW public.hu010_r2_association WITH (security_barrier=true) AS
                            SELECT tenant_id, attribute_id, category_id, association_id, required, recorded_at
                            FROM public.category_attribute WHERE ended_at IS NULL;
                        CREATE VIEW public.hu010_r2_current_value WITH (security_barrier=true) AS
                            SELECT tenant_id, product_id, attribute_id, value_id, data_type, unit_code_snapshot,
                                   unit_snapshot_known, text_value, integer_value, decimal_value, boolean_value,
                                   date_value, single_option_id, recorded_at
                            FROM public.product_attribute_value WHERE ended_at IS NULL;
                        CREATE VIEW public.hu010_r2_current_option WITH (security_barrier=true) AS
                            SELECT m.tenant_id, m.value_id, m.attribute_id, m.option_id
                            FROM public.product_attribute_value_option m JOIN public.product_attribute_value v
                                USING (tenant_id,value_id,attribute_id)
                            WHERE v.ended_at IS NULL;
                        GRANT SELECT ON public.hu010_r2_definition, public.hu010_r2_option, public.hu010_r2_association,
                            public.hu010_r2_current_value, public.hu010_r2_current_option TO commercecore_runtime
                        """);
                q.execute("""
                        GRANT EXECUTE ON FUNCTION
                            public.hu010_create_definition(uuid,uuid,text,text,text,text,text,integer,boolean,boolean),
                            public.hu010_edit_definition(uuid,uuid,bigint,text,text,text,integer,boolean,boolean,text),
                            public.hu010_write_option(uuid,uuid,bigint,uuid,text,integer,text,boolean),
                            public.hu010_write_association(uuid,uuid,bigint,uuid,boolean),
                            public.hu010_write_values(uuid,uuid,bigint,jsonb) TO commercecore_runtime
                        """);
            }
            try (var runtime = DriverManager.getConnection(url, RUNTIME, runtimeSecret); var q = runtime.createStatement();
                 var row = q.executeQuery("""
                         SELECT current_database(), current_user, current_setting('server_version'),
                             to_regprocedure('public.hu010_write_values(uuid,uuid,bigint,jsonb)') IS NOT NULL,
                             pg_has_role(current_user,'commercecore_owner','MEMBER')
                         """)) {
                if (!row.next() || !DATABASE.equals(row.getString(1)) || !RUNTIME.equals(row.getString(2))
                        || !row.getBoolean(4) || row.getBoolean(5)) throw new IllegalStateException("Unexpected fixture runtime");
                System.out.println("HU-010.2 R2 PostgreSQL " + row.getString(3) + ", Flyway V10, runtime no owner");
            }
            return Map.of("quarkus.datasource.jdbc.url", url, "quarkus.datasource.username", RUNTIME,
                    "quarkus.datasource.password", runtimeSecret, "commercecore.hu010.fixture.password", inspectionSecret);
        } catch (Exception error) {
            stop();
            throw new IllegalStateException("HU-010 R2 temporary fixture could not be initialized", error);
        }
    }

    static Connection inspect() throws SQLException {
        return connect(INSPECTOR, "commercecore.hu010.fixture.password");
    }

    static Connection runtime() throws SQLException {
        return connect(RUNTIME, "quarkus.datasource.password");
    }

    private static Connection connect(String user, String credential) throws SQLException {
        var config = ConfigProvider.getConfig();
        String url = config.getValue("quarkus.datasource.jdbc.url", String.class);
        if (!url.matches("jdbc:postgresql://(?:localhost|127\\.0\\.0\\.1):[0-9]+/hu010_r2_ephemeral\\?.+")) {
            throw new IllegalStateException("Expected HU-010 R2 disposable database");
        }
        return DriverManager.getConnection(url, user, config.getValue(credential, String.class));
    }

    @Override public void stop() {
        if (postgres != null) postgres.close();
    }
}

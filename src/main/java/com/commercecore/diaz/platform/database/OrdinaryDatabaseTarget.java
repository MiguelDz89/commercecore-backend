package com.commercecore.diaz.platform.database;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import org.flywaydb.core.Flyway;

final class OrdinaryDatabaseTarget {
    private static final int LAST_ORDINARY_VERSION = 8;
    private static final String ORDINARY_HISTORY_TABLE = """
            SELECT EXISTS (
                SELECT FROM pg_catalog.pg_class c JOIN pg_catalog.pg_namespace n ON n.oid = c.relnamespace
                WHERE n.nspname = 'public' AND c.relname = 'flyway_schema_history'
                  AND c.relkind = 'r' AND c.relpersistence = 'p' AND NOT c.relrowsecurity
                  AND pg_catalog.pg_get_userbyid(c.relowner) = 'commercecore_owner'
                  AND (SELECT count(*) FROM pg_catalog.pg_attribute a
                       WHERE a.attrelid = c.oid AND a.attnum > 0 AND NOT a.attisdropped
                         AND (a.attname, a.atttypid) IN (
                             ('installed_rank', 'pg_catalog.int4'::regtype),
                             ('version', 'pg_catalog.varchar'::regtype),
                             ('type', 'pg_catalog.varchar'::regtype),
                             ('checksum', 'pg_catalog.int4'::regtype),
                             ('success', 'pg_catalog.bool'::regtype)
                         )) = 5
            )
            """;
    private static final String EMPTY_DESTINATION = """
            SELECT NOT EXISTS (
                       SELECT FROM pg_catalog.pg_namespace
                       WHERE nspname NOT IN ('public', 'information_schema') AND nspname !~ '^pg_'
                   )
                   AND NOT EXISTS (
                       SELECT FROM pg_catalog.pg_class c JOIN pg_catalog.pg_namespace n ON n.oid = c.relnamespace
                       WHERE n.nspname = 'public'
                   )
                   AND NOT EXISTS (
                       SELECT FROM pg_catalog.pg_proc p JOIN pg_catalog.pg_namespace n ON n.oid = p.pronamespace
                       WHERE n.nspname = 'public'
                   )
                   AND NOT EXISTS (
                       SELECT FROM pg_catalog.pg_type t JOIN pg_catalog.pg_namespace n ON n.oid = t.typnamespace
                       WHERE n.nspname = 'public'
                   )
            """;

    private OrdinaryDatabaseTarget() {
    }

    static void requireUnprovisioned(Connection connection) throws SQLException {
        beginReadOnly(connection);
        try {
            requireTrue(connection, EMPTY_DESTINATION, "Provisioning requires an empty database.");
            requireTrue(connection, """
                    SELECT EXISTS (SELECT FROM pg_catalog.pg_namespace
                                   WHERE nspname = 'public'
                                     AND pg_catalog.pg_get_userbyid(nspowner) = 'pg_database_owner')
                       AND NOT EXISTS (SELECT FROM pg_catalog.pg_roles
                                       WHERE rolname IN ('commercecore_migrator', 'commercecore_owner', 'commercecore_runtime'))
                    """, "Provisioning requires a fresh public schema and technical roles.");
        } finally {
            connection.rollback();
            connection.setReadOnly(false);
        }
    }

    static void requireCompatibleBeforeMigration(Flyway flyway) throws SQLException {
        var configuration = flyway.getConfiguration();
        var locations = configuration.getLocations();
        if (locations.length != 1 || !DatabaseStartup.LOCATION.equals(locations[0].getDescriptor())) {
            throw new IllegalStateException("Unexpected Flyway locations for the ordinary artifact.");
        }
        try (var connection = configuration.getDataSource().getConnection()) {
            beginReadOnly(connection);
            requireTrue(connection, """
                    SELECT EXISTS (
                        SELECT FROM pg_catalog.pg_roles WHERE rolname = session_user
                            AND rolname = 'commercecore_migrator' AND NOT rolsuper AND NOT rolcreaterole
                            AND NOT rolbypassrls
                    ) AND EXISTS (
                        SELECT FROM pg_catalog.pg_namespace
                        WHERE nspname = 'public' AND pg_catalog.pg_get_userbyid(nspowner) = 'commercecore_owner'
                    )
                    """, "Unexpected migrator or owner of the ordinary target.");
            try (var statement = connection.createStatement()) {
                statement.execute("SET LOCAL ROLE commercecore_owner");
            }
            boolean hasHistory = check(connection, "SELECT pg_catalog.to_regclass('public.flyway_schema_history') IS NOT NULL");
            if (hasHistory) {
                requireTrue(connection, ORDINARY_HISTORY_TABLE, "Unexpected Flyway history relation.");
            } else {
                requireTrue(connection, EMPTY_DESTINATION, "Unversioned database is not empty.");
            }
            // Pending migrations are expected on a fresh or older V8-lineage target.
            // The explicit list replaces Flyway's default which ignores future migrations.
            Flyway.configure().configuration(configuration)
                    .ignoreMigrationPatterns("*:pending").load().validate();
            if (hasHistory) {
                requireAppliedOrdinaryPrefix(connection);
            }
            connection.rollback();
        }
    }

    private static void requireAppliedOrdinaryPrefix(Connection connection) throws SQLException {
        try (var statement = connection.createStatement(); var rows = statement.executeQuery("""
                SELECT installed_rank, version, type, checksum, success
                FROM public.flyway_schema_history ORDER BY installed_rank
                """)) {
            int expectedVersion = 1;
            while (rows.next()) {
                if (expectedVersion > LAST_ORDINARY_VERSION || rows.getInt("installed_rank") != expectedVersion
                        || !Integer.toString(expectedVersion).equals(rows.getString("version"))
                        || !"SQL".equals(rows.getString("type")) || rows.getObject("checksum") == null
                        || !rows.getBoolean("success")) {
                    throw new IllegalStateException("Expected a successful prefix of ordinary SQL migrations.");
                }
                expectedVersion++;
            }
            if (expectedVersion == 1) {
                throw new IllegalStateException("An existing Flyway history must contain applied ordinary migrations.");
            }
        }
    }

    static void requireRuntime(String url, String password) throws SQLException {
        try (var connection = DriverManager.getConnection(url, "commercecore_runtime", password)) {
            beginReadOnly(connection);
            requireTrue(connection, """
                    SELECT EXISTS (
                        SELECT FROM pg_catalog.pg_roles WHERE rolname = session_user
                            AND rolname = 'commercecore_runtime' AND current_user = session_user
                            AND NOT rolsuper AND NOT rolcreaterole AND NOT rolcreatedb AND NOT rolbypassrls
                            AND NOT pg_catalog.pg_has_role(oid, 'commercecore_owner', 'MEMBER')
                            AND NOT pg_catalog.pg_has_role(oid, 'commercecore_migrator', 'MEMBER')
                    )
                    """, "Unexpected runtime role for the ordinary artifact.");
            connection.rollback();
        }
    }

    private static void beginReadOnly(Connection connection) throws SQLException {
        connection.setReadOnly(true);
        connection.setAutoCommit(false);
        requireTrue(connection, "SELECT pg_catalog.current_setting('transaction_read_only') = 'on'",
                "Required read-only database preflight.");
    }

    private static void requireTrue(Connection connection, String query, String message) throws SQLException {
        if (!check(connection, query)) {
            throw new IllegalStateException(message);
        }
    }

    private static boolean check(Connection connection, String query) throws SQLException {
        try (var statement = connection.createStatement(); var result = statement.executeQuery(query)) {
            return result.next() && result.getBoolean(1);
        }
    }
}

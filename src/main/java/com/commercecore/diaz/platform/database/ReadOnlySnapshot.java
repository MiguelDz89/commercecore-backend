package com.commercecore.diaz.platform.database;

import io.quarkus.narayana.jta.runtime.TransactionConfiguration;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.transaction.Transactional;

import javax.sql.DataSource;
import java.sql.SQLException;
import java.util.function.Supplier;

/** A bounded PostgreSQL snapshot on the default, JTA-enlisted Agroal datasource. */
@ApplicationScoped
public class ReadOnlySnapshot {
    private final DataSource dataSource;

    public ReadOnlySnapshot(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    @Transactional(Transactional.TxType.REQUIRES_NEW)
    @TransactionConfiguration(timeout = 12)
    public <T> T read(Supplier<T> operation) {
        // Hold an enlisted handle for the whole operation. Other default datasource
        // handles in this JTA resolve to the same transaction-associated connection.
        try (var connection = dataSource.getConnection();
             var setup = connection.createStatement()) {
            if (connection.getAutoCommit()) {
                throw new IllegalStateException("Snapshot datasource is not enlisted");
            }
            setup.execute("SET TRANSACTION ISOLATION LEVEL REPEATABLE READ, READ ONLY");
            setup.execute("SET LOCAL statement_timeout = '4s'");
            setup.execute("SET LOCAL lock_timeout = '3s'");
            return operation.get();
        } catch (SQLException e) {
            throw new IllegalStateException("Unable to read consistent snapshot", e);
        }
    }
}

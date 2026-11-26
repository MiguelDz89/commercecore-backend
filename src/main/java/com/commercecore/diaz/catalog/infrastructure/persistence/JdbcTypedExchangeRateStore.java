package com.commercecore.diaz.catalog.infrastructure.persistence;

import com.commercecore.diaz.catalog.application.TypedExchangeRateConflictException;
import com.commercecore.diaz.catalog.application.port.TypedExchangeRateStore;
import com.commercecore.diaz.catalog.domain.TypedExchangeRate;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.transaction.Transactional;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;
import javax.sql.DataSource;
import org.postgresql.util.PSQLException;

@ApplicationScoped
@Transactional(Transactional.TxType.MANDATORY)
public class JdbcTypedExchangeRateStore implements TypedExchangeRateStore {
    private final DataSource source;

    public JdbcTypedExchangeRateStore(DataSource source) {
        this.source = source;
    }

    @Override
    public boolean exists(UUID tenant, TypedExchangeRate.Key key) {
        return hasRow("""
                SELECT 1 FROM rate_day WHERE tenant_id=? AND rate_date=? AND source_currency=?
                    AND target_currency=? AND rate_type=?
                """, tenant, key.rateDate(), key.sourceCurrency(), key.targetCurrency(), key.type().name());
    }

    @Override
    public boolean ownsDay(UUID tenant, UUID day) {
        return hasRow("SELECT 1 FROM rate_day WHERE tenant_id=? AND rate_day_id=?", tenant, day);
    }

    @Override
    public Optional<TypedExchangeRate> lockCurrent(UUID tenant, UUID day) {
        try (var connection = source.getConnection()) {
            try (var lock = connection.prepareStatement("SELECT 1 FROM rate_day WHERE tenant_id=? AND rate_day_id=? FOR UPDATE")) {
                lock.setObject(1, tenant);
                lock.setObject(2, day);
                try (var row = lock.executeQuery()) {
                    if (!row.next()) return Optional.empty();
                }
            }
            // A fresh READ COMMITTED snapshot can see a revision committed while the row wait was in progress.
            try (var statement = connection.prepareStatement("""
                    SELECT d.rate_date, d.source_currency, d.target_currency, d.rate_type, d.version,
                           r.revision_id, r.revision_number, r.value, r.actor_id, r.created_at
                    FROM rate_day d JOIN rate_revision r
                      ON r.tenant_id=d.tenant_id AND r.rate_day_id=d.rate_day_id AND r.revision_id=d.current_revision_id
                    WHERE d.tenant_id=? AND d.rate_day_id=?
                    """)) {
                statement.setObject(1, tenant);
                statement.setObject(2, day);
                try (var row = statement.executeQuery()) {
                    if (!row.next()) throw new IllegalStateException("Rate day has no current revision");
                    var key = new TypedExchangeRate.Key(row.getObject("rate_date", LocalDate.class),
                            row.getString("source_currency"), row.getString("target_currency"),
                            TypedExchangeRate.Type.valueOf(row.getString("rate_type")));
                    return Optional.of(new TypedExchangeRate(tenant, day, key, row.getObject("revision_id", UUID.class),
                            row.getLong("revision_number"), row.getLong("version"), row.getBigDecimal("value"),
                            row.getObject("actor_id", UUID.class), row.getObject("created_at", OffsetDateTime.class)));
                }
            }
        } catch (SQLException error) {
            throw persistenceFailure(error);
        }
    }

    @Override
    public void insertDay(TypedExchangeRate rate) {
        var key = rate.key();
        try {
            requireOne(execute("""
                    INSERT INTO rate_day(tenant_id,rate_day_id,rate_date,source_currency,target_currency,
                                         rate_type,current_revision_id,version) VALUES (?,?,?,?,?,?,?,?)
                    """, rate.tenantId(), rate.dayId(), key.rateDate(), key.sourceCurrency(), key.targetCurrency(),
                    key.type().name(), rate.revisionId(), rate.version()));
        } catch (SQLException error) {
            if (error instanceof PSQLException pg && "23505".equals(pg.getSQLState())
                    && pg.getServerErrorMessage() != null
                    && "uq_rate_day_identity".equals(pg.getServerErrorMessage().getConstraint())) {
                throw new TypedExchangeRateConflictException(TypedExchangeRateConflictException.Reason.DAILY_IDENTITY_EXISTS);
            }
            throw persistenceFailure(error);
        }
    }

    @Override
    public void insertRevision(TypedExchangeRate rate) {
        try {
            requireOne(execute("""
                    INSERT INTO rate_revision(tenant_id,rate_day_id,revision_id,revision_number,value,actor_id,created_at)
                    VALUES (?,?,?,?,?,?,?)
                    """, rate.tenantId(), rate.dayId(), rate.revisionId(), rate.revisionNumber(), rate.value(),
                    rate.actorId(), rate.createdAt()));
        } catch (SQLException error) {
            throw persistenceFailure(error);
        }
    }

    @Override
    public boolean advance(TypedExchangeRate next, long expectedVersion) {
        try {
            int rows = execute("""
                    UPDATE rate_day SET current_revision_id=?, version=?
                    WHERE tenant_id=? AND rate_day_id=? AND version=?
                    """, next.revisionId(), next.version(), next.tenantId(), next.dayId(), expectedVersion);
            if (rows == 0) return false;
            requireOne(rows);
            return true;
        } catch (SQLException error) {
            throw persistenceFailure(error);
        }
    }

    private boolean hasRow(String sql, Object... parameters) {
        try (var connection = source.getConnection(); var statement = connection.prepareStatement(sql)) {
            bind(statement, parameters);
            try (var row = statement.executeQuery()) {
                return row.next();
            }
        } catch (SQLException error) {
            throw persistenceFailure(error);
        }
    }

    private int execute(String sql, Object... parameters) throws SQLException {
        try (var connection = source.getConnection(); var statement = connection.prepareStatement(sql)) {
            bind(statement, parameters);
            return statement.executeUpdate();
        }
    }

    private static void bind(java.sql.PreparedStatement statement, Object[] parameters) throws SQLException {
        for (int i = 0; i < parameters.length; i++) statement.setObject(i + 1, parameters[i]);
    }

    private static void requireOne(int rows) {
        if (rows != 1) throw new IllegalStateException("Typed rate write did not affect exactly one row");
    }

    private static IllegalStateException persistenceFailure(SQLException error) {
        return new IllegalStateException("Typed exchange rate persistence failed", error);
    }
}

package com.commercecore.diaz.identity.infrastructure.persistence;

import com.commercecore.diaz.identity.application.port.AccountTenantDiscoveryStore;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.transaction.Transactional;
import java.sql.SQLException;
import java.sql.SQLTransientConnectionException;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import javax.sql.DataSource;

@ApplicationScoped
@Transactional(Transactional.TxType.MANDATORY)
public class JdbcAccountTenantDiscoveryStore implements AccountTenantDiscoveryStore {
    private static final String QUERY = """
            SELECT t.tenant_id, t.display_name
            FROM tenant_membership m
            JOIN tenant t ON t.tenant_id = m.tenant_id
            WHERE m.user_id = ? AND m.status = 'ACTIVE' AND t.status = 'ACTIVE'
            ORDER BY normalize(
                casefold(normalize(btrim(t.display_name, E' \\t\\n\\r\\f\\013'), NFC)
                    COLLATE pg_catalog.pg_unicode_fast),
                NFC
            ) COLLATE pg_catalog."C", t.tenant_id
            OFFSET ? LIMIT ?
            """;

    private final DataSource source;

    public JdbcAccountTenantDiscoveryStore(DataSource source) {
        this.source = source;
    }

    @Override
    public List<Company> findEligible(UUID accountId, int offset, int fetchSize) {
        try (var connection = source.getConnection(); var statement = connection.prepareStatement(QUERY)) {
            statement.setObject(1, accountId);
            statement.setInt(2, offset);
            statement.setInt(3, fetchSize);
            try (var result = statement.executeQuery()) {
                var rows = new ArrayList<Company>();
                while (result.next()) {
                    rows.add(new Company(result.getObject(1, UUID.class), result.getString(2)));
                }
                return rows;
            }
        } catch (SQLException error) {
            if ("57P01".equals(error.getSQLState())) {
                throw new IllegalStateException("Discovery connection closed by PostgreSQL",
                        new SQLTransientConnectionException(error));
            }
            throw new IllegalStateException("Unable to read eligible companies", error);
        }
    }
}

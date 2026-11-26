package com.commercecore.diaz.catalog.infrastructure.persistence;

import com.commercecore.diaz.catalog.application.CatalogBatchLimits;
import com.commercecore.diaz.catalog.application.CatalogSettingsConflictException;
import com.commercecore.diaz.catalog.application.CatalogSettingsQuery.Settings;
import com.commercecore.diaz.catalog.application.port.CatalogSettingsStore;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.transaction.Transactional;
import java.sql.SQLException;
import java.util.Optional;
import java.util.UUID;
import javax.sql.DataSource;

@ApplicationScoped
public class JdbcCatalogSettingsStore implements CatalogSettingsStore {
    private final DataSource dataSource;

    public JdbcCatalogSettingsStore(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    @Override
    public void insert(UUID tenantId, boolean fractionalQuantitiesEnabled, CatalogBatchLimits limits) {
        try (var connection = dataSource.getConnection();
                var statement = connection.prepareStatement("""
                        INSERT INTO tenant_catalog_settings
                            (tenant_id, fractional_quantities_enabled, max_batch_status_changes, max_batch_publish,
                             max_batch_unpublish, max_batch_republish)
                        VALUES (?, ?, ?, ?, ?, ?)
                        """)) {
            statement.setObject(1, tenantId);
            statement.setBoolean(2, fractionalQuantitiesEnabled);
            statement.setInt(3, limits.maxBatchStatusChanges());
            statement.setInt(4, limits.maxBatchPublish());
            statement.setInt(5, limits.maxBatchUnpublish());
            statement.setInt(6, limits.maxBatchRepublish());
            if (statement.executeUpdate() != 1) throw new IllegalStateException("Catalog settings row was not created");
        } catch (SQLException error) {
            throw new IllegalStateException("Catalog settings initialization failed", error);
        }
    }

    @Override
    public Optional<Settings> find(UUID tenantId) {
        try (var connection = dataSource.getConnection();
                var statement = connection.prepareStatement("""
                        SELECT fractional_quantities_enabled, max_batch_status_changes, max_batch_publish,
                               max_batch_unpublish, max_batch_republish, presentation_mode_enabled, version
                        FROM tenant_catalog_settings
                        WHERE tenant_id = ?
                        """)) {
            statement.setObject(1, tenantId);
            try (var row = statement.executeQuery()) {
                if (!row.next()) return Optional.empty();
                var limits = new CatalogBatchLimits(row.getInt(2), row.getInt(3), row.getInt(4), row.getInt(5));
                return Optional.of(new Settings(row.getBoolean(1), limits, row.getBoolean(6), row.getLong(7)));
            }
        } catch (SQLException error) {
            throw new IllegalStateException("Catalog settings lookup failed", error);
        }
    }

    @Override
    @Transactional(Transactional.TxType.MANDATORY)
    public boolean updateLimits(UUID tenantId, long version, CatalogBatchLimits limits, UUID actorAccountId) {
        try (var connection = dataSource.getConnection();
                var statement = connection.prepareStatement("""
                        UPDATE tenant_catalog_settings
                        SET max_batch_status_changes = ?, max_batch_publish = ?, max_batch_unpublish = ?,
                            max_batch_republish = ?, version = version + 1, updated_at = statement_timestamp(),
                            updated_by = ?
                        WHERE tenant_id = ? AND version = ?
                        """)) {
            statement.setInt(1, limits.maxBatchStatusChanges());
            statement.setInt(2, limits.maxBatchPublish());
            statement.setInt(3, limits.maxBatchUnpublish());
            statement.setInt(4, limits.maxBatchRepublish());
            statement.setObject(5, actorAccountId);
            statement.setObject(6, tenantId);
            statement.setLong(7, version);
            return statement.executeUpdate() == 1;
        } catch (SQLException error) {
            String state = error.getSQLState();
            if ("55P03".equals(state) || "40P01".equals(state) || "40001".equals(state)) {
                throw new CatalogSettingsConflictException("Concurrent settings update", error);
            }
            throw new IllegalStateException("Catalog settings update failed", error);
        }
    }
}

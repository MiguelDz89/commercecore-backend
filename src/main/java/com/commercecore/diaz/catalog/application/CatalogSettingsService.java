package com.commercecore.diaz.catalog.application;

import com.commercecore.diaz.catalog.application.port.CatalogSettingsStore;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.transaction.Transactional;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

@ApplicationScoped
public class CatalogSettingsService implements CatalogSettingsInitialization, CatalogSettingsQuery {
    private final CatalogSettingsStore store;

    public CatalogSettingsService(CatalogSettingsStore store) {
        this.store = store;
    }

    @Override
    @Transactional(Transactional.TxType.MANDATORY)
    public void initialize(UUID tenantId, boolean fractionalQuantitiesEnabled, CatalogBatchLimits limits) {
        store.insert(Objects.requireNonNull(tenantId, "tenantId"), fractionalQuantitiesEnabled,
                Objects.requireNonNull(limits, "limits"));
    }

    @Override
    public Optional<Settings> findSettings(UUID tenantId) {
        return store.find(Objects.requireNonNull(tenantId, "tenantId"));
    }
}

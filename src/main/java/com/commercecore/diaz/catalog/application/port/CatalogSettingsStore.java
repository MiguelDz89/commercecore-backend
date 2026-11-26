package com.commercecore.diaz.catalog.application.port;

import com.commercecore.diaz.catalog.application.CatalogBatchLimits;
import com.commercecore.diaz.catalog.application.CatalogSettingsQuery.Settings;
import java.util.Optional;
import java.util.UUID;

public interface CatalogSettingsStore {
    void insert(UUID tenantId, boolean fractionalQuantitiesEnabled, CatalogBatchLimits limits);

    Optional<Settings> find(UUID tenantId);
    boolean updateLimits(UUID tenantId, long version, CatalogBatchLimits limits, UUID actorAccountId);
}

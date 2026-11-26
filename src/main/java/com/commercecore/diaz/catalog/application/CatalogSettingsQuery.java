package com.commercecore.diaz.catalog.application;

import java.util.Optional;
import java.util.UUID;

public interface CatalogSettingsQuery {
    record Settings(boolean fractionalQuantitiesEnabled, CatalogBatchLimits limits, boolean presentationModeEnabled,
                    long version) { }

    Optional<Settings> findSettings(UUID tenantId);
}

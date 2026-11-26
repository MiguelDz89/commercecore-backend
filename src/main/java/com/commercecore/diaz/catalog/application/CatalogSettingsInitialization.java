package com.commercecore.diaz.catalog.application;

import java.util.UUID;

public interface CatalogSettingsInitialization {
    void initialize(UUID tenantId, boolean fractionalQuantitiesEnabled, CatalogBatchLimits limits);
}

package com.commercecore.diaz.catalog.application;

public record CatalogBatchLimits(int maxBatchStatusChanges, int maxBatchPublish,
                                  int maxBatchUnpublish, int maxBatchRepublish) {
    public static final int DEFAULT_LIMIT = 100;

    public CatalogBatchLimits {
        if (maxBatchStatusChanges < 1 || maxBatchPublish < 1
                || maxBatchUnpublish < 1 || maxBatchRepublish < 1) {
            throw new IllegalArgumentException("Catalog batch limits must be positive integers");
        }
    }

    public static CatalogBatchLimits defaults() {
        return new CatalogBatchLimits(DEFAULT_LIMIT, DEFAULT_LIMIT, DEFAULT_LIMIT, DEFAULT_LIMIT);
    }
}

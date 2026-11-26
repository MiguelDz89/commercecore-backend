package com.commercecore.diaz.catalog.application;

public record CatalogSettingsPatch(long version, String reason, Integer maxBatchStatusChanges, Integer maxBatchPublish,
                                   Integer maxBatchUnpublish, Integer maxBatchRepublish) {
    public CatalogSettingsPatch {
        if (version < 0) throw new IllegalArgumentException("Invalid version");
        reason = reason == null ? "" : reason.strip();
        if (reason.isEmpty() || reason.codePointCount(0, reason.length()) > 500 || reason.indexOf('\0') >= 0) {
            throw new IllegalArgumentException("Invalid reason");
        }
        if (maxBatchStatusChanges == null && maxBatchPublish == null && maxBatchUnpublish == null
                && maxBatchRepublish == null) {
            throw new IllegalArgumentException("At least one limit is required");
        }
        // Validate supplied values with the same invariant as initialization.
        applyPatch(CatalogBatchLimits.defaults(), maxBatchStatusChanges, maxBatchPublish, maxBatchUnpublish,
                maxBatchRepublish);
    }

    CatalogBatchLimits applyTo(CatalogBatchLimits current) {
        return applyPatch(current, maxBatchStatusChanges, maxBatchPublish, maxBatchUnpublish, maxBatchRepublish);
    }

    private static CatalogBatchLimits applyPatch(CatalogBatchLimits current, Integer statusChanges, Integer publish,
                                                 Integer unpublish, Integer republish) {
        return new CatalogBatchLimits(statusChanges == null ? current.maxBatchStatusChanges() : statusChanges,
                publish == null ? current.maxBatchPublish() : publish,
                unpublish == null ? current.maxBatchUnpublish() : unpublish,
                republish == null ? current.maxBatchRepublish() : republish);
    }
}

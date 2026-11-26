package com.commercecore.diaz.audit.application;

import java.util.UUID;

public interface CatalogSettingsAuditRecorder {
    record Snapshot(int maxBatchStatusChanges, int maxBatchPublish, int maxBatchUnpublish,
                    int maxBatchRepublish, long version) { }

    void recordUpdate(UUID tenantId, UUID actorAccountId, UUID correlationId, String reason,
                      Snapshot before, Snapshot after);
}

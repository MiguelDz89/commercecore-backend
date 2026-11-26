package com.commercecore.diaz.catalog.application;

import com.commercecore.diaz.audit.application.CatalogSettingsAuditRecorder;
import com.commercecore.diaz.catalog.application.port.CatalogSettingsStore;
import com.commercecore.diaz.catalog.application.port.CategoryStore;
import com.commercecore.diaz.identity.application.ActiveAccountQuery;
import com.commercecore.diaz.identity.application.TenantAuthorization;
import com.commercecore.diaz.identity.application.TenantPermissionDecision;
import com.commercecore.diaz.tenant.application.TenantStatusQuery;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.transaction.Transactional;
import java.util.UUID;

@ApplicationScoped
public class CatalogSettingsAdministration {
    private final CatalogSettingsStore store;
    private final CategoryStore locks;
    private final TenantAuthorization authorization;
    private final TenantStatusQuery tenants;
    private final ActiveAccountQuery accounts;
    private final CatalogSettingsAuditRecorder audit;

    public CatalogSettingsAdministration(CatalogSettingsStore store, CategoryStore locks,
                                         TenantAuthorization authorization, TenantStatusQuery tenants,
                                         ActiveAccountQuery accounts, CatalogSettingsAuditRecorder audit) {
        this.store = store;
        this.locks = locks;
        this.authorization = authorization;
        this.tenants = tenants;
        this.accounts = accounts;
        this.audit = audit;
    }

    @Transactional
    public CatalogSettingsQuery.Settings get(UUID tenantId) {
        requireActiveTenant(tenantId, authorization.hasPermission(tenantId, "CATALOG_SETTINGS_READ"));
        return requireSettings(tenantId);
    }

    @Transactional
    public UUID patch(UUID tenantId, CatalogSettingsPatch patch) {
        requireAdministrator(tenantId);
        locks.lockHierarchy(tenantId);
        UUID actor = requireAdministrator(tenantId);

        var before = requireSettings(tenantId);
        if (before.version() != patch.version()) throw new CatalogSettingsConflictException("Stale settings version");
        var after = patch.applyTo(before.limits());
        if (after.equals(before.limits())) throw new CatalogSettingsConflictException("No effective change");
        if (!store.updateLimits(tenantId, before.version(), after, actor)) {
            throw new CatalogSettingsConflictException("Concurrent settings update");
        }

        UUID correlationId = UUID.randomUUID();
        audit.recordUpdate(tenantId, actor, correlationId, patch.reason(), snapshot(before.limits(), before.version()),
                snapshot(after, before.version() + 1));
        return correlationId;
    }

    private UUID requireAdministrator(UUID tenantId) {
        requireActiveTenant(tenantId, authorization.hasPermissionAsAdministrator(tenantId, "CATALOG_SETTINGS_UPDATE"));
        return accounts.currentAccountId().orElseThrow(CatalogSettingsAdministration::denied);
    }

    private void requireActiveTenant(UUID tenantId, TenantPermissionDecision decision) {
        if (decision != TenantPermissionDecision.ALLOW || tenants.statusOf(tenantId) != TenantStatusQuery.Result.ACTIVE) {
            throw denied();
        }
    }

    private CatalogSettingsQuery.Settings requireSettings(UUID tenantId) {
        return store.find(tenantId).orElseThrow(CatalogSettingsAdministration::denied);
    }

    private static SecurityException denied() {
        return new SecurityException("Catalog settings unavailable");
    }

    private static CatalogSettingsAuditRecorder.Snapshot snapshot(CatalogBatchLimits limits, long version) {
        return new CatalogSettingsAuditRecorder.Snapshot(limits.maxBatchStatusChanges(), limits.maxBatchPublish(),
                limits.maxBatchUnpublish(), limits.maxBatchRepublish(), version);
    }
}

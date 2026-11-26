package com.commercecore.diaz.identity.application;

import com.commercecore.diaz.identity.application.port.TenantPermissionLookup;
import jakarta.enterprise.context.ApplicationScoped;
import java.util.UUID;

@ApplicationScoped
public class TenantAuthorizationService implements TenantAuthorization {
    private final CurrentActor currentActor;
    private final TenantPermissionLookup lookup;

    public TenantAuthorizationService(CurrentActor currentActor, TenantPermissionLookup lookup) {
        this.currentActor = currentActor;
        this.lookup = lookup;
    }

    @Override
    public TenantPermissionDecision hasPermission(UUID tenantId, String permissionCode) {
        return evaluate(tenantId, permissionCode, false);
    }

    @Override
    public TenantPermissionDecision hasPermissionAsAdministrator(UUID tenantId, String permissionCode) {
        return evaluate(tenantId, permissionCode, true);
    }

    private TenantPermissionDecision evaluate(UUID tenantId, String permissionCode, boolean administratorRequired) {
        if (tenantId == null || permissionCode == null || permissionCode.isBlank()) {
            return TenantPermissionDecision.DENY;
        }
        return currentActor.id()
                .filter(actor -> administratorRequired
                        ? lookup.hasPermissionAsAdministrator(actor, tenantId, permissionCode)
                        : lookup.hasPermission(actor, tenantId, permissionCode))
                .map(actor -> TenantPermissionDecision.ALLOW)
                .orElse(TenantPermissionDecision.DENY);
    }
}

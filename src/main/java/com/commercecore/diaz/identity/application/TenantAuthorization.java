package com.commercecore.diaz.identity.application;

import java.util.UUID;

/** Evaluates permissions for the authenticated actor, never for a client-supplied identity. */
public interface TenantAuthorization {
    TenantPermissionDecision hasPermission(UUID tenantId, String permissionCode);

    /** Requires both an active administrator membership and the effective permission in that tenant. */
    default TenantPermissionDecision hasPermissionAsAdministrator(UUID tenantId, String permissionCode) {
        return TenantPermissionDecision.DENY;
    }
}

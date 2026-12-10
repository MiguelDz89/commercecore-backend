package com.commercecore.diaz.catalog.application;

import com.commercecore.diaz.catalog.application.port.SimpleProductSearchStore;
import com.commercecore.diaz.identity.application.TenantAuthorization;
import com.commercecore.diaz.identity.application.TenantPermissionDecision;
import com.commercecore.diaz.platform.database.ReadOnlySnapshot;
import com.commercecore.diaz.tenant.application.TenantStatusQuery;
import jakarta.enterprise.context.ApplicationScoped;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@ApplicationScoped
public class SimpleProductSearchService {
    private final ReadOnlySnapshot snapshot;
    private final TenantAuthorization authorization;
    private final TenantStatusQuery tenants;
    private final SimpleProductSearchStore store;

    public SimpleProductSearchService(ReadOnlySnapshot snapshot, TenantAuthorization authorization,
                                      TenantStatusQuery tenants, SimpleProductSearchStore store) {
        this.snapshot = snapshot;
        this.authorization = authorization;
        this.tenants = tenants;
        this.store = store;
    }

    public SimpleProductSearchPage search(UUID tenantId, Map<String, ? extends List<String>> parameters) {
        return snapshot.read(() -> {
            // Identity's effective-permission lookup already requires an active account and membership
            // and validates the invariants of all assigned roles. No global role substitutes for it.
            if (authorization.hasPermission(tenantId, "PRODUCT_READ") != TenantPermissionDecision.ALLOW
                    || tenants.statusOf(tenantId) != TenantStatusQuery.Result.ACTIVE) {
                throw new SecurityException("Product search unavailable");
            }
            var query = SimpleProductSearchQuery.parse(parameters);
            var rows = store.findPage(tenantId, query);
            boolean hasNext = rows.size() > query.limit();
            return new SimpleProductSearchPage(hasNext ? rows.subList(0, query.limit()) : rows,
                    query.offset(), query.limit(), hasNext);
        });
    }
}

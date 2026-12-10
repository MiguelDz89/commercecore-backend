package com.commercecore.diaz.identity.application.port;

import java.util.List;
import java.util.UUID;

public interface AccountTenantDiscoveryStore {
    List<Company> findEligible(UUID accountId, int offset, int fetchSize);

    record Company(UUID tenantId, String displayName) {}
}

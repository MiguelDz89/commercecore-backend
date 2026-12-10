package com.commercecore.diaz.identity.api.dto;

import com.commercecore.diaz.identity.application.AccountTenantDiscovery.Page;
import java.util.List;
import java.util.UUID;
import org.eclipse.microprofile.openapi.annotations.media.Schema;

@Schema(requiredProperties = {"items", "offset", "limit", "hasNext"})
public record AccountTenantPageResponse(List<Item> items, int offset, int limit, boolean hasNext) {
    public static AccountTenantPageResponse from(Page page) {
        var items = page.items().stream().map(company -> new Item(company.tenantId(), company.displayName())).toList();
        return new AccountTenantPageResponse(items, page.offset(), page.limit(), page.hasNext());
    }

    @Schema(requiredProperties = {"tenantId", "displayName"})
    public record Item(@Schema(format = "uuid") UUID tenantId, String displayName) {}
}

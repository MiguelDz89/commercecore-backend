package com.commercecore.diaz.onboarding.application;

import com.commercecore.diaz.catalog.application.CatalogBatchLimits;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

public record CreateTenantCommand(String slug, String legalName, String displayName, String currencyCode,
                                  String timeZone, UUID initialAdministratorAccountId, Set<String> commercialProfiles,
                                  boolean fractionalQuantitiesEnabled, CatalogBatchLimits catalogBatchLimits) {
    public CreateTenantCommand(String slug, String legalName, String displayName, String currencyCode,
                               String timeZone, UUID initialAdministratorAccountId, Set<String> commercialProfiles) {
        this(slug, legalName, displayName, currencyCode, timeZone, initialAdministratorAccountId, commercialProfiles,
                false, CatalogBatchLimits.defaults());
    }
    public CreateTenantCommand {
        commercialProfiles = Set.copyOf(commercialProfiles);
        Objects.requireNonNull(catalogBatchLimits, "catalogBatchLimits");
        if (currencyCode == null) currencyCode = "PEN";
    }
}

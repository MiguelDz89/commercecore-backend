package com.commercecore.diaz.catalog.application.port;

import com.commercecore.diaz.catalog.domain.TypedExchangeRate;
import java.util.Optional;
import java.util.UUID;

/** Catalog persistence for the typed candidate, separate from the legacy rate store. */
public interface TypedExchangeRateStore {
    boolean exists(UUID tenant, TypedExchangeRate.Key key);
    boolean ownsDay(UUID tenant, UUID day);

    /** Locks only the requested tenant's day, then reads the current revision in a fresh statement. */
    Optional<TypedExchangeRate> lockCurrent(UUID tenant, UUID day);

    void insertDay(TypedExchangeRate firstRevision);
    void insertRevision(TypedExchangeRate revision);
    boolean advance(TypedExchangeRate next, long expectedVersion);
}

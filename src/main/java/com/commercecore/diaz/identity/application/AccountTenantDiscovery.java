package com.commercecore.diaz.identity.application;

import com.commercecore.diaz.identity.application.port.AccountTenantDiscoveryStore;
import com.commercecore.diaz.identity.application.port.AccountTenantDiscoveryStore.Company;
import com.commercecore.diaz.platform.database.ReadOnlySnapshot;
import jakarta.enterprise.context.ApplicationScoped;
import java.util.List;
import java.util.Map;

@ApplicationScoped
public class AccountTenantDiscovery {
    private final ReadOnlySnapshot snapshot;
    private final ActiveAccountQuery accounts;
    private final AccountTenantDiscoveryStore store;

    public AccountTenantDiscovery(ReadOnlySnapshot snapshot, ActiveAccountQuery accounts, AccountTenantDiscoveryStore store) {
        this.snapshot = snapshot;
        this.accounts = accounts;
        this.store = store;
    }

    public Page list(Map<String, List<String>> parameters) {
        return snapshot.read(() -> {
            var account = accounts.currentAccountId().orElseThrow(AccountUnavailable::new);
            int offset = pageParameter(parameters.get("offset"), 0, 0, Integer.MAX_VALUE);
            int limit = pageParameter(parameters.get("limit"), 20, 1, 100);
            var rows = store.findEligible(account, offset, limit + 1);
            boolean hasNext = rows.size() > limit;
            return new Page(List.copyOf(hasNext ? rows.subList(0, limit) : rows), offset, limit, hasNext);
        });
    }

    private static int pageParameter(List<String> values, int defaultValue, int minimum, int maximum) {
        if (values == null) return defaultValue;
        if (values.size() != 1 || !values.getFirst().matches("[0-9]+")) {
            throw new IllegalArgumentException("Invalid pagination parameter");
        }
        int value = Integer.parseInt(values.getFirst());
        if (value < minimum || value > maximum) {
            throw new IllegalArgumentException("Pagination parameter out of range");
        }
        return value;
    }

    public record Page(List<Company> items, int offset, int limit, boolean hasNext) {}

    public static final class AccountUnavailable extends RuntimeException {}
}

package com.commercecore.diaz.catalog.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.commercecore.diaz.catalog.application.port.CategoryStore;
import com.commercecore.diaz.catalog.application.port.ProductPriceStore;
import com.commercecore.diaz.catalog.application.port.ProductStore;
import com.commercecore.diaz.catalog.domain.Category;
import com.commercecore.diaz.catalog.domain.PriceSchedule;
import com.commercecore.diaz.catalog.domain.Product;
import com.commercecore.diaz.identity.application.ActiveAccountQuery;
import com.commercecore.diaz.identity.application.TenantAuthorization;
import com.commercecore.diaz.identity.application.TenantPermissionDecision;
import com.commercecore.diaz.tenant.application.TenantStatusQuery;
import java.lang.reflect.Proxy;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Consumer;
import org.junit.jupiter.api.Test;

class CatalogLockAuthorizationTest {
    private static final UUID TENANT = UUID.randomUUID();
    private static final UUID ACTOR = UUID.randomUUID();
    private static final UUID ITEM = UUID.randomUUID();
    private static final UUID REFERENCE = UUID.randomUUID();
    private static final Category CATEGORY = new Category(ITEM, TENANT, null, "CAT", "Category", null,
            Category.Status.ACTIVE, Instant.EPOCH, Instant.EPOCH, null, 0);
    private static final Product PRODUCT = new Product(ITEM, TENANT, REFERENCE, null, "Product", null,
            Product.Status.DRAFT, 0, Instant.EPOCH, Instant.EPOCH, "UNIT", false, Product.Type.VARIABLE,
            null, Map.of(), false, false);
    private static final List<Operation> OPERATIONS = List.of(
            new Operation("product create", "PRODUCT_CREATE", true, f -> f.products.create(TENANT,
                    new CreateProduct(REFERENCE, "SKU", "Variant", null, "UNIT", false,
                            Product.Type.VARIANT, ITEM, Map.of("size", "M")))),
            new Operation("product update", "PRODUCT_UPDATE", true, f -> f.products.update(TENANT, ITEM,
                    new ProductPatch(0, true, "Example", false, null, true, REFERENCE, null, null, null))),
            new Operation("product status", "PRODUCT_STATUS_UPDATE", true, f -> f.products.changeStatus(TENANT,
                    new ProductStatusChange(Product.Status.ACTIVE, null, List.of(new ProductStatusChange.Item(ITEM, 0))))),
            new Operation("publication batch", "PRODUCT_PUBLISH", true, f -> f.products.changePublications(TENANT,
                    new ProductPublicationChange(ProductPublicationChange.Action.PUBLISH, null,
                            List.of(new ProductPublicationChange.Item(ITEM, 0))))),
            new Operation("category create", "CATEGORY_CREATE", true,
                    f -> f.categories.create(TENANT, "CAT", "Example", null, REFERENCE, null)),
            new Operation("category update", "CATEGORY_UPDATE", true,
                    f -> f.categories.update(TENANT, ITEM, new CategoryPatch(0, false, null, false, null, true, REFERENCE, false, null))),
            new Operation("category deactivate", "CATEGORY_UPDATE", true, f -> f.categories.deactivate(TENANT, ITEM, 0)),
            new Operation("category reactivate", "CATEGORY_UPDATE", true, f -> f.categories.reactivate(TENANT, ITEM, 0)),
            new Operation("tiers", "PRODUCT_PRICE_TIER_READ", true, f -> f.prices.tiers(TENANT, ITEM)),
            new Operation("quote", "PRODUCT_PRICE_TIER_READ", true, f -> f.prices.quote(TENANT, ITEM, BigDecimal.ONE)),
            new Operation("sale update", "PRODUCT_PRICE_UPDATE", true,
                    f -> f.prices.updateSale(TENANT, ITEM, 0, new PriceSchedule(BigDecimal.ONE, List.of()))),
            new Operation("cost update", "PRODUCT_COST_UPDATE", true,
                    f -> f.prices.updateCost(TENANT, ITEM, 0, BigDecimal.ONE, null, null)),
            new Operation("exchange rate upsert", "PURCHASE_EXCHANGE_RATE_UPDATE", false,
                    f -> f.exchangeRates.put(TENANT, "USD", LocalDate.of(2026, 1, 1), BigDecimal.ONE)));

    @Test
    void deniesBeforeLockOrResourceLookupWhenPermissionTenantOrAccountIsInvalid() {
        for (Operation operation : OPERATIONS) {
            for (Denial denial : Denial.values()) {
                var fixture = new Fixture(operation.permission());
                denial.apply(fixture);
                assertThrows(SecurityException.class, () -> operation.invoke().accept(fixture), operation.name());
                assertEquals(0, fixture.locks, operation.name());
                assertEquals(0, fixture.lookups, operation.name());
            }
        }
    }

    @Test
    void revalidatesPermissionTenantAndAccountAfterLockBeforeContinuing() {
        for (Operation operation : OPERATIONS) {
            for (Denial denial : Denial.values()) {
                var fixture = new Fixture(operation.permission());
                fixture.onLock = () -> denial.apply(fixture);
                assertThrows(SecurityException.class, () -> operation.invoke().accept(fixture), operation.name());
                assertEquals(1, fixture.locks, operation.name());
                assertEquals(0, fixture.lookupsAfterLock, operation.name());
            }
        }
    }

    @Test
    void checksResourceVisibilityBeforeLockAndAgainAfterLock() {
        for (Operation operation : OPERATIONS.stream().filter(Operation::scoped).toList()) {
            var unavailable = new Fixture(operation.permission());
            unavailable.visible = false;
            assertThrows(SecurityException.class, () -> operation.invoke().accept(unavailable), operation.name());
            assertEquals(0, unavailable.locks, operation.name());

            var changed = new Fixture(operation.permission());
            changed.onLock = () -> changed.visible = false;
            assertThrows(SecurityException.class, () -> operation.invoke().accept(changed), operation.name());
            assertEquals(1, changed.locks, operation.name());
            assertEquals(1, changed.lookupsAfterLock, operation.name());
        }
    }

    @Test
    void checksAllSelectedProductsAndExplicitReferencesBeforeLock() {
        var batch = new Fixture("PRODUCT_STATUS_UPDATE");
        assertThrows(SecurityException.class, () -> batch.products.changeStatus(TENANT,
                new ProductStatusChange(Product.Status.ACTIVE, null, List.of(
                        new ProductStatusChange.Item(ITEM, 0), new ProductStatusChange.Item(REFERENCE, 0)))));
        assertEquals(0, batch.locks);

        var category = new Fixture("CATEGORY_UPDATE");
        category.hiddenId = REFERENCE;
        assertThrows(SecurityException.class, () -> category.categories.update(TENANT, ITEM,
                new CategoryPatch(0, false, null, false, null, true, REFERENCE, false, null)));
        assertEquals(0, category.locks);

        var variant = new Fixture("PRODUCT_CREATE");
        variant.hiddenId = REFERENCE;
        assertThrows(SecurityException.class, () -> variant.products.create(TENANT,
                new CreateProduct(ITEM, "SKU", "Variant", null, "UNIT", false,
                        Product.Type.VARIANT, REFERENCE, Map.of("size", "M"))));
        assertEquals(0, variant.locks);
    }

    private record Operation(String name, String permission, boolean scoped, Consumer<Fixture> invoke) { }

    private enum Denial {
        PERMISSION, TENANT, ACCOUNT;

        void apply(Fixture fixture) {
            switch (this) {
                case PERMISSION -> fixture.allowed = false;
                case TENANT -> fixture.tenantActive = false;
                case ACCOUNT -> fixture.accountActive = false;
            }
        }
    }

    private static final class Fixture {
        boolean allowed = true;
        boolean tenantActive = true;
        boolean accountActive = true;
        boolean visible = true;
        UUID hiddenId;
        int locks;
        int lookups;
        int lookupsAfterLock;
        Runnable onLock = () -> {};

        final ProductAdministrationService products;
        final CategoryAdministrationService categories;
        final ProductPriceAdministrationService prices;
        final ExchangeRateAdministration exchangeRates;

        Fixture(String permission) {
            TenantAuthorization authorization = (tenant, requested) -> {
                assertEquals(TENANT, tenant);
                assertEquals(permission, requested);
                return allowed ? TenantPermissionDecision.ALLOW : TenantPermissionDecision.DENY;
            };
            TenantStatusQuery tenants = tenant -> {
                assertEquals(TENANT, tenant);
                return tenantActive ? TenantStatusQuery.Result.ACTIVE : TenantStatusQuery.Result.SUSPENDED;
            };
            ActiveAccountQuery accounts = () -> accountActive ? Optional.of(ACTOR) : Optional.empty();
            var categoryStore = port(CategoryStore.class, (name, args) -> switch (name) {
                case "find" -> lookup(args) ? Optional.of(CATEGORY) : Optional.empty();
                case "lockHierarchy" -> {
                    assertEquals(TENANT, args[0]);
                    locks++;
                    onLock.run();
                    yield null;
                }
                default -> throw new AssertionError("Unexpected category operation: " + name);
            });
            var productStore = port(ProductStore.class, (name, args) -> switch (name) {
                case "find" -> lookup(args) ? Optional.of(PRODUCT) : Optional.empty();
                case "findSelected" -> lookup(args) ? List.of(PRODUCT) : List.of();
                default -> throw new AssertionError("Unexpected product operation: " + name);
            });
            var priceStore = port(ProductPriceStore.class, (name, args) -> switch (name) {
                case "sale" -> lookup(args)
                        ? Optional.of(new ProductPriceStore.Sale(true, BigDecimal.ONE, "PEN", 0, false, false))
                        : Optional.empty();
                case "cost" -> lookup(args)
                        ? Optional.of(new ProductPriceStore.Cost(BigDecimal.ONE, 0, false, "PEN", null))
                        : Optional.empty();
                default -> throw new AssertionError("Unexpected price operation: " + name);
            });
            products = new ProductAdministrationService(productStore, categoryStore, authorization, tenants, accounts,
                    null, null, null, null);
            categories = new CategoryAdministrationService(categoryStore, authorization, tenants, accounts, null);
            prices = new ProductPriceAdministrationService(priceStore, categoryStore, authorization, tenants, accounts,
                    null, null, null, null);
            exchangeRates = new ExchangeRateAdministration(null, authorization, tenants, null, accounts, categoryStore, null);
        }

        private boolean lookup(Object[] args) {
            assertEquals(TENANT, args[0]);
            lookups++;
            if (locks > 0) lookupsAfterLock++;
            return visible && !args[1].equals(hiddenId);
        }
    }

    @FunctionalInterface
    private interface PortAnswer {
        Object invoke(String method, Object[] arguments);
    }

    private static <T> T port(Class<T> type, PortAnswer answer) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] { type },
                (proxy, method, args) -> answer.invoke(method.getName(), args)));
    }
}

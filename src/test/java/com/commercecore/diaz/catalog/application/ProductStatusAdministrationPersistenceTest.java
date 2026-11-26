package com.commercecore.diaz.catalog.application;

import static com.commercecore.diaz.catalog.application.ProductPublicationChange.Action.PUBLISH;
import static com.commercecore.diaz.catalog.application.ProductPublicationChange.Action.REPUBLISH;
import static com.commercecore.diaz.catalog.application.ProductPublicationChange.Action.UNPUBLISH;
import static com.commercecore.diaz.catalog.application.ProductPublicationChange.Conflict.ALREADY_PUBLISHED;
import static com.commercecore.diaz.catalog.application.ProductPublicationChange.Conflict.ALREADY_UNPUBLISHED;
import static com.commercecore.diaz.catalog.application.ProductPublicationChange.Conflict.PRODUCT_NOT_ACTIVE;
import static com.commercecore.diaz.catalog.application.ProductPublicationChange.Conflict.VERSION_CONFLICT;
import static com.commercecore.diaz.catalog.domain.Product.Status.ACTIVE;
import static com.commercecore.diaz.catalog.domain.Product.Status.ARCHIVED;
import static com.commercecore.diaz.catalog.domain.Product.Status.DRAFT;
import static com.commercecore.diaz.catalog.domain.Product.Status.INACTIVE;
import static com.commercecore.diaz.catalog.domain.Product.Status.PENDING_RECEIPT;
import static org.junit.jupiter.api.Assertions.*;

import com.commercecore.diaz.catalog.domain.Product;
import com.commercecore.diaz.catalog.domain.PriceSchedule;
import com.commercecore.diaz.catalog.application.ProductStatusConflictException.Code;
import com.commercecore.diaz.catalog.application.ProductStatusConflictException.Conflict;
import com.commercecore.diaz.catalog.application.port.CategoryStore;
import com.commercecore.diaz.identity.application.CurrentActor;
import com.commercecore.diaz.identity.domain.ActorId;
import io.quarkus.narayana.jta.QuarkusTransaction;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.junit.TestProfile;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Alternative;
import jakarta.inject.Inject;
import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;
import com.commercecore.diaz.audit.support.P1AuditDatabaseResource;
import com.commercecore.diaz.audit.support.P1AuditFixtures;
import com.commercecore.diaz.audit.support.P1AuditTestProfile;
import io.quarkus.test.common.QuarkusTestResource;
import javax.sql.DataSource;
import org.junit.jupiter.api.Test;

@QuarkusTest
@QuarkusTestResource(value = P1AuditDatabaseResource.class, restrictToAnnotatedClass = true)
@TestProfile(ProductStatusAdministrationPersistenceTest.Profile.class)
class ProductStatusAdministrationPersistenceTest {
    private static final String PERMISSION = "PRODUCT_STATUS_UPDATE";
    private static final String ISSUER = "https://test.example/catalog";
    private static final OffsetDateTime SEED_TIMESTAMP = OffsetDateTime.parse("2000-01-01T00:00:00Z");

    @Inject P1AuditFixtures fixtures;
    @Inject DataSource runtime;
    @Inject ProductAdministration administration;
    @Inject ProductPriceAdministration prices;
    @Inject CatalogSettingsAdministration settings;
    @Inject CategoryStore catalogLock;
    @Inject FixtureActor fixtureActor;

    @Test
    void publishesUnpublishesAndRepublishesAnIndividualProductWithAudit() throws SQLException {
        var fixture = fixture("PRODUCT_PUBLISH");
        UUID group = product(fixture, "VARIABLE", null, ACTIVE, false, false);

        UUID published = administration.changePublication(fixture.tenant(), publication(PUBLISH, group, 0, null));
        assertState(fixture, group, ACTIVE, 1, true, true);
        assertPublicationAudit(fixture, group, published, "PRODUCT_PUBLISHED", 0, false, false, true, null);

        UUID variant = product(fixture, "VARIANT", group, ACTIVE, true, true);
        execute("UPDATE role_permission SET permission_code='PRODUCT_UNPUBLISH' WHERE tenant_id=?", fixture.tenant());
        UUID unpublished = administration.changePublication(fixture.tenant(), publication(UNPUBLISH, group, 1, "  Temporada "));
        assertState(fixture, group, ACTIVE, 2, false, true);
        assertState(fixture, variant, ACTIVE, 0, true, true);
        assertPublicationAudit(fixture, group, unpublished, "PRODUCT_UNPUBLISHED", 1, true, true, false, "Temporada");

        execute("UPDATE role_permission SET permission_code='PRODUCT_REPUBLISH' WHERE tenant_id=?", fixture.tenant());
        UUID republished = administration.changePublication(fixture.tenant(), publication(REPUBLISH, group, 2, "Nueva campaña"));
        assertState(fixture, group, ACTIVE, 3, true, true);
        assertState(fixture, variant, ACTIVE, 0, true, true);
        assertPublicationAudit(fixture, group, republished, "PRODUCT_REPUBLISHED", 2, false, true, true, "Nueva campaña");
        assertEquals(3, publicationAuditCount(fixture));
    }

    @Test
    void publishesVariantIndependentlyAndPreservesCommercialData() throws SQLException {
        var fixture = fixture("PRODUCT_PUBLISH");
        UUID group = product(fixture, "VARIABLE", null, INACTIVE, false, true);
        UUID variant = product(fixture, "VARIANT", group, ACTIVE, false, false);
        execute("UPDATE product SET sale_price=19.5, sale_price_configured=true, cost_price=8 WHERE product_id=?", variant);

        administration.changePublication(fixture.tenant(), publication(PUBLISH, variant, 0, null));

        assertState(fixture, group, INACTIVE, 0, false, true);
        assertState(fixture, variant, ACTIVE, 1, true, true);
        assertEquals(1, publicationAuditCount(fixture));
        assertEquals(1, count("""
                SELECT count(*) FROM product WHERE tenant_id=? AND product_id=? AND parent_id=?
                  AND sale_price=19.5 AND sale_price_configured AND cost_price=8
                  AND updated_by=? AND updated_at>?
                """, fixture.tenant(), variant, group, fixture.actor(), SEED_TIMESTAMP));
    }

    @Test
    void rejectsIndividualPublicationConflictsWithoutWritingOrAuditing() throws SQLException {
        var fixture = fixture("PRODUCT_PUBLISH", "PRODUCT_UNPUBLISH", "PRODUCT_REPUBLISH");
        UUID hidden = product(fixture, "SIMPLE", null, ACTIVE, false, true);
        UUID inactive = product(fixture, "SIMPLE", null, INACTIVE, false, false);
        UUID neverPublished = product(fixture, "SIMPLE", null, ACTIVE, false, false);

        assertPublicationConflicts(fixture, publication(PUBLISH, hidden, 1, null),
                ProductPublicationChange.Conflict.VERSION_CONFLICT, ProductPublicationChange.Conflict.REPUBLISH_REQUIRED);
        assertPublicationConflicts(fixture, publication(PUBLISH, inactive, 0, null),
                ProductPublicationChange.Conflict.PRODUCT_NOT_ACTIVE);
        assertPublicationConflicts(fixture, publication(UNPUBLISH, neverPublished, 0, "Motivo"),
                ProductPublicationChange.Conflict.NEVER_PUBLISHED);
        var multiple = new ProductPublicationChange(PUBLISH, null, List.of(
                new ProductPublicationChange.Item(neverPublished, 0), new ProductPublicationChange.Item(hidden, 0)));
        assertThrows(IllegalArgumentException.class, () -> administration.changePublication(fixture.tenant(), multiple));

        assertState(fixture, hidden, ACTIVE, 0, false, true);
        assertState(fixture, inactive, INACTIVE, 0, false, false);
        assertState(fixture, neverPublished, ACTIVE, 0, false, false);
        assertEquals(0, publicationAuditCount(fixture));
    }

    @Test
    void enforcesActionSpecificPermissionsAndTenantIsolationForPublication() throws SQLException {
        var publisher = fixture("PRODUCT_PUBLISH");
        var foreign = fixture("PRODUCT_PUBLISH");
        UUID foreignProduct = product(foreign, "SIMPLE", null, ACTIVE, false, false);
        UUID published = product(publisher, "SIMPLE", null, ACTIVE, true, true);
        UUID hidden = product(publisher, "SIMPLE", null, ACTIVE, false, true);
        fixtureActor.identifyAs(new ActorId(ISSUER, publisher.actor().toString()));

        assertThrows(SecurityException.class,
                () -> administration.changePublication(publisher.tenant(), publication(UNPUBLISH, published, 0, "Motivo")));
        assertThrows(SecurityException.class,
                () -> administration.changePublication(publisher.tenant(), publication(REPUBLISH, hidden, 0, "Motivo")));
        var foreignDenied = assertThrows(SecurityException.class, () -> administration.changePublication(
                publisher.tenant(), publication(PUBLISH, foreignProduct, 0, null)));
        var missingDenied = assertThrows(SecurityException.class, () -> administration.changePublication(
                publisher.tenant(), publication(PUBLISH, UUID.randomUUID(), 0, null)));
        assertEquals(missingDenied.getMessage(), foreignDenied.getMessage());
        assertThrows(SecurityException.class, () -> administration.changePublication(
                foreign.tenant(), publication(PUBLISH, foreignProduct, 0, null)));

        UUID ownProduct = product(publisher, "SIMPLE", null, ACTIVE, false, false);
        var change = publication(PUBLISH, ownProduct, 0, null);
        execute("UPDATE tenant SET status='SUSPENDED' WHERE tenant_id=?", publisher.tenant());
        assertThrows(SecurityException.class, () -> administration.changePublication(publisher.tenant(), change));
        execute("UPDATE tenant SET status='ACTIVE' WHERE tenant_id=?", publisher.tenant());
        execute("UPDATE user_account SET status='DISABLED' WHERE user_id=?", publisher.actor());
        assertThrows(SecurityException.class, () -> administration.changePublication(publisher.tenant(), change));

        assertState(publisher, published, ACTIVE, 0, true, true);
        assertState(publisher, hidden, ACTIVE, 0, false, true);
        assertState(publisher, ownProduct, ACTIVE, 0, false, false);
        assertState(foreign, foreignProduct, ACTIVE, 0, false, false);
        assertEquals(0, publicationAuditCount(publisher));
        assertEquals(0, publicationAuditCount(foreign));
    }

    @Test
    void rollsBackIndividualPublicationWhenAuditInsertFails() throws SQLException {
        var fixture = fixture("PRODUCT_PUBLISH");
        UUID id = product(fixture, "SIMPLE", null, ACTIVE, false, false);
        String constraint = "reject_publication_" + id.toString().replace("-", "");
        execute("ALTER TABLE audit_event ADD CONSTRAINT " + constraint
                + " CHECK (entity_id <> '" + id + "' OR action <> 'PRODUCT_PUBLISHED')");
        try {
            var failure = assertThrows(IllegalStateException.class,
                    () -> administration.changePublication(fixture.tenant(), publication(PUBLISH, id, 0, null)));
            assertEquals("23514", assertInstanceOf(SQLException.class, failure.getCause()).getSQLState());
            assertState(fixture, id, ACTIVE, 0, false, false);
            assertEquals(1, count("SELECT count(*) FROM product WHERE product_id=? AND updated_by IS NULL AND updated_at=?",
                    id, SEED_TIMESTAMP));
            assertEquals(0, publicationAuditCount(fixture));
        } finally {
            execute("ALTER TABLE audit_event DROP CONSTRAINT " + constraint);
        }
    }

    @Test
    void translatesAnUnappliedPublicationWriteIntoConcurrentModification() throws SQLException {
        var fixture = fixture("PRODUCT_PUBLISH");
        UUID id = product(fixture, "SIMPLE", null, ACTIVE, false, false);
        String guard = "skip_publication_" + id.toString().replace("-", "");
        execute("CREATE FUNCTION " + guard + "() RETURNS trigger LANGUAGE plpgsql AS 'BEGIN RETURN NULL; END;'");
        try {
            execute("CREATE TRIGGER " + guard + " BEFORE UPDATE OF published ON product FOR EACH ROW WHEN (OLD.product_id='"
                    + id + "') EXECUTE FUNCTION " + guard + "()");
            assertPublicationConflicts(fixture, publication(PUBLISH, id, 0, null),
                    ProductPublicationChange.Conflict.CONCURRENT_MODIFICATION);
            assertState(fixture, id, ACTIVE, 0, false, false);
            assertEquals(0, publicationAuditCount(fixture));
        } finally {
            execute("DROP TRIGGER IF EXISTS " + guard + " ON product");
            execute("DROP FUNCTION " + guard + "()");
        }
    }

    @Test
    void publishesUnpublishesAndRepublishesBatchesWithCommonAuditCorrelation() throws SQLException {
        var fixture = fixture("PRODUCT_PUBLISH");
        execute("""
                UPDATE tenant_catalog_settings SET max_batch_status_changes=1, max_batch_publish=2,
                    max_batch_unpublish=2, max_batch_republish=2 WHERE tenant_id=?
                """, fixture.tenant());
        UUID group = product(fixture, "VARIABLE", null, ACTIVE, false, false);
        UUID variant = product(fixture, "VARIANT", group, ACTIVE, false, false);

        UUID published = administration.changePublications(fixture.tenant(), publicationBatch(PUBLISH, null,
                publicationItem(group, 0), publicationItem(variant, 0)));
        for (UUID id : List.of(group, variant)) {
            assertState(fixture, id, ACTIVE, 1, true, true);
            assertPublicationAudit(fixture, id, published, "PRODUCT_PUBLISHED", 0, false, false, true, null);
        }

        execute("UPDATE role_permission SET permission_code='PRODUCT_UNPUBLISH' WHERE tenant_id=?", fixture.tenant());
        UUID unpublished = administration.changePublications(fixture.tenant(), publicationBatch(UNPUBLISH, "  Temporada ",
                publicationItem(group, 1), publicationItem(variant, 1)));
        for (UUID id : List.of(group, variant)) {
            assertState(fixture, id, ACTIVE, 2, false, true);
            assertPublicationAudit(fixture, id, unpublished, "PRODUCT_UNPUBLISHED", 1, true, true, false, "Temporada");
        }

        execute("UPDATE role_permission SET permission_code='PRODUCT_REPUBLISH' WHERE tenant_id=?", fixture.tenant());
        UUID republished = administration.changePublications(fixture.tenant(), publicationBatch(REPUBLISH, "Campaña",
                publicationItem(group, 2), publicationItem(variant, 2)));
        for (UUID id : List.of(group, variant)) {
            assertState(fixture, id, ACTIVE, 3, true, true);
            assertPublicationAudit(fixture, id, republished, "PRODUCT_REPUBLISHED", 2, false, true, true, "Campaña");
        }
        assertEquals(3, Set.of(published, unpublished, republished).size());
        assertEquals(6, publicationAuditCount(fixture));
    }

    @Test
    void appliesPublicationLimitsPerActionBeforeCheckingVersionsOrHistory() throws SQLException {
        var fixture = fixture("PRODUCT_PUBLISH", "PRODUCT_UNPUBLISH", "PRODUCT_REPUBLISH");
        execute("""
                UPDATE tenant_catalog_settings SET max_batch_publish=1, max_batch_unpublish=2,
                    max_batch_republish=3 WHERE tenant_id=?
                """, fixture.tenant());
        var products = new ProductPublicationChange.Item[4];
        for (int i = 0; i < products.length; i++) {
            UUID id = product(fixture, "SIMPLE", null, ACTIVE, false, false);
            products[i] = publicationItem(id, 1);
        }
        assertPublicationLimit(fixture, publicationBatch(PUBLISH, null, products), 1);
        assertPublicationLimit(fixture, publicationBatch(UNPUBLISH, "Temporada", products), 2);
        assertPublicationLimit(fixture, publicationBatch(REPUBLISH, "Campaña", products), 3);
        for (var item : products) assertState(fixture, item.productId(), ACTIVE, 0, false, false);
        assertEquals(0, publicationAuditCount(fixture));
    }

    @Test
    void rejectsMalformedOrUnauthorizedPublicationBatchesBeforeDisclosingLimits() throws SQLException {
        var local = fixture("PRODUCT_PUBLISH");
        var other = fixture("PRODUCT_PUBLISH");
        var own = publicationItem(product(local, "SIMPLE", null, ACTIVE, false, false), 0);
        var second = publicationItem(product(local, "SIMPLE", null, ACTIVE, false, false), 0);
        var foreign = publicationItem(product(other, "SIMPLE", null, ACTIVE, false, false), 0);
        fixtureActor.identifyAs(new ActorId(ISSUER, local.actor().toString()));
        execute("""
                UPDATE tenant_catalog_settings SET max_batch_publish=1, max_batch_unpublish=1,
                    max_batch_republish=1 WHERE tenant_id=?
                """, local.tenant());

        assertThrows(IllegalArgumentException.class, () -> administration.changePublications(
                local.tenant(), publicationBatch(UNPUBLISH, "Temporada", own, publicationItem(own.productId(), 1))));
        assertThrows(SecurityException.class, () -> administration.changePublications(
                local.tenant(), publicationBatch(UNPUBLISH, "Temporada", own, second)));
        assertThrows(SecurityException.class, () -> administration.changePublications(
                local.tenant(), publicationBatch(REPUBLISH, "Campaña", own, second)));
        var foreignDenied = assertThrows(SecurityException.class, () -> administration.changePublications(
                local.tenant(), publicationBatch(PUBLISH, null, own, foreign)));
        var missingDenied = assertThrows(SecurityException.class, () -> administration.changePublications(
                local.tenant(), publicationBatch(PUBLISH, null, own, publicationItem(UUID.randomUUID(), 0))));
        assertEquals(missingDenied.getMessage(), foreignDenied.getMessage());
        assertThrows(SecurityException.class, () -> administration.changePublications(
                other.tenant(), publicationBatch(PUBLISH, null, foreign)));

        assertState(local, own.productId(), ACTIVE, 0, false, false);
        assertState(local, second.productId(), ACTIVE, 0, false, false);
        assertState(other, foreign.productId(), ACTIVE, 0, false, false);
        assertEquals(0, publicationAuditCount(local));
        assertEquals(0, publicationAuditCount(other));
    }

    @Test
    void groupsPublicationConflictsAcrossProductsBeforeWritingAnything() throws SQLException {
        var fixture = fixture("PRODUCT_PUBLISH");
        UUID valid = product(fixture, "SIMPLE", null, ACTIVE, false, false);
        UUID hidden = product(fixture, "SIMPLE", null, ACTIVE, false, true);
        UUID inactive = product(fixture, "SIMPLE", null, INACTIVE, false, false);
        var failure = assertThrows(ProductPublicationConflictException.class, () -> administration.changePublications(
                fixture.tenant(), publicationBatch(PUBLISH, null,
                        publicationItem(valid, 0), publicationItem(hidden, 1), publicationItem(inactive, 0))));

        var expected = List.of(
                new ProductPublicationConflictException.Conflict(hidden, ProductPublicationChange.Conflict.VERSION_CONFLICT),
                new ProductPublicationConflictException.Conflict(hidden, ProductPublicationChange.Conflict.REPUBLISH_REQUIRED),
                new ProductPublicationConflictException.Conflict(inactive, ProductPublicationChange.Conflict.PRODUCT_NOT_ACTIVE));
        assertEquals(expected.stream().sorted(Comparator.comparing(ProductPublicationConflictException.Conflict::productId))
                .toList(), failure.conflicts());
        assertState(fixture, valid, ACTIVE, 0, false, false);
        assertState(fixture, hidden, ACTIVE, 0, false, true);
        assertState(fixture, inactive, INACTIVE, 0, false, false);
        assertEquals(0, publicationAuditCount(fixture));
    }

    @Test
    void rollsBackPublicationBatchWhenTheSecondAuditFails() throws SQLException {
        var fixture = fixture("PRODUCT_PUBLISH");
        var selected = unpublishedPair(fixture);
        UUID second = selected.getLast().productId();
        String constraint = "reject_batch_publication_" + second.toString().replace("-", "");
        execute("ALTER TABLE audit_event ADD CONSTRAINT " + constraint
                + " CHECK (entity_id <> '" + second + "' OR action <> 'PRODUCT_PUBLISHED')");
        try {
            var change = new ProductPublicationChange(PUBLISH, null, selected);
            var failure = assertThrows(IllegalStateException.class,
                    () -> administration.changePublications(fixture.tenant(), change));
            assertEquals("23514", assertInstanceOf(SQLException.class, failure.getCause()).getSQLState());
            assertPublicationBatchUnchanged(fixture, selected);
        } finally {
            execute("ALTER TABLE audit_event DROP CONSTRAINT " + constraint);
        }
    }

    @Test
    void rollsBackPublicationBatchWhenTheSecondOptimisticWriteAffectsNoRows() throws SQLException {
        var fixture = fixture("PRODUCT_PUBLISH");
        var selected = unpublishedPair(fixture);
        UUID second = selected.getLast().productId();
        String guard = "skip_batch_publication_" + second.toString().replace("-", "");
        execute("CREATE FUNCTION " + guard + "() RETURNS trigger LANGUAGE plpgsql AS 'BEGIN RETURN NULL; END;'");
        try {
            execute("CREATE TRIGGER " + guard + " BEFORE UPDATE OF published ON product FOR EACH ROW WHEN (OLD.product_id='"
                    + second + "') EXECUTE FUNCTION " + guard + "()");
            var change = new ProductPublicationChange(PUBLISH, null, selected);
            var failure = assertThrows(ProductPublicationConflictException.class,
                    () -> administration.changePublications(fixture.tenant(), change));
            assertEquals(List.of(new ProductPublicationConflictException.Conflict(second,
                    ProductPublicationChange.Conflict.CONCURRENT_MODIFICATION)), failure.conflicts());
            assertPublicationBatchUnchanged(fixture, selected);
        } finally {
            execute("DROP TRIGGER IF EXISTS " + guard + " ON product");
            execute("DROP FUNCTION " + guard + "()");
        }
    }

    private List<ProductPublicationChange.Item> unpublishedPair(Fixture fixture) throws SQLException {
        UUID first = product(fixture, "SIMPLE", null, ACTIVE, false, false);
        UUID second = product(fixture, "SIMPLE", null, ACTIVE, false, false);
        return List.of(publicationItem(first, 0), publicationItem(second, 0)).stream()
                .sorted(Comparator.comparing(ProductPublicationChange.Item::productId)).toList();
    }

    private void assertPublicationBatchUnchanged(Fixture fixture, List<ProductPublicationChange.Item> selected)
            throws SQLException {
        for (var item : selected) {
            assertState(fixture, item.productId(), ACTIVE, 0, false, false);
            assertEquals(1, count("SELECT count(*) FROM product WHERE product_id=? AND updated_by IS NULL AND updated_at=?",
                    item.productId(), SEED_TIMESTAMP));
        }
        assertEquals(0, publicationAuditCount(fixture));
    }

    private void assertPublicationLimit(Fixture fixture, ProductPublicationChange change, int expectedLimit) {
        var error = assertThrows(ProductBatchLimitExceededException.class,
                () -> administration.changePublications(fixture.tenant(), change));
        assertEquals(expectedLimit, error.maxAllowed());
        assertEquals(change.items().size(), error.requestedCount());
    }

    private static ProductPublicationChange.Item publicationItem(UUID id, long version) {
        return new ProductPublicationChange.Item(id, version);
    }

    private static ProductPublicationChange publicationBatch(ProductPublicationChange.Action action, String reason,
                                                              ProductPublicationChange.Item... items) {
        return new ProductPublicationChange(action, reason, List.of(items));
    }

    private static ProductPublicationChange publication(ProductPublicationChange.Action action, UUID id,
                                                         long version, String reason) {
        return publicationBatch(action, reason, publicationItem(id, version));
    }

    private void assertPublicationConflicts(Fixture fixture, ProductPublicationChange command,
                                            ProductPublicationChange.Conflict... expected) {
        var failure = assertThrows(ProductPublicationConflictException.class,
                () -> administration.changePublication(fixture.tenant(), command));
        assertEquals(List.of(expected), failure.conflicts().stream()
                .map(ProductPublicationConflictException.Conflict::code).toList());
        assertTrue(failure.conflicts().stream().allMatch(c -> c.productId().equals(command.items().getFirst().productId())));
    }

    private int publicationAuditCount(Fixture fixture) throws SQLException {
        return count("""
                SELECT count(*) FROM audit_event WHERE tenant_id=?
                  AND action IN ('PRODUCT_PUBLISHED','PRODUCT_UNPUBLISHED','PRODUCT_REPUBLISHED')
                """, fixture.tenant());
    }

    private void assertPublicationAudit(Fixture fixture, UUID product, UUID correlation, String action, long version,
                                         boolean priorPublished, boolean priorHistory, boolean published, String reason)
            throws SQLException {
        assertEquals(1, count("""
                SELECT count(*) FROM audit_event WHERE tenant_id=? AND entity_id=? AND actor_user_id=?
                  AND entity_type='PRODUCT' AND correlation_id=? AND action=? AND occurred_at IS NOT NULL
                  AND before_data->>'status'='ACTIVE' AND after_data->>'status'='ACTIVE'
                  AND (before_data->>'version')::bigint=? AND (after_data->>'version')::bigint=?
                  AND (before_data->>'published')::boolean=? AND (before_data->>'everPublished')::boolean=?
                  AND (after_data->>'published')::boolean=? AND (after_data->>'everPublished')::boolean
                  AND after_data->>'reason' IS NOT DISTINCT FROM CAST(? AS text)
                """, fixture.tenant(), product, fixture.actor(), correlation.toString(), action,
                version, version + 1, priorPublished, priorHistory, published, reason));
    }

    @Test
    void permitsFirstActivationWithoutReasonAndRejectsDraftAsDestination() throws SQLException {
        var fixture = fixture(PERMISSION);
        UUID product = product(fixture, "SIMPLE", null, DRAFT, false, false);

        UUID correlation = administration.changeStatus(fixture.tenant(), change(ACTIVE, null, item(product, 0)));
        assertState(fixture, product, ACTIVE, 1, false, false);
        assertEquals(1, count("""
                SELECT count(*) FROM audit_event WHERE tenant_id=? AND entity_id=? AND correlation_id=?
                  AND entity_type='PRODUCT' AND action='PRODUCT_STATUS_CHANGED'
                  AND before_data->>'status'='DRAFT' AND after_data->>'status'='ACTIVE'
                  AND after_data->>'reason' IS NULL
                """, fixture.tenant(), product, correlation.toString()));

        assertThrows(ProductConflictException.class,
                () -> administration.changeStatus(fixture.tenant(), change(DRAFT, null, item(product, 1))));
        assertState(fixture, product, ACTIVE, 1, false, false);
        assertEquals(1, auditCount(fixture));
    }

    @Test
    void inactivatesPublishedProductAndRetainsItsHistoryOnReactivation() throws SQLException {
        var fixture = fixture(PERMISSION);
        UUID group = product(fixture, "VARIABLE", null, ACTIVE, true, true);
        UUID variant = product(fixture, "VARIANT", group, ACTIVE, true, true);

        UUID correlation = administration.changeStatus(fixture.tenant(), change(INACTIVE, "Temporada", item(group, 0)));
        assertState(fixture, group, INACTIVE, 1, false, true);
        assertState(fixture, variant, ACTIVE, 0, true, true);
        assertEquals(1, count("""
                SELECT count(*) FROM audit_event WHERE tenant_id=? AND entity_id=? AND actor_user_id=?
                  AND correlation_id=? AND action='PRODUCT_STATUS_CHANGED' AND occurred_at>?
                  AND before_data @> '{"status":"ACTIVE","version":0,"published":true,"everPublished":true}'
                  AND after_data @> '{"status":"INACTIVE","version":1,"published":false,"everPublished":true,"reason":"Temporada"}'
                """, fixture.tenant(), group, fixture.actor(), correlation.toString(), SEED_TIMESTAMP));
        assertEquals(1, count("""
                SELECT count(*) FROM product WHERE tenant_id=? AND product_id=? AND updated_by=? AND updated_at>?
                """, fixture.tenant(), group, fixture.actor(), SEED_TIMESTAMP));

        administration.changeStatus(fixture.tenant(), change(ACTIVE, null, item(group, 1)));
        assertState(fixture, group, ACTIVE, 2, false, true);
        assertState(fixture, variant, ACTIVE, 0, true, true);
    }

    @Test
    void rejectsStaleAndForbiddenTransitionsBeforeWritingAnyItem() throws SQLException {
        var fixture = fixture(PERMISSION);
        UUID draft = product(fixture, "SIMPLE", null, DRAFT, false, false);
        UUID active = product(fixture, "SIMPLE", null, ACTIVE, true, true);

        var invalid = assertThrows(ProductStatusConflictException.class,
                () -> administration.changeStatus(fixture.tenant(),
                        change(ACTIVE, null, item(draft, 0), item(active, 0))));
        assertEquals(List.of(new Conflict(active, Code.INVALID_TRANSITION)), invalid.conflicts());
        var stale = assertThrows(ProductStatusConflictException.class,
                () -> administration.changeStatus(fixture.tenant(),
                        change(PENDING_RECEIPT, null, item(draft, 0), item(active, 1))));
        assertEquals(List.of(new Conflict(active, Code.VERSION_CONFLICT)), stale.conflicts());
        assertState(fixture, draft, DRAFT, 0, false, false);
        assertState(fixture, active, ACTIVE, 0, true, true);
        assertEquals(0, auditCount(fixture));
    }

    @Test
    void archivesAnExplicitBatchWithSharedAuditCorrelationAndPreservedCommerceData() throws SQLException {
        var fixture = fixture(PERMISSION);
        UUID group = product(fixture, "VARIABLE", null, ACTIVE, true, true);
        UUID pending = product(fixture, "VARIANT", group, PENDING_RECEIPT, false, false);
        UUID alreadyArchived = product(fixture, "VARIANT", group, ARCHIVED, false, true);
        UUID composite = product(fixture, "COMPOSITE", null, DRAFT, false, false);
        execute("""
                UPDATE product SET sale_price=14.25, sale_price_configured=true, cost_price=8.91, currency_code='USD'
                WHERE tenant_id=? AND product_id=?
                """, fixture.tenant(), pending);
        execute("""
                INSERT INTO product_price_tier (tenant_id,product_id,minimum_quantity,unit_price) VALUES (?,?,1.250,12.10)
                """, fixture.tenant(), pending);

        var blocked = assertThrows(ProductStatusConflictException.class,
                () -> administration.changeStatus(fixture.tenant(),
                        change(ARCHIVED, "Fin de vida", item(group, 0), item(composite, 0))));
        assertEquals(List.of(new Conflict(group, Code.UNARCHIVED_VARIANT, pending)), blocked.conflicts());
        assertState(fixture, group, ACTIVE, 0, true, true);
        assertState(fixture, composite, DRAFT, 0, false, false);
        assertEquals(0, auditCount(fixture));

        UUID correlation = administration.changeStatus(fixture.tenant(),
                change(ARCHIVED, "Fin de vida", item(pending, 0), item(composite, 0), item(group, 0)));
        assertState(fixture, group, ARCHIVED, 1, false, true);
        assertState(fixture, pending, ARCHIVED, 1, false, false);
        assertState(fixture, alreadyArchived, ARCHIVED, 0, false, true);
        assertState(fixture, composite, ARCHIVED, 1, false, false);
        assertEquals(3, count("""
                SELECT count(DISTINCT entity_id) FROM audit_event WHERE tenant_id=? AND correlation_id=?
                  AND actor_user_id=? AND action='PRODUCT_STATUS_CHANGED' AND after_data->>'reason'='Fin de vida'
                """, fixture.tenant(), correlation.toString(), fixture.actor()));
        assertEquals(3, auditCount(fixture));
        assertEquals(1, count("""
                SELECT count(*) FROM product p JOIN product_price_tier tier
                  ON tier.tenant_id=p.tenant_id AND tier.product_id=p.product_id
                WHERE p.tenant_id=? AND p.product_id=? AND p.parent_id=? AND p.sku=?
                  AND p.variant_attributes @> '{"color":"negro"}' AND p.sale_price_configured
                  AND p.sale_price=14.25 AND p.cost_price=8.91 AND p.currency_code='USD'
                  AND tier.minimum_quantity=1.250 AND tier.unit_price=12.10
                """, fixture.tenant(), pending, group, pending.toString()));
        assertThrows(ProductConflictException.class,
                () -> administration.changeStatus(fixture.tenant(), change(ACTIVE, null, item(pending, 1))));
        assertState(fixture, pending, ARCHIVED, 1, false, false);
        assertEquals(3, auditCount(fixture));
    }

    @Test
    void deniesForeignAndUnknownProductsWithTheSameResponse() throws SQLException {
        var local = fixture(PERMISSION);
        UUID own = product(local, "SIMPLE", null, DRAFT, false, false);
        UUID otherTenant = tenant();
        UUID foreignCategory = category(otherTenant);
        var other = new Fixture(otherTenant, foreignCategory, local.actor(), local.membership());
        UUID foreign = product(other, "SIMPLE", null, DRAFT, false, false);

        var denied = assertThrows(SecurityException.class,
                () -> administration.changeStatus(local.tenant(), change(ACTIVE, null, item(own, 0), item(foreign, 0))));
        var unknown = assertThrows(SecurityException.class,
                () -> administration.changeStatus(local.tenant(), change(ACTIVE, null, item(UUID.randomUUID(), 0))));
        assertEquals(unknown.getMessage(), denied.getMessage());
        assertFalse(denied.getMessage().contains(foreign.toString()));
        assertState(local, own, DRAFT, 0, false, false);
        assertState(other, foreign, DRAFT, 0, false, false);
        assertEquals(0, auditCount(local));
        assertEquals(0, auditCount(other));
    }

    @Test
    void deniesAnActorWithThePlatformRoleAndNoStatusPermission() throws SQLException {
        var fixture = fixture("PRODUCT_UPDATE");
        UUID product = product(fixture, "SIMPLE", null, DRAFT, false, false);
        assertDenied(fixture, product);
    }

    @Test
    void deniesSuspendedTenantsAndInactiveMembershipsOrAccounts() throws SQLException {
        var fixture = fixture(PERMISSION);
        UUID product = product(fixture, "SIMPLE", null, DRAFT, false, false);
        execute("UPDATE tenant SET status='SUSPENDED' WHERE tenant_id=?", fixture.tenant());
        assertDenied(fixture, product);

        execute("UPDATE tenant SET status='ACTIVE' WHERE tenant_id=?", fixture.tenant());
        execute("UPDATE tenant_membership SET status='SUSPENDED' WHERE tenant_id=? AND membership_id=?",
                fixture.tenant(), fixture.membership());
        assertDenied(fixture, product);

        execute("UPDATE tenant_membership SET status='ACTIVE' WHERE tenant_id=? AND membership_id=?",
                fixture.tenant(), fixture.membership());
        execute("UPDATE user_account SET status='DISABLED' WHERE user_id=?", fixture.actor());
        assertDenied(fixture, product);
    }

    @Test
    void rollsBackTheWholeBatchIfTheSecondAuditInsertFails() throws SQLException {
        var fixture = fixture(PERMISSION);
        UUID first = product(fixture, "SIMPLE", null, ACTIVE, true, true);
        UUID second = product(fixture, "SIMPLE", null, ACTIVE, true, true);
        UUID last = first.compareTo(second) > 0 ? first : second;
        String constraint = "reject_status_audit_" + last.toString().replace("-", "");
        execute("ALTER TABLE audit_event ADD CONSTRAINT " + constraint
                + " CHECK (entity_id <> '" + last + "' OR action <> 'PRODUCT_STATUS_CHANGED')");
        try {
            var error = assertThrows(IllegalStateException.class,
                    () -> administration.changeStatus(fixture.tenant(),
                            change(INACTIVE, "Prueba de rollback", item(first, 0), item(second, 0))));
            var sqlError = assertInstanceOf(SQLException.class, error.getCause());
            assertEquals("23514", sqlError.getSQLState());
            assertTrue(sqlError.getMessage().contains(constraint));
            assertState(fixture, first, ACTIVE, 0, true, true);
            assertState(fixture, second, ACTIVE, 0, true, true);
            assertEquals(0, auditCount(fixture));
        } finally {
            execute("ALTER TABLE audit_event DROP CONSTRAINT " + constraint);
        }
    }

    @Test
    void serializesConcurrentStatusChangesAtTheSameVersion() throws Exception {
        var fixture = fixture(PERMISSION);
        UUID product = product(fixture, "SIMPLE", null, ACTIVE, true, true);

        UUID winner = race(
                () -> administration.changeStatus(fixture.tenant(), change(INACTIVE, "Temporada", item(product, 0))),
                () -> assertConflicts(fixture, change(PENDING_RECEIPT, null, item(product, 0)),
                        new Conflict(product, Code.VERSION_CONFLICT)));

        assertState(fixture, product, INACTIVE, 1, false, true);
        assertStatusAudit(fixture, winner, product, ACTIVE, INACTIVE, "Temporada");
        assertEquals(1, auditCount(fixture));
    }

    @Test
    void rollsBackTheLosingOverlappingBatchWithoutChangingItsExclusiveProduct() throws Exception {
        var fixture = fixture(PERMISSION);
        UUID shared = product(fixture, "SIMPLE", null, ACTIVE, true, true);
        UUID winnerOnly = product(fixture, "SIMPLE", null, ACTIVE, true, true);
        UUID loserOnly = product(fixture, "SIMPLE", null, ACTIVE, true, true);

        UUID winner = race(
                () -> administration.changeStatus(fixture.tenant(),
                        change(INACTIVE, "Temporada", item(shared, 0), item(winnerOnly, 0))),
                () -> assertConflicts(fixture, change(PENDING_RECEIPT, null, item(loserOnly, 0), item(shared, 0)),
                        new Conflict(shared, Code.VERSION_CONFLICT)));

        for (UUID id : List.of(shared, winnerOnly)) {
            assertState(fixture, id, INACTIVE, 1, false, true);
            assertStatusAudit(fixture, winner, id, ACTIVE, INACTIVE, "Temporada");
        }
        assertState(fixture, loserOnly, ACTIVE, 0, true, true);
        assertEquals(2, auditCount(fixture));
    }

    @Test
    void groupArchivingAndVariantCreationPreserveTheInvariantInBothOrders() throws Exception {
        var fixture = fixture(PERMISSION, "PRODUCT_CREATE");
        UUID createdFirst = product(fixture, "VARIABLE", null, ACTIVE, true, true);
        var creation = race(
                () -> administration.create(fixture.tenant(), newVariant(fixture, createdFirst)),
                () -> {
                    var conflict = assertThrows(ProductStatusConflictException.class,
                            () -> administration.changeStatus(fixture.tenant(),
                                    change(ARCHIVED, "Fin de vida", item(createdFirst, 0))));
                    assertEquals(1, conflict.conflicts().size());
                    assertEquals(Code.UNARCHIVED_VARIANT, conflict.conflicts().getFirst().code());
                    assertEquals(createdFirst, conflict.conflicts().getFirst().productId());
                    return conflict.conflicts().getFirst().variantId();
                });
        assertEquals(creation.first().id(), creation.second());
        assertState(fixture, createdFirst, ACTIVE, 0, true, true);
        assertState(fixture, creation.first().id(), DRAFT, 0, false, false);
        assertActionCount(fixture, creation.first().id(), "PRODUCT_CREATED", 1);
        assertEquals(0, auditCount(fixture));

        UUID archivedFirst = product(fixture, "VARIABLE", null, ACTIVE, true, true);
        UUID correlation = race(
                () -> administration.changeStatus(fixture.tenant(), change(ARCHIVED, "Fin de vida", item(archivedFirst, 0))),
                () -> assertEquals("Invalid variant parent", assertThrows(ProductConflictException.class,
                        () -> administration.create(fixture.tenant(), newVariant(fixture, archivedFirst))).getMessage()));
        assertState(fixture, archivedFirst, ARCHIVED, 1, false, true);
        assertStatusAudit(fixture, correlation, archivedFirst, ACTIVE, ARCHIVED, "Fin de vida");
        assertEquals(0, count("SELECT count(*) FROM product WHERE tenant_id=? AND parent_id=?",
                fixture.tenant(), archivedFirst));
        assertEquals(1, count("SELECT count(*) FROM audit_event WHERE tenant_id=? AND action='PRODUCT_CREATED'",
                fixture.tenant()));
        assertEquals(1, auditCount(fixture));
    }

    @Test
    void groupArchivingAndVariantStatusChangesPreserveTheInvariantInBothOrders() throws Exception {
        var fixture = fixture(PERMISSION);
        UUID group = product(fixture, "VARIABLE", null, ACTIVE, true, true);
        UUID variant = product(fixture, "VARIANT", group, ACTIVE, true, true);

        UUID changedFirst = race(
                () -> administration.changeStatus(fixture.tenant(), change(INACTIVE, "Temporada", item(variant, 0))),
                () -> assertConflicts(fixture, change(ARCHIVED, "Fin de vida", item(group, 0), item(variant, 0)),
                        new Conflict(variant, Code.VERSION_CONFLICT),
                        new Conflict(group, Code.UNARCHIVED_VARIANT, variant)));
        assertState(fixture, group, ACTIVE, 0, true, true);
        assertState(fixture, variant, INACTIVE, 1, false, true);
        assertStatusAudit(fixture, changedFirst, variant, ACTIVE, INACTIVE, "Temporada");
        assertEquals(1, auditCount(fixture));

        UUID archivedFirst = race(
                () -> administration.changeStatus(fixture.tenant(), change(ARCHIVED, "Fin de vida", item(group, 0), item(variant, 1))),
                () -> assertConflicts(fixture, change(PENDING_RECEIPT, null, item(variant, 1)),
                        new Conflict(variant, Code.VERSION_CONFLICT), new Conflict(variant, Code.INVALID_TRANSITION)));
        assertState(fixture, group, ARCHIVED, 1, false, true);
        assertState(fixture, variant, ARCHIVED, 2, false, true);
        assertStatusAudit(fixture, archivedFirst, group, ACTIVE, ARCHIVED, "Fin de vida");
        assertStatusAudit(fixture, archivedFirst, variant, INACTIVE, ARCHIVED, "Fin de vida");
        assertEquals(3, auditCount(fixture));
    }

    @Test
    void serializesProductEditingAndStatusChangesWithoutLosingTheWinningEdit() throws Exception {
        var fixture = fixture(PERMISSION, "PRODUCT_UPDATE");
        UUID product = product(fixture, "SIMPLE", null, ACTIVE, true, true);
        var patch = new ProductPatch(0, true, "Nombre nuevo", false, null, false, null, null, null, null);

        Product updated = race(
                () -> administration.update(fixture.tenant(), product, patch),
                () -> assertConflicts(fixture, change(INACTIVE, "Temporada", item(product, 0)),
                        new Conflict(product, Code.VERSION_CONFLICT)));

        assertEquals("Nombre nuevo", updated.name());
        assertState(fixture, product, ACTIVE, 1, true, true);
        assertActionCount(fixture, product, "PRODUCT_UPDATED", 1);
        assertEquals(0, auditCount(fixture));

        UUID correlation = administration.changeStatus(fixture.tenant(), change(INACTIVE, "Temporada", item(product, 1)));
        assertState(fixture, product, INACTIVE, 2, false, true);
        assertStatusAudit(fixture, correlation, product, ACTIVE, INACTIVE, "Temporada");
        assertEquals(1, count("SELECT count(*) FROM product WHERE tenant_id=? AND product_id=? AND name='Nombre nuevo'",
                fixture.tenant(), product));
        assertEquals(1, auditCount(fixture));
    }

    @Test
    void serializesPriceAndCostWritesWithStatusChangesWithoutOverwritingCommercialData() throws Exception {
        var fixture = fixture(PERMISSION, "PRODUCT_PRICE_UPDATE", "PRODUCT_COST_UPDATE");
        UUID product = product(fixture, "SIMPLE", null, ACTIVE, true, true);
        var schedule = new PriceSchedule(new BigDecimal("25.00"),
                List.of(new PriceSchedule.Tier(BigDecimal.valueOf(2), new BigDecimal("22.00"))));
        var date = LocalDate.of(2026, 1, 1);
        prices.updateCost(fixture.tenant(), product, 0, new BigDecimal("12.00"), null, date);

        race(() -> {
            prices.updateSale(fixture.tenant(), product, 1, schedule);
            return null;
        }, () -> assertConflicts(fixture, change(INACTIVE, "Temporada", item(product, 1)),
                new Conflict(product, Code.VERSION_CONFLICT)));
        assertState(fixture, product, ACTIVE, 2, true, true);
        assertEquals(0, auditCount(fixture));

        UUID correlation = race(
                () -> administration.changeStatus(fixture.tenant(), change(INACTIVE, "Temporada", item(product, 2))),
                () -> assertEquals("Product version conflict", assertThrows(ProductConflictException.class,
                        () -> prices.updateCost(fixture.tenant(), product, 2, new BigDecimal("14.00"), null, date)).getMessage()));
        assertState(fixture, product, INACTIVE, 3, false, true);
        assertEquals(1, count("""
                SELECT count(*) FROM product p JOIN product_price_tier tier
                  ON tier.tenant_id=p.tenant_id AND tier.product_id=p.product_id
                WHERE p.tenant_id=? AND p.product_id=? AND p.sale_price_configured
                  AND p.sale_price=25.00 AND p.cost_price=12.00 AND p.currency_code='PEN'
                  AND tier.minimum_quantity=2 AND tier.unit_price=22.00
                """, fixture.tenant(), product));
        assertActionCount(fixture, product, "PRODUCT_SALE_PRICES_UPDATED", 1);
        assertActionCount(fixture, product, "PRODUCT_COST_UPDATED", 1);
        assertStatusAudit(fixture, correlation, product, ACTIVE, INACTIVE, "Temporada");
        assertEquals(1, auditCount(fixture));
    }

    @Test
    void rollsBackTheBatchWhenAnExternalVersionChangeDefeatsTheOptimisticWrite() throws Exception {
        var fixture = fixture(PERMISSION);
        var products = List.of(product(fixture, "SIMPLE", null, ACTIVE, true, true),
                product(fixture, "SIMPLE", null, ACTIVE, true, true)).stream().sorted().toList();
        UUID first = products.getFirst();
        UUID last = products.getLast();
        var worker = Executors.newSingleThreadExecutor();
        try (var external = fixtures.open()) {
            external.setAutoCommit(false);
            try {
                int blocker = backendPid(external);
                try (var update = prepare(external, """
                        UPDATE product SET version=version+1 WHERE tenant_id=? AND product_id=?
                        """, fixture.tenant(), last)) {
                    assertEquals(1, update.executeUpdate());
                }
                // Catalog reads the committed versions and begins the ordered batch while this row is locked.
                var application = worker.submit(() -> assertConflicts(fixture,
                        change(INACTIVE, "Temporada", item(first, 0), item(last, 0)),
                        new Conflict(last, Code.CONCURRENT_MODIFICATION)));
                awaitBlockedBy(blocker, "transactionid");
                external.commit();
                application.get(10, TimeUnit.SECONDS);
            } finally {
                external.rollback();
            }
        } finally {
            worker.shutdownNow();
            assertTrue(worker.awaitTermination(10, TimeUnit.SECONDS));
        }

        assertState(fixture, first, ACTIVE, 0, true, true);
        assertState(fixture, last, ACTIVE, 1, true, true);
        assertEquals(2, count("SELECT count(*) FROM product WHERE tenant_id=? AND updated_at=? AND updated_by IS NULL",
                fixture.tenant(), SEED_TIMESTAMP));
        assertEquals(0, auditCount(fixture));
    }

    @Test
    void concurrentPublicationAtSameVersionCommitsExactlyOnce() throws Exception {
        var fixture = fixture("PRODUCT_PUBLISH");
        UUID shared = product(fixture, "SIMPLE", null, ACTIVE, false, false);
        var change = publication(PUBLISH, shared, 0, null);

        UUID winner = race(() -> administration.changePublication(fixture.tenant(), change),
                () -> assertPublicationConflicts(fixture, change, VERSION_CONFLICT, ALREADY_PUBLISHED));

        assertState(fixture, shared, ACTIVE, 1, true, true);
        assertPublicationAudit(fixture, shared, winner, "PRODUCT_PUBLISHED", 0, false, false, true, null);
        assertEquals(1, publicationAuditCount(fixture));
    }

    @Test
    void publicationAndStatusChangeSerializeInBothLockOrders() throws Exception {
        var fixture = fixture("PRODUCT_PUBLISH", "PRODUCT_REPUBLISH", PERMISSION);
        UUID publicationFirst = product(fixture, "SIMPLE", null, ACTIVE, false, false);
        UUID statusFirst = product(fixture, "SIMPLE", null, ACTIVE, false, true);

        UUID published = race(
                () -> administration.changePublication(fixture.tenant(), publication(PUBLISH, publicationFirst, 0, null)),
                () -> assertConflicts(fixture, change(INACTIVE, "Temporada", item(publicationFirst, 0)),
                        new Conflict(publicationFirst, Code.VERSION_CONFLICT)));
        assertState(fixture, publicationFirst, ACTIVE, 1, true, true);
        assertEquals(0, auditCount(fixture));
        UUID inactivated = administration.changeStatus(fixture.tenant(),
                change(INACTIVE, "Temporada", item(publicationFirst, 1)));
        assertState(fixture, publicationFirst, INACTIVE, 2, false, true);
        assertPublicationAudit(fixture, publicationFirst, published, "PRODUCT_PUBLISHED", 0, false, false, true, null);
        assertStatusAudit(fixture, inactivated, publicationFirst, ACTIVE, INACTIVE, "Temporada");

        UUID status = race(
                () -> administration.changeStatus(fixture.tenant(), change(INACTIVE, "Temporada", item(statusFirst, 0))),
                () -> assertPublicationConflicts(fixture, publication(REPUBLISH, statusFirst, 0, "Campaña"),
                        VERSION_CONFLICT, PRODUCT_NOT_ACTIVE));
        assertState(fixture, statusFirst, INACTIVE, 1, false, true);
        assertStatusAudit(fixture, status, statusFirst, ACTIVE, INACTIVE, "Temporada");
        assertEquals(2, auditCount(fixture));
        assertEquals(1, publicationAuditCount(fixture));
    }

    @Test
    void individualAndBatchPublicationSerializeInBothLockOrders() throws Exception {
        var fixture = fixture("PRODUCT_PUBLISH");
        UUID sharedSingleFirst = product(fixture, "SIMPLE", null, ACTIVE, false, false);
        UUID losingBatchOnly = product(fixture, "SIMPLE", null, ACTIVE, false, false);
        UUID single = race(
                () -> administration.changePublication(fixture.tenant(), publication(PUBLISH, sharedSingleFirst, 0, null)),
                () -> assertBatchPublicationConflicts(fixture, publicationBatch(PUBLISH, null,
                        publicationItem(losingBatchOnly, 0), publicationItem(sharedSingleFirst, 0)),
                        sharedSingleFirst, VERSION_CONFLICT, ALREADY_PUBLISHED));
        assertState(fixture, sharedSingleFirst, ACTIVE, 1, true, true);
        assertState(fixture, losingBatchOnly, ACTIVE, 0, false, false);
        assertPublicationAudit(fixture, sharedSingleFirst, single, "PRODUCT_PUBLISHED", 0, false, false, true, null);

        UUID sharedBatchFirst = product(fixture, "SIMPLE", null, ACTIVE, false, false);
        UUID winningBatchOnly = product(fixture, "SIMPLE", null, ACTIVE, false, false);
        UUID batch = race(() -> administration.changePublications(fixture.tenant(), publicationBatch(PUBLISH, null,
                        publicationItem(sharedBatchFirst, 0), publicationItem(winningBatchOnly, 0))),
                () -> assertPublicationConflicts(fixture, publication(PUBLISH, sharedBatchFirst, 0, null),
                        VERSION_CONFLICT, ALREADY_PUBLISHED));
        for (UUID id : List.of(sharedBatchFirst, winningBatchOnly)) {
            assertState(fixture, id, ACTIVE, 1, true, true);
            assertPublicationAudit(fixture, id, batch, "PRODUCT_PUBLISHED", 0, false, false, true, null);
        }
        assertNotEquals(single, batch);
        assertEquals(3, publicationAuditCount(fixture));
    }

    @Test
    void overlappingPublicationBatchesRejectTheEntireLosingBatch() throws Exception {
        var fixture = fixture("PRODUCT_UNPUBLISH");
        UUID shared = product(fixture, "SIMPLE", null, ACTIVE, true, true);
        UUID winnerOnly = product(fixture, "SIMPLE", null, ACTIVE, true, true);
        UUID loserOnly = product(fixture, "SIMPLE", null, ACTIVE, true, true);
        String reason = "Temporada";
        UUID winner = race(() -> administration.changePublications(fixture.tenant(), publicationBatch(UNPUBLISH, reason,
                        publicationItem(shared, 0), publicationItem(winnerOnly, 0))),
                () -> assertBatchPublicationConflicts(fixture, publicationBatch(UNPUBLISH, reason,
                        publicationItem(loserOnly, 0), publicationItem(shared, 0)), shared,
                        VERSION_CONFLICT, ALREADY_UNPUBLISHED));

        for (UUID id : List.of(shared, winnerOnly)) {
            assertState(fixture, id, ACTIVE, 1, false, true);
            assertPublicationAudit(fixture, id, winner, "PRODUCT_UNPUBLISHED", 0, true, true, false, reason);
        }
        assertState(fixture, loserOnly, ACTIVE, 0, true, true);
        assertActionCount(fixture, loserOnly, "PRODUCT_UNPUBLISHED", 0);
        assertEquals(2, publicationAuditCount(fixture));
    }

    @Test
    void publicationBatchUsesCurrentSettingsInBothLockOrders() throws Exception {
        var reduction = new CatalogSettingsPatch(0, "Ajuste de límite", null, 1, null, null);
        var settingsFirst = publishLimitFixture();
        var firstPair = unpublishedPair(settingsFirst);
        var firstBatch = new ProductPublicationChange(PUBLISH, null, firstPair);
        UUID settingsWinner = race(() -> settings.patch(settingsFirst.tenant(), reduction),
                () -> assertPublicationLimit(settingsFirst, firstBatch, 1));
        assertPublicationBatchUnchanged(settingsFirst, firstPair);
        assertPublishLimitUpdate(settingsFirst, settingsWinner);

        var batchFirst = publishLimitFixture();
        var secondPair = unpublishedPair(batchFirst);
        var secondBatch = new ProductPublicationChange(PUBLISH, null, secondPair);
        var ordered = race(() -> administration.changePublications(batchFirst.tenant(), secondBatch),
                () -> settings.patch(batchFirst.tenant(), reduction));
        for (var item : secondPair) {
            assertState(batchFirst, item.productId(), ACTIVE, 1, true, true);
            assertPublicationAudit(batchFirst, item.productId(), ordered.first(), "PRODUCT_PUBLISHED", 0, false, false, true, null);
        }
        assertEquals(2, publicationAuditCount(batchFirst));
        assertPublishLimitUpdate(batchFirst, ordered.second());
        assertNotEquals(ordered.first(), ordered.second());
    }

    @Test
    void publicationRevalidatesPermissionRevokedWhileWaitingForCatalog() throws Exception {
        var fixture = fixture("PRODUCT_PUBLISH");
        var selected = unpublishedPair(fixture);
        var change = new ProductPublicationChange(PUBLISH, null, selected);

        withFirstTransactionOpen(() -> {
            catalogLock.lockHierarchy(fixture.tenant());
            return null;
        }, () -> assertThrows(SecurityException.class, () -> administration.changePublications(fixture.tenant(), change)),
                (blocker, waiter) -> {
                    awaitBlockedBy(blocker, "advisory");
                    execute("DELETE FROM role_permission WHERE tenant_id=? AND permission_code='PRODUCT_PUBLISH'", fixture.tenant());
                });

        assertPublicationBatchUnchanged(fixture, selected);
    }

    @Test
    void publicationInAnotherTenantCommitsWhileFirstCatalogLockIsHeld() throws Exception {
        var first = fixture("PRODUCT_PUBLISH");
        var second = fixtureForActor(first.actor(), "PRODUCT_PUBLISH");
        UUID firstProduct = product(first, "SIMPLE", null, ACTIVE, false, false);
        UUID secondProduct = product(second, "SIMPLE", null, ACTIVE, false, false);
        var ordered = withFirstTransactionOpen(
                () -> administration.changePublication(first.tenant(), publication(PUBLISH, firstProduct, 0, null)),
                () -> administration.changePublication(second.tenant(), publication(PUBLISH, secondProduct, 0, null)),
                (blocker, other) -> {
                    assertEquals(1, count("SELECT count(*) FROM pg_locks WHERE pid=? AND locktype='advisory' AND granted",
                            blocker));
                    UUID committed = other.get(5, TimeUnit.SECONDS);
                    assertState(second, secondProduct, ACTIVE, 1, true, true);
                    assertPublicationAudit(second, secondProduct, committed, "PRODUCT_PUBLISHED", 0, false, false, true, null);
                    assertState(first, firstProduct, ACTIVE, 0, false, false);
                    assertEquals(0, publicationAuditCount(first));
                });
        assertState(first, firstProduct, ACTIVE, 1, true, true);
        assertPublicationAudit(first, firstProduct, ordered.first(), "PRODUCT_PUBLISHED", 0, false, false, true, null);
        assertNotEquals(ordered.first(), ordered.second());
        assertEquals(1, publicationAuditCount(first));
        assertEquals(1, publicationAuditCount(second));
    }

    private void assertBatchPublicationConflicts(Fixture fixture, ProductPublicationChange command, UUID id,
                                                ProductPublicationChange.Conflict... codes) {
        var error = assertThrows(ProductPublicationConflictException.class,
                () -> administration.changePublications(fixture.tenant(), command));
        assertEquals(java.util.Arrays.stream(codes)
                .map(code -> new ProductPublicationConflictException.Conflict(id, code)).toList(), error.conflicts());
    }

    private Fixture publishLimitFixture() throws SQLException {
        var fixture = fixture("CATALOG_SETTINGS_UPDATE", "PRODUCT_PUBLISH");
        UUID adminRole = UUID.randomUUID();
        try (var connection = fixtures.open()) {
            connection.setAutoCommit(false);
            try (var role = prepare(connection, "INSERT INTO app_role (tenant_id,role_id,code,name) VALUES (?,?,'TENANT_ADMIN','Tenant admin')",
                         fixture.tenant(), adminRole);
                 var permissions = prepare(connection, """
                         INSERT INTO role_permission (tenant_id,role_id,permission_code)
                         SELECT ?,?,permission_code FROM permission WHERE permission_code IN ('TENANT_READ','TENANT_MANAGE','USER_MANAGE')
                         """, fixture.tenant(), adminRole);
                 var assign = prepare(connection, "INSERT INTO membership_role (tenant_id,membership_id,role_id) VALUES (?,?,?)",
                         fixture.tenant(), fixture.membership(), adminRole)) {
                assertEquals(1, role.executeUpdate());
                assertEquals(3, permissions.executeUpdate());
                assertEquals(1, assign.executeUpdate());
                connection.commit();
            } finally {
                connection.rollback();
            }
        }
        execute("UPDATE tenant_catalog_settings SET max_batch_publish=2 WHERE tenant_id=?", fixture.tenant());
        return fixture;
    }

    private void assertPublishLimitUpdate(Fixture fixture, UUID correlation) throws SQLException {
        assertEquals(1, count("SELECT count(*) FROM tenant_catalog_settings WHERE tenant_id=? AND version=1 AND max_batch_publish=1",
                fixture.tenant()));
        assertEquals(1, count("""
                SELECT count(*) FROM audit_event WHERE tenant_id=? AND actor_user_id=? AND entity_id=?
                  AND action='CATALOG_SETTINGS_UPDATED' AND correlation_id=?
                  AND before_data->>'maxBatchPublish'='2' AND after_data->>'maxBatchPublish'='1'
                  AND before_data->>'version'='0' AND after_data->>'version'='1'
                """, fixture.tenant(), fixture.actor(), fixture.tenant(), correlation.toString()));
        assertEquals(1, count("SELECT count(*) FROM audit_event WHERE tenant_id=? AND action='CATALOG_SETTINGS_UPDATED'", fixture.tenant()));
    }

    private <A> A race(Supplier<A> first, Runnable second) throws Exception {
        return race(first, () -> {
            second.run();
            return null;
        }).first();
    }

    private <A, B> Race<A, B> race(Supplier<A> first, Supplier<B> second) throws Exception {
        return withFirstTransactionOpen(first, second, (blocker, waiter) -> awaitBlockedBy(blocker, "advisory"));
    }

    @FunctionalInterface
    private interface BeforeCommit<B> {
        void check(int blocker, Future<B> second) throws Exception;
    }

    private <A, B> Race<A, B> withFirstTransactionOpen(Supplier<A> first, Supplier<B> second, BeforeCommit<B> beforeCommit)
            throws Exception {
        var workers = Executors.newFixedThreadPool(2);
        var holding = new CompletableFuture<Integer>();
        var commit = new CompletableFuture<Void>();
        try {
            // Keep the first transaction open while the callback observes the second operation.
            var firstResult = workers.submit(() -> QuarkusTransaction.requiringNew().timeout(15).call(() -> {
                A result = first.get();
                try (var connection = runtime.getConnection()) {
                    holding.complete(backendPid(connection));
                }
                commit.get(10, TimeUnit.SECONDS);
                return result;
            }));
            int blocker = holding.get(8, TimeUnit.SECONDS);
            var secondResult = workers.submit(second::get);
            beforeCommit.check(blocker, secondResult);
            commit.complete(null);
            return new Race<>(firstResult.get(10, TimeUnit.SECONDS), secondResult.get(10, TimeUnit.SECONDS));
        } finally {
            commit.complete(null);
            workers.shutdownNow();
            assertTrue(workers.awaitTermination(10, TimeUnit.SECONDS));
        }
    }

    private int backendPid(Connection connection) throws SQLException {
        try (var statement = connection.prepareStatement("SELECT pg_backend_pid()"); var result = statement.executeQuery()) {
            assertTrue(result.next());
            return result.getInt(1);
        }
    }

    private void awaitBlockedBy(int blocker, String lockType) throws SQLException, InterruptedException {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(2);
        do {
            if (count("""
                    SELECT count(*) FROM pg_locks WHERE locktype=? AND NOT granted AND ?=ANY(pg_blocking_pids(pid))
                    """, lockType, blocker) == 1) return;
            Thread.sleep(10);
        } while (System.nanoTime() < deadline);
        fail("No " + lockType + " waiter for PostgreSQL backend " + blocker);
    }

    private void assertConflicts(Fixture fixture, ProductStatusChange command, Conflict... expected) {
        var conflict = assertThrows(ProductStatusConflictException.class,
                () -> administration.changeStatus(fixture.tenant(), command));
        assertEquals(expected.length, conflict.conflicts().size());
        assertEquals(Set.of(expected), Set.copyOf(conflict.conflicts()));
    }

    private CreateProduct newVariant(Fixture fixture, UUID group) {
        return new CreateProduct(fixture.category(), "VAR-" + group, "Variante", null,
                "UNIT", false, Product.Type.VARIANT, group, Map.of("color", "negro"));
    }

    private void assertStatusAudit(Fixture fixture, UUID correlation, UUID product, Product.Status before,
                                   Product.Status after, String reason) throws SQLException {
        assertEquals(1, count("""
                SELECT count(*) FROM audit_event WHERE tenant_id=? AND entity_id=? AND actor_user_id=?
                  AND correlation_id=? AND action='PRODUCT_STATUS_CHANGED'
                  AND before_data->>'status'=? AND after_data->>'status'=? AND after_data->>'reason'=?
                """, fixture.tenant(), product, fixture.actor(), correlation.toString(), before.name(), after.name(), reason));
    }

    private void assertActionCount(Fixture fixture, UUID product, String action, int expected) throws SQLException {
        assertEquals(expected, count("SELECT count(*) FROM audit_event WHERE tenant_id=? AND entity_id=? AND action=?",
                fixture.tenant(), product, action));
    }

    private record Race<A, B>(A first, B second) { }

    private void assertDenied(Fixture fixture, UUID product) throws SQLException {
        assertThrows(SecurityException.class,
                () -> administration.changeStatus(fixture.tenant(), change(ACTIVE, null, item(product, 0))));
        assertState(fixture, product, DRAFT, 0, false, false);
        assertEquals(0, auditCount(fixture));
    }

    private void assertState(Fixture fixture, UUID product, Product.Status state, long version, boolean published,
                             boolean everPublished) throws SQLException {
        assertEquals(1, count("""
                SELECT count(*) FROM product WHERE tenant_id=? AND product_id=? AND status=? AND version=?
                  AND published=? AND ever_published=?
                """, fixture.tenant(), product, state.name(), version, published, everPublished));
    }

    private int auditCount(Fixture fixture) throws SQLException {
        return count("SELECT count(*) FROM audit_event WHERE tenant_id=? AND action='PRODUCT_STATUS_CHANGED'", fixture.tenant());
    }

    private Fixture fixture(String... permissions) throws SQLException {
        UUID actor = UUID.randomUUID();
        execute("INSERT INTO user_account (user_id,oidc_issuer,oidc_subject) VALUES (?,?,?)",
                actor, ISSUER, actor.toString());
        return fixtureForActor(actor, permissions);
    }

    private Fixture fixtureForActor(UUID actor, String... permissions) throws SQLException {
        UUID tenant = tenant();
        UUID category = category(tenant);
        UUID membership = UUID.randomUUID();
        UUID role = UUID.randomUUID();
        var actorId = new ActorId(ISSUER, actor.toString());
        execute("INSERT INTO tenant_membership (tenant_id,membership_id,user_id) VALUES (?,?,?)", tenant, membership, actor);
        execute("INSERT INTO app_role (tenant_id,role_id,code,name) VALUES (?,?,'CATALOG_TEST','Catalog test')", tenant, role);
        for (String permission : permissions) {
            execute("INSERT INTO role_permission (tenant_id,role_id,permission_code) VALUES (?,?,?)", tenant, role, permission);
        }
        execute("INSERT INTO membership_role (tenant_id,membership_id,role_id) VALUES (?,?,?)", tenant, membership, role);
        fixtureActor.identifyAs(actorId);
        return new Fixture(tenant, category, actor, membership);
    }

    private UUID tenant() throws SQLException {
        UUID id = UUID.randomUUID();
        execute("INSERT INTO tenant (tenant_id,slug,legal_name,display_name) VALUES (?,?,'Catalog test','Catalog test')",
                id, "catalog-" + id);
        execute("INSERT INTO tenant_catalog_settings (tenant_id) VALUES (?)", id);
        return id;
    }

    private UUID category(UUID tenant) throws SQLException {
        UUID id = UUID.randomUUID();
        execute("INSERT INTO category (tenant_id,category_id,code,name) VALUES (?,?,'TEST','Catalog test')", tenant, id);
        return id;
    }

    private UUID product(Fixture fixture, String type, UUID parent, Product.Status state, boolean published,
                         boolean everPublished) throws SQLException {
        UUID id = UUID.randomUUID();
        String attributes = parent == null ? null : "{\"color\":\"negro\",\"size\":\"" + id + "\"}";
        execute("""
                INSERT INTO product (tenant_id,category_id,product_id,sku,name,structure_type,parent_id,
                                     variant_attributes,status,published,ever_published,updated_at)
                VALUES (?,?,?,?,'Product test',?,?,CAST(? AS jsonb),?,?,?,?)
                """, fixture.tenant(), fixture.category(), id, "VARIABLE".equals(type) ? null : id.toString(), type, parent,
                attributes, state.name(), published, everPublished, SEED_TIMESTAMP);
        return id;
    }

    private void execute(String sql, Object... parameters) throws SQLException {
        try (var connection = fixtures.open(); var statement = prepare(connection, sql, parameters)) {
            statement.executeUpdate();
        }
    }

    private int count(String sql, Object... parameters) throws SQLException {
        try (var connection = fixtures.open(); var statement = prepare(connection, sql, parameters);
                var result = statement.executeQuery()) {
            assertTrue(result.next());
            return result.getInt(1);
        }
    }

    private static PreparedStatement prepare(Connection connection, String sql, Object... parameters) throws SQLException {
        var statement = connection.prepareStatement(sql);
        for (int index = 0; index < parameters.length; index++) statement.setObject(index + 1, parameters[index]);
        return statement;
    }

    private static ProductStatusChange.Item item(UUID id, long version) {
        return new ProductStatusChange.Item(id, version);
    }

    private static ProductStatusChange change(Product.Status target, String reason, ProductStatusChange.Item... items) {
        return new ProductStatusChange(target, reason, List.of(items));
    }

    private record Fixture(UUID tenant, UUID category, UUID actor, UUID membership) { }

    public static class Profile extends P1AuditTestProfile {
        @Override
        public Set<Class<?>> getEnabledAlternatives() {
            return Set.of(FixtureActor.class);
        }
    }

    @Alternative
    @ApplicationScoped
    static class FixtureActor implements CurrentActor {
        private ActorId actorId;

        void identifyAs(ActorId actorId) { this.actorId = actorId; }
        @Override public Optional<ActorId> id() { return Optional.ofNullable(actorId); }
        @Override public boolean hasPlatformSuperAdminRole() { return true; }
    }
}

package com.commercecore.diaz.catalog.application;

import com.commercecore.diaz.audit.support.P1AuditDatabaseResource;
import com.commercecore.diaz.audit.support.P1AuditFixtures;
import com.commercecore.diaz.audit.support.P1AuditTestProfile;
import com.commercecore.diaz.catalog.application.TypedExchangeRateAdministration.Correct;
import com.commercecore.diaz.catalog.application.TypedExchangeRateAdministration.Register;
import com.commercecore.diaz.catalog.application.port.CategoryStore;
import com.commercecore.diaz.catalog.domain.TypedExchangeRate;
import com.commercecore.diaz.catalog.domain.TypedExchangeRate.Type;
import com.commercecore.diaz.identity.application.CurrentActor;
import com.commercecore.diaz.identity.domain.ActorId;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.quarkus.narayana.jta.QuarkusTransaction;
import io.quarkus.test.common.QuarkusTestResource;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.junit.TestProfile;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Alternative;
import jakarta.inject.Inject;
import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.*;
import java.util.function.Supplier;
import javax.sql.DataSource;
import org.junit.jupiter.api.Test;

import static com.commercecore.diaz.catalog.application.TypedExchangeRateConflictException.Reason.*;
import static org.junit.jupiter.api.Assertions.*;

@QuarkusTest
@TestProfile(TypedExchangeRatePersistenceTest.Profile.class)
@QuarkusTestResource(value = P1AuditDatabaseResource.class, restrictToAnnotatedClass = true)
class TypedExchangeRatePersistenceTest {
    private static final LocalDate DATE = LocalDate.of(2026, 11, 24);
    private static final String PERMISSION = "PURCHASE_EXCHANGE_RATE_UPDATE";

    @Inject TypedExchangeRateAdministration rates;
    @Inject CategoryStore catalogLock;
    @Inject P1AuditFixtures fixtures;
    @Inject ActorFixture actors;
    @Inject DataSource runtime;
    @Inject ObjectMapper json;

    @Test
    void createsThreeIndependentTypesAndIsolatedTenantKeysWithoutChangingLegacyRates() throws Exception {
        var operator = account();
        var tenant = tenant(operator, true);
        var other = tenant(operator, true);
        execute("""
                INSERT INTO purchase_exchange_rate(tenant_id,source_currency,target_currency,rate_date,rate,recorded_by)
                VALUES (?,'USD','PEN',? - 1,3.1234567,?), (?,'USD','PEN',?,3.12345678,?)
                """, tenant.id(), DATE, operator.id(), tenant.id(), DATE, operator.id());
        try (var connection = runtime.getConnection()) {
            assertEquals("commercecore_runtime", scalar(connection, "SELECT current_user"));
            for (String table : List.of("rate_day", "rate_revision")) {
                assertEquals(true, scalar(connection, "SELECT has_table_privilege(?,'SELECT')", table));
                assertEquals(true, scalar(connection, "SELECT has_table_privilege(?,'INSERT')", table));
            }
            assertEquals(List.of(List.of("current_revision_id"), List.of("version")), rows(connection, """
                    SELECT attname::text FROM pg_attribute WHERE attrelid='rate_day'::regclass AND attnum>0
                       AND NOT attisdropped AND has_column_privilege('rate_day',attname,'UPDATE')
                    ORDER BY attname
                    """));
            assertEquals(false, scalar(connection, "SELECT has_any_column_privilege('rate_revision','UPDATE')"));
            assertEquals(false, scalar(connection, "SELECT has_table_privilege('rate_revision','DELETE,TRUNCATE')"));
        }

        for (Type type : Type.values()) {
            var created = register(tenant, type, "3.12345675");
            assertEquals(new BigDecimal("3.123457"), created.value());
            assertEquals(tenant.id(), created.tenantId());
            assertEquals(operator.id(), created.actorId());
            assertEquals(new TypedExchangeRate.Key(DATE, "USD", "PEN", type), created.key());
            assertEquals(List.of(List.of(created.revisionId(), 0L)), state(created));
            assertEquals(List.of(List.of(1L, "3.123457", true, true)), revisions(created));
            assertEquals(true, inspectScalar(
                    "SELECT created_at=? FROM rate_revision WHERE tenant_id=? AND rate_day_id=?",
                    created.createdAt(), tenant.id(), created.dayId()));
            JsonNode snapshot = audit(created, "EXCHANGE_RATE_CREATED", operator.id(), false);
            assertEquals(created.revisionId().toString(), snapshot.path("revisionId").asText());
            assertEquals(type.name(), snapshot.path("key").path("type").asText());
            assertEquals(DATE.toString(), snapshot.path("key").path("rateDate").asText());
            assertEquals("USD", snapshot.path("key").path("sourceCurrency").asText());
            assertEquals("PEN", snapshot.path("key").path("targetCurrency").asText());
            assertEquals(1, snapshot.path("revisionNumber").asInt());
            assertEquals(0, snapshot.path("version").asInt());
            assertEquals(0, snapshot.path("value").decimalValue().compareTo(created.value()));
        }
        assertEquals(3L, inspectScalar("SELECT count(*) FROM rate_day WHERE tenant_id=?", tenant.id()));
        assertConflict(DAILY_IDENTITY_EXISTS, () -> register(tenant, Type.BUY, "9.99"));
        assertEquals(3L, auditCount(tenant));
        assertEquals(other.id(), register(other, Type.BUY, "5").tenantId());
        assertEquals(List.of(List.of("3.12345670"), List.of("3.12345678")), inspect(
                "SELECT rate::text FROM purchase_exchange_rate WHERE tenant_id=? ORDER BY rate_date", tenant.id()));
    }

    @Test
    void correctionAppendsAndCanRestoreAValueWithoutMovingBackwards() throws Exception {
        var tenant = tenant(account(), true);
        var first = register(tenant, Type.BUY, "4");
        var second = correct(tenant, first.dayId(), 0, "5.1234565");
        assertEquals(2, second.revisionNumber());
        assertEquals(1, second.version());
        assertEquals(first.key(), second.key());
        assertEquals(new BigDecimal("5.123457"), second.value());
        assertConflict(VERSION_MISMATCH, () -> correct(tenant, first.dayId(), 0, "9"));
        assertThrows(IllegalArgumentException.class, () -> correct(tenant, first.dayId(), -1, "9"));
        assertThrows(IllegalArgumentException.class, () -> correct(tenant, first.dayId(), 1, "0.0000004"));
        assertEquals(2, revisions(first).size());
        assertEquals(2L, auditCount(tenant));

        var third = correct(tenant, first.dayId(), 1, "4");
        assertEquals(3, third.revisionNumber());
        assertEquals(2, third.version());
        assertEquals(first.key(), third.key());
        assertNotEquals(first.revisionId(), third.revisionId());
        assertEquals(List.of(List.of(third.revisionId(), 2L)), state(first));
        assertEquals(List.of(List.of(1L, "4.000000", true, true), List.of(2L, "5.123457", true, true),
                List.of(3L, "4.000000", true, true)), revisions(first));
        assertEquals(List.of(List.of(DATE.toString(), "USD", "PEN", "BUY")), inspect("""
                SELECT rate_date::text,source_currency,target_currency,rate_type FROM rate_day WHERE tenant_id=? AND rate_day_id=?
                """, tenant.id(), first.dayId()));
        var correction = audit(third, "EXCHANGE_RATE_CORRECTED", tenant.owner().id(), true);
        assertEquals(second.revisionId().toString(), correction.path("before").path("revisionId").asText());
        assertEquals(1, correction.path("before").path("version").asInt());
        assertEquals(2, correction.path("before").path("revisionNumber").asInt());
        assertEquals(0, correction.path("before").path("value").decimalValue().compareTo(second.value()));
        assertEquals(third.revisionId().toString(), correction.path("after").path("revisionId").asText());
        assertEquals(2, correction.path("after").path("version").asInt());
        assertEquals(0, correction.path("after").path("value").decimalValue().compareTo(first.value()));
        assertEquals(3L, auditCount(tenant));
    }

    @Test
    void rejectsUnauthorizedActorsAndForeignDaysBeforeWaitingOnCatalog() throws Exception {
        var tenant = tenant(account(), true);
        var foreign = tenant(account(), true);
        var valid = register(tenant, Type.BUY, "4");
        var hidden = register(foreign, Type.BUY, "9");
        var deniedTenant = tenant(account(), false);
        var executor = Executors.newSingleThreadExecutor();
        try {
            withCatalogHeld(deniedTenant, pid -> {
                var denied = executor.submit(() -> as(deniedTenant, true,
                        () -> assertThrows(SecurityException.class, () -> rates.register(deniedTenant.id(), command(Type.SELL, "4")))));
                assertNotNull(denied.get(2, TimeUnit.SECONDS));
            });
            withCatalogHeld(tenant, pid -> {
                var denied = executor.submit(() -> assertThrows(SecurityException.class,
                        () -> correct(tenant, hidden.dayId(), 0, "8")));
                String foreignMessage = denied.get(2, TimeUnit.SECONDS).getMessage();
                var missing = executor.submit(() -> assertThrows(SecurityException.class,
                        () -> correct(tenant, UUID.randomUUID(), 0, "8")));
                assertEquals(foreignMessage, missing.get(2, TimeUnit.SECONDS).getMessage());
            });
        } finally {
            executor.shutdownNow();
        }

        execute("UPDATE user_account SET status='DISABLED' WHERE user_id=?", tenant.owner().id());
        assertThrows(SecurityException.class, () -> register(tenant, Type.SELL, "4"));
        execute("UPDATE user_account SET status='ACTIVE' WHERE user_id=?", tenant.owner().id());
        execute("UPDATE tenant_membership SET status='SUSPENDED' WHERE tenant_id=?", tenant.id());
        assertThrows(SecurityException.class, () -> correct(tenant, valid.dayId(), 0, "8"));
        execute("UPDATE tenant_membership SET status='ACTIVE' WHERE tenant_id=?", tenant.id());
        for (String status : List.of("SUSPENDED", "CLOSED")) {
            execute("UPDATE tenant SET status=? WHERE tenant_id=?", status, tenant.id());
            assertThrows(SecurityException.class, () -> register(tenant, Type.SELL, "4"));
            assertThrows(SecurityException.class, () -> correct(tenant, valid.dayId(), 0, "8"));
        }
        assertEquals(1L, auditCount(tenant));
        assertEquals(1L, auditCount(foreign));
        assertEquals(0L, auditCount(deniedTenant));
    }

    @Test
    void rejectsAnExplicitTargetThatDoesNotMatchTheTenantCurrency() throws Exception {
        var tenant = tenant(account(), true);
        assertThrows(IllegalArgumentException.class, () -> as(tenant, false, () -> rates.register(tenant.id(),
                new Register(DATE, "USD", "EUR", Type.BUY, new BigDecimal("4")))));
        assertThrows(IllegalArgumentException.class, () -> register(tenant, null, "4"));
        assertEquals(0L, auditCount(tenant));
        assertEquals(0L, inspectScalar("SELECT count(*) FROM rate_day WHERE tenant_id=?", tenant.id()));
    }

    @Test
    void concurrentCreatesAndCorrectionsHaveOneWinnerPerIdentity() throws Exception {
        var tenant = tenant(account(), true);
        var executor = Executors.newSingleThreadExecutor();
        try {
            var firstWaiter = new java.util.concurrent.atomic.AtomicReference<Future<TypedExchangeRate>>();
            var winner = QuarkusTransaction.requiringNew().timeout(12).call(() -> {
                var first = register(tenant, Type.BUY, "4");
                firstWaiter.set(executor.submit(() -> register(tenant, Type.BUY, "9")));
                awaitBlockedBy(backendPid(), "advisory", firstWaiter.get());
                return first;
            });
            assertFutureConflict(DAILY_IDENTITY_EXISTS, firstWaiter.get());

            var correctionWaiter = new java.util.concurrent.atomic.AtomicReference<Future<TypedExchangeRate>>();
            var corrected = QuarkusTransaction.requiringNew().timeout(12).call(() -> {
                var next = correct(tenant, winner.dayId(), 0, "5");
                correctionWaiter.set(executor.submit(() -> correct(tenant, winner.dayId(), 0, "8")));
                awaitBlockedBy(backendPid(), "advisory", correctionWaiter.get());
                return next;
            });
            assertFutureConflict(VERSION_MISMATCH, correctionWaiter.get());
            assertEquals(List.of(List.of(corrected.revisionId(), 1L)), state(winner));
            assertEquals(List.of(List.of(1L, "4.000000", true, true), List.of(2L, "5.000000", true, true)),
                    revisions(winner));
            assertEquals(2L, auditCount(tenant));
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    void anotherTenantCommitsWhileTheFirstCatalogLockIsHeldAndWaiterRevalidatesPermission() throws Exception {
        var sharedActor = account();
        var tenant = tenant(sharedActor, true);
        var independent = tenant(sharedActor, true);
        var executor = Executors.newSingleThreadExecutor();
        var waiter = new java.util.concurrent.atomic.AtomicReference<Future<TypedExchangeRate>>();
        try {
            withCatalogHeld(tenant, pid -> {
                var other = executor.submit(() -> register(independent, Type.BUY, "6")).get(2, TimeUnit.SECONDS);
                assertEquals(List.of(List.of(other.revisionId(), 0L)), state(other));
                assertEquals(1L, auditCount(independent));
                waiter.set(executor.submit(() -> register(tenant, Type.BUY, "4")));
                awaitBlockedBy(pid, "advisory", waiter.get());
                execute("DELETE FROM role_permission WHERE tenant_id=? AND role_id=? AND permission_code=?",
                        tenant.id(), tenant.role(), PERMISSION);
            });
            assertInstanceOf(SecurityException.class,
                    assertThrows(ExecutionException.class, () -> waiter.get().get(8, TimeUnit.SECONDS)).getCause());
            assertEquals(0L, auditCount(tenant));
            assertEquals(0L, inspectScalar("SELECT count(*) FROM rate_day WHERE tenant_id=?", tenant.id()));
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    void correctionObservesARealExternalWriteCommittedWhileWaitingForTheDayRow() throws Exception {
        var tenant = tenant(account(), true);
        var first = register(tenant, Type.BUY, "4");
        UUID externalRevision = UUID.randomUUID();
        var executor = Executors.newSingleThreadExecutor();
        try (var external = runtime.getConnection()) {
            external.setAutoCommit(false);
            update(external, "SET LOCAL lock_timeout='4s'");
            rows(external, "SELECT 1 FROM rate_day WHERE tenant_id=? AND rate_day_id=? FOR UPDATE",
                    tenant.id(), first.dayId());
            assertEquals(1, update(external, """
                    INSERT INTO rate_revision(tenant_id,rate_day_id,revision_id,revision_number,value,actor_id,created_at)
                    VALUES (?,?,?,2,7.000000,?,now())
                    """, tenant.id(), first.dayId(), externalRevision, tenant.owner().id()));
            assertEquals(1, update(external, """
                    UPDATE rate_day SET current_revision_id=?,version=1 WHERE tenant_id=? AND rate_day_id=? AND version=0
                    """, externalRevision, tenant.id(), first.dayId()));
            int blocker = (int) scalar(external, "SELECT pg_backend_pid()");
            var waiter = executor.submit(() -> correct(tenant, first.dayId(), 0, "8"));
            awaitBlockedBy(blocker, null, waiter);
            external.commit();
            assertFutureConflict(VERSION_MISMATCH, waiter);
            assertEquals(List.of(List.of(externalRevision, 1L)), state(first));
            assertEquals(List.of(List.of(1L, "4.000000", true, true), List.of(2L, "7.000000", true, true)),
                    revisions(first));
            assertEquals(1L, auditCount(tenant));
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    void defensiveCasReturningZeroRollsBackTheAppendedRevision() throws Exception {
        var tenant = tenant(account(), true);
        var first = register(tenant, Type.BUY, "4");
        // A second session cannot change this row after the service locks it.
        // This temporary hook advances it inside the same transaction using the real V6 guard.
        execute("""
                CREATE FUNCTION p13_force_pointer_advance() RETURNS trigger LANGUAGE plpgsql AS $$
                BEGIN
                    UPDATE public.rate_day SET current_revision_id=NEW.revision_id, version=1
                    WHERE tenant_id=NEW.tenant_id AND rate_day_id=NEW.rate_day_id AND version=0;
                    RETURN NULL;
                END $$;
                """);
        try {
            execute("""
                    CREATE TRIGGER p13_force_pointer_advance AFTER INSERT ON rate_revision FOR EACH ROW
                    WHEN (NEW.tenant_id='%s'::uuid AND NEW.revision_number=2)
                    EXECUTE FUNCTION p13_force_pointer_advance()
                    """.formatted(tenant.id()));
            assertConflict(CONCURRENT_MODIFICATION, () -> correct(tenant, first.dayId(), 0, "5"));
            assertEquals(List.of(List.of(first.revisionId(), 0L)), state(first));
            assertEquals(List.of(List.of(1L, "4.000000", true, true)), revisions(first));
            assertEquals(1L, auditCount(tenant));
        } finally {
            execute("DROP TRIGGER IF EXISTS p13_force_pointer_advance ON rate_revision");
            execute("DROP FUNCTION p13_force_pointer_advance()");
        }
        assertEquals(1, correct(tenant, first.dayId(), 0, "5").version());
    }

    @Test
    void immediateAuditFailureRollsBackRegistrationAndCorrection() throws Exception {
        var tenant = tenant(account(), true);
        withAuditFailure(tenant, "EXCHANGE_RATE_CREATED", () -> {
            assertSqlFailure("23514", () -> register(tenant, Type.BUY, "4"));
            assertEmpty(tenant);
        });
        var first = register(tenant, Type.BUY, "4");
        withAuditFailure(tenant, "EXCHANGE_RATE_CORRECTED", () -> {
            assertSqlFailure("23514", () -> correct(tenant, first.dayId(), 0, "5"));
            assertEquals(List.of(List.of(first.revisionId(), 0L)), state(first));
            assertEquals(List.of(List.of(1L, "4.000000", true, true)), revisions(first));
            assertEquals(1L, auditCount(tenant));
        });
        assertEquals(1, correct(tenant, first.dayId(), 0, "5").version());
        assertEquals(2L, auditCount(tenant));
    }

    @Test
    void deferredIntegrityFailureAtCommitRejectsTheReceiptAndRollsBackAudit() throws Exception {
        var tenant = tenant(account(), true);
        var first = register(tenant, Type.BUY, "4");
        execute("""
                CREATE FUNCTION p13_reject_deferred_audit() RETURNS trigger LANGUAGE plpgsql AS $$
                BEGIN
                    RAISE EXCEPTION 'P1.3 deferred integrity fixture' USING ERRCODE='23514';
                END $$;
                """);
        try {
            execute("""
                    CREATE CONSTRAINT TRIGGER p13_reject_deferred_audit
                    AFTER INSERT ON audit_event DEFERRABLE INITIALLY DEFERRED FOR EACH ROW
                    WHEN (NEW.tenant_id='%s'::uuid) EXECUTE FUNCTION p13_reject_deferred_audit()
                    """.formatted(tenant.id()));
            assertSqlFailure("23514", () -> register(tenant, Type.SELL, "8"));
            assertSqlFailure("23514", () -> correct(tenant, first.dayId(), 0, "5"));
            assertEquals(1L, inspectScalar("SELECT count(*) FROM rate_day WHERE tenant_id=?", tenant.id()));
            assertEquals(1L, inspectScalar("SELECT count(*) FROM rate_revision WHERE tenant_id=?", tenant.id()));
            assertEquals(List.of(List.of(first.revisionId(), 0L)), state(first));
            assertEquals(1L, auditCount(tenant));
        } finally {
            execute("DROP TRIGGER IF EXISTS p13_reject_deferred_audit ON audit_event");
            execute("DROP FUNCTION p13_reject_deferred_audit()");
        }
        assertEquals(0, register(tenant, Type.SELL, "8").version());
        assertEquals(1, correct(tenant, first.dayId(), 0, "5").version());
        assertEquals(3L, auditCount(tenant));
    }

    private void withAuditFailure(TenantFixture tenant, String action,
                                  org.junit.jupiter.api.function.Executable work) throws Exception {
        execute("""
                ALTER TABLE audit_event ADD CONSTRAINT p13_reject_audit_fixture
                CHECK (tenant_id IS DISTINCT FROM '%s'::uuid OR action <> '%s') NOT VALID
                """.formatted(tenant.id(), action));
        try {
            work.execute();
        } catch (Exception | AssertionError failure) {
            throw failure;
        } catch (Throwable failure) {
            throw new AssertionError(failure);
        } finally {
            execute("ALTER TABLE audit_event DROP CONSTRAINT p13_reject_audit_fixture");
        }
    }

    private void assertEmpty(TenantFixture tenant) throws SQLException {
        assertEquals(0L, inspectScalar("SELECT count(*) FROM rate_day WHERE tenant_id=?", tenant.id()));
        assertEquals(0L, inspectScalar("SELECT count(*) FROM rate_revision WHERE tenant_id=?", tenant.id()));
        assertEquals(0L, auditCount(tenant));
    }

    private static void assertSqlFailure(String expected, org.junit.jupiter.api.function.Executable action) {
        var error = assertThrows(RuntimeException.class, action);
        var pending = new ArrayDeque<Throwable>();
        Set<Throwable> visited = Collections.newSetFromMap(new IdentityHashMap<>());
        pending.add(error);
        while (!pending.isEmpty()) {
            Throwable cause = pending.removeFirst();
            if (!visited.add(cause)) continue;
            if (cause instanceof SQLException sql && expected.equals(sql.getSQLState())) return;
            if (cause.getCause() != null) pending.add(cause.getCause());
            Collections.addAll(pending, cause.getSuppressed());
        }
        fail("Expected SQLSTATE " + expected, error);
    }

    private static void assertFutureConflict(TypedExchangeRateConflictException.Reason expected, Future<?> future) {
        var failure = assertThrows(ExecutionException.class, () -> future.get(8, TimeUnit.SECONDS));
        assertEquals(expected, assertInstanceOf(TypedExchangeRateConflictException.class, failure.getCause()).reason());
    }

    @FunctionalInterface
    private interface WhileLocked {
        void check(int pid) throws Exception;
    }

    private void withCatalogHeld(TenantFixture tenant, WhileLocked work) {
        QuarkusTransaction.requiringNew().timeout(12).call(() -> {
            catalogLock.lockHierarchy(tenant.id());
            work.check(backendPid());
            return null;
        });
    }

    private int backendPid() throws SQLException {
        try (var connection = runtime.getConnection()) {
            return (int) scalar(connection, "SELECT pg_backend_pid()");
        }
    }

    private void awaitBlockedBy(int pid, String lockType, Future<?> waiter) throws Exception {
        long limit = System.nanoTime() + TimeUnit.SECONDS.toNanos(2);
        do {
            if ((boolean) inspectScalar("""
                    SELECT EXISTS (SELECT FROM pg_locks
                        WHERE NOT granted AND (?::text IS NULL OR locktype=?) AND ?=ANY(pg_blocking_pids(pid)))
                    """, lockType, lockType, pid)) return;
            if (waiter.isDone()) {
                fail("Operation finished before it waited: " + waiter.get());
            }
            Thread.sleep(20);
        } while (System.nanoTime() < limit);
        fail("Expected PostgreSQL lock wait was not observed");
    }

    private void execute(String sql, Object... args) throws SQLException {
        try (var connection = fixtures.open()) {
            update(connection, sql, args);
        }
    }

    private List<List<Object>> inspect(String sql, Object... args) throws SQLException {
        try (var connection = fixtures.open()) {
            return rows(connection, sql, args);
        }
    }

    private static Object scalar(Connection connection, String sql, Object... args) throws SQLException {
        return rows(connection, sql, args).getFirst().getFirst();
    }

    private static int update(Connection connection, String sql, Object... args) throws SQLException {
        try (var statement = connection.prepareStatement(sql)) {
            for (int i = 0; i < args.length; i++) statement.setObject(i + 1, args[i]);
            return statement.executeUpdate();
        }
    }

    private static List<List<Object>> rows(Connection connection, String sql, Object... args) throws SQLException {
        try (var statement = connection.prepareStatement(sql)) {
            for (int i = 0; i < args.length; i++) statement.setObject(i + 1, args[i]);
            try (var result = statement.executeQuery()) {
                List<List<Object>> output = new ArrayList<>();
                while (result.next()) {
                    List<Object> row = new ArrayList<>();
                    for (int i = 1; i <= result.getMetaData().getColumnCount(); i++) row.add(result.getObject(i));
                    output.add(row);
                }
                return output;
            }
        }
    }

    private TypedExchangeRate register(TenantFixture tenant, Type type, String value) {
        return as(tenant, false, () -> rates.register(tenant.id(), command(type, value)));
    }

    private TypedExchangeRate correct(TenantFixture tenant, UUID day, long version, String value) {
        return as(tenant, false, () -> rates.correct(tenant.id(), new Correct(day, version, new BigDecimal(value))));
    }

    private static Register command(Type type, String value) {
        return new Register(DATE, "USD", "PEN", type, new BigDecimal(value));
    }

    private <T> T as(TenantFixture tenant, boolean platform, Supplier<T> action) {
        return actors.as(tenant.owner().identity(), platform, action);
    }

    private Account account() throws SQLException {
        UUID id = UUID.randomUUID();
        ActorId identity = new ActorId("https://p13.test/oidc", id.toString());
        execute("INSERT INTO user_account(user_id,oidc_issuer,oidc_subject) VALUES (?,?,?)",
                id, identity.issuer(), identity.subject());
        return new Account(id, identity);
    }

    private TenantFixture tenant(Account owner, boolean permit) throws SQLException {
        UUID tenant = UUID.randomUUID(), role = UUID.randomUUID(), membership = UUID.randomUUID();
        execute("INSERT INTO tenant(tenant_id,slug,legal_name,display_name) VALUES (?,?,'P1.3','P1.3')", tenant, "p13-" + tenant);
        execute("INSERT INTO tenant_membership(tenant_id,membership_id,user_id) VALUES (?,?,?)", tenant, membership, owner.id());
        execute("INSERT INTO app_role(tenant_id,role_id,code,name) VALUES (?,?,'RATE_OPERATOR','Rate operator')", tenant, role);
        execute("INSERT INTO membership_role(tenant_id,membership_id,role_id) VALUES (?,?,?)", tenant, membership, role);
        if (permit) execute("INSERT INTO role_permission(tenant_id,role_id,permission_code) VALUES (?,?,?)", tenant, role, PERMISSION);
        return new TenantFixture(tenant, owner, role);
    }

    private List<List<Object>> state(TypedExchangeRate rate) throws SQLException {
        return inspect("SELECT current_revision_id,version FROM rate_day WHERE tenant_id=? AND rate_day_id=?",
                rate.tenantId(), rate.dayId());
    }

    private List<List<Object>> revisions(TypedExchangeRate rate) throws SQLException {
        return inspect("""
                SELECT revision_number,value::text,source_rate_day_id IS NULL,source_revision_id IS NULL
                FROM rate_revision WHERE tenant_id=? AND rate_day_id=? ORDER BY revision_number
                """, rate.tenantId(), rate.dayId());
    }

    private Object inspectScalar(String sql, Object... args) throws SQLException {
        return inspect(sql, args).getFirst().getFirst();
    }

    private long auditCount(TenantFixture tenant) throws SQLException {
        return (long) inspectScalar("SELECT count(*) FROM audit_event WHERE tenant_id=?", tenant.id());
    }

    private JsonNode audit(TypedExchangeRate rate, String action, UUID actor, boolean correction) throws Exception {
        var result = inspect("""
                SELECT actor_user_id,source_module,entity_type,outcome,actor_context::text,correlation_id,
                       before_data::text,after_data::text,source_ip IS NULL,occurred_at>=?
                FROM audit_event WHERE tenant_id=? AND entity_id=? AND action=?
                  AND after_data->>'revisionId'=?
                """, rate.createdAt(), rate.tenantId(), rate.dayId(), action, rate.revisionId().toString());
        assertEquals(1, result.size());
        var row = result.getFirst();
        assertEquals(List.of(actor, "catalog", "TYPED_EXCHANGE_RATE", "SUCCESS"), row.subList(0, 4));
        var context = json.readTree((String) row.get(4));
        assertEquals("HUMAN", context.path("actorKind").asText());
        assertEquals("TENANT", context.path("scope").asText());
        assertEquals("TENANT_PERMISSION", context.path("authority").asText());
        assertEquals(PERMISSION, context.path("permission").asText());
        assertNotNull(UUID.fromString((String) row.get(5)));
        assertEquals(true, row.get(8));
        assertEquals(true, row.get(9));
        var after = json.readTree((String) row.get(7));
        if (!correction) {
            assertNull(row.get(6));
            return after;
        }
        return json.createObjectNode().setAll(java.util.Map.of(
                "before", json.readTree((String) row.get(6)), "after", after));
    }

    private static void assertConflict(TypedExchangeRateConflictException.Reason reason,
                                       org.junit.jupiter.api.function.Executable command) {
        assertEquals(reason, assertThrows(TypedExchangeRateConflictException.class, command).reason());
    }

    private record Account(UUID id, ActorId identity) {}
    private record TenantFixture(UUID id, Account owner, UUID role) {}

    public static class Profile extends P1AuditTestProfile {
        @Override
        public Set<Class<?>> getEnabledAlternatives() {
            return Set.of(ActorFixture.class);
        }
    }

    @Alternative
    @ApplicationScoped
    public static class ActorFixture implements CurrentActor {
        private record Principal(ActorId identity, boolean platform) {}
        private final ThreadLocal<Principal> principal = new ThreadLocal<>();

        <T> T as(ActorId identity, boolean platform, Supplier<T> action) {
            var previous = principal.get();
            principal.set(new Principal(identity, platform));
            try {
                return action.get();
            } finally {
                if (previous == null) principal.remove();
                else principal.set(previous);
            }
        }

        @Override
        public Optional<ActorId> id() {
            return Optional.ofNullable(principal.get()).map(Principal::identity);
        }

        @Override
        public boolean hasPlatformSuperAdminRole() {
            return Optional.ofNullable(principal.get()).map(Principal::platform).orElse(false);
        }
    }
}

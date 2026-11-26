package com.commercecore.diaz.catalog.application;

import com.commercecore.diaz.audit.application.AuditEventWriter;
import com.commercecore.diaz.audit.application.AuditOrigin;
import com.commercecore.diaz.catalog.application.port.CategoryStore;
import com.commercecore.diaz.catalog.application.port.TypedExchangeRateStore;
import com.commercecore.diaz.catalog.domain.TypedExchangeRate;
import com.commercecore.diaz.identity.application.ActiveAccountQuery;
import com.commercecore.diaz.identity.application.TenantAuthorization;
import com.commercecore.diaz.identity.application.TenantPermissionDecision;
import com.commercecore.diaz.tenant.application.TenantCommercialSettingsQuery;
import com.commercecore.diaz.tenant.application.TenantStatusQuery;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.transaction.Transactional;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

import static com.commercecore.diaz.catalog.application.TypedExchangeRateConflictException.Reason.*;

/** Internal mutation boundary for typed rates. Reused by future transports. */
@ApplicationScoped
public class TypedExchangeRateAdministration {
    private static final String UPDATE_PERMISSION = "PURCHASE_EXCHANGE_RATE_UPDATE";
    private static final AuditOrigin AUDIT_ORIGIN = AuditOrigin.tenant(AuditOrigin.Module.CATALOG, UPDATE_PERMISSION);

    public record Register(LocalDate rateDate, String sourceCurrency, String targetCurrency,
                           TypedExchangeRate.Type type, BigDecimal value) { }
    public record Correct(UUID dayId, long expectedVersion, BigDecimal value) { }

    private final TypedExchangeRateStore rates;
    private final TenantAuthorization authorization;
    private final TenantStatusQuery tenants;
    private final TenantCommercialSettingsQuery settings;
    private final ActiveAccountQuery accounts;
    private final CategoryStore locks;
    private final AuditEventWriter audit;
    private final ObjectMapper mapper;

    public TypedExchangeRateAdministration(TypedExchangeRateStore rates, TenantAuthorization authorization,
            TenantStatusQuery tenants, TenantCommercialSettingsQuery settings, ActiveAccountQuery accounts,
            CategoryStore locks, AuditEventWriter audit, ObjectMapper mapper) {
        this.rates = rates;
        this.authorization = authorization;
        this.tenants = tenants;
        this.settings = settings;
        this.accounts = accounts;
        this.locks = locks;
        this.audit = audit;
        this.mapper = mapper;
    }

    @Transactional
    public TypedExchangeRate register(UUID tenant, Register command) {
        authorize(tenant);
        if (command == null) throw new IllegalArgumentException("Rate registration is required");
        var key = new TypedExchangeRate.Key(command.rateDate(), command.sourceCurrency(),
                command.targetCurrency(), command.type());
        BigDecimal value = TypedExchangeRate.normalize(command.value());
        requireCommercialCurrency(tenant, key);

        locks.lockHierarchy(tenant);
        UUID actor = authorize(tenant);
        requireCommercialCurrency(tenant, key);
        if (rates.exists(tenant, key)) throw new TypedExchangeRateConflictException(DAILY_IDENTITY_EXISTS);
        var first = new TypedExchangeRate(tenant, UUID.randomUUID(), key, UUID.randomUUID(),
                1, 0, value, actor, revisionTime());
        rates.insertDay(first);
        rates.insertRevision(first);
        record("EXCHANGE_RATE_CREATED", null, first);
        return first;
    }

    @Transactional
    public TypedExchangeRate correct(UUID tenant, Correct command) {
        authorize(tenant);
        if (command == null || command.dayId() == null || command.expectedVersion() < 0) {
            throw new IllegalArgumentException("Rate identity and nonnegative expected version are required");
        }
        if (!rates.ownsDay(tenant, command.dayId())) throw denied();

        locks.lockHierarchy(tenant);
        authorize(tenant);
        var current = rates.lockCurrent(tenant, command.dayId()).orElseThrow(TypedExchangeRateAdministration::denied);
        UUID actor = authorize(tenant);
        if (current.version() != command.expectedVersion()) {
            throw new TypedExchangeRateConflictException(VERSION_MISMATCH);
        }
        requireCommercialCurrency(tenant, current.key());
        BigDecimal value = TypedExchangeRate.normalize(command.value());
        var next = new TypedExchangeRate(tenant, current.dayId(), current.key(), UUID.randomUUID(),
                Math.incrementExact(current.revisionNumber()), Math.incrementExact(current.version()), value, actor, revisionTime());
        rates.insertRevision(next);
        if (!rates.advance(next, command.expectedVersion())) {
            throw new TypedExchangeRateConflictException(CONCURRENT_MODIFICATION);
        }
        record("EXCHANGE_RATE_CORRECTED", current, next);
        return next;
    }

    private UUID authorize(UUID tenant) {
        if (authorization.hasPermission(tenant, UPDATE_PERMISSION) != TenantPermissionDecision.ALLOW
                || tenants.statusOf(tenant) != TenantStatusQuery.Result.ACTIVE) {
            throw denied();
        }
        return accounts.currentAccountId().orElseThrow(TypedExchangeRateAdministration::denied);
    }

    private void requireCommercialCurrency(UUID tenant, TypedExchangeRate.Key key) {
        String commercial = settings.commercialSettings(tenant)
                .orElseThrow(TypedExchangeRateAdministration::denied).currency();
        if (!key.targetCurrency().equals(commercial)) {
            throw new IllegalArgumentException("Rate target must match the tenant commercial currency");
        }
    }

    private void record(String action, TypedExchangeRate before, TypedExchangeRate after) {
        audit.write(new AuditEventWriter.Event(after.tenantId(), after.actorId(), AUDIT_ORIGIN,
                "TYPED_EXCHANGE_RATE", after.dayId(), action,
                before == null ? null : mapper.valueToTree(before), mapper.valueToTree(after), null));
    }

    private static OffsetDateTime revisionTime() {
        return OffsetDateTime.now(ZoneOffset.UTC).truncatedTo(ChronoUnit.MICROS);
    }

    private static SecurityException denied() {
        return new SecurityException("Exchange rates unavailable");
    }
}

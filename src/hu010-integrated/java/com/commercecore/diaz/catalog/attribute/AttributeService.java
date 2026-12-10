package com.commercecore.diaz.catalog.attribute;

import static com.commercecore.diaz.catalog.attribute.Attributes.*;

import com.commercecore.diaz.audit.application.AuditEventWriter;
import com.commercecore.diaz.audit.application.AuditOrigin;
import com.commercecore.diaz.catalog.application.port.CategoryStore;
import com.commercecore.diaz.catalog.domain.Category;
import com.commercecore.diaz.identity.application.ActiveAccountQuery;
import com.commercecore.diaz.identity.application.TenantAuthorization;
import com.commercecore.diaz.identity.application.TenantPermissionDecision;
import com.commercecore.diaz.tenant.application.TenantStatusQuery;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.quarkus.arc.properties.IfBuildProperty;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.transaction.Transactional;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@ApplicationScoped
@IfBuildProperty(name = "commercecore.hu010.candidate", stringValue = "true")
@Transactional
class AttributeService {
    private static final String READ = "ATTRIBUTE_READ";
    private static final String CREATE = "ATTRIBUTE_CREATE";
    private static final String UPDATE = "ATTRIBUTE_UPDATE";
    private static final String DELETE = "ATTRIBUTE_DELETE";
    private static final String PRODUCT_READ = "PRODUCT_READ";
    private static final String PRODUCT_UPDATE = "PRODUCT_UPDATE";

    private final AttributeStore store;
    private final CategoryStore categories;
    private final TenantAuthorization permissions;
    private final TenantStatusQuery tenants;
    private final ActiveAccountQuery accounts;
    private final AuditEventWriter audit;
    private final ObjectMapper mapper;

    AttributeService(AttributeStore store, CategoryStore categories, TenantAuthorization permissions,
                     TenantStatusQuery tenants, ActiveAccountQuery accounts, AuditEventWriter audit, ObjectMapper mapper) {
        this.store = store;
        this.categories = categories;
        this.permissions = permissions;
        this.tenants = tenants;
        this.accounts = accounts;
        this.audit = audit;
        this.mapper = mapper;
    }

    public List<Definition> definitions(UUID tenant, int offset, int limit) {
        authorize(tenant, READ);
        return store.definitions(tenant, offset, limit);
    }

    public Definition definition(UUID tenant, UUID id) {
        authorize(tenant, READ);
        return visible(definitionScope(tenant, id));
    }

    public List<Option> options(UUID tenant, UUID id, int offset, int limit) {
        authorize(tenant, READ);
        visible(definitionScope(tenant, id));
        return store.options(tenant, id, offset, limit);
    }

    public Option option(UUID tenant, UUID id, UUID optionId) {
        authorize(tenant, READ);
        visible(definitionScope(tenant, id));
        Option option = optionScope(tenant, id, optionId);
        if (option.status() == Status.DELETED) throw AttributeFailure.missing();
        return option;
    }

    public List<Association> associations(UUID tenant, UUID id, int offset, int limit) {
        authorize(tenant, READ);
        visible(definitionScope(tenant, id));
        return store.associations(tenant, id, offset, limit);
    }

    public List<Characteristic> characteristics(UUID tenant, UUID product) {
        authorize(tenant, PRODUCT_READ);
        if (productScope(tenant, product).variant()) throw AttributeFailure.conflict();
        return store.characteristics(tenant, product);
    }

    public Mutation<Definition> create(UUID tenant, String code, AttributeValue.Type type, Metadata metadata) {
        authorize(tenant, CREATE);
        if (code == null || !code.matches("[a-z][a-z0-9_-]{0,79}")) throw new IllegalArgumentException("Invalid code");
        metadata.validateType(type);
        UUID actor = lock(tenant, CREATE);
        Definition desired = new Definition(UUID.randomUUID(), code, type, metadata, Status.ACTIVE, 0);
        store.createDefinition(tenant, desired);
        Definition after = definitionScope(tenant, desired.id());
        return recorded(tenant, actor, CREATE, "ATTRIBUTE_DEFINITION", after.id(), "ATTRIBUTE_DEFINITION_CREATED",
                null, after, after, after.version());
    }

    public Mutation<Definition> edit(UUID tenant, UUID id, long version, MetadataPatch patch, Status transition) {
        String permission = transition == Status.DELETED ? DELETE : UPDATE;
        authorize(tenant, permission);
        definitionScope(tenant, id);
        UUID actor = lock(tenant, permission);
        Definition before = definitionScope(tenant, id);
        checkVersion(version, before.version());
        Status desired = nextStatus(before.status(), transition);
        Metadata metadata = patch == null ? before.metadata() : patch.merge(before.metadata());
        metadata.validateType(before.type());
        long next = store.editDefinition(tenant, new Definition(id, before.code(), before.type(), metadata, desired, version));
        if (transition == Status.ACTIVE && store.hasIncompleteActiveRequirement(tenant, id)) throw AttributeFailure.conflict();
        Definition after = definitionScope(tenant, id);
        return recorded(tenant, actor, permission, "ATTRIBUTE_DEFINITION", id,
                "ATTRIBUTE_DEFINITION_" + action(transition), before, after, after, next);
    }

    public Mutation<Option> writeOption(UUID tenant, UUID attribute, UUID option, long version, Field<String> label,
                                       Field<Integer> order, Status transition) {
        boolean create = option == null;
        String permission = transition == Status.DELETED ? DELETE : UPDATE;
        authorize(tenant, permission);
        definitionScope(tenant, attribute);
        if (!create) optionScope(tenant, attribute, option);
        UUID actor = lock(tenant, permission);
        Definition definition = definitionScope(tenant, attribute);
        Option before = create ? null : optionScope(tenant, attribute, option);
        checkVersion(version, definition.version());
        if (definition.status() == Status.DELETED || (definition.type() != AttributeValue.Type.SINGLE_SELECT
                && definition.type() != AttributeValue.Type.MULTI_SELECT)) throw AttributeFailure.conflict();
        UUID id = create ? UUID.randomUUID() : option;
        Status desired = create ? Status.ACTIVE : nextStatus(before.status(), transition);
        Option change = new Option(id, Field.merge(label, create ? null : before.label()),
                Field.merge(order, create ? null : before.order()), desired);
        long next = store.writeOption(tenant, attribute, version, change, create);
        Option after = optionScope(tenant, attribute, id);
        return recorded(tenant, actor, permission, "ATTRIBUTE_OPTION", id,
                "ATTRIBUTE_OPTION_" + (create ? "CREATED" : action(transition)),
                optionSnapshot(attribute, version, before), optionSnapshot(attribute, next, after), after, next);
    }

    public Mutation<Association> writeAssociation(UUID tenant, UUID attribute, UUID category, long version, Boolean required) {
        authorize(tenant, UPDATE);
        definitionScope(tenant, attribute);
        categoryScope(tenant, category);
        if (required == null) associationScope(tenant, attribute, category);
        UUID actor = lock(tenant, UPDATE);
        Definition definition = definitionScope(tenant, attribute);
        Category target = categoryScope(tenant, category);
        Association before = required == null ? associationScope(tenant, attribute, category)
                : store.association(tenant, attribute, category).orElse(null);
        checkVersion(version, definition.version());
        if (definition.status() == Status.DELETED || (required != null && target.status() == Category.Status.DELETED)) {
            throw AttributeFailure.conflict();
        }
        long next = store.writeAssociation(tenant, attribute, version, category, required);
        if (Boolean.TRUE.equals(required) && store.hasIncompleteActiveRequirement(tenant, attribute)) {
            throw AttributeFailure.conflict();
        }
        if (required == null && store.hasOrphanedLiveValue(tenant, attribute)) throw AttributeFailure.conflict();
        Association after = required == null ? null : associationScope(tenant, attribute, category);
        return recorded(tenant, actor, UPDATE, "CATEGORY_ATTRIBUTE", after == null ? before.id() : after.id(),
                required == null ? "CATEGORY_ATTRIBUTE_REMOVED" : "CATEGORY_ATTRIBUTE_ASSIGNED",
                associationSnapshot(attribute, version, before), associationSnapshot(attribute, next, after), after, next);
    }

    public Mutation<ValueResult> writeValues(UUID tenant, UUID product, long version, List<Change> changes) {
        authorize(tenant, PRODUCT_UPDATE);
        if (changes.isEmpty()) throw new IllegalArgumentException("Empty changes");
        var seen = new HashSet<UUID>();
        if (changes.stream().anyMatch(change -> !seen.add(change.attributeId()))) {
            throw new IllegalArgumentException("Duplicate attribute");
        }
        productScope(tenant, product);
        valueScopes(tenant, changes);
        UUID actor = lock(tenant, PRODUCT_UPDATE);
        ProductScope productBefore = productScope(tenant, product);
        Map<UUID, Definition> definitions = valueScopes(tenant, changes);
        checkVersion(version, productBefore.version());
        if (productBefore.variant() || productBefore.archived()) throw AttributeFailure.conflict();
        var effective = new HashMap<UUID, Characteristic>();
        store.characteristics(tenant, product).forEach(item -> effective.put(item.attributeId(), item));
        var previous = new HashMap<UUID, CurrentValue>();
        for (Change change : changes) {
            Definition definition = definitions.get(change.attributeId());
            if (definition.type() != change.type()) throw new IllegalArgumentException("Attribute type mismatch");
            if (definition.status() == Status.DELETED || (change.value() != null
                    && (definition.status() != Status.ACTIVE || !effective.containsKey(change.attributeId())))) {
                throw AttributeFailure.conflict();
            }
            var live = store.current(tenant, product, change.attributeId());
            if (change.value() == null && live.isEmpty()) throw AttributeFailure.missing();
            live.ifPresent(value -> previous.put(change.attributeId(), value));
        }
        ValueResult result = store.writeValues(tenant, product, version, changes);
        if (productBefore.active() && store.characteristics(tenant, product).stream()
                .anyMatch(characteristic -> characteristic.required() && characteristic.current() == null)) {
            throw AttributeFailure.conflict();
        }
        UUID correlation = UUID.randomUUID();
        var events = new ArrayList<AuditEventWriter.Event>();
        for (Revision revision : result.revisions()) {
            UUID attribute = revision.attributeId();
            var after = store.current(tenant, product, attribute).orElse(null);
            if (!java.util.Objects.equals(revision.revisionId(), after == null ? null : after.revisionId())) {
                throw new IllegalStateException("Unexpected stored revision");
            }
            events.add(event(tenant, actor, PRODUCT_UPDATE, "PRODUCT_ATTRIBUTE", product,
                    after == null ? "PRODUCT_ATTRIBUTE_WITHDRAWN" : "PRODUCT_ATTRIBUTE_ASSIGNED",
                    valueSnapshot(product, attribute, version, previous.get(attribute)),
                    valueSnapshot(product, attribute, result.version(), after), correlation));
        }
        audit.writeAll(events);
        return new Mutation<>(result, result.version(), correlation);
    }

    private Map<UUID, Definition> valueScopes(UUID tenant, List<Change> changes) {
        var definitions = new HashMap<UUID, Definition>();
        for (Change change : changes) {
            UUID id = change.attributeId();
            definitions.put(id, definitionScope(tenant, id));
            switch (change.value()) {
                case AttributeValue.Single single -> optionScope(tenant, id, single.value());
                case AttributeValue.Multi multi -> multi.value().forEach(option -> optionScope(tenant, id, option));
                case null, default -> { }
            }
        }
        return definitions;
    }

    private UUID authorize(UUID tenant, String permission) {
        if (permissions.hasPermission(tenant, permission) != TenantPermissionDecision.ALLOW
                || tenants.statusOf(tenant) != TenantStatusQuery.Result.ACTIVE) throw AttributeFailure.missing();
        return accounts.currentAccountId().orElseThrow(AttributeFailure::missing);
    }

    private UUID lock(UUID tenant, String permission) {
        categories.lockHierarchy(tenant);
        return authorize(tenant, permission);
    }

    private Definition definitionScope(UUID tenant, UUID id) {
        return store.definition(tenant, id).orElseThrow(AttributeFailure::missing);
    }

    private Option optionScope(UUID tenant, UUID attribute, UUID option) {
        return store.option(tenant, attribute, option).orElseThrow(AttributeFailure::missing);
    }

    private Association associationScope(UUID tenant, UUID attribute, UUID category) {
        return store.association(tenant, attribute, category).orElseThrow(AttributeFailure::missing);
    }

    private Category categoryScope(UUID tenant, UUID category) {
        return categories.find(tenant, category).orElseThrow(AttributeFailure::missing);
    }

    private ProductScope productScope(UUID tenant, UUID product) {
        return store.product(tenant, product).orElseThrow(AttributeFailure::missing);
    }

    private static Definition visible(Definition definition) {
        if (definition.status() == Status.DELETED) throw AttributeFailure.missing();
        return definition;
    }

    private static void checkVersion(long supplied, long current) {
        if (supplied < 0) throw new IllegalArgumentException("Invalid version");
        if (supplied != current) throw AttributeFailure.conflict();
    }

    private static Status nextStatus(Status before, Status transition) {
        if (before == Status.DELETED || before == transition) throw AttributeFailure.conflict();
        return transition == null ? before : transition;
    }

    private static String action(Status transition) {
        return switch (transition) {
            case null -> "UPDATED";
            case INACTIVE -> "DEACTIVATED";
            case ACTIVE -> "REACTIVATED";
            case DELETED -> "DELETED";
        };
    }

    private <T> Mutation<T> recorded(UUID tenant, UUID actor, String permission, String entity, UUID id, String action,
                                     Object before, Object after, T result, long version) {
        UUID correlation = UUID.randomUUID();
        audit.write(event(tenant, actor, permission, entity, id, action,
                before == null ? null : mapper.valueToTree(before), after == null ? null : mapper.valueToTree(after),
                correlation));
        return new Mutation<>(result, version, correlation);
    }

    private static AuditEventWriter.Event event(UUID tenant, UUID actor, String permission, String entity, UUID id,
                                                String action, JsonNode before, JsonNode after, UUID correlation) {
        return new AuditEventWriter.Event(tenant, actor, AuditOrigin.tenant(AuditOrigin.Module.CATALOG, permission),
                entity, id, action, before, after, correlation);
    }

    private static Object optionSnapshot(UUID attribute, long version, Option option) {
        return option == null ? null : new OptionSnapshot(attribute, version, option);
    }

    private static Object associationSnapshot(UUID attribute, long version, Association association) {
        return association == null ? null : new AssociationSnapshot(attribute, version, association);
    }

    private JsonNode valueSnapshot(UUID product, UUID attribute, long version, CurrentValue value) {
        return mapper.valueToTree(new ValueSnapshot(product, attribute, version, AttributeJson.current(value)));
    }

    record OptionSnapshot(UUID attributeId, long version, Option option) {}
    record AssociationSnapshot(UUID attributeId, long version, Association association) {}
    record ValueSnapshot(UUID productId, UUID attributeId, long version, AttributeJson.Current current) {}
}

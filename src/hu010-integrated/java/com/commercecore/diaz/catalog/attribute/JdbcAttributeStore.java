package com.commercecore.diaz.catalog.attribute;

import static com.commercecore.diaz.catalog.attribute.Attributes.*;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.quarkus.arc.properties.IfBuildProperty;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.transaction.Transactional;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import javax.sql.DataSource;

@ApplicationScoped
@IfBuildProperty(name = "commercecore.hu010.candidate", stringValue = "true")
@Transactional(Transactional.TxType.MANDATORY)
class JdbcAttributeStore implements AttributeStore {
    private static final String DEFINITION = """
            SELECT attribute_id, code, data_type, name, description, unit_code, presentation_order,
                   public_visible, public_filter, status, version
            FROM public.hu010_r2_definition WHERE tenant_id=?
            """;
    private static final String OPTION = """
            SELECT option_id, label, presentation_order, status FROM public.hu010_r2_option
            WHERE tenant_id=? AND attribute_id=?
            """;
    private static final String ASSOCIATION = """
            SELECT association_id, category_id, required, recorded_at FROM public.hu010_r2_association
            WHERE tenant_id=? AND attribute_id=?
            """;
    private static final String VALUE = """
            SELECT v.value_id, v.unit_code_snapshot, v.unit_snapshot_known, v.recorded_at, v.text_value,
                   v.integer_value, v.decimal_value, v.boolean_value, v.date_value, v.single_option_id,
                   ARRAY(SELECT m.option_id FROM public.hu010_r2_current_option m
                         WHERE (m.tenant_id,m.value_id,m.attribute_id)=(v.tenant_id,v.value_id,v.attribute_id)
                         ORDER BY m.option_id) AS member_ids
            """;
    private static final String EFFECTIVE = """
            WITH RECURSIVE products AS (
                SELECT p.tenant_id, p.product_id, p.category_id, p.status FROM public.product p
                WHERE p.tenant_id=? AND p.structure_type<>'VARIANT' %s
            ), roots(tenant_id, product_id, category_id, primary_path) AS (
                SELECT tenant_id, product_id, category_id, true FROM products
                UNION ALL
                SELECT p.tenant_id, p.product_id, s.category_id, false
                FROM products p JOIN public.product_secondary_category s USING (tenant_id,product_id)
            ), paths(tenant_id, product_id, category_id, primary_path, seen) AS (
                SELECT tenant_id, product_id, category_id, primary_path, ARRAY[category_id] FROM roots
                UNION ALL
                SELECT x.tenant_id, x.product_id, c.parent_category_id, x.primary_path, x.seen || c.parent_category_id
                FROM paths x JOIN public.category c USING (tenant_id,category_id)
                WHERE c.parent_category_id IS NOT NULL AND NOT c.parent_category_id=ANY(x.seen)
            ), effective AS (
                SELECT x.tenant_id, x.product_id, a.attribute_id, bool_or(x.primary_path AND a.required) AS required
                FROM paths x JOIN public.category c USING (tenant_id,category_id)
                JOIN public.hu010_r2_association a USING (tenant_id,category_id)
                WHERE c.status<>'DELETED'
                GROUP BY x.tenant_id, x.product_id, a.attribute_id
            )
            """;

    private final DataSource source;
    private final ObjectMapper mapper;

    JdbcAttributeStore(DataSource source, ObjectMapper mapper) {
        this.source = source;
        this.mapper = mapper;
    }

    @Override public Optional<Definition> definition(UUID tenant, UUID id) {
        return first(read(DEFINITION + " AND attribute_id=?", JdbcAttributeStore::definition, tenant, id));
    }

    @Override public List<Definition> definitions(UUID tenant, int offset, int limit) {
        return read(DEFINITION + " AND status<>'DELETED' ORDER BY code OFFSET ? LIMIT ?",
                JdbcAttributeStore::definition, tenant, offset, limit);
    }

    @Override public Optional<Option> option(UUID tenant, UUID attribute, UUID option) {
        return first(read(OPTION + " AND option_id=?", JdbcAttributeStore::option, tenant, attribute, option));
    }

    @Override public List<Option> options(UUID tenant, UUID attribute, int offset, int limit) {
        return read(OPTION + " AND status<>'DELETED' ORDER BY presentation_order NULLS LAST, option_id OFFSET ? LIMIT ?",
                JdbcAttributeStore::option, tenant, attribute, offset, limit);
    }

    @Override public Optional<Association> association(UUID tenant, UUID attribute, UUID category) {
        return first(read(ASSOCIATION + " AND category_id=?", JdbcAttributeStore::association, tenant, attribute, category));
    }

    @Override public List<Association> associations(UUID tenant, UUID attribute, int offset, int limit) {
        return read(ASSOCIATION + " ORDER BY category_id OFFSET ? LIMIT ?",
                JdbcAttributeStore::association, tenant, attribute, offset, limit);
    }

    @Override public Optional<ProductScope> product(UUID tenant, UUID product) {
        return first(read("SELECT version, status, structure_type FROM public.product WHERE tenant_id=? AND product_id=?",
                row -> new ProductScope(row.getLong("version"), "ACTIVE".equals(row.getString("status")),
                        "ARCHIVED".equals(row.getString("status")), "VARIANT".equals(row.getString("structure_type"))),
                tenant, product));
    }

    @Override public List<Characteristic> characteristics(UUID tenant, UUID product) {
        return read(EFFECTIVE.formatted("AND p.product_id=?") + VALUE + """
                , e.attribute_id, d.code, d.name, d.unit_code, d.data_type, d.status,
                  (e.required AND d.status='ACTIVE') AS required,
                  coalesce((SELECT jsonb_agg(jsonb_build_object('id', o.option_id, 'label', o.label,
                                'order', o.presentation_order, 'status', o.status)
                                ORDER BY o.presentation_order NULLS LAST, o.option_id)
                            FROM public.hu010_r2_option o
                            WHERE (o.tenant_id,o.attribute_id)=(e.tenant_id,e.attribute_id) AND
                              ((d.status='ACTIVE' AND o.status='ACTIVE') OR o.option_id=v.single_option_id OR EXISTS (
                                SELECT 1 FROM public.hu010_r2_current_option m
                                WHERE (m.tenant_id,m.value_id,m.attribute_id,m.option_id)=
                                      (v.tenant_id,v.value_id,v.attribute_id,o.option_id)))), '[]'::jsonb) AS choices
                FROM effective e JOIN public.hu010_r2_definition d USING (tenant_id,attribute_id)
                LEFT JOIN public.hu010_r2_current_value v ON
                    (v.tenant_id,v.product_id,v.attribute_id)=(e.tenant_id,e.product_id,e.attribute_id)
                WHERE d.status<>'DELETED' ORDER BY d.code
                """, row -> new Characteristic(uuid(row, "attribute_id"), row.getString("code"), row.getString("name"),
                row.getString("unit_code"), type(row), Status.valueOf(row.getString("status")),
                row.getBoolean("required"), currentValue(row), choices(row)),
                tenant, product);
    }

    @Override public Optional<CurrentValue> current(UUID tenant, UUID product, UUID attribute) {
        return first(read(VALUE + """
                , v.data_type FROM public.hu010_r2_current_value v
                WHERE v.tenant_id=? AND v.product_id=? AND v.attribute_id=?
                """, JdbcAttributeStore::currentValue, tenant, product, attribute));
    }

    @Override public boolean hasIncompleteActiveRequirement(UUID tenant, UUID attribute) {
        return read(EFFECTIVE.formatted("AND p.status='ACTIVE'") + """
                SELECT EXISTS(SELECT 1 FROM effective e
                JOIN public.hu010_r2_definition d USING (tenant_id,attribute_id)
                LEFT JOIN public.hu010_r2_current_value v ON
                    (v.tenant_id,v.product_id,v.attribute_id)=(e.tenant_id,e.product_id,e.attribute_id)
                WHERE e.attribute_id=? AND e.required AND d.status='ACTIVE' AND v.value_id IS NULL)
                """, row -> row.getBoolean(1), tenant, attribute).getFirst();
    }

    @Override public boolean hasOrphanedLiveValue(UUID tenant, UUID attribute) {
        return read(EFFECTIVE.formatted("AND p.status<>'ARCHIVED'") + """
                SELECT EXISTS(SELECT 1 FROM products p
                JOIN public.hu010_r2_current_value v USING (tenant_id,product_id)
                LEFT JOIN effective e ON (e.tenant_id,e.product_id,e.attribute_id)=(v.tenant_id,v.product_id,v.attribute_id)
                WHERE v.attribute_id=? AND e.attribute_id IS NULL)
                """, row -> row.getBoolean(1), tenant, attribute).getFirst();
    }

    @Override public void createDefinition(UUID tenant, Definition definition) {
        Metadata m = definition.metadata();
        var id = write("SELECT public.hu010_create_definition(?,?,?,?,?,?,?,?,?,?)", row -> row.getObject(1, UUID.class),
                tenant, definition.id(), definition.code(), m.name(), m.description(), definition.type().name(),
                m.unit(), m.order(), false, false).getFirst();
        if (!definition.id().equals(id)) throw new IllegalStateException("Unexpected definition result");
    }

    @Override public long editDefinition(UUID tenant, Definition definition) {
        Metadata m = definition.metadata();
        return scalar("SELECT public.hu010_edit_definition(?,?,?,?,?,?,?,?,?,?)", tenant, definition.id(),
                definition.version(), m.name(), m.description(), m.unit(), m.order(), m.publicVisible(),
                m.publicFilter(), definition.status().name());
    }

    @Override public long writeOption(UUID tenant, UUID attribute, long version, Option option, boolean create) {
        return scalar("SELECT public.hu010_write_option(?,?,?,?,?,?,?,?)", tenant, attribute, version,
                option.id(), option.label(), option.order(), option.status().name(), create);
    }

    @Override public long writeAssociation(UUID tenant, UUID attribute, long version, UUID category, Boolean required) {
        return scalar("SELECT public.hu010_write_association(?,?,?,?,?)", tenant, attribute, version, category, required);
    }

    @Override public ValueResult writeValues(UUID tenant, UUID product, long version, List<Change> changes) {
        var payload = mapper.createArrayNode();
        for (Change change : changes) {
            var entry = payload.addObject().put("attributeId", change.attributeId().toString());
            switch (change.value()) {
                case null -> entry.putNull("scalar");
                case AttributeValue.Text value -> entry.put("scalar", value.value());
                case AttributeValue.IntegerValue value -> entry.put("scalar", Long.toString(value.value()));
                case AttributeValue.Decimal value -> entry.put("scalar", value.value().toPlainString());
                case AttributeValue.BooleanValue value -> entry.put("scalar", Boolean.toString(value.value()));
                case AttributeValue.Date value -> entry.put("scalar", value.value().toString());
                case AttributeValue.Single value -> entry.putArray("optionIds").add(value.value().toString());
                case AttributeValue.Multi value -> {
                    var ids = entry.putArray("optionIds");
                    value.value().stream().sorted().forEach(id -> ids.add(id.toString()));
                }
            }
        }
        long next = Math.addExact(version, 1);
        var revisions = write("SELECT version, attribute_id, revision_id FROM public.hu010_write_values(?,?,?,CAST(? AS jsonb))",
                row -> {
                    if (row.getLong("version") != next) throw new IllegalStateException("Unexpected product version");
                    return new Revision(uuid(row, "attribute_id"), uuid(row, "revision_id"));
                }, tenant, product, version, payload.toString());
        Map<UUID, Revision> byId = new HashMap<>();
        revisions.forEach(row -> byId.put(row.attributeId(), row));
        if (revisions.size() != changes.size() || byId.size() != revisions.size()
                || changes.stream().anyMatch(change -> !byId.containsKey(change.attributeId()))) {
            throw new IllegalStateException("Unexpected value revisions");
        }
        return new ValueResult(next, changes.stream().map(change -> byId.get(change.attributeId())).toList());
    }

    private long scalar(String sql, Object... params) {
        return write(sql, row -> row.getLong(1), params).getFirst();
    }

    private <T> List<T> read(String sql, Row<T> from, Object... params) {
        try {
            return query(sql, from, params);
        } catch (SQLException error) {
            throw new IllegalStateException("Attribute read failed");
        }
    }

    private <T> List<T> write(String sql, Row<T> from, Object... params) {
        try {
            return query(sql, from, params);
        } catch (SQLException error) {
            throw AttributeFailure.write(error);
        }
    }

    private <T> List<T> query(String sql, Row<T> from, Object... params) throws SQLException {
        try (var connection = source.getConnection(); var statement = connection.prepareStatement(sql)) {
            for (int i = 0; i < params.length; i++) statement.setObject(i + 1, params[i]);
            try (var rows = statement.executeQuery()) {
                var result = new ArrayList<T>();
                while (rows.next()) result.add(from.read(rows));
                return result;
            }
        }
    }

    private static Definition definition(ResultSet row) throws SQLException {
        return new Definition(uuid(row, "attribute_id"), row.getString("code"), type(row),
                new Metadata(row.getString("name"), row.getString("description"), row.getString("unit_code"),
                        row.getObject("presentation_order", Integer.class), row.getBoolean("public_visible"),
                        row.getBoolean("public_filter")), Status.valueOf(row.getString("status")), row.getLong("version"));
    }

    private static Option option(ResultSet row) throws SQLException {
        return new Option(uuid(row, "option_id"), row.getString("label"),
                row.getObject("presentation_order", Integer.class), Status.valueOf(row.getString("status")));
    }

    private static Association association(ResultSet row) throws SQLException {
        return new Association(uuid(row, "association_id"), uuid(row, "category_id"), row.getBoolean("required"),
                row.getObject("recorded_at", OffsetDateTime.class));
    }

    private static CurrentValue currentValue(ResultSet row) throws SQLException {
        UUID id = uuid(row, "value_id");
        if (id == null) return null;
        AttributeValue value = switch (type(row)) {
            case TEXT -> new AttributeValue.Text(row.getString("text_value"));
            case INTEGER -> new AttributeValue.IntegerValue(row.getLong("integer_value"));
            case DECIMAL -> new AttributeValue.Decimal(row.getBigDecimal("decimal_value"));
            case BOOLEAN -> new AttributeValue.BooleanValue(row.getBoolean("boolean_value"));
            case DATE -> new AttributeValue.Date(row.getObject("date_value", LocalDate.class));
            case SINGLE_SELECT -> new AttributeValue.Single(uuid(row, "single_option_id"));
            case MULTI_SELECT -> new AttributeValue.Multi(members(row));
        };
        return new CurrentValue(id, value, row.getString("unit_code_snapshot"), row.getBoolean("unit_snapshot_known"),
                row.getObject("recorded_at", OffsetDateTime.class));
    }

    private static Set<UUID> members(ResultSet row) throws SQLException {
        var array = row.getArray("member_ids");
        try {
            return Set.copyOf(Arrays.asList((UUID[]) array.getArray()));
        } finally {
            array.free();
        }
    }

    private List<Option> choices(ResultSet row) throws SQLException {
        try {
            return mapper.readerForListOf(Option.class).readValue(row.getString("choices"));
        } catch (com.fasterxml.jackson.core.JsonProcessingException error) {
            throw new SQLException("Invalid option projection");
        }
    }

    private static AttributeValue.Type type(ResultSet row) throws SQLException {
        return AttributeValue.Type.valueOf(row.getString("data_type"));
    }

    private static UUID uuid(ResultSet row, String label) throws SQLException {
        return row.getObject(label, UUID.class);
    }

    private static <T> Optional<T> first(List<T> list) {
        return list.isEmpty() ? Optional.empty() : Optional.of(list.getFirst());
    }

    @FunctionalInterface
    private interface Row<T> {
        T read(ResultSet row) throws SQLException;
    }
}

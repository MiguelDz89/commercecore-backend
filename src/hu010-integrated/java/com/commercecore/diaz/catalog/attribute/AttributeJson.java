package com.commercecore.diaz.catalog.attribute;

import static com.commercecore.diaz.catalog.attribute.Attributes.*;

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.ObjectReader;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.eclipse.microprofile.openapi.annotations.media.DiscriminatorMapping;
import org.eclipse.microprofile.openapi.annotations.media.Schema;

public final class AttributeJson {
    static final String INTEGER_PATTERN = "^-?[0-9]{1,19}$";
    static final String DECIMAL_PATTERN = "^-?[0-9]{1,12}(\\.[0-9]{1,6})?$";
    static final String DATE_PATTERN = "^[0-9]{4}-[0-9]{2}-[0-9]{2}$";
    private static final String UUID_PATTERN = "[a-fA-F0-9]{8}-[a-fA-F0-9]{4}-[a-fA-F0-9]{4}-[a-fA-F0-9]{4}-[a-fA-F0-9]{12}";
    private final ObjectReader reader;

    AttributeJson(ObjectMapper mapper) {
        reader = mapper.reader().with(JsonParser.Feature.STRICT_DUPLICATE_DETECTION)
                .with(DeserializationFeature.FAIL_ON_TRAILING_TOKENS);
    }

    JsonNode object(String body, String... fields) {
        try {
            if (body == null) throw invalid();
            return fields(reader.readTree(body), fields);
        } catch (JsonProcessingException error) {
            throw invalid();
        }
    }

    private static JsonNode fields(JsonNode body, String... fields) {
        if (body == null || !body.isObject()) throw invalid();
        Set<String> allowed = Set.of(fields);
        body.fieldNames().forEachRemaining(field -> {
            if (!allowed.contains(field)) throw invalid();
        });
        return body;
    }

    static ValueCommand valueCommand(JsonNode root) {
        JsonNode array = root.get("changes");
        if (array == null || !array.isArray() || array.isEmpty()) throw invalid();
        var entries = new ArrayList<Change>();
        for (JsonNode entry : array) {
            fields(entry, "attributeId", "type", "value");
            var type = AttributeValue.Type.valueOf(string(entry.get("type")));
            if (!entry.has("value")) throw invalid();
            entries.add(new Change(uuid(string(entry.get("attributeId"))), type, value(type, entry.get("value"))));
        }
        return new ValueCommand(version(root.get("expectedVersion")), List.copyOf(entries));
    }

    static AttributeValue value(AttributeValue.Type type, JsonNode raw) {
        if (raw.isNull()) return null;
        try {
            return switch (type) {
                case TEXT -> new AttributeValue.Text(string(raw));
                case INTEGER -> new AttributeValue.IntegerValue(Long.parseLong(matching(raw, INTEGER_PATTERN)));
                case DECIMAL -> new AttributeValue.Decimal(new BigDecimal(matching(raw, DECIMAL_PATTERN)));
                case BOOLEAN -> new AttributeValue.BooleanValue(bool(raw));
                case DATE -> new AttributeValue.Date(LocalDate.parse(matching(raw, DATE_PATTERN)));
                case SINGLE_SELECT -> new AttributeValue.Single(uuid(string(raw)));
                case MULTI_SELECT -> options(raw);
            };
        } catch (DateTimeParseException error) {
            throw invalid();
        }
    }

    private static AttributeValue options(JsonNode node) {
        if (!node.isArray()) throw invalid();
        if (node.isEmpty()) return null;
        var selected = new HashSet<UUID>();
        for (JsonNode item : node) {
            if (!selected.add(uuid(string(item)))) throw invalid();
        }
        return new AttributeValue.Multi(selected);
    }

    static String string(JsonNode node) {
        if (node == null || !node.isTextual()) throw invalid();
        return node.textValue();
    }

    private static String matching(JsonNode raw, String pattern) {
        String result = string(raw);
        if (!result.matches(pattern)) throw invalid();
        return result;
    }

    static boolean bool(JsonNode node) {
        if (node == null || !node.isBoolean()) throw invalid();
        return node.booleanValue();
    }

    static Integer order(JsonNode node) {
        if (node == null || node.isNull()) return null;
        if (!node.isIntegralNumber() || !node.canConvertToInt() || node.intValue() < 0) throw invalid();
        return node.intValue();
    }

    static String nullableString(JsonNode node) {
        return node == null || node.isNull() ? null : string(node);
    }

    static long version(JsonNode node) {
        if (node == null || !node.isIntegralNumber() || !node.canConvertToLong() || node.longValue() < 0) throw invalid();
        return node.longValue();
    }

    static long version(String version) {
        if (version == null || !version.matches("[0-9]{1,19}")) throw invalid();
        return Long.parseLong(version);
    }

    static UUID uuid(String id) {
        if (id == null || !id.matches(UUID_PATTERN)) throw invalid();
        return UUID.fromString(id);
    }

    static IllegalArgumentException invalid() { return new IllegalArgumentException("Invalid attribute request"); }

    static Current current(CurrentValue current) {
        if (current == null) return null;
        UUID id = current.revisionId();
        String type = current.value().type().name();
        String unit = current.unit();
        boolean known = current.unitKnown();
        OffsetDateTime at = current.recordedAt();
        return switch (current.value()) {
            case AttributeValue.Text value -> new TextCurrent(id, type, value.value(), unit, known, at);
            case AttributeValue.IntegerValue value -> new IntegerCurrent(id, type, Long.toString(value.value()), unit, known, at);
            case AttributeValue.Decimal value -> new DecimalCurrent(id, type, value.value().toPlainString(), unit, known, at);
            case AttributeValue.BooleanValue value -> new BooleanCurrent(id, type, value.value(), unit, known, at);
            case AttributeValue.Date value -> new DateCurrent(id, type, value.value().toString(), unit, known, at);
            case AttributeValue.Single value -> new SingleCurrent(id, type, value.value().toString(), unit, known, at);
            case AttributeValue.Multi value -> new MultiCurrent(id, type, value.value().stream().sorted().toList(), unit, known, at);
        };
    }

    record ValueCommand(long version, List<Change> changes) {}

    @Schema(oneOf = {TextCurrent.class, IntegerCurrent.class, DecimalCurrent.class, BooleanCurrent.class, DateCurrent.class,
            SingleCurrent.class, MultiCurrent.class}, discriminatorProperty = "type", discriminatorMapping = {
            @DiscriminatorMapping(value = "TEXT", schema = TextCurrent.class),
            @DiscriminatorMapping(value = "INTEGER", schema = IntegerCurrent.class),
            @DiscriminatorMapping(value = "DECIMAL", schema = DecimalCurrent.class),
            @DiscriminatorMapping(value = "BOOLEAN", schema = BooleanCurrent.class),
            @DiscriminatorMapping(value = "DATE", schema = DateCurrent.class),
            @DiscriminatorMapping(value = "SINGLE_SELECT", schema = SingleCurrent.class),
            @DiscriminatorMapping(value = "MULTI_SELECT", schema = MultiCurrent.class)
    })
    public interface Current {}

    @Schema(name = "Hu010TextCurrent", requiredProperties = {"revisionId", "type", "value", "unit", "unitKnown", "recordedAt"})
    public record TextCurrent(UUID revisionId, @Schema(enumeration = "TEXT") String type,
                              @Schema(maxLength = 2000) String value, @Schema(nullable = true) String unit,
                              boolean unitKnown, OffsetDateTime recordedAt) implements Current {}

    @Schema(name = "Hu010IntegerCurrent", requiredProperties = {"revisionId", "type", "value", "unit", "unitKnown", "recordedAt"})
    public record IntegerCurrent(UUID revisionId, @Schema(enumeration = "INTEGER") String type,
                              @Schema(pattern = INTEGER_PATTERN) String value, @Schema(nullable = true) String unit,
                              boolean unitKnown, OffsetDateTime recordedAt) implements Current {}

    @Schema(name = "Hu010DecimalCurrent", requiredProperties = {"revisionId", "type", "value", "unit", "unitKnown", "recordedAt"})
    public record DecimalCurrent(UUID revisionId, @Schema(enumeration = "DECIMAL") String type,
                              @Schema(pattern = DECIMAL_PATTERN) String value, @Schema(nullable = true) String unit,
                              boolean unitKnown, OffsetDateTime recordedAt) implements Current {}

    @Schema(name = "Hu010BooleanCurrent", requiredProperties = {"revisionId", "type", "value", "unit", "unitKnown", "recordedAt"})
    public record BooleanCurrent(UUID revisionId, @Schema(enumeration = "BOOLEAN") String type,
                              boolean value, @Schema(nullable = true) String unit,
                              boolean unitKnown, OffsetDateTime recordedAt) implements Current {}

    @Schema(name = "Hu010DateCurrent", requiredProperties = {"revisionId", "type", "value", "unit", "unitKnown", "recordedAt"})
    public record DateCurrent(UUID revisionId, @Schema(enumeration = "DATE") String type,
                              @Schema(format = "date", pattern = DATE_PATTERN) String value, @Schema(nullable = true) String unit,
                              boolean unitKnown, OffsetDateTime recordedAt) implements Current {}

    @Schema(name = "Hu010SingleCurrent", requiredProperties = {"revisionId", "type", "value", "unit", "unitKnown", "recordedAt"})
    public record SingleCurrent(UUID revisionId, @Schema(enumeration = "SINGLE_SELECT") String type,
                              @Schema(format = "uuid") String value, @Schema(nullable = true) String unit,
                              boolean unitKnown, OffsetDateTime recordedAt) implements Current {}

    @Schema(name = "Hu010MultiCurrent", requiredProperties = {"revisionId", "type", "value", "unit", "unitKnown", "recordedAt"})
    public record MultiCurrent(UUID revisionId, @Schema(enumeration = "MULTI_SELECT") String type,
                              @Schema(uniqueItems = true, minItems = 1) List<UUID> value, @Schema(nullable = true) String unit,
                              boolean unitKnown, OffsetDateTime recordedAt) implements Current {}

    @Schema(requiredProperties = {"expectedVersion", "changes"}, additionalProperties = Schema.False.class)
    public record ValueRequest(@Schema(minimum = "0") long expectedVersion,
                               @Schema(minItems = 1) List<ValueChange> changes) {}

    @Schema(oneOf = {TextChange.class, IntegerChange.class, DecimalChange.class, BooleanChange.class,
            DateChange.class, SingleChange.class, MultiChange.class}, discriminatorProperty = "type", discriminatorMapping = {
            @DiscriminatorMapping(value = "TEXT", schema = TextChange.class),
            @DiscriminatorMapping(value = "INTEGER", schema = IntegerChange.class),
            @DiscriminatorMapping(value = "DECIMAL", schema = DecimalChange.class),
            @DiscriminatorMapping(value = "BOOLEAN", schema = BooleanChange.class),
            @DiscriminatorMapping(value = "DATE", schema = DateChange.class),
            @DiscriminatorMapping(value = "SINGLE_SELECT", schema = SingleChange.class),
            @DiscriminatorMapping(value = "MULTI_SELECT", schema = MultiChange.class)
    },
            description = "Un atributo ausente de changes conserva su valor. value nulo retira su valor.")
    public interface ValueChange {}

    @Schema(name = "Hu010TextChange", requiredProperties = {"attributeId", "type", "value"},
            additionalProperties = Schema.False.class)
    public record TextChange(UUID attributeId, @Schema(enumeration = "TEXT") String type,
                              @Schema(nullable = true, maxLength = 2000) String value) {}

    @Schema(name = "Hu010IntegerChange", requiredProperties = {"attributeId", "type", "value"},
            additionalProperties = Schema.False.class)
    public record IntegerChange(UUID attributeId, @Schema(enumeration = "INTEGER") String type,
                              @Schema(nullable = true, pattern = INTEGER_PATTERN, description = "Entero entre -9223372036854775808 y 9223372036854775807.") String value) {}

    @Schema(name = "Hu010DecimalChange", requiredProperties = {"attributeId", "type", "value"},
            additionalProperties = Schema.False.class)
    public record DecimalChange(UUID attributeId, @Schema(enumeration = "DECIMAL") String type,
                              @Schema(nullable = true, pattern = DECIMAL_PATTERN) String value) {}

    @Schema(name = "Hu010BooleanChange", requiredProperties = {"attributeId", "type", "value"},
            additionalProperties = Schema.False.class)
    public record BooleanChange(UUID attributeId, @Schema(enumeration = "BOOLEAN") String type,
                              @Schema(nullable = true) Boolean value) {}

    @Schema(name = "Hu010DateChange", requiredProperties = {"attributeId", "type", "value"},
            additionalProperties = Schema.False.class)
    public record DateChange(UUID attributeId, @Schema(enumeration = "DATE") String type,
                              @Schema(nullable = true, format = "date", pattern = DATE_PATTERN) String value) {}

    @Schema(name = "Hu010SingleChange", requiredProperties = {"attributeId", "type", "value"},
            additionalProperties = Schema.False.class)
    public record SingleChange(UUID attributeId, @Schema(enumeration = "SINGLE_SELECT") String type,
                              @Schema(nullable = true, format = "uuid") String value) {}

    @Schema(name = "Hu010MultiChange", requiredProperties = {"attributeId", "type", "value"},
            additionalProperties = Schema.False.class)
    public record MultiChange(UUID attributeId, @Schema(enumeration = "MULTI_SELECT") String type,
                              @Schema(nullable = true, uniqueItems = true, description = "Un arreglo vacío retira el valor.") List<UUID> value) {}
}

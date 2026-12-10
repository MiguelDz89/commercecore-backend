package com.commercecore.diaz.catalog.attribute;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

final class Attributes {
    private Attributes() {}

    enum Status { ACTIVE, INACTIVE, DELETED }

    record Definition(UUID id, String code, AttributeValue.Type type, Metadata metadata,
                      Status status, long version) {}

    record Metadata(String name, String description, String unit, Integer order,
                    boolean publicVisible, boolean publicFilter) {
        Metadata {
            requiredText(name, 140);
            if ((description != null && description.indexOf(0) >= 0)
                    || (unit != null && !unit.matches("[A-Z][A-Z0-9_]{0,31}"))
                    || (order != null && order < 0) || (publicFilter && !publicVisible)) {
                throw new IllegalArgumentException("Invalid attribute metadata");
            }
        }

        void validateType(AttributeValue.Type type) {
            if (unit != null && type != AttributeValue.Type.INTEGER && type != AttributeValue.Type.DECIMAL) {
                throw new IllegalArgumentException("Unit requires a numeric attribute");
            }
        }
    }

    record Option(UUID id, String label, Integer order, Status status) {
        Option {
            if (label != null) label = label.strip();
            requiredText(label, 140);
            if (order != null && order < 0) throw new IllegalArgumentException("Invalid option order");
        }
    }

    record Association(UUID id, UUID categoryId, boolean required, OffsetDateTime recordedAt) {}

    record ProductScope(long version, boolean active, boolean archived, boolean variant) {}

    record CurrentValue(UUID revisionId, AttributeValue value, String unit, boolean unitKnown,
                        OffsetDateTime recordedAt) {}

    record Characteristic(UUID attributeId, String code, String name, String unit, AttributeValue.Type type,
                          Status status, boolean required, CurrentValue current, List<Option> options) {
        Characteristic { options = List.copyOf(options); }
    }

    record Change(UUID attributeId, AttributeValue.Type type, AttributeValue value) {
        Change {
            if (attributeId == null || type == null || (value != null && type != value.type())) {
                throw new IllegalArgumentException("Invalid value change");
            }
        }
    }

    record ValueResult(long version, List<Revision> revisions) {
        ValueResult { revisions = List.copyOf(revisions); }
    }

    record Revision(UUID attributeId, UUID revisionId) {}

    record Mutation<T>(T result, long version, UUID correlationId) {}

    record Field<T>(T value) {
        static <T> T merge(Field<T> change, T previous) {
            return change == null ? previous : change.value();
        }
    }

    record MetadataPatch(Field<String> name, Field<String> description, Field<String> unit,
                         Field<Integer> order, Field<Boolean> publicVisible, Field<Boolean> publicFilter) {
        Metadata merge(Metadata previous) {
            return new Metadata(Field.merge(name, previous.name()), Field.merge(description, previous.description()),
                    Field.merge(unit, previous.unit()), Field.merge(order, previous.order()),
                    Field.merge(publicVisible, previous.publicVisible()), Field.merge(publicFilter, previous.publicFilter()));
        }
    }

    static void requiredText(String value, int length) {
        if (value == null || value.isBlank() || value.indexOf(0) >= 0
                || value.codePointCount(0, value.length()) > length) {
            throw new IllegalArgumentException("Invalid attribute text");
        }
    }
}

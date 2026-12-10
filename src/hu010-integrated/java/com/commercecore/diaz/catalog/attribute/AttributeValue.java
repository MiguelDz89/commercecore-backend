package com.commercecore.diaz.catalog.attribute;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

sealed interface AttributeValue {
    enum Type { TEXT, INTEGER, DECIMAL, BOOLEAN, DATE, SINGLE_SELECT, MULTI_SELECT }

    Type type();

    record Text(String value) implements AttributeValue {
        public Text {
            if (value == null || value.isBlank() || value.indexOf(0) >= 0
                    || value.codePointCount(0, value.length()) > 2000) {
                throw new IllegalArgumentException("Invalid attribute text");
            }
        }
        public Type type() { return Type.TEXT; }
    }

    record IntegerValue(long value) implements AttributeValue {
        public Type type() { return Type.INTEGER; }
    }

    record Decimal(BigDecimal value) implements AttributeValue {
        public Decimal {
            Objects.requireNonNull(value);
            if (value.scale() > 6 || (long) value.precision() - value.scale() > 12) {
                throw new IllegalArgumentException("Invalid attribute decimal");
            }
        }
        public Type type() { return Type.DECIMAL; }
    }

    record BooleanValue(boolean value) implements AttributeValue {
        public Type type() { return Type.BOOLEAN; }
    }

    record Date(LocalDate value) implements AttributeValue {
        public Date {
            Objects.requireNonNull(value);
            if (value.getYear() < 1 || value.getYear() > 9999) {
                throw new IllegalArgumentException("Invalid attribute date");
            }
        }
        public Type type() { return Type.DATE; }
    }

    record Single(UUID value) implements AttributeValue {
        public Single { Objects.requireNonNull(value); }
        public Type type() { return Type.SINGLE_SELECT; }
    }

    record Multi(Set<UUID> value) implements AttributeValue {
        public Multi {
            value = Set.copyOf(value);
            if (value.isEmpty()) throw new IllegalArgumentException("Empty selection is a withdrawal");
        }
        public Type type() { return Type.MULTI_SELECT; }
    }
}

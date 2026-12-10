package com.commercecore.diaz.catalog.attribute;

import static com.commercecore.diaz.catalog.attribute.AttributeFailure.Kind.*;
import static org.junit.jupiter.api.Assertions.*;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.postgresql.util.PSQLException;
import org.postgresql.util.ServerErrorMessage;

class AttributeContractTest {
    @Test void domainUsesExactValuesAndImmutableSet() {
        assertEquals(Long.MIN_VALUE, new AttributeValue.IntegerValue(Long.MIN_VALUE).value());
        assertEquals(Long.MAX_VALUE, new AttributeValue.IntegerValue(Long.MAX_VALUE).value());
        assertEquals(new BigDecimal("999999999999.999999"),
                new AttributeValue.Decimal(new BigDecimal("999999999999.999999")).value());
        assertThrows(IllegalArgumentException.class,
                () -> new AttributeValue.Decimal(new BigDecimal("1000000000000")));
        assertThrows(IllegalArgumentException.class,
                () -> new AttributeValue.Decimal(new BigDecimal("0.0000000")));
        assertEquals(LocalDate.of(2024, 2, 29), new AttributeValue.Date(LocalDate.of(2024, 2, 29)).value());
        assertDoesNotThrow(() -> new AttributeValue.Text("😀".repeat(2000)));
        assertThrows(IllegalArgumentException.class, () -> new AttributeValue.Text("😀".repeat(2001)));
        UUID id = UUID.randomUUID();
        var ids = new HashSet<>(Set.of(id));
        var value = new AttributeValue.Multi(ids);
        ids.clear();
        assertEquals(Set.of(id), value.value());
        assertThrows(IllegalArgumentException.class, () -> new AttributeValue.Multi(Set.of()));
    }

    @Test void missingChangeIsDistinctFromExplicitWithdrawal() {
        var json = new AttributeJson(new ObjectMapper());
        UUID id = UUID.randomUUID();
        var changes = AttributeJson.valueCommand(json.object("""
                {"expectedVersion":5,"changes":[{"attributeId":"%s","type":"BOOLEAN","value":null}]}
                """.formatted(id), "expectedVersion", "changes"));
        assertEquals(5, changes.version());
        assertEquals(id, changes.changes().getFirst().attributeId());
        assertNull(changes.changes().getFirst().value());
        assertThrows(IllegalArgumentException.class, () -> AttributeJson.valueCommand(json.object("""
                {"expectedVersion":5,"changes":[{"attributeId":"%s","type":"BOOLEAN"}]}
                """.formatted(id), "expectedVersion", "changes")));
        assertThrows(IllegalArgumentException.class,
                () -> json.object("{\"expectedVersion\":1,\"expectedVersion\":2,\"changes\":[]}", "expectedVersion", "changes"));
    }

    @Test void jdbcOnlyClassifiesAllowlistedDiagnosticsAndNeverUsesServerMessages() {
        assertEquals(MISSING, AttributeFailure.write(pg("CC101", "OPTION_MISSING", null)).kind());
        assertEquals(CONFLICT, AttributeFailure.write(pg("CC102", "PRODUCT_VERSION", null)).kind());
        assertEquals(CONFLICT, AttributeFailure.write(pg("CC103", "DEFINITION_INACTIVE", null)).kind());
        assertEquals(CONFLICT, AttributeFailure.write(pg("CC104", "OPTION_HISTORY", null)).kind());
        assertEquals(CONFLICT, AttributeFailure.write(pg("CC105", "SELECTION_OPTION_INACTIVE", null)).kind());
        assertEquals(CONFLICT, AttributeFailure.write(pg("CC106", "PRODUCT_CAS", null)).kind());
        assertEquals(CONFLICT, AttributeFailure.write(pg("23505", null, "uq_hu010_option_label")).kind());
        assertEquals(CONFLICT, AttributeFailure.write(pg("23503", null, "category_attribute_tenant_id_category_id_fkey")).kind());
        assertEquals(INVALID, AttributeFailure.write(pg("22023", "DUPLICATE_OPTION", null)).kind());
        assertEquals(CONFLICT, AttributeFailure.write(pg("55P03", null, null)).kind());
        for (SQLException unrecognized : Set.of(pg("CC101", "PRODUCT_VERSION", null),
                pg("CC102", null, null), pg("23505", null, "another_constraint"), pg("23503", null, "another_constraint"),
                pg("22023", "UNKNOWN_DETAIL", null), new SQLException("OPTION_MISSING", "CC101"),
                new SQLException("Unexpected", "P0001"))) {
            var failure = AttributeFailure.write(unrecognized);
            assertEquals(TECHNICAL, failure.kind());
            assertNull(failure.getMessage());
            assertNull(failure.getCause());
        }
    }

    private static PSQLException pg(String state, String detail, String constraint) {
        String server = "SERROR\0C" + state + "\0MBackend diagnostic\0"
                + (detail == null ? "" : "D" + detail + "\0")
                + (constraint == null ? "" : "n" + constraint + "\0") + "\0";
        return new PSQLException(new ServerErrorMessage(server));
    }
}

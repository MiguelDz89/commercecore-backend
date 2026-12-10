package com.commercecore.diaz.catalog.application;

import org.junit.jupiter.api.Test;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class SimpleProductSearchQueryTest {
    @Test
    void normalizesTermsWithoutTreatingPunctuationAsSyntax() {
        var query = SimpleProductSearchQuery.parse(Map.of("q", List.of("  Cafe\u0301_%/ "), "brand", List.of(" \u2003Marca Á "),
                "categoryId", List.of("5301d274-adef-45a8-85a7-c9ca0864e136")));
        assertEquals("Café_%/", query.text());
        assertEquals("Marca Á", query.brand());
        assertEquals("5301d274-adef-45a8-85a7-c9ca0864e136",query.categoryId().toString());
        assertEquals(20, query.limit());
        assertEquals(0, query.offset());
        assertEquals(SimpleProductSearchQuery.Sort.NAME, query.sort());
        assertEquals(SimpleProductSearchQuery.Direction.ASC, query.direction());
        assertNull(SimpleProductSearchQuery.parse(Map.of("q",List.of("  "))).text());
        assertEquals(160,SimpleProductSearchQuery.parse(Map.of("q",List.of("😀".repeat(160)))).text().codePointCount(0,320));
    }

    @Test
    void rejectsMalformedParametersAndOverflow() {
        for (var parameters : List.of(
                Map.of("unknown",List.of("1")), Map.of("limit",List.of("20","50")), Map.of("limit",List.of("21")),
                Map.of("offset",List.of("2147483648")), Map.of("offset",List.of("-1")),
                Map.of("q",List.of("x\u0000")), Map.of("q",List.of("😀".repeat(161))), Map.of("brand",List.of("  ")),
                Map.of("q",List.of("x\n")), Map.of("categoryId",List.of("1-1-1-1-1")),
                Map.of("status",List.of("draft")), Map.of("sort",List.of("price")), Map.of("direction",List.of("DESC")))) {
            assertThrows(IllegalArgumentException.class, () -> SimpleProductSearchQuery.parse(parameters));
        }
    }

    @Test
    void rejectsMissingOffsetsAndInvertedWindows() {
        var query = SimpleProductSearchQuery.parse(Map.of("updatedFrom",List.of("2026-12-02T05:13:00.123456-05:00"),
                "updatedBefore",List.of("2026-12-02T10:13:01Z")));
        assertEquals("2026-12-02T10:13:00.123456Z",query.updatedFrom().toString());
        for (var parameters : List.of(
                Map.of("createdBefore",List.of("2026-12-02T10:13:01")),
                Map.of("createdBefore",List.of("2026-12-02T10:13:01.1234560Z")),
                Map.of("createdFrom",List.of("2026-12-02T10:14:00Z"),"createdBefore",List.of("2026-12-02T10:13:00Z")),
                Map.of("updatedFrom",List.of("2026-12-02T10:13:00Z"),"updatedBefore",List.of("2026-12-02T05:13:00-05:00")))) {
            assertThrows(IllegalArgumentException.class, () -> SimpleProductSearchQuery.parse(parameters));
        }
    }
}

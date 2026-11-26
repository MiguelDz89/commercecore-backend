package com.commercecore.diaz.catalog.domain;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;

import static com.commercecore.diaz.catalog.domain.TypedExchangeRate.normalize;
import static org.junit.jupiter.api.Assertions.*;

class TypedExchangeRateTest {
    @Test
    void normalizesHalfUpAndReturnsTheExactDatabaseScale() {
        assertEquals(new BigDecimal("1.234567"), normalize(new BigDecimal("1.2345674")));
        assertEquals(new BigDecimal("1.234568"), normalize(new BigDecimal("1.2345675")));
        assertEquals(new BigDecimal("0.000001"), normalize(new BigDecimal("0.0000005")));
        assertEquals(new BigDecimal("999999999999.999999"), normalize(new BigDecimal("999999999999.9999994")));
        assertEquals(new BigDecimal("999999999999.999999"), normalize(new BigDecimal("999999999999.999999")));
        assertEquals(new BigDecimal("12.000000"), normalize(new BigDecimal("12")));
    }

    @Test
    void rejectsNonpositiveUnderflowAndOverflowIncludingAfterRounding() {
        assertThrows(IllegalArgumentException.class, () -> normalize(null));
        for (String invalid : List.of("-0.000001", "0", "0.00000049999", "1000000000000", "999999999999.9999995")) {
            assertThrows(IllegalArgumentException.class, () -> normalize(new BigDecimal(invalid)), invalid);
        }
    }

    @Test
    void requiresAnExplicitTypeDateAndTwoRecognizedCurrencies() {
        var date = LocalDate.of(2026, 11, 24);
        for (var type : TypedExchangeRate.Type.values()) {
            assertEquals(type, new TypedExchangeRate.Key(date, "USD", "PEN", type).type());
        }
        var buy = TypedExchangeRate.Type.BUY;
        assertThrows(IllegalArgumentException.class, () -> TypedExchangeRate.Type.valueOf("MIDDLE"));
        assertThrows(IllegalArgumentException.class, () -> new TypedExchangeRate.Key(date, "USD", "PEN", null));
        assertThrows(IllegalArgumentException.class, () -> new TypedExchangeRate.Key(null, "USD", "PEN", buy));
        assertThrows(IllegalArgumentException.class, () -> new TypedExchangeRate.Key(date, "PEN", "PEN", buy));
        assertThrows(IllegalArgumentException.class, () -> new TypedExchangeRate.Key(date, "usd", "PEN", buy));
        assertThrows(IllegalArgumentException.class, () -> new TypedExchangeRate.Key(date, "ZZZ", "PEN", buy));
    }
}

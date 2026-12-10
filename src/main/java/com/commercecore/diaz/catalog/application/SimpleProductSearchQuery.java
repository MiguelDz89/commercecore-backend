package com.commercecore.diaz.catalog.application;

import com.commercecore.diaz.catalog.domain.Product;

import java.text.Normalizer;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;

public record SimpleProductSearchQuery(String text, UUID categoryId, String brand, Product.Status status,
                                       OffsetDateTime createdFrom, OffsetDateTime createdBefore,
                                       OffsetDateTime updatedFrom, OffsetDateTime updatedBefore,
                                       Sort sort, Direction direction, int offset, int limit) {
    public enum Sort { SKU, NAME, CATEGORY, UPDATED_AT }
    public enum Direction { ASC, DESC }

    private static final Set<String> PARAMETERS = Set.of("q", "categoryId", "brand", "status",
            "createdFrom", "createdBefore", "updatedFrom", "updatedBefore", "sort", "direction", "offset", "limit");
    private static final Pattern UUID_TEXT = Pattern.compile("[0-9a-fA-F]{8}(?:-[0-9a-fA-F]{4}){3}-[0-9a-fA-F]{12}");
    private static final Pattern OFFSET_DATE_TIME = Pattern.compile(
            "[0-9]{4}-[0-9]{2}-[0-9]{2}T[0-9]{2}:[0-9]{2}(?::[0-9]{2}(?:[.][0-9]{1,6})?)?(?:Z|[+-][0-9]{2}:[0-9]{2})");

    public static SimpleProductSearchQuery parse(Map<String, ? extends List<String>> input) {
        if (input.entrySet().stream().anyMatch(entry -> !PARAMETERS.contains(entry.getKey()) || entry.getValue().size() != 1)) {
            throw invalid();
        }
        String status = value(input, "status", null);
        String category = value(input, "categoryId", null);
        var createdFrom = instant(input, "createdFrom");
        var createdBefore = instant(input, "createdBefore");
        var updatedFrom = instant(input, "updatedFrom");
        var updatedBefore = instant(input, "updatedBefore");
        if (invalidWindow(createdFrom, createdBefore) || invalidWindow(updatedFrom, updatedBefore)) throw invalid();

        var sort = switch (value(input, "sort", "name")) {
            case "sku" -> Sort.SKU;
            case "name" -> Sort.NAME;
            case "category" -> Sort.CATEGORY;
            case "updatedAt" -> Sort.UPDATED_AT;
            default -> throw invalid();
        };
        var direction = switch (value(input, "direction", "asc")) {
            case "asc" -> Direction.ASC;
            case "desc" -> Direction.DESC;
            default -> throw invalid();
        };
        var limit = number(value(input, "limit", "20"));
        if (!Set.of(20, 50, 100).contains(limit)) throw invalid();
        return new SimpleProductSearchQuery(normalized(value(input, "q", null), true),
                category == null ? null : uuid(category), normalized(value(input, "brand", null), false),
                status == null ? null : Product.Status.valueOf(status), createdFrom, createdBefore, updatedFrom,
                updatedBefore, sort, direction, number(value(input, "offset", "0")), limit);
    }

    public static UUID uuid(String value) {
        if (!UUID_TEXT.matcher(value).matches()) throw invalid();
        return UUID.fromString(value);
    }

    private static String value(Map<String, ? extends List<String>> input, String parameter, String fallback) {
        var values = input.get(parameter);
        return values == null ? fallback : values.getFirst();
    }

    private static int number(String value) {
        if (!value.matches("[0-9]{1,10}")) throw invalid();
        return Integer.parseInt(value);
    }

    private static OffsetDateTime instant(Map<String, ? extends List<String>> input, String parameter) {
        var value = value(input, parameter, null);
        if (value == null) return null;
        if (!OFFSET_DATE_TIME.matcher(value).matches()) throw invalid();
        try {
            var utc = OffsetDateTime.parse(value).withOffsetSameInstant(ZoneOffset.UTC);
            if (utc.getYear() < 1 || utc.getYear() > 9999) throw invalid();
            return utc;
        } catch (DateTimeParseException error) {
            throw invalid();
        }
    }

    private static boolean invalidWindow(OffsetDateTime start, OffsetDateTime end) {
        return start != null && end != null && !start.isBefore(end);
    }

    private static String normalized(String value, boolean blankMeansAbsent) {
        if (value == null) return null;
        if (value.codePoints().anyMatch(cp -> Character.isISOControl(cp)
                || (cp >= Character.MIN_SURROGATE && cp <= Character.MAX_SURROGATE))) throw invalid();
        var text = Normalizer.normalize(value.strip(), Normalizer.Form.NFC);
        if (text.isEmpty()) {
            if (blankMeansAbsent) return null;
            throw invalid();
        }
        if (text.codePointCount(0, text.length()) > 160) throw invalid();
        return text;
    }

    private static IllegalArgumentException invalid() {
        return new IllegalArgumentException("Invalid product search parameters");
    }
}

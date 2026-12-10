package com.commercecore.diaz.catalog.attribute;

import java.sql.SQLException;
import java.util.Map;
import java.util.Set;
import org.postgresql.util.PSQLException;

final class AttributeFailure extends RuntimeException {
    enum Kind { MISSING, CONFLICT, INVALID, TECHNICAL }
    private final Kind kind;
    private static final Map<String, Set<String>> DETAIL = Map.of(
            "CC101", Set.of("DEFINITION_MISSING", "OPTION_MISSING", "ASSOCIATION_MISSING",
                    "PRODUCT_MISSING", "VALUE_MISSING"),
            "CC102", Set.of("DEFINITION_VERSION", "PRODUCT_VERSION"),
            "CC103", Set.of("DEFINITION_DELETED", "OPTION_DELETED", "CATEGORY_DELETED",
                    "PRODUCT_ARCHIVED", "PRODUCT_VARIANT", "DEFINITION_INACTIVE"),
            "CC104", Set.of("UNIT_HISTORY", "DEFINITION_LIVE_REFERENCES", "OPTION_HISTORY"),
            "CC105", Set.of("SELECTION_OPTION_MISSING", "SELECTION_OPTION_DELETED",
                    "SELECTION_OPTION_INACTIVE"),
            "CC106", Set.of("DEFINITION_CAS", "OPTION_WRITE", "PRODUCT_CAS"));
    private static final Set<String> SHAPE_DETAILS = Set.of("EMPTY_CHANGES", "CHANGE_SHAPE",
            "DUPLICATE_ATTRIBUTE", "OPTION_SHAPE", "VALUE_SHAPE", "DUPLICATE_OPTION");

    private AttributeFailure(Kind kind) { this.kind = kind; }

    Kind kind() { return kind; }

    static AttributeFailure missing() { return new AttributeFailure(Kind.MISSING); }
    static AttributeFailure conflict() { return new AttributeFailure(Kind.CONFLICT); }

    static AttributeFailure write(SQLException error) {
        String state = error.getSQLState();
        var diag = error instanceof PSQLException pg ? pg.getServerErrorMessage() : null;
        String detail = diag == null ? "" : java.util.Objects.toString(diag.getDetail(), "");
        String constraint = diag == null ? "" : java.util.Objects.toString(diag.getConstraint(), "");
        if (state != null && DETAIL.getOrDefault(state, Set.of()).contains(detail)) {
            return "CC101".equals(state) ? missing() : conflict();
        }
        if ("55P03".equals(state)) return conflict();
        if (("23505".equals(state) && Set.of("attribute_definition_tenant_id_code_key",
                "uq_hu010_option_label").contains(constraint))
                || ("23503".equals(state) && "category_attribute_tenant_id_category_id_fkey".equals(constraint))) {
            return conflict();
        }
        if ("22023".equals(state) && SHAPE_DETAILS.contains(detail)) return new AttributeFailure(Kind.INVALID);
        return new AttributeFailure(Kind.TECHNICAL);
    }
}

package com.commercecore.diaz.catalog.infrastructure.persistence;

import com.commercecore.diaz.catalog.application.SimpleProductSearchPage.Item;
import com.commercecore.diaz.catalog.application.SimpleProductSearchQuery;
import com.commercecore.diaz.catalog.application.port.SimpleProductSearchStore;
import com.commercecore.diaz.catalog.domain.Product;
import jakarta.enterprise.context.ApplicationScoped;

import javax.sql.DataSource;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;

@ApplicationScoped
public class JdbcSimpleProductSearchStore implements SimpleProductSearchStore {
    private static final String QUERY = """
            WITH RECURSIVE args AS (
                SELECT ?::uuid AS tenant, ?::uuid AS category_id, %s AS needle, %s AS brand,
                       ?::text AS state, ?::timestamptz AS created_from, ?::timestamptz AS created_before,
                       ?::timestamptz AS updated_from, ?::timestamptz AS updated_before
            ), rooted(id, depth) AS (
                SELECT c.category_id, 1
                FROM category c JOIN args a ON a.tenant = c.tenant_id
                WHERE c.parent_category_id IS NULL
                UNION ALL
                SELECT c.category_id, r.depth + 1
                FROM rooted r JOIN category c ON c.parent_category_id = r.id
                JOIN args a ON a.tenant = c.tenant_id
                WHERE r.depth < 3
            ), hierarchy AS (
                SELECT EXISTS (
                    SELECT 1 FROM category c JOIN args a ON a.tenant = c.tenant_id
                    WHERE NOT EXISTS (SELECT 1 FROM rooted r WHERE r.id = c.category_id)
                ) AS broken
            ), selected(id, depth) AS (
                SELECT r.id, r.depth FROM rooted r JOIN args a ON a.category_id = r.id
                UNION ALL
                SELECT c.category_id, s.depth + 1
                FROM selected s JOIN category c ON c.parent_category_id = s.id
                JOIN args a ON a.tenant = c.tenant_id
                WHERE s.depth < 3
            ), page AS (
                SELECT p.tenant_id, p.product_id, p.sku, p.name, p.brand, p.status,
                       p.category_id, c.name AS category_name, p.created_at, p.updated_at, p.version,
                       %s AS sort_key
                FROM product p
                JOIN args a ON a.tenant = p.tenant_id
                JOIN category c ON c.tenant_id = p.tenant_id AND c.category_id = p.category_id
                CROSS JOIN hierarchy h
                WHERE NOT h.broken
                  AND p.structure_type = 'SIMPLE'
                  AND ((a.state IS NULL AND p.status <> 'ARCHIVED') OR p.status = a.state)
                  AND (a.needle IS NULL OR strpos(%s, a.needle) > 0 OR strpos(%s, a.needle) > 0
                       OR strpos(%s, a.needle) > 0 OR strpos(%s, a.needle) > 0)
                  AND (a.brand IS NULL OR %s = a.brand)
                  AND (a.created_from IS NULL OR p.created_at >= a.created_from)
                  AND (a.created_before IS NULL OR p.created_at < a.created_before)
                  AND (a.updated_from IS NULL OR p.updated_at >= a.updated_from)
                  AND (a.updated_before IS NULL OR p.updated_at < a.updated_before)
                  AND (a.category_id IS NULL
                       OR EXISTS (SELECT 1 FROM selected s WHERE s.id = p.category_id)
                       OR EXISTS (
                           SELECT 1 FROM product_secondary_category sc JOIN selected s ON s.id = sc.category_id
                           WHERE sc.tenant_id = p.tenant_id AND sc.product_id = p.product_id
                       ))
                ORDER BY sort_key %s NULLS LAST, p.product_id ASC
                LIMIT ? OFFSET ?
            ), secondary AS (
                SELECT s.tenant_id, s.product_id, array_agg(s.category_id ORDER BY s.category_id) AS ids
                FROM page p JOIN product_secondary_category s
                  ON s.tenant_id = p.tenant_id AND s.product_id = p.product_id
                GROUP BY s.tenant_id, s.product_id
            )
            SELECT h.broken, p.*, s.ids
            FROM hierarchy h LEFT JOIN page p ON NOT h.broken
            LEFT JOIN secondary s ON s.tenant_id = p.tenant_id AND s.product_id = p.product_id
            ORDER BY p.sort_key %s NULLS LAST, p.product_id ASC
            """;

    private final DataSource dataSource;

    public JdbcSimpleProductSearchStore(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    @Override
    public List<Item> findPage(UUID tenantId, SimpleProductSearchQuery query) {
        try (var connection = dataSource.getConnection();
             var statement = connection.prepareStatement(pageSql(query))) {
            bindPage(statement, tenantId, query);
            try (var rows = statement.executeQuery()) {
                List<Item> items = new ArrayList<>();
                while (rows.next()) {
                    if (rows.getBoolean("broken")) throw new IllegalStateException("Inconsistent category hierarchy");
                    UUID id = rows.getObject("product_id", UUID.class);
                    if (id != null) items.add(readItem(rows, id));
                }
                return items;
            }
        } catch (SQLException error) {
            throw new IllegalStateException("Unable to read simple products", error);
        }
    }

    static String pageSql(SimpleProductSearchQuery query) {
        var order = switch (query.sort()) {
            case SKU -> fold("p.sku");
            case NAME -> fold("p.name");
            case CATEGORY -> fold("c.name");
            case UPDATED_AT -> "p.updated_at";
        };
        String direction = query.direction().name();
        // Only internal constant expressions vary; all inputs and limits are bound.
        return QUERY.formatted(fold("?::text"), fold("?::text"), order,
                fold("p.sku"), fold("p.name"), fold("p.brand"), fold("p.description"), fold("p.brand"),
                direction, direction);
    }

    static void bindPage(java.sql.PreparedStatement statement, UUID tenantId, SimpleProductSearchQuery query)
            throws SQLException {
        statement.setObject(1, tenantId);
        statement.setObject(2, query.categoryId());
        statement.setString(3, query.text());
        statement.setString(4, query.brand());
        statement.setString(5, query.status() == null ? null : query.status().name());
        statement.setObject(6, query.createdFrom());
        statement.setObject(7, query.createdBefore());
        statement.setObject(8, query.updatedFrom());
        statement.setObject(9, query.updatedBefore());
        statement.setInt(10, query.limit() + 1);
        statement.setInt(11, query.offset());
    }

    private static Item readItem(ResultSet row, UUID id) throws SQLException {
        var array = row.getArray("ids");
        List<UUID> secondary = List.of();
        if (array != null) {
            try {
                secondary = Arrays.asList((UUID[]) array.getArray());
            } finally {
                array.free();
            }
        }
        return new Item(id, row.getString("sku"), row.getString("name"), row.getString("brand"),
                Product.Status.valueOf(row.getString("status")), row.getObject("category_id", UUID.class),
                row.getString("category_name"), secondary,
                row.getObject("created_at", OffsetDateTime.class).toInstant(),
                row.getObject("updated_at", OffsetDateTime.class).toInstant(), row.getLong("version"));
    }

    private static String fold(String expression) {
        // Same non-control edge whitespace as String.strip(); input controls are rejected in Java.
        // PostgreSQL 18's collation is also used by V7; fold operands here, not by different runtimes.
        return "normalize(casefold(normalize(btrim(" + expression
                + ", U&' \\1680\\2000\\2001\\2002\\2003\\2004\\2005\\2006\\2008\\2009\\200A"
                + "\\2028\\2029\\205F\\3000'), NFC) COLLATE pg_catalog.pg_unicode_fast), NFC)"
                + " COLLATE pg_catalog.pg_unicode_fast";
    }
}

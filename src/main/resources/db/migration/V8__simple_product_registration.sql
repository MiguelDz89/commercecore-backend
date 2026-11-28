LOCK TABLE product IN SHARE ROW EXCLUSIVE MODE;

DO $$
DECLARE
    incompatible_count BIGINT;
    sample TEXT;
BEGIN
    WITH incompatible AS (
        SELECT tenant_id, product_id
        FROM product
        WHERE structure_type = 'SIMPLE'
          AND (sku IS NULL
            OR sku COLLATE "C" !~ '^[A-Za-z0-9]+(-[A-Za-z0-9]+)*$'
            OR sku_normalized COLLATE "C" IS DISTINCT FROM upper(sku COLLATE "C"))
    ), first_rows AS (
        SELECT tenant_id, product_id FROM incompatible ORDER BY tenant_id, product_id LIMIT 20
    )
    SELECT (SELECT count(*) FROM incompatible),
           (SELECT string_agg(tenant_id::text || '/' || product_id::text, ', ' ORDER BY tenant_id, product_id)
            FROM first_rows)
    INTO incompatible_count, sample;

    IF incompatible_count > 0 THEN
        RAISE EXCEPTION 'HU-008 incompatible SIMPLE SKU rows: %', incompatible_count
            USING ERRCODE = '23514', DETAIL = 'tenant_id/product_id (up to 20): ' || sample;
    END IF;
END $$;

-- Lowercase compatible historical values retain their stored representation.
-- The existing tenant-wide unique key also reserves SKUs on archived rows.
ALTER TABLE product
    ADD CONSTRAINT ck_product_simple_sku CHECK (
        structure_type <> 'SIMPLE' OR (
            sku COLLATE "C" ~ '^[A-Za-z0-9]+(-[A-Za-z0-9]+)*$'
            AND sku_normalized COLLATE "C" = upper(sku COLLATE "C")
        )
    ),
    ADD COLUMN brand VARCHAR(160),
    ADD CONSTRAINT ck_product_simple_brand CHECK (
        brand IS NULL OR (structure_type = 'SIMPLE' AND brand = btrim(brand) AND brand <> '')
    );

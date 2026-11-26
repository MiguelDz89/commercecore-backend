-- Diagnose incompatible legacy data before enforcing the new rules.
LOCK TABLE category IN SHARE ROW EXCLUSIVE MODE;

DO $$
DECLARE
    conflict UUID;
BEGIN
    SELECT category_id INTO conflict FROM category
    WHERE name <> btrim(name, E' \t\n\r\f\013')
       OR btrim(name, E' \t\n\r\f\013') = ''
    ORDER BY category_id LIMIT 1;
    IF FOUND THEN
        RAISE EXCEPTION 'HU-007 category name requires review: %', conflict USING ERRCODE = '23514';
    END IF;

    SELECT (array_agg(category_id ORDER BY category_id))[1] INTO conflict
    FROM category
    GROUP BY tenant_id, parent_category_id, casefold(name COLLATE pg_catalog.pg_unicode_fast)
    HAVING count(*) > 1 LIMIT 1;
    IF FOUND THEN
        RAISE EXCEPTION 'HU-007 duplicate sibling category names at category: %', conflict USING ERRCODE = '23505';
    END IF;

    WITH RECURSIVE tree(tenant_id, category_id, depth) AS (
        SELECT tenant_id, category_id, 1 FROM category WHERE parent_category_id IS NULL
        UNION ALL
        SELECT child.tenant_id, child.category_id, parent.depth + 1
        FROM category child JOIN tree parent
          ON child.tenant_id = parent.tenant_id AND child.parent_category_id = parent.category_id
        WHERE parent.depth < 3
    )
    SELECT c.category_id INTO conflict FROM category c
    WHERE NOT EXISTS (SELECT 1 FROM tree t WHERE t.tenant_id=c.tenant_id AND t.category_id=c.category_id)
    ORDER BY c.category_id LIMIT 1;
    IF FOUND THEN
        RAISE EXCEPTION 'HU-007 hierarchy has a cycle or exceeds three levels at category: %', conflict USING ERRCODE = '23514';
    END IF;
END $$;

ALTER TABLE category
    DROP CONSTRAINT category_status_check,
    ADD CONSTRAINT category_status_check CHECK (status IN ('ACTIVE', 'INACTIVE', 'DELETED')),
    ADD COLUMN presentation_order INTEGER CHECK (presentation_order >= 0),
    ADD COLUMN version BIGINT NOT NULL DEFAULT 0 CHECK (version >= 0),
    ADD CONSTRAINT ck_category_name_trimmed CHECK (
        name = btrim(name, E' \t\n\r\f\013') AND name <> ''
    );

CREATE UNIQUE INDEX uq_category_sibling_name ON category
    (tenant_id, parent_category_id, (casefold(name COLLATE pg_catalog.pg_unicode_fast)))
    NULLS NOT DISTINCT;

REVOKE UPDATE ON category FROM commercecore_runtime;
GRANT UPDATE (name, description, parent_category_id, status, presentation_order, version, updated_at)
    ON category TO commercecore_runtime;

CREATE TABLE product_secondary_category (
    tenant_id UUID NOT NULL,
    product_id UUID NOT NULL,
    category_id UUID NOT NULL,
    PRIMARY KEY (tenant_id, product_id, category_id),
    FOREIGN KEY (tenant_id, product_id) REFERENCES product (tenant_id, product_id),
    FOREIGN KEY (tenant_id, category_id) REFERENCES category (tenant_id, category_id)
);
CREATE INDEX ix_product_secondary_category_dependents
    ON product_secondary_category (tenant_id, category_id, product_id);
GRANT SELECT, INSERT, DELETE ON product_secondary_category TO commercecore_runtime;

INSERT INTO permission (permission_code, description) VALUES
    ('CATEGORY_READ', 'Consultar categorías'),
    ('CATEGORY_CREATE', 'Crear categorías'),
    ('CATEGORY_UPDATE', 'Actualizar categorías'),
    ('CATEGORY_DELETE', 'Eliminar categorías lógicamente');

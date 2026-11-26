CREATE TABLE category (
    category_id     UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id       UUID NOT NULL REFERENCES tenant(tenant_id),
    parent_category_id UUID,
    code            VARCHAR(80) NOT NULL,
    name            VARCHAR(160) NOT NULL,
    description     TEXT,
    status          VARCHAR(20) NOT NULL DEFAULT 'ACTIVE'
                    CHECK (status IN ('ACTIVE', 'INACTIVE')),
    created_at      TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT uq_category_tenant_code UNIQUE (tenant_id, code),
    CONSTRAINT uq_category_tenant_id UNIQUE (tenant_id, category_id),
    CONSTRAINT ck_category_not_own_parent CHECK (parent_category_id IS NULL OR parent_category_id <> category_id),
    CONSTRAINT fk_category_parent_tenant FOREIGN KEY (tenant_id, parent_category_id)
      REFERENCES category(tenant_id, category_id)
);
CREATE INDEX ix_category_tenant_parent ON category(tenant_id, parent_category_id);

-- 07. PRODUCTOS (SIMPLES Y COMPUESTOS) Y METADATOS SEO
CREATE TABLE product (
    product_id       UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id        UUID NOT NULL REFERENCES tenant(tenant_id),
    category_id      UUID NOT NULL,
    sku              VARCHAR(80) NOT NULL,
    sku_normalized   VARCHAR(80) GENERATED ALWAYS AS (upper(btrim(sku))) STORED,
    name             VARCHAR(200) NOT NULL,
    description      TEXT,
    structure_type   VARCHAR(20) NOT NULL DEFAULT 'SIMPLE'
                     CHECK (structure_type IN ('SIMPLE', 'COMPOSITE')),
    fulfillment_mode VARCHAR(24) NOT NULL DEFAULT 'STANDARD'
                     CHECK (fulfillment_mode IN ('STANDARD', 'COMPONENT_PICK', 'PREASSEMBLED', 'MAKE_TO_ORDER')),
    sale_price       NUMERIC(18, 2) NOT NULL DEFAULT 0 CHECK (sale_price >= 0),
    currency_code    CHAR(3) NOT NULL DEFAULT 'PEN',
    status           VARCHAR(20) NOT NULL DEFAULT 'DRAFT'
                     CHECK (status IN ('DRAFT', 'ACTIVE', 'INACTIVE', 'ARCHIVED')),
    seo_title        VARCHAR(180),
    seo_description  VARCHAR(350),
    slug             VARCHAR(220),
    version          BIGINT NOT NULL DEFAULT 0,
    created_by       UUID REFERENCES user_account(user_id),
    updated_by       UUID REFERENCES user_account(user_id),
    created_at       TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at       TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT ck_product_nonblank_sku CHECK (btrim(sku) <> ''),
    CONSTRAINT ck_product_nonblank_name CHECK (btrim(name) <> ''),
    CONSTRAINT uq_product_tenant_sku UNIQUE (tenant_id, sku_normalized),
    CONSTRAINT uq_product_tenant_id UNIQUE (tenant_id, product_id),
    CONSTRAINT fk_product_category_tenant FOREIGN KEY (tenant_id, category_id)
      REFERENCES category(tenant_id, category_id)
);
CREATE INDEX ix_product_tenant_status_category ON product(tenant_id, status, category_id);
CREATE INDEX ix_product_tenant_name ON product(tenant_id, name);
CREATE UNIQUE INDEX uq_product_tenant_slug ON product(tenant_id, lower(slug)) WHERE slug IS NOT NULL;

ALTER TABLE category
    ADD COLUMN updated_at TIMESTAMPTZ NOT NULL DEFAULT now();
ALTER TABLE category
    ADD CONSTRAINT ck_category_code_nonblank CHECK (btrim(code) <> ''),
    ADD CONSTRAINT ck_category_name_nonblank CHECK (btrim(name) <> '');

-- Historical sale_price values are preserved but require explicit confirmation.
ALTER TABLE product ADD COLUMN sale_price_configured BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE product ADD COLUMN cost_price NUMERIC(18,2)
    CHECK (cost_price IS NULL OR (cost_price >= 0 AND cost_price <> 'NaN'::numeric));

CREATE TABLE product_price_tier (
    price_tier_id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id UUID NOT NULL,
    product_id UUID NOT NULL,
    minimum_quantity NUMERIC(18,3) NOT NULL CHECK (minimum_quantity > 0 AND minimum_quantity <> 'NaN'::numeric),
    unit_price NUMERIC(18,2) NOT NULL CHECK (unit_price >= 0 AND unit_price <> 'NaN'::numeric),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT uq_price_tier_quantity UNIQUE (tenant_id, product_id, minimum_quantity),
    CONSTRAINT fk_price_tier_product FOREIGN KEY (tenant_id, product_id) REFERENCES product(tenant_id, product_id)
);

ALTER TABLE product
    ADD COLUMN base_unit VARCHAR(32) NOT NULL DEFAULT 'UNIT',
    ADD COLUMN fractional_quantities_enabled BOOLEAN NOT NULL DEFAULT FALSE,
    ADD CONSTRAINT ck_product_base_unit CHECK (base_unit ~ '^[A-Z][A-Z0-9_]{0,31}$');

-- Exchange rates are tenant-specific. Updating a rate never changes recorded costs.
CREATE TABLE purchase_exchange_rate (
    exchange_rate_id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id UUID NOT NULL REFERENCES tenant(tenant_id),
    source_currency CHAR(3) NOT NULL CHECK (source_currency ~ '^[A-Z]{3}$'),
    target_currency CHAR(3) NOT NULL CHECK (target_currency ~ '^[A-Z]{3}$'),
    rate_date DATE NOT NULL,
    rate NUMERIC(18,8) NOT NULL CHECK (rate > 0 AND rate <> 'NaN'::numeric),
    recorded_by UUID NOT NULL REFERENCES user_account(user_id),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CHECK (source_currency <> target_currency),
    CONSTRAINT uq_purchase_exchange_rate_day UNIQUE (tenant_id,source_currency,target_currency,rate_date)
);

ALTER TABLE product
    ADD COLUMN cost_source_amount NUMERIC(18,2),
    ADD COLUMN cost_source_currency CHAR(3),
    ADD COLUMN cost_operation_date DATE,
    ADD COLUMN cost_rate_date DATE,
    ADD COLUMN cost_exchange_rate NUMERIC(18,8),
    ADD COLUMN cost_recorded_by UUID REFERENCES user_account(user_id),
    ADD CONSTRAINT ck_purchase_cost_evidence CHECK (
        (cost_source_amount IS NULL AND cost_source_currency IS NULL AND cost_operation_date IS NULL
            AND cost_rate_date IS NULL AND cost_exchange_rate IS NULL AND cost_recorded_by IS NULL)
        OR
        (cost_price IS NOT NULL AND cost_source_amount IS NOT NULL AND cost_source_amount >= 0
            AND cost_source_amount <> 'NaN'::numeric
            AND cost_source_currency IS NOT NULL AND cost_source_currency ~ '^[A-Z]{3}$'
            AND cost_operation_date IS NOT NULL AND cost_recorded_by IS NOT NULL
            AND (
                (cost_source_currency = currency_code AND cost_rate_date IS NULL AND cost_exchange_rate IS NULL
                    AND cost_price = cost_source_amount)
                OR
                (cost_source_currency <> currency_code AND cost_rate_date IS NOT NULL
                    AND cost_rate_date <= cost_operation_date AND cost_exchange_rate IS NOT NULL
                    AND cost_exchange_rate > 0 AND cost_exchange_rate <> 'NaN'::numeric
                    AND cost_price = round(cost_source_amount * cost_exchange_rate, 2))
            ))
    );

-- The existing product identity remains the identity of each sellable SKU.
ALTER TABLE product
    DROP CONSTRAINT product_structure_type_check,
    DROP CONSTRAINT ck_product_nonblank_sku,
    ALTER COLUMN sku DROP NOT NULL,
    ADD COLUMN parent_id UUID,
    ADD COLUMN variant_attributes JSONB,
    ADD COLUMN parent_structure_type VARCHAR(20) GENERATED ALWAYS AS (
        CASE WHEN parent_id IS NOT NULL THEN 'VARIABLE' END
    ) STORED,
    ADD COLUMN sellable BOOLEAN GENERATED ALWAYS AS (structure_type <> 'VARIABLE') STORED,
    ADD CONSTRAINT ck_product_structure_type
        CHECK (structure_type IN ('SIMPLE', 'VARIABLE', 'VARIANT', 'COMPOSITE')),
    ADD CONSTRAINT ck_product_sku_by_structure CHECK (
        (structure_type = 'VARIABLE' AND sku IS NULL)
        OR (structure_type <> 'VARIABLE' AND sku IS NOT NULL AND btrim(sku) <> '')
    ),
    ADD CONSTRAINT ck_product_variant_shape CHECK (
        (structure_type = 'VARIANT' AND parent_id IS NOT NULL
            AND variant_attributes IS NOT NULL AND jsonb_typeof(variant_attributes) = 'object'
            AND variant_attributes <> '{}'::jsonb AND octet_length(variant_attributes::text) <= 2000
            AND NOT jsonb_path_exists(variant_attributes, '$.* ? (@.type() != "string")'))
        OR (structure_type <> 'VARIANT' AND parent_id IS NULL AND variant_attributes IS NULL)
    ),
    ADD CONSTRAINT ck_product_group_has_no_price CHECK (
        structure_type <> 'VARIABLE' OR
        (NOT sale_price_configured AND sale_price = 0 AND cost_price IS NULL)
    ),
    ADD CONSTRAINT uq_product_tenant_structure UNIQUE (tenant_id, product_id, structure_type),
    ADD CONSTRAINT uq_product_tenant_sellable UNIQUE (tenant_id, product_id, sellable),
    ADD CONSTRAINT fk_product_variant_parent FOREIGN KEY (tenant_id, parent_id, parent_structure_type)
        REFERENCES product(tenant_id, product_id, structure_type);

CREATE UNIQUE INDEX uq_product_variant_attributes
    ON product(tenant_id, parent_id, variant_attributes)
    WHERE parent_id IS NOT NULL;

ALTER TABLE product_price_tier
    ADD COLUMN sellable BOOLEAN GENERATED ALWAYS AS (true) STORED,
    ADD CONSTRAINT fk_price_tier_sellable_product FOREIGN KEY (tenant_id, product_id, sellable)
        REFERENCES product(tenant_id, product_id, sellable);

-- Preserve every existing product state and publication setting.
ALTER TABLE product DROP CONSTRAINT product_status_check;
ALTER TABLE product ADD CONSTRAINT product_status_check
    CHECK (status IN ('DRAFT', 'PENDING_RECEIPT', 'ACTIVE', 'INACTIVE', 'ARCHIVED'));

ALTER TABLE product
    ADD COLUMN published BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN ever_published BOOLEAN NOT NULL DEFAULT FALSE,
    ADD CONSTRAINT ck_product_published_active CHECK (NOT published OR status = 'ACTIVE'),
    ADD CONSTRAINT ck_product_published_history CHECK (NOT published OR ever_published);

CREATE TABLE tenant_catalog_settings (
    tenant_id UUID PRIMARY KEY REFERENCES tenant(tenant_id),
    fractional_quantities_enabled BOOLEAN NOT NULL DEFAULT FALSE,
    max_batch_status_changes INTEGER NOT NULL DEFAULT 100 CHECK (max_batch_status_changes > 0),
    max_batch_publish INTEGER NOT NULL DEFAULT 100 CHECK (max_batch_publish > 0),
    max_batch_unpublish INTEGER NOT NULL DEFAULT 100 CHECK (max_batch_unpublish > 0),
    max_batch_republish INTEGER NOT NULL DEFAULT 100 CHECK (max_batch_republish > 0),
    presentation_mode_enabled BOOLEAN NOT NULL DEFAULT FALSE,
    version BIGINT NOT NULL DEFAULT 0,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_by UUID
);

GRANT SELECT, INSERT, UPDATE ON category, product, tenant_catalog_settings, purchase_exchange_rate TO commercecore_runtime;
GRANT SELECT, INSERT, DELETE ON product_price_tier TO commercecore_runtime;

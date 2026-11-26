CREATE TABLE attribute_definition (
    attribute_id     UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id        UUID NOT NULL REFERENCES tenant(tenant_id),
    category_id      UUID,
    code             VARCHAR(80) NOT NULL,
    name             VARCHAR(140) NOT NULL,
    data_type        VARCHAR(20) NOT NULL
                     CHECK (data_type IN ('TEXT', 'NUMBER', 'BOOLEAN', 'DATE', 'OPTION')),
    required         BOOLEAN NOT NULL DEFAULT FALSE,
    options_json     JSONB,
    created_at       TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT uq_attr_tenant_id UNIQUE (tenant_id, attribute_id),
    CONSTRAINT fk_attr_category_tenant FOREIGN KEY (tenant_id, category_id)
      REFERENCES category(tenant_id, category_id)
);
CREATE UNIQUE INDEX uq_attr_global_code ON attribute_definition(tenant_id, code)
    WHERE category_id IS NULL;
CREATE UNIQUE INDEX uq_attr_category_code ON attribute_definition(tenant_id, category_id, code)
    WHERE category_id IS NOT NULL;

CREATE TABLE product_attribute_value (
    tenant_id        UUID NOT NULL,
    product_id       UUID NOT NULL,
    attribute_id     UUID NOT NULL,
    value_json       JSONB NOT NULL,
    PRIMARY KEY (tenant_id, product_id, attribute_id),
    CONSTRAINT fk_pav_product FOREIGN KEY (tenant_id, product_id)
      REFERENCES product(tenant_id, product_id) ON DELETE CASCADE,
    CONSTRAINT fk_pav_definition FOREIGN KEY (tenant_id, attribute_id)
      REFERENCES attribute_definition(tenant_id, attribute_id)
);

-- 09. LISTA DE MATERIALES VERSIONADA (BOM)
CREATE TABLE product_bom (
    bom_id            UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id         UUID NOT NULL,
    product_id        UUID NOT NULL,
    bom_version       INTEGER NOT NULL CHECK (bom_version > 0),
    status            VARCHAR(20) NOT NULL DEFAULT 'DRAFT'
                      CHECK (status IN ('DRAFT', 'ACTIVE', 'RETIRED')),
    created_at        TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT uq_bom_tenant_id UNIQUE (tenant_id, bom_id),
    CONSTRAINT uq_bom_version UNIQUE (tenant_id, product_id, bom_version),
    CONSTRAINT fk_bom_product FOREIGN KEY (tenant_id, product_id)
      REFERENCES product(tenant_id, product_id)
);
CREATE UNIQUE INDEX uq_bom_active_product ON product_bom(tenant_id, product_id)
    WHERE status = 'ACTIVE';

CREATE TABLE product_bom_item (
    bom_item_id       UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id         UUID NOT NULL,
    bom_id            UUID NOT NULL,
    component_product_id UUID NOT NULL,
    quantity          NUMERIC(18, 3) NOT NULL CHECK (quantity > 0),
    unit_code         VARCHAR(20) NOT NULL DEFAULT 'UND',
    CONSTRAINT uq_bom_item_component UNIQUE (tenant_id, bom_id, component_product_id),
    CONSTRAINT fk_bom_item_header FOREIGN KEY (tenant_id, bom_id)
      REFERENCES product_bom(tenant_id, bom_id) ON DELETE CASCADE,
    CONSTRAINT fk_bom_item_product FOREIGN KEY (tenant_id, component_product_id)
      REFERENCES product(tenant_id, product_id)
);
CREATE INDEX ix_bom_item_component ON product_bom_item(tenant_id, component_product_id);

-- 10. FOTOGRAFÍAS EN CLOUDFLARE R2: SOLO METADATOS, NO BINARIOS
CREATE TABLE product_image (
    image_id          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id         UUID NOT NULL,
    product_id        UUID NOT NULL,
    storage_provider  VARCHAR(30) NOT NULL DEFAULT 'R2',
    bucket_name       VARCHAR(140) NOT NULL,
    object_key        VARCHAR(800) NOT NULL,
    content_type      VARCHAR(100),
    byte_size         BIGINT CHECK (byte_size IS NULL OR byte_size >= 0),
    status            VARCHAR(20) NOT NULL DEFAULT 'PENDING'
                      CHECK (status IN ('PENDING', 'READY', 'FAILED')),
    sort_order        INTEGER NOT NULL DEFAULT 0 CHECK (sort_order >= 0),
    is_primary        BOOLEAN NOT NULL DEFAULT FALSE,
    created_at        TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT uq_image_storage_key UNIQUE (storage_provider, bucket_name, object_key),
    CONSTRAINT fk_image_product FOREIGN KEY (tenant_id, product_id)
      REFERENCES product(tenant_id, product_id) ON DELETE CASCADE,
    CONSTRAINT ck_image_ready_metadata CHECK (
      status <> 'READY' OR (content_type IS NOT NULL AND byte_size IS NOT NULL)
    )
);
CREATE INDEX ix_product_image_product ON product_image(tenant_id, product_id, sort_order);
CREATE UNIQUE INDEX uq_product_primary_image ON product_image(tenant_id, product_id)
    WHERE is_primary = TRUE AND status = 'READY';

-- 11. COMPATIBILIDAD VEHICULAR (CAPACIDAD OPCIONAL POR EMPRESA)
CREATE TABLE vehicle_make (
    make_id           UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    name              VARCHAR(120) NOT NULL
);
CREATE UNIQUE INDEX uq_vehicle_make_name ON vehicle_make(lower(name));

CREATE TABLE vehicle_model (
    vehicle_model_id  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id         UUID NOT NULL REFERENCES tenant(tenant_id),
    make_id           UUID NOT NULL REFERENCES vehicle_make(make_id),
    model_name        VARCHAR(140) NOT NULL,
    variant           VARCHAR(140) NOT NULL DEFAULT '',
    engine_cc         INTEGER CHECK (engine_cc IS NULL OR engine_cc > 0),
    created_at        TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT uq_vehicle_model_tenant_id UNIQUE (tenant_id, vehicle_model_id)
);
CREATE UNIQUE INDEX uq_vehicle_model_business_key
    ON vehicle_model(tenant_id, make_id, lower(model_name), lower(variant), COALESCE(engine_cc, -1));

CREATE TABLE product_vehicle_compatibility (
    compatibility_id  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id         UUID NOT NULL,
    product_id        UUID NOT NULL,
    vehicle_model_id  UUID NOT NULL,
    year_from         INTEGER NOT NULL CHECK (year_from BETWEEN 1900 AND 2200),
    year_to           INTEGER NOT NULL CHECK (year_to BETWEEN 1900 AND 2200),
    notes             TEXT,
    CONSTRAINT ck_compat_years CHECK (year_to >= year_from),
    CONSTRAINT uq_compat UNIQUE (tenant_id, product_id, vehicle_model_id, year_from, year_to),
    CONSTRAINT fk_compat_product FOREIGN KEY (tenant_id, product_id)
      REFERENCES product(tenant_id, product_id) ON DELETE CASCADE,
    CONSTRAINT fk_compat_vehicle FOREIGN KEY (tenant_id, vehicle_model_id)
      REFERENCES vehicle_model(tenant_id, vehicle_model_id)
);
CREATE INDEX ix_compat_vehicle ON product_vehicle_compatibility(tenant_id, vehicle_model_id);

-- 12. IMPORTACIÓN DE EXCEL Y RESULTADOS POR FILA
CREATE TABLE import_job (
    import_job_id     UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id         UUID NOT NULL REFERENCES tenant(tenant_id),
    requested_by      UUID REFERENCES user_account(user_id),
    original_filename VARCHAR(255) NOT NULL,
    file_sha256       CHAR(64),
    import_mode       VARCHAR(20) NOT NULL DEFAULT 'UPSERT'
                      CHECK (import_mode IN ('INSERT_ONLY', 'UPSERT')),
    status            VARCHAR(20) NOT NULL DEFAULT 'UPLOADED'
                      CHECK (status IN ('UPLOADED', 'VALIDATED', 'COMMITTED', 'FAILED')),
    total_rows        INTEGER NOT NULL DEFAULT 0 CHECK (total_rows >= 0),
    success_rows      INTEGER NOT NULL DEFAULT 0 CHECK (success_rows >= 0),
    error_rows        INTEGER NOT NULL DEFAULT 0 CHECK (error_rows >= 0),
    created_at        TIMESTAMPTZ NOT NULL DEFAULT now(),
    finished_at       TIMESTAMPTZ,
    CONSTRAINT uq_import_tenant_id UNIQUE (tenant_id, import_job_id)
);
CREATE INDEX ix_import_tenant_created ON import_job(tenant_id, created_at DESC);

CREATE TABLE import_job_item (
    item_id           UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id         UUID NOT NULL,
    import_job_id     UUID NOT NULL,
    sheet_name        VARCHAR(90) NOT NULL,
    row_number        INTEGER NOT NULL CHECK (row_number >= 1),
    source_sku        VARCHAR(80),
    raw_data          JSONB,
    validation_errors JSONB,
    status            VARCHAR(20) NOT NULL DEFAULT 'PENDING'
                      CHECK (status IN ('PENDING', 'VALID', 'INVALID', 'APPLIED')),
    CONSTRAINT uq_import_sheet_row UNIQUE (tenant_id, import_job_id, sheet_name, row_number),
    CONSTRAINT fk_import_item_job FOREIGN KEY (tenant_id, import_job_id)
      REFERENCES import_job(tenant_id, import_job_id) ON DELETE CASCADE
);

ALTER TABLE attribute_definition
    ADD CONSTRAINT ck_attribute_code_nonblank CHECK (btrim(code) <> '');
ALTER TABLE product_bom_item
    ADD CONSTRAINT ck_bom_unit_nonblank CHECK (btrim(unit_code) <> '');

-- Fotografías: checksum e identidad de quien realizó la subida.
-- Los objetos binarios siguen estando exclusivamente en Cloudflare R2.
ALTER TABLE product_image
    ADD COLUMN content_sha256 CHAR(64),
    ADD COLUMN uploaded_by UUID REFERENCES user_account(user_id);
ALTER TABLE product_image
    ADD CONSTRAINT ck_product_image_sha256_format
        CHECK (content_sha256 IS NULL OR content_sha256 ~ '^[0-9a-fA-F]{64}$');

-- Versiones de BOM: trazabilidad opcional del creador.
ALTER TABLE product_bom
    ADD COLUMN created_by UUID REFERENCES user_account(user_id);

-- Las importaciones masivas requieren un estado de procesamiento y resultado parcial.
-- Los nombres originales de constraints vienen de las CHECK inline de V1.
ALTER TABLE import_job
    DROP CONSTRAINT import_job_status_check;
ALTER TABLE import_job
    ADD CONSTRAINT ck_import_job_status_v2
        CHECK (status IN ('UPLOADED','VALIDATED','IMPORTING','PARTIAL','COMMITTED','FAILED'));

ALTER TABLE import_job_item
    DROP CONSTRAINT import_job_item_status_check;
ALTER TABLE import_job_item
    ADD CONSTRAINT ck_import_job_item_status_v2
        CHECK (status IN ('PENDING','VALID','INVALID','APPLIED','FAILED','SKIPPED'));
ALTER TABLE import_job_item
    ADD COLUMN applied_at TIMESTAMPTZ;

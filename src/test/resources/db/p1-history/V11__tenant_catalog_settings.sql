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

INSERT INTO tenant_catalog_settings (tenant_id, fractional_quantities_enabled)
SELECT tenant_id, fractional_quantities_enabled FROM tenant;

ALTER TABLE tenant DROP COLUMN fractional_quantities_enabled;

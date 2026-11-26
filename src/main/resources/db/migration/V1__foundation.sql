-- Roles are provisioned by infrastructure before migration. Flyway runs as commercecore_owner.
DO $$
BEGIN
    IF current_user <> 'commercecore_owner' THEN
        RAISE EXCEPTION 'Candidate installation must own objects as commercecore_owner';
    END IF;
END $$;

REVOKE CREATE ON SCHEMA public FROM PUBLIC;
GRANT USAGE ON SCHEMA public TO commercecore_runtime;

CREATE TABLE tenant (
    tenant_id      UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    slug           VARCHAR(80) NOT NULL UNIQUE,
    legal_name     VARCHAR(200) NOT NULL,
    display_name   VARCHAR(160) NOT NULL,
    currency_code  CHAR(3) NOT NULL DEFAULT 'PEN',
    status         VARCHAR(20) NOT NULL DEFAULT 'ACTIVE'
                   CHECK (status IN ('ACTIVE', 'SUSPENDED', 'CLOSED')),
    created_at     TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at     TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT ck_tenant_slug CHECK (slug ~ '^[a-z0-9]+(?:-[a-z0-9]+)*$')
);

-- 02. IDENTIDAD GLOBAL: usuarios autenticados por proveedor externo OIDC
CREATE TABLE user_account (
    user_id        UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    oidc_issuer    VARCHAR(300) NOT NULL,
    oidc_subject   VARCHAR(255) NOT NULL,
    email          VARCHAR(320),
    display_name   VARCHAR(180),
    status         VARCHAR(20) NOT NULL DEFAULT 'ACTIVE'
                   CHECK (status IN ('ACTIVE', 'DISABLED')),
    created_at     TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at     TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT uq_user_oidc UNIQUE (oidc_issuer, oidc_subject)
);

CREATE TABLE tenant_feature (
    tenant_id       UUID NOT NULL REFERENCES tenant(tenant_id),
    feature_code    VARCHAR(80) NOT NULL,
    enabled         BOOLEAN NOT NULL DEFAULT TRUE,
    PRIMARY KEY (tenant_id, feature_code)
);

ALTER TABLE tenant
    ADD COLUMN time_zone VARCHAR(64) NOT NULL DEFAULT 'UTC';
ALTER TABLE tenant
    ADD CONSTRAINT ck_tenant_time_zone_nonblank CHECK (btrim(time_zone) <> '');

GRANT SELECT, INSERT, UPDATE ON tenant TO commercecore_runtime;
GRANT SELECT, INSERT ON user_account TO commercecore_runtime;

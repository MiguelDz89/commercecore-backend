-- Candidate for new events. Legacy import policy is a separate operational decision.
CREATE TABLE audit_event (
    audit_id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id UUID REFERENCES tenant(tenant_id),
    actor_user_id UUID REFERENCES user_account(user_id),
    entity_type VARCHAR(100) NOT NULL,
    entity_id UUID NOT NULL,
    action VARCHAR(100) NOT NULL,
    before_data JSONB,
    after_data JSONB,
    correlation_id VARCHAR(100) NOT NULL,
    occurred_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    actor_context JSONB NOT NULL,
    source_ip INET,
    source_module VARCHAR(32) NOT NULL,
    outcome VARCHAR(24) NOT NULL,
    CONSTRAINT ck_audit_actor_context CHECK (
      jsonb_typeof(actor_context) = 'object'
      AND COALESCE(
        (actor_context->>'actorKind' = 'HUMAN' AND actor_user_id IS NOT NULL)
        OR (actor_context->>'actorKind' = 'SYSTEM' AND actor_user_id IS NULL), FALSE)
      AND COALESCE(
        (actor_context->>'scope' = 'TENANT' AND tenant_id IS NOT NULL)
        OR (actor_context->>'scope' = 'GLOBAL' AND tenant_id IS NULL), FALSE)
    ),
    CONSTRAINT ck_audit_source_ip_host CHECK (
      source_ip IS NULL OR masklen(source_ip) = CASE family(source_ip) WHEN 4 THEN 32 ELSE 128 END
    ),
    CONSTRAINT ck_audit_nonblank_fields CHECK (
      btrim(correlation_id) <> '' AND btrim(action) <> '' AND btrim(entity_type) <> ''
    ),
    CONSTRAINT ck_audit_source_module CHECK (source_module ~ '^[a-z][a-z0-9_]*$'),
    CONSTRAINT ck_audit_success_outcome CHECK (outcome = 'SUCCESS')
);

CREATE INDEX ix_audit_tenant_entity ON audit_event(tenant_id, entity_type, entity_id, occurred_at DESC);
CREATE INDEX ix_audit_tenant_time ON audit_event(tenant_id, occurred_at DESC);

-- Shared by the Audit and rate revision history guards.
CREATE FUNCTION reject_history_mutation() RETURNS trigger LANGUAGE plpgsql
SET search_path = pg_catalog, pg_temp AS $$
BEGIN
    RAISE EXCEPTION 'Operation % is prohibited on history table %', TG_OP, TG_TABLE_NAME
        USING ERRCODE = '23514';
END $$;
REVOKE ALL ON FUNCTION reject_history_mutation() FROM PUBLIC;

CREATE TRIGGER protect_audit_event_mutation BEFORE UPDATE OR DELETE ON audit_event
    FOR EACH ROW EXECUTE FUNCTION reject_history_mutation();
CREATE TRIGGER protect_audit_event_truncate BEFORE TRUNCATE ON audit_event
    FOR EACH STATEMENT EXECUTE FUNCTION reject_history_mutation();

GRANT INSERT ON audit_event TO commercecore_runtime;
-- Existing ProductCommercialHistoryQuery needs only an existence check by these columns.
GRANT SELECT (tenant_id, entity_type, entity_id, action) ON audit_event TO commercecore_runtime;

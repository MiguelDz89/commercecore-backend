CREATE TABLE rate_day (
    tenant_id UUID NOT NULL REFERENCES tenant(tenant_id),
    rate_day_id UUID NOT NULL,
    rate_date DATE NOT NULL,
    source_currency CHAR(3) NOT NULL,
    target_currency CHAR(3) NOT NULL,
    rate_type VARCHAR(10) NOT NULL,
    current_revision_id UUID NOT NULL,
    version BIGINT NOT NULL DEFAULT 0,
    PRIMARY KEY (tenant_id, rate_day_id),
    CONSTRAINT uq_rate_day_identity UNIQUE (tenant_id, source_currency, target_currency, rate_type, rate_date),
    CONSTRAINT ck_rate_day_currency CHECK (
      source_currency ~ '^[A-Z]{3}$' AND target_currency ~ '^[A-Z]{3}$' AND source_currency <> target_currency
    ),
    CONSTRAINT ck_rate_day_type CHECK (rate_type IN ('BUY', 'SELL', 'AVERAGE')),
    CONSTRAINT ck_rate_day_version CHECK (version >= 0)
);

CREATE TABLE rate_revision (
    tenant_id UUID NOT NULL,
    rate_day_id UUID NOT NULL,
    revision_id UUID NOT NULL,
    revision_number BIGINT NOT NULL,
    value NUMERIC(18,6) NOT NULL,
    actor_id UUID NOT NULL REFERENCES user_account(user_id),
    created_at TIMESTAMPTZ NOT NULL,
    source_rate_day_id UUID,
    source_revision_id UUID,
    PRIMARY KEY (tenant_id, rate_day_id, revision_id),
    CONSTRAINT fk_rate_revision_day FOREIGN KEY (tenant_id, rate_day_id)
        REFERENCES rate_day(tenant_id, rate_day_id),
    CONSTRAINT uq_rate_revision_number UNIQUE (tenant_id, rate_day_id, revision_number),
    CONSTRAINT ck_rate_revision_number CHECK (revision_number > 0),
    CONSTRAINT ck_rate_revision_value CHECK (value > 0 AND value <> 'NaN'::numeric),
    CONSTRAINT ck_rate_revision_source_pair CHECK ((source_rate_day_id IS NULL) = (source_revision_id IS NULL)),
    CONSTRAINT fk_rate_revision_source FOREIGN KEY (tenant_id, source_rate_day_id, source_revision_id)
        REFERENCES rate_revision(tenant_id, rate_day_id, revision_id)
);

ALTER TABLE rate_day ADD CONSTRAINT fk_rate_day_current_revision
    FOREIGN KEY (tenant_id, rate_day_id, current_revision_id)
    REFERENCES rate_revision(tenant_id, rate_day_id, revision_id)
    DEFERRABLE INITIALLY DEFERRED;

CREATE FUNCTION guard_rate_day_transition() RETURNS trigger LANGUAGE plpgsql
SET search_path = pg_catalog, pg_temp AS $$
BEGIN
    IF TG_OP = 'INSERT' THEN
        IF NEW.version <> 0 THEN
            RAISE EXCEPTION 'Rate day must start at version zero' USING ERRCODE = '23514';
        END IF;
        RETURN NEW;
    END IF;

    IF ROW(NEW.tenant_id, NEW.rate_day_id, NEW.rate_date, NEW.source_currency, NEW.target_currency, NEW.rate_type)
        IS DISTINCT FROM
       ROW(OLD.tenant_id, OLD.rate_day_id, OLD.rate_date, OLD.source_currency, OLD.target_currency, OLD.rate_type) THEN
        RAISE EXCEPTION 'Rate day identity is immutable' USING ERRCODE = '23514';
    END IF;

    IF NEW.version <> OLD.version + 1 OR NEW.current_revision_id = OLD.current_revision_id
        OR NOT EXISTS (
            SELECT FROM public.rate_revision
            WHERE tenant_id = OLD.tenant_id AND rate_day_id = OLD.rate_day_id
              AND revision_id = OLD.current_revision_id AND revision_number = OLD.version + 1
        )
        OR NOT EXISTS (
            SELECT FROM public.rate_revision
            WHERE tenant_id = NEW.tenant_id AND rate_day_id = NEW.rate_day_id
              AND revision_id = NEW.current_revision_id AND revision_number = NEW.version + 1
        ) THEN
        RAISE EXCEPTION 'Rate day must advance exactly one revision' USING ERRCODE = '23514';
    END IF;
    RETURN NEW;
END $$;

CREATE FUNCTION check_initial_rate_revision() RETURNS trigger LANGUAGE plpgsql
SET search_path = pg_catalog, pg_temp AS $$
BEGIN
    IF NOT EXISTS (
        SELECT FROM public.rate_revision
        WHERE tenant_id = NEW.tenant_id AND rate_day_id = NEW.rate_day_id
          AND revision_id = NEW.current_revision_id AND revision_number = 1
    ) THEN
        RAISE EXCEPTION 'Initial rate day pointer must reference revision one' USING ERRCODE = '23514';
    END IF;
    RETURN NULL;
END $$;

CREATE FUNCTION check_rate_revision_reached() RETURNS trigger LANGUAGE plpgsql
SET search_path = pg_catalog, pg_temp AS $$
BEGIN
    IF NOT EXISTS (
        SELECT FROM public.rate_day
        WHERE tenant_id = NEW.tenant_id AND rate_day_id = NEW.rate_day_id
          AND version >= NEW.revision_number - 1
    ) THEN
        RAISE EXCEPTION 'Rate revision must belong to a confirmed transition' USING ERRCODE = '23514';
    END IF;
    RETURN NULL;
END $$;

REVOKE ALL ON FUNCTION guard_rate_day_transition(), check_initial_rate_revision(), check_rate_revision_reached()
    FROM PUBLIC;

CREATE TRIGGER protect_rate_day_transition BEFORE INSERT OR UPDATE ON rate_day
    FOR EACH ROW EXECUTE FUNCTION guard_rate_day_transition();
CREATE CONSTRAINT TRIGGER validate_rate_day_initial_revision AFTER INSERT ON rate_day
    DEFERRABLE INITIALLY DEFERRED FOR EACH ROW EXECUTE FUNCTION check_initial_rate_revision();
CREATE CONSTRAINT TRIGGER validate_rate_revision_reached AFTER INSERT ON rate_revision
    DEFERRABLE INITIALLY DEFERRED FOR EACH ROW EXECUTE FUNCTION check_rate_revision_reached();
CREATE TRIGGER protect_rate_revision_append_only BEFORE UPDATE OR DELETE ON rate_revision
    FOR EACH ROW EXECUTE FUNCTION reject_history_mutation();
CREATE TRIGGER protect_rate_revision_truncate BEFORE TRUNCATE ON rate_revision
    FOR EACH STATEMENT EXECUTE FUNCTION reject_history_mutation();

GRANT SELECT, INSERT ON rate_day, rate_revision TO commercecore_runtime;
GRANT UPDATE (current_revision_id, version) ON rate_day TO commercecore_runtime;

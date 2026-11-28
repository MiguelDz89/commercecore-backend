-- CANDIDATE ONLY. V8 is the latest ordinary migration.
LOCK TABLE public.category, public.product, public.product_secondary_category,
    public.attribute_definition, public.product_attribute_value IN SHARE ROW EXCLUSIVE MODE;

CREATE TEMP TABLE hu010_map (
    tenant_id uuid NOT NULL,
    attribute_id uuid NOT NULL,
    legacy_type text NOT NULL,
    target_type text NOT NULL,
    categories jsonb,
    options jsonb,
    archive_variants jsonb,
    PRIMARY KEY (tenant_id, attribute_id)
) ON COMMIT DROP;

DO $$
DECLARE
    v_source text;
    v_batch record;
    v_count bigint;
    v_bad text;
BEGIN
    IF to_regnamespace('hu010_stage') IS NOT NULL THEN
        IF to_regclass('hu010_stage.approved_batch') IS NULL THEN
            RAISE EXCEPTION 'HU-010.1 invalid staging structure';
        END IF;
        LOCK TABLE hu010_stage.approved_batch IN ACCESS EXCLUSIVE MODE;
        IF (SELECT nspowner <> (current_user::regrole)::oid FROM pg_namespace WHERE nspname='hu010_stage')
           OR (SELECT relowner <> (current_user::regrole)::oid OR relkind<>'r'
               FROM pg_class WHERE oid='hu010_stage.approved_batch'::regclass)
           OR has_schema_privilege('commercecore_runtime','hu010_stage','USAGE,CREATE')
           OR has_table_privilege('commercecore_runtime','hu010_stage.approved_batch','SELECT,INSERT,UPDATE,DELETE,TRUNCATE,REFERENCES,TRIGGER')
           OR has_any_column_privilege('commercecore_runtime','hu010_stage.approved_batch','SELECT,INSERT,UPDATE,REFERENCES') THEN
            RAISE EXCEPTION 'HU-010.1 staging ownership or ACL is incompatible';
        END IF;
        SELECT count(*) INTO v_count FROM hu010_stage.approved_batch;
        IF v_count <> 1 THEN RAISE EXCEPTION 'HU-010.1 exactly one sealed staging batch required'; END IF;
        SELECT * INTO STRICT v_batch FROM hu010_stage.approved_batch;
        -- Fixed array sections; rows sorted by immutable UUID keys. PostgreSQL 18
        -- jsonb canonical text, JSON null for SQL NULL, numeric JSON text, UTF-8.
        SELECT encode(sha256(convert_to(jsonb_build_array(
            (SELECT coalesce(jsonb_agg(jsonb_build_array(tenant_id,attribute_id,category_id,code,name,data_type,required,options_json,
                extract(epoch FROM created_at))
                ORDER BY tenant_id,attribute_id),'[]') FROM public.attribute_definition),
            (SELECT coalesce(jsonb_agg(jsonb_build_array(tenant_id,product_id,attribute_id,value_json)
                ORDER BY tenant_id,product_id,attribute_id),'[]') FROM public.product_attribute_value),
            (SELECT coalesce(jsonb_agg(jsonb_build_array(tenant_id,category_id,parent_category_id,status)
                ORDER BY tenant_id,category_id),'[]') FROM public.category),
            (SELECT coalesce(jsonb_agg(jsonb_build_array(tenant_id,product_id,category_id,structure_type,status,variant_attributes)
                ORDER BY tenant_id,product_id),'[]') FROM public.product),
            (SELECT coalesce(jsonb_agg(jsonb_build_array(tenant_id,product_id,category_id)
                ORDER BY tenant_id,product_id,category_id),'[]') FROM public.product_secondary_category)
        )::text,'UTF8')),'hex') INTO v_source;
        IF v_batch.destination IS DISTINCT FROM current_database() || '/' || current_schema()
           OR v_batch.source_version IS DISTINCT FROM 8 OR v_batch.format_version IS DISTINCT FROM 1
           OR v_batch.batch_id IS NULL OR btrim(v_batch.approval) IS NULL OR btrim(v_batch.approval)=''
           OR v_batch.source_sha256 IS DISTINCT FROM v_source
           OR v_batch.mapping_sha256 IS DISTINCT FROM encode(sha256(convert_to(v_batch.mappings::text,'UTF8')),'hex')
           OR jsonb_typeof(v_batch.mappings) IS DISTINCT FROM 'array' THEN
            RAISE EXCEPTION 'HU-010.1 staging metadata or fingerprint mismatch';
        END IF;
        IF EXISTS (SELECT 1 FROM jsonb_array_elements(v_batch.mappings) AS m(entry)
            WHERE jsonb_typeof(entry) <> 'object'
              OR (entry - ARRAY['tenant_id','attribute_id','legacy_type','target_type','categories','options','archive_variants']) <> '{}'::jsonb) THEN
            RAISE EXCEPTION 'HU-010.1 malformed mapping entry';
        END IF;
        BEGIN
            INSERT INTO pg_temp.hu010_map SELECT * FROM jsonb_to_recordset(v_batch.mappings) AS m(
                tenant_id uuid, attribute_id uuid, legacy_type text, target_type text,
                categories jsonb, options jsonb, archive_variants jsonb);
        EXCEPTION WHEN data_exception OR integrity_constraint_violation THEN
            RAISE EXCEPTION USING ERRCODE=SQLSTATE,
                MESSAGE='HU-010.1 incompatible staging mapping count=1 scope=' || v_batch.batch_id
                    || CASE SQLSTATE WHEN '23505' THEN ' reason=duplicate mapping key'
                                     ELSE ' reason=invalid or missing mapping field' END;
        END;
    END IF;

    WITH incompatibilities AS (
        SELECT tenant_id,attribute_id,'definition shape' AS reason FROM public.attribute_definition
         WHERE code COLLATE "C" !~ '^[a-z][a-z0-9_-]{0,79}$' OR name !~ '[^[:space:]]'
        UNION ALL
        SELECT tenant_id, min(attribute_id::text)::uuid,'duplicate tenant code'
          FROM public.attribute_definition GROUP BY tenant_id,code HAVING count(*)>1
        UNION ALL
        SELECT a.tenant_id,a.attribute_id,'authorized mapping required'
          FROM public.attribute_definition a LEFT JOIN pg_temp.hu010_map m USING (tenant_id,attribute_id)
         WHERE m.attribute_id IS NULL AND (a.data_type IN ('NUMBER','OPTION')
            OR (a.category_id IS NULL AND (a.required OR EXISTS (
                SELECT 1 FROM public.product_attribute_value v WHERE (v.tenant_id,v.attribute_id)=(a.tenant_id,a.attribute_id))))
            OR EXISTS (SELECT 1 FROM public.product_attribute_value v JOIN public.product p USING (tenant_id,product_id)
                WHERE (v.tenant_id,v.attribute_id)=(a.tenant_id,a.attribute_id) AND p.structure_type='VARIANT'))
        UNION ALL
        SELECT m.tenant_id,m.attribute_id,'invalid or surplus mapping'
          FROM pg_temp.hu010_map m LEFT JOIN public.attribute_definition a USING (tenant_id,attribute_id)
         WHERE a.attribute_id IS NULL OR m.legacy_type<>a.data_type
            OR NOT CASE a.data_type WHEN 'NUMBER' THEN m.target_type IN ('INTEGER','DECIMAL')
                WHEN 'OPTION' THEN m.target_type IN ('SINGLE_SELECT','MULTI_SELECT') ELSE m.target_type=a.data_type END
            OR (m.categories IS NOT NULL AND (a.category_id IS NOT NULL OR jsonb_typeof(m.categories)<>'array'))
            OR (a.category_id IS NULL AND (a.required OR EXISTS (SELECT 1 FROM public.product_attribute_value v
                WHERE (v.tenant_id,v.attribute_id)=(a.tenant_id,a.attribute_id))) AND m.categories IS NULL)
            OR (m.options IS NOT NULL AND (a.data_type<>'OPTION' OR jsonb_typeof(m.options)<>'array'))
            OR (a.data_type='OPTION' AND m.options IS NULL)
            OR (m.archive_variants IS NOT NULL AND jsonb_typeof(m.archive_variants)<>'array')
            OR (a.data_type NOT IN ('NUMBER','OPTION') AND m.categories IS NULL AND m.archive_variants IS NULL)
    )
    SELECT count(*),min(tenant_id::text || '/' || attribute_id::text || ' ' || reason)
    INTO v_count,v_bad FROM incompatibilities;
    IF v_count>0 THEN RAISE EXCEPTION 'HU-010.1 incompatible definitions count=% first=%',v_count,v_bad; END IF;
END $$;

ALTER TABLE public.product_attribute_value RENAME TO product_attribute_value_legacy;
ALTER TABLE public.attribute_definition RENAME TO attribute_definition_legacy;
ALTER TABLE public.product_attribute_value_legacy DROP CONSTRAINT fk_pav_product,
    ADD CONSTRAINT fk_pav_legacy_product FOREIGN KEY (tenant_id,product_id)
        REFERENCES public.product(tenant_id,product_id) ON DELETE RESTRICT ON UPDATE RESTRICT;

CREATE TABLE public.attribute_definition (
    tenant_id uuid NOT NULL REFERENCES public.tenant(tenant_id) ON DELETE RESTRICT ON UPDATE RESTRICT,
    attribute_id uuid NOT NULL DEFAULT gen_random_uuid(),
    code varchar(80) COLLATE "C" NOT NULL CHECK (code ~ '^[a-z][a-z0-9_-]{0,79}$'),
    name varchar(140) NOT NULL CHECK (name ~ '[^[:space:]]'),
    description text,
    data_type varchar(20) NOT NULL CHECK (data_type IN
        ('TEXT','INTEGER','DECIMAL','BOOLEAN','DATE','SINGLE_SELECT','MULTI_SELECT')),
    unit_code varchar(32) COLLATE "C" CHECK (unit_code IS NULL OR
        (data_type IN ('INTEGER','DECIMAL') AND unit_code ~ '^[A-Z][A-Z0-9_]{0,31}$')),
    status varchar(8) NOT NULL DEFAULT 'ACTIVE' CHECK (status IN ('ACTIVE','INACTIVE','DELETED')),
    public_visible boolean NOT NULL DEFAULT false,
    public_filter boolean NOT NULL DEFAULT false CHECK (NOT public_filter OR public_visible),
    presentation_order integer CHECK (presentation_order >= 0),
    version bigint NOT NULL DEFAULT 0 CHECK (version >= 0),
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT pk_hu010_definition PRIMARY KEY (tenant_id,attribute_id),
    UNIQUE (attribute_id),
    UNIQUE (tenant_id,code),
    UNIQUE (tenant_id,attribute_id,data_type)
);

CREATE TABLE public.attribute_option (
    tenant_id uuid NOT NULL,
    attribute_id uuid NOT NULL,
    option_id uuid NOT NULL DEFAULT gen_random_uuid(),
    data_type varchar(20) NOT NULL CHECK (data_type IN ('SINGLE_SELECT','MULTI_SELECT')),
    label varchar(140) NOT NULL CHECK (label ~ '[^[:space:]]'
        AND label COLLATE "C" = regexp_replace(label,'^[[:space:]]+|[[:space:]]+$','','g') COLLATE "C"),
    status varchar(8) NOT NULL DEFAULT 'ACTIVE' CHECK (status IN ('ACTIVE','INACTIVE','DELETED')),
    presentation_order integer CHECK (presentation_order >= 0),
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now(),
    PRIMARY KEY (tenant_id,attribute_id,option_id),
    FOREIGN KEY (tenant_id,attribute_id,data_type)
        REFERENCES public.attribute_definition(tenant_id,attribute_id,data_type) ON DELETE RESTRICT ON UPDATE RESTRICT
);
CREATE UNIQUE INDEX uq_hu010_option_label ON public.attribute_option
    (tenant_id,attribute_id,(casefold(label COLLATE pg_catalog.pg_unicode_fast) COLLATE "C"));

CREATE TABLE public.category_attribute (
    tenant_id uuid NOT NULL,
    category_id uuid NOT NULL,
    attribute_id uuid NOT NULL,
    association_id uuid NOT NULL DEFAULT gen_random_uuid(),
    required boolean NOT NULL,
    recorded_at timestamptz NOT NULL,
    ended_at timestamptz CHECK (ended_at IS NULL OR ended_at >= recorded_at),
    PRIMARY KEY (tenant_id,association_id),
    FOREIGN KEY (tenant_id,category_id) REFERENCES public.category(tenant_id,category_id) ON DELETE RESTRICT ON UPDATE RESTRICT,
    FOREIGN KEY (tenant_id,attribute_id) REFERENCES public.attribute_definition(tenant_id,attribute_id) ON DELETE RESTRICT ON UPDATE RESTRICT
);
CREATE UNIQUE INDEX uq_hu010_association_live ON public.category_attribute(tenant_id,category_id,attribute_id) WHERE ended_at IS NULL;
CREATE INDEX ix_hu010_association_definition ON public.category_attribute(tenant_id,attribute_id,category_id);
CREATE INDEX ix_hu010_association_category ON public.category_attribute(tenant_id,category_id,attribute_id);

CREATE TABLE public.product_attribute_value (
    tenant_id uuid NOT NULL,
    product_id uuid NOT NULL,
    attribute_id uuid NOT NULL,
    value_id uuid NOT NULL DEFAULT gen_random_uuid(),
    data_type varchar(20) NOT NULL,
    product_structure_type varchar(20) NOT NULL CHECK (product_structure_type IN ('SIMPLE','COMPOSITE','VARIABLE')),
    unit_code_snapshot varchar(32) COLLATE "C",
    unit_snapshot_known boolean NOT NULL DEFAULT true,
    text_value varchar(2000) CHECK (text_value IS NULL OR text_value ~ '[^[:space:]]'),
    integer_value bigint,
    decimal_value numeric(18,6) CHECK (decimal_value NOT IN ('NaN'::numeric,'Infinity'::numeric,'-Infinity'::numeric)),
    boolean_value boolean,
    date_value date CHECK (isfinite(date_value)),
    single_option_id uuid,
    recorded_at timestamptz NOT NULL,
    source_event_at timestamptz,
    ended_at timestamptz CHECK (ended_at IS NULL OR ended_at >= recorded_at),
    CONSTRAINT pk_hu010_value PRIMARY KEY (tenant_id,value_id),
    UNIQUE (tenant_id,value_id,attribute_id,data_type),
    FOREIGN KEY (tenant_id,product_id,product_structure_type)
        REFERENCES public.product(tenant_id,product_id,structure_type) ON DELETE RESTRICT ON UPDATE RESTRICT,
    FOREIGN KEY (tenant_id,attribute_id,data_type)
        REFERENCES public.attribute_definition(tenant_id,attribute_id,data_type) ON DELETE RESTRICT ON UPDATE RESTRICT,
    FOREIGN KEY (tenant_id,attribute_id,single_option_id)
        REFERENCES public.attribute_option(tenant_id,attribute_id,option_id) ON DELETE RESTRICT ON UPDATE RESTRICT,
    CHECK (unit_code_snapshot IS NULL OR (unit_snapshot_known AND data_type IN ('INTEGER','DECIMAL')
        AND unit_code_snapshot ~ '^[A-Z][A-Z0-9_]{0,31}$')),
    CHECK (unit_snapshot_known OR data_type IN ('INTEGER','DECIMAL')),
    CHECK ((text_value IS NOT NULL) = (data_type='TEXT')
       AND (integer_value IS NOT NULL) = (data_type='INTEGER')
       AND (decimal_value IS NOT NULL) = (data_type='DECIMAL')
       AND (boolean_value IS NOT NULL) = (data_type='BOOLEAN')
       AND (date_value IS NOT NULL) = (data_type='DATE')
       AND (single_option_id IS NOT NULL) = (data_type='SINGLE_SELECT'))
);
CREATE UNIQUE INDEX uq_hu010_value_live ON public.product_attribute_value(tenant_id,product_id,attribute_id) WHERE ended_at IS NULL;
CREATE INDEX ix_hu010_value_history ON public.product_attribute_value(tenant_id,product_id,attribute_id,recorded_at,value_id);
CREATE INDEX ix_hu010_value_definition ON public.product_attribute_value(tenant_id,attribute_id,product_id);
CREATE INDEX ix_hu010_value_single ON public.product_attribute_value(tenant_id,attribute_id,single_option_id) WHERE single_option_id IS NOT NULL;

CREATE TABLE public.product_attribute_value_option (
    tenant_id uuid NOT NULL,
    value_id uuid NOT NULL,
    attribute_id uuid NOT NULL,
    option_id uuid NOT NULL,
    data_type varchar(20) NOT NULL DEFAULT 'MULTI_SELECT' CHECK (data_type='MULTI_SELECT'),
    PRIMARY KEY (tenant_id,value_id,option_id),
    FOREIGN KEY (tenant_id,value_id,attribute_id,data_type)
        REFERENCES public.product_attribute_value(tenant_id,value_id,attribute_id,data_type) ON DELETE RESTRICT ON UPDATE RESTRICT,
    FOREIGN KEY (tenant_id,attribute_id,option_id)
        REFERENCES public.attribute_option(tenant_id,attribute_id,option_id) ON DELETE RESTRICT ON UPDATE RESTRICT
);
CREATE INDEX ix_hu010_value_multi ON public.product_attribute_value_option(tenant_id,attribute_id,option_id,value_id);

CREATE TABLE public.attribute_legacy_option_use (
    tenant_id uuid NOT NULL,
    product_id uuid NOT NULL,
    attribute_id uuid NOT NULL,
    option_id uuid NOT NULL,
    PRIMARY KEY (tenant_id,product_id,attribute_id,option_id),
    FOREIGN KEY (tenant_id,product_id,attribute_id)
        REFERENCES public.product_attribute_value_legacy(tenant_id,product_id,attribute_id) ON DELETE RESTRICT ON UPDATE RESTRICT,
    FOREIGN KEY (tenant_id,attribute_id,option_id)
        REFERENCES public.attribute_option(tenant_id,attribute_id,option_id) ON DELETE RESTRICT ON UPDATE RESTRICT
);
CREATE INDEX ix_hu010_option_legacy_use ON public.attribute_legacy_option_use(tenant_id,attribute_id,option_id);

CREATE FUNCTION public.hu010_parse_integer(p_value text) RETURNS bigint
LANGUAGE plpgsql IMMUTABLE STRICT SET search_path = pg_catalog, pg_temp AS $$
BEGIN
    IF p_value COLLATE "C" !~ '^-?[0-9]{1,19}$' THEN
        RAISE EXCEPTION USING ERRCODE='22023', MESSAGE='HU-010.1 invalid integer lexeme';
    END IF;
    RETURN p_value::bigint;
END $$;

CREATE FUNCTION public.hu010_parse_decimal(p_value text) RETURNS numeric
LANGUAGE plpgsql IMMUTABLE STRICT SET search_path = pg_catalog, pg_temp AS $$
BEGIN
    IF p_value COLLATE "C" !~ '^-?[0-9]{1,12}(\.[0-9]{1,6})?$' THEN
        RAISE EXCEPTION USING ERRCODE='22023', MESSAGE='HU-010.1 invalid decimal lexeme';
    END IF;
    RETURN p_value::numeric(18,6);
END $$;

CREATE FUNCTION public.hu010_parse_date(p_value text) RETURNS date
LANGUAGE plpgsql IMMUTABLE STRICT SET search_path = pg_catalog, pg_temp AS $$
BEGIN
    IF p_value COLLATE "C" !~ '^[0-9]{4}-[0-9]{2}-[0-9]{2}$' THEN
        RAISE EXCEPTION USING ERRCODE='22023', MESSAGE='HU-010.1 invalid date lexeme';
    END IF;
    RETURN p_value::date;
END $$;

CREATE TEMP TABLE hu010_option_map (
    tenant_id uuid NOT NULL,
    attribute_id uuid NOT NULL,
    legacy jsonb NOT NULL CHECK (legacy <> 'null'::jsonb),
    option_id uuid NOT NULL,
    label varchar(140) NOT NULL,
    PRIMARY KEY (tenant_id,attribute_id,legacy),
    UNIQUE (tenant_id,attribute_id,option_id)
) ON COMMIT DROP;
CREATE TEMP TABLE hu010_variant_map (
    tenant_id uuid NOT NULL,
    attribute_id uuid NOT NULL,
    product_id uuid NOT NULL,
    PRIMARY KEY (tenant_id,attribute_id,product_id)
) ON COMMIT DROP;
CREATE TEMP TABLE hu010_value_map (
    tenant_id uuid NOT NULL,
    product_id uuid NOT NULL,
    attribute_id uuid NOT NULL,
    option_id uuid NOT NULL,
    PRIMARY KEY (tenant_id,product_id,attribute_id,option_id)
) ON COMMIT DROP;

DO $$
DECLARE
    d record;
    v record;
    v_type text;
    v_set jsonb;
    v_option uuid;
    v_values uuid[];
    v_scalar text;
    v_time timestamptz := clock_timestamp();
    v_phase text := 'definition';
    v_scope text;
BEGIN
    FOR d IN
        SELECT a.*,m.target_type,m.options,m.categories,m.archive_variants
        FROM public.attribute_definition_legacy a LEFT JOIN pg_temp.hu010_map m USING (tenant_id,attribute_id)
        ORDER BY a.tenant_id,a.attribute_id
    LOOP
        v_scope := d.tenant_id::text || '/' || d.attribute_id::text;
        v_type := coalesce(d.target_type,d.data_type);
        v_phase := 'definition';
        INSERT INTO public.attribute_definition
            (tenant_id,attribute_id,code,name,data_type,created_at,updated_at)
        VALUES (d.tenant_id,d.attribute_id,d.code,d.name,v_type,d.created_at,v_time);

        v_phase := 'category association';
        IF d.category_id IS NOT NULL THEN
            INSERT INTO public.category_attribute(tenant_id,category_id,attribute_id,required,recorded_at)
            VALUES (d.tenant_id,d.category_id,d.attribute_id,d.required,v_time);
        ELSIF d.categories IS NOT NULL THEN
            IF EXISTS (SELECT 1 FROM jsonb_array_elements(d.categories) AS c(item)
                WHERE jsonb_typeof(item) <> 'object' OR jsonb_typeof(item->'required') IS DISTINCT FROM 'boolean'
                   OR jsonb_typeof(item->'category_id') IS DISTINCT FROM 'string'
                   OR item - ARRAY['category_id','required'] <> '{}'::jsonb) THEN
                RAISE EXCEPTION USING ERRCODE='22023', MESSAGE='Malformed category mapping';
            END IF;
            INSERT INTO public.category_attribute(tenant_id,category_id,attribute_id,required,recorded_at)
            SELECT d.tenant_id,c.category_id,d.attribute_id,c.required,v_time
              FROM jsonb_to_recordset(d.categories) c(category_id uuid,required boolean);
        END IF;

        v_phase := 'option mapping';
        IF d.data_type='OPTION' THEN
            IF EXISTS (SELECT 1 FROM jsonb_array_elements(d.options) AS o(item)
                WHERE jsonb_typeof(item) <> 'object' OR jsonb_typeof(item->'option_id') IS DISTINCT FROM 'string'
                   OR jsonb_typeof(item->'label') IS DISTINCT FROM 'string'
                   OR item - ARRAY['legacy','option_id','label'] <> '{}'::jsonb) THEN
                RAISE EXCEPTION USING ERRCODE='22023', MESSAGE='Malformed option mapping';
            END IF;
            INSERT INTO pg_temp.hu010_option_map
            SELECT d.tenant_id,d.attribute_id,item->'legacy',(item->>'option_id')::uuid,item->>'label'
              FROM jsonb_array_elements(d.options) o(item);
            IF d.options_json IS NOT NULL AND jsonb_typeof(d.options_json)<>'array' THEN
                RAISE EXCEPTION USING ERRCODE='22023', MESSAGE='Unknown legacy option collection';
            END IF;
            IF EXISTS (SELECT 1 FROM jsonb_array_elements(d.options_json) AS l(entry)
                WHERE NOT EXISTS (SELECT 1 FROM pg_temp.hu010_option_map m
                    WHERE (m.tenant_id,m.attribute_id,m.legacy)=(d.tenant_id,d.attribute_id,l.entry))) THEN
                RAISE EXCEPTION USING ERRCODE='22023', MESSAGE='Legacy options not fully mapped';
            END IF;
            INSERT INTO public.attribute_option(tenant_id,attribute_id,option_id,data_type,label)
            SELECT tenant_id,attribute_id,option_id,v_type,label FROM pg_temp.hu010_option_map
            WHERE (tenant_id,attribute_id)=(d.tenant_id,d.attribute_id);
        ELSIF d.options_json IS NOT NULL THEN
            RAISE EXCEPTION USING ERRCODE='22023', MESSAGE='Unexpected legacy options';
        END IF;
        v_phase := 'variant mapping';
        INSERT INTO pg_temp.hu010_variant_map
        SELECT d.tenant_id,d.attribute_id,entry::uuid
          FROM jsonb_array_elements_text(d.archive_variants) AS v(entry);
    END LOOP;

    FOR v IN
        SELECT l.*,p.structure_type,a.data_type
          FROM public.product_attribute_value_legacy l
          JOIN public.attribute_definition a USING (tenant_id,attribute_id)
          JOIN public.product p USING (tenant_id,product_id)
         ORDER BY l.tenant_id,l.product_id,l.attribute_id
    LOOP
        v_phase := 'value mapping';
        v_scope := v.tenant_id::text || '/' || v.product_id::text || '/' || v.attribute_id::text;
        v_type := v.data_type;
        v_scalar := v.value_json #>> '{}';
        v_values := NULL;
        IF v.value_json = 'null'::jsonb OR NOT (CASE v_type
            WHEN 'TEXT' THEN jsonb_typeof(v.value_json)='string' AND char_length(v_scalar)<=2000 AND v_scalar ~ '[^[:space:]]'
            WHEN 'INTEGER' THEN jsonb_typeof(v.value_json)='number'
            WHEN 'DECIMAL' THEN jsonb_typeof(v.value_json)='number'
            WHEN 'BOOLEAN' THEN jsonb_typeof(v.value_json)='boolean'
            WHEN 'DATE' THEN jsonb_typeof(v.value_json)='string'
            WHEN 'MULTI_SELECT' THEN jsonb_typeof(v.value_json)='array'
            WHEN 'SINGLE_SELECT' THEN true
            ELSE false END) THEN
            RAISE EXCEPTION USING ERRCODE='22023', MESSAGE='Incompatible legacy JSON value';
        END IF;
        IF v_type='INTEGER' THEN PERFORM public.hu010_parse_integer(v_scalar); END IF;
        IF v_type='DECIMAL' THEN PERFORM public.hu010_parse_decimal(v_scalar); END IF;
        IF v_type='DATE' THEN PERFORM public.hu010_parse_date(v_scalar); END IF;
        IF v_type IN ('SINGLE_SELECT','MULTI_SELECT') THEN
            v_set := CASE WHEN v_type='SINGLE_SELECT' THEN jsonb_build_array(v.value_json) ELSE v.value_json END;
            IF jsonb_array_length(v_set)=0 THEN
                RAISE EXCEPTION USING ERRCODE='22023', MESSAGE='Empty legacy selection requires review';
            END IF;
            FOR v_option IN
                SELECT m.option_id FROM jsonb_array_elements(v_set) AS e(entry)
                LEFT JOIN pg_temp.hu010_option_map m
                  ON (m.tenant_id,m.attribute_id,m.legacy)=(v.tenant_id,v.attribute_id,e.entry)
            LOOP
                INSERT INTO pg_temp.hu010_value_map VALUES (v.tenant_id,v.product_id,v.attribute_id,v_option);
            END LOOP;
            SELECT array_agg(option_id ORDER BY option_id) INTO v_values FROM pg_temp.hu010_value_map
            WHERE (tenant_id,product_id,attribute_id)=(v.tenant_id,v.product_id,v.attribute_id);
        END IF;

        IF v.structure_type='VARIANT' THEN
            IF NOT EXISTS (SELECT 1 FROM pg_temp.hu010_variant_map m
                WHERE (m.tenant_id,m.product_id,m.attribute_id)=(v.tenant_id,v.product_id,v.attribute_id)) THEN
                RAISE EXCEPTION USING ERRCODE='22023', MESSAGE='VARIANT archival disposition required';
            END IF;
            INSERT INTO public.attribute_legacy_option_use
            SELECT v.tenant_id,v.product_id,v.attribute_id,option_id FROM unnest(v_values) AS o(option_id);
        ELSE
            -- Durable correlation. V4 has a triplet primary key rather than a value UUID.
            INSERT INTO public.product_attribute_value
                (tenant_id,product_id,attribute_id,value_id,data_type,product_structure_type,unit_snapshot_known,
                 text_value,integer_value,decimal_value,boolean_value,date_value,single_option_id,recorded_at)
            VALUES (v.tenant_id,v.product_id,v.attribute_id,
                md5('hu010-v4:' || v_scope)::uuid,v_type,v.structure_type,v_type NOT IN ('INTEGER','DECIMAL'),
                CASE WHEN v_type='TEXT' THEN v_scalar END,
                CASE WHEN v_type='INTEGER' THEN public.hu010_parse_integer(v_scalar) END,
                CASE WHEN v_type='DECIMAL' THEN public.hu010_parse_decimal(v_scalar) END,
                CASE WHEN v_type='BOOLEAN' THEN v_scalar::boolean END,
                CASE WHEN v_type='DATE' THEN public.hu010_parse_date(v_scalar) END,
                CASE WHEN v_type='SINGLE_SELECT' THEN v_values[1] END,v_time);
            IF v_type='MULTI_SELECT' THEN
                INSERT INTO public.product_attribute_value_option(tenant_id,value_id,attribute_id,option_id)
                SELECT v.tenant_id,md5('hu010-v4:' || v_scope)::uuid,v.attribute_id,option_id
                  FROM unnest(v_values) AS o(option_id);
            END IF;
        END IF;
    END LOOP;

    v_phase := 'mapping reconciliation';
    v_scope := 'sealed-batch';
    IF EXISTS (SELECT 1 FROM pg_temp.hu010_variant_map m
        WHERE NOT EXISTS (SELECT 1 FROM public.product_attribute_value_legacy lv JOIN public.product p USING (tenant_id,product_id)
            WHERE (lv.tenant_id,lv.product_id,lv.attribute_id)=(m.tenant_id,m.product_id,m.attribute_id) AND p.structure_type='VARIANT'))
       OR EXISTS (SELECT 1 FROM pg_temp.hu010_option_map m
            JOIN public.attribute_definition_legacy ld USING (tenant_id,attribute_id)
            WHERE NOT EXISTS (SELECT 1 FROM jsonb_array_elements(ld.options_json) l(entry) WHERE l.entry=m.legacy)
              AND NOT EXISTS (SELECT 1 FROM pg_temp.hu010_value_map mv
                  WHERE (mv.tenant_id,mv.attribute_id,mv.option_id)=(m.tenant_id,m.attribute_id,m.option_id))) THEN
        RAISE EXCEPTION USING ERRCODE='22023', MESSAGE='Surplus legacy mappings';
    END IF;
    IF (SELECT count(*) FROM public.attribute_definition_legacy) <> (SELECT count(*) FROM public.attribute_definition)
       OR (SELECT count(*) FROM public.product_attribute_value_legacy) <>
          (SELECT count(*) FROM public.product_attribute_value)+(SELECT count(*) FROM pg_temp.hu010_variant_map)
       OR (SELECT count(*) FROM pg_temp.hu010_value_map) <>
          (SELECT count(*) FROM public.product_attribute_value WHERE single_option_id IS NOT NULL)
          +(SELECT count(*) FROM public.product_attribute_value_option)
          +(SELECT count(*) FROM public.attribute_legacy_option_use) THEN
        RAISE EXCEPTION USING ERRCODE='22023', MESSAGE='Legacy conversion count mismatch';
    END IF;
EXCEPTION WHEN data_exception OR integrity_constraint_violation THEN
    -- Keep payload and raw parsing errors outside migration diagnostics.
    RAISE EXCEPTION USING ERRCODE=SQLSTATE,
        MESSAGE='HU-010.1 incompatible ' || v_phase || ' count=1 scope=' || coalesce(v_scope,'unknown')
            || CASE SQLSTATE
                WHEN '22003' THEN ' reason=numeric value out of range'
                WHEN '22007' THEN ' reason=invalid date format'
                WHEN '22008' THEN ' reason=invalid date value'
                WHEN '23502' THEN ' reason=missing required field or option mapping'
                WHEN '23503' THEN ' reason=missing or foreign reference'
                WHEN '23505' THEN ' reason=duplicate key, label or option selection'
                WHEN '23514' THEN ' reason=incompatible value or option shape'
                ELSE ' reason=invalid value or mapping' END;
END $$;

DO $$
DECLARE
    v_count bigint;
    v_first text;
BEGIN
    WITH RECURSIVE roots AS (
        SELECT tenant_id,product_id,category_id,true AS primary_path FROM public.product
         WHERE structure_type<>'VARIANT' AND status<>'ARCHIVED'
        UNION ALL
        SELECT s.tenant_id,s.product_id,s.category_id,false FROM public.product_secondary_category s
        JOIN public.product p USING (tenant_id,product_id)
        WHERE p.structure_type<>'VARIANT' AND p.status<>'ARCHIVED'
    ), path(tenant_id,product_id,category_id,primary_path,seen) AS (
        SELECT tenant_id,product_id,category_id,primary_path,ARRAY[category_id] FROM roots
        UNION ALL
        SELECT x.tenant_id,x.product_id,c.parent_category_id,x.primary_path,x.seen || c.parent_category_id
        FROM path x JOIN public.category c USING (tenant_id,category_id)
        WHERE c.parent_category_id IS NOT NULL AND NOT c.parent_category_id=ANY(x.seen)
    ), effective AS (
        SELECT x.tenant_id,x.product_id,a.attribute_id,bool_or(x.primary_path AND a.required) AS required
        FROM path x JOIN public.category c USING (tenant_id,category_id)
        JOIN public.category_attribute a USING (tenant_id,category_id)
        WHERE c.status<>'DELETED' AND a.ended_at IS NULL
        GROUP BY x.tenant_id,x.product_id,a.attribute_id
    ), violations AS (
        SELECT e.tenant_id,e.product_id,e.attribute_id,'ACTIVE required value missing' AS reason FROM effective e
        JOIN public.product p USING (tenant_id,product_id)
        LEFT JOIN public.product_attribute_value v USING (tenant_id,product_id,attribute_id)
        WHERE p.status='ACTIVE' AND e.required AND v.value_id IS NULL
        UNION ALL
        SELECT v.tenant_id,v.product_id,v.attribute_id,'legacy value outside classification' FROM public.product_attribute_value v
        JOIN public.product p USING (tenant_id,product_id)
        LEFT JOIN effective e USING (tenant_id,product_id,attribute_id)
        WHERE p.status<>'ARCHIVED' AND e.attribute_id IS NULL
    )
    SELECT count(*),min(tenant_id::text || '/' || product_id::text || '/' || attribute_id::text || ' ' || reason)
        INTO v_count,v_first FROM violations;
    IF v_count>0 THEN RAISE EXCEPTION 'HU-010.1 incompatible classifications count=% first=%',v_count,v_first; END IF;
END $$;

CREATE FUNCTION public.hu010_lock_catalog(p_tenant uuid) RETURNS void
LANGUAGE plpgsql SET search_path=pg_catalog,pg_temp AS $$
DECLARE
    v_previous text;
BEGIN
    IF p_tenant IS NULL OR current_setting('transaction_isolation') <> 'read committed' THEN
        RAISE EXCEPTION USING ERRCODE='22023', MESSAGE='HU-010.1 tenant and READ COMMITTED required';
    END IF;
    v_previous := current_setting('lock_timeout');
    PERFORM set_config('lock_timeout','3s',true);
    PERFORM pg_advisory_xact_lock(hashtextextended('commercecore:catalog:category:' || p_tenant::text,0));
    PERFORM set_config('lock_timeout',v_previous,true);
END $$;

CREATE FUNCTION public.hu010_create_definition(
    p_tenant uuid,p_id uuid,p_code text,p_name text,p_description text,p_type text,
    p_unit text,p_order integer,p_public boolean,p_filter boolean
) RETURNS uuid
LANGUAGE plpgsql SECURITY DEFINER SET search_path=pg_catalog,pg_temp AS $$
DECLARE v_time timestamptz;
BEGIN
    PERFORM public.hu010_lock_catalog(p_tenant);
    v_time := clock_timestamp();
    INSERT INTO public.attribute_definition
        (tenant_id,attribute_id,code,name,description,data_type,unit_code,presentation_order,
         public_visible,public_filter,created_at,updated_at)
    VALUES (p_tenant,p_id,p_code,p_name,p_description,p_type,p_unit,p_order,
            coalesce(p_public,false),coalesce(p_filter,false),v_time,v_time);
    RETURN p_id;
END $$;

CREATE FUNCTION public.hu010_edit_definition(
    p_tenant uuid,p_id uuid,p_version bigint,p_name text,p_description text,p_unit text,
    p_order integer,p_public boolean,p_filter boolean,p_status text
) RETURNS bigint
LANGUAGE plpgsql SECURITY DEFINER SET search_path=pg_catalog,pg_temp AS $$
DECLARE d public.attribute_definition%ROWTYPE;
BEGIN
    PERFORM public.hu010_lock_catalog(p_tenant);
    SELECT * INTO d FROM public.attribute_definition WHERE (tenant_id,attribute_id)=(p_tenant,p_id);
    IF NOT FOUND OR p_version IS DISTINCT FROM d.version OR d.status='DELETED' THEN
        RAISE EXCEPTION USING ERRCODE='P0001', MESSAGE='HU-010.1 definition version/state conflict';
    END IF;
    IF p_unit IS DISTINCT FROM d.unit_code AND (
        EXISTS (SELECT 1 FROM public.product_attribute_value WHERE (tenant_id,attribute_id)=(p_tenant,p_id))
        OR EXISTS (SELECT 1 FROM public.product_attribute_value_legacy WHERE (tenant_id,attribute_id)=(p_tenant,p_id))) THEN
        RAISE EXCEPTION USING ERRCODE='P0001', MESSAGE='HU-010.1 unit has historical values';
    END IF;
    IF p_status='DELETED' AND (
        EXISTS (SELECT 1 FROM public.category_attribute a JOIN public.category c USING (tenant_id,category_id)
                 WHERE (a.tenant_id,a.attribute_id)=(p_tenant,p_id) AND a.ended_at IS NULL AND c.status<>'DELETED')
        OR EXISTS (SELECT 1 FROM public.product_attribute_value v JOIN public.product p USING (tenant_id,product_id)
                 WHERE (v.tenant_id,v.attribute_id)=(p_tenant,p_id) AND v.ended_at IS NULL AND p.status<>'ARCHIVED')) THEN
        RAISE EXCEPTION USING ERRCODE='P0001', MESSAGE='HU-010.1 definition has protected live references';
    END IF;
    UPDATE public.attribute_definition SET name=p_name,description=p_description,unit_code=p_unit,
        presentation_order=p_order,public_visible=p_public,public_filter=p_filter,status=p_status,
        version=version+1,updated_at=greatest(clock_timestamp(),d.updated_at)
    WHERE (tenant_id,attribute_id,version)=(p_tenant,p_id,p_version);
    IF NOT FOUND THEN RAISE EXCEPTION USING ERRCODE='P0001', MESSAGE='HU-010.1 definition CAS conflict'; END IF;
    RETURN p_version+1;
END $$;

CREATE FUNCTION public.hu010_write_option(
    p_tenant uuid,p_id uuid,p_version bigint,p_option uuid,p_label text,
    p_order integer,p_status text,p_create boolean
) RETURNS bigint
LANGUAGE plpgsql SECURITY DEFINER SET search_path=pg_catalog,pg_temp AS $$
DECLARE
    d public.attribute_definition%ROWTYPE;
    v_time timestamptz;
BEGIN
    PERFORM public.hu010_lock_catalog(p_tenant);
    SELECT * INTO d FROM public.attribute_definition WHERE (tenant_id,attribute_id)=(p_tenant,p_id);
    IF NOT FOUND OR p_version IS DISTINCT FROM d.version OR d.status='DELETED' THEN
        RAISE EXCEPTION USING ERRCODE='P0001', MESSAGE='HU-010.1 definition version/state conflict';
    END IF;
    IF p_create IS NULL OR (p_create AND p_status IS DISTINCT FROM 'ACTIVE') THEN
        RAISE EXCEPTION USING ERRCODE='22023', MESSAGE='HU-010.1 new option must be active';
    END IF;
    v_time := greatest(clock_timestamp(),d.updated_at);
    IF p_create THEN
        INSERT INTO public.attribute_option(tenant_id,attribute_id,option_id,data_type,label,presentation_order,created_at,updated_at)
        VALUES (p_tenant,p_id,p_option,d.data_type,regexp_replace(p_label,'^[[:space:]]+|[[:space:]]+$','','g'),
                p_order,v_time,v_time);
    ELSE
        IF p_status='DELETED' AND (
            EXISTS (SELECT 1 FROM public.product_attribute_value
                     WHERE (tenant_id,attribute_id,single_option_id)=(p_tenant,p_id,p_option))
            OR EXISTS (SELECT 1 FROM public.product_attribute_value_option
                     WHERE (tenant_id,attribute_id,option_id)=(p_tenant,p_id,p_option))
            OR EXISTS (SELECT 1 FROM public.attribute_legacy_option_use
                     WHERE (tenant_id,attribute_id,option_id)=(p_tenant,p_id,p_option))) THEN
            RAISE EXCEPTION USING ERRCODE='P0001', MESSAGE='HU-010.1 option has historical usage';
        END IF;
        UPDATE public.attribute_option SET label=regexp_replace(p_label,'^[[:space:]]+|[[:space:]]+$','','g'),
            presentation_order=p_order,status=p_status,updated_at=v_time
        WHERE (tenant_id,attribute_id,option_id)=(p_tenant,p_id,p_option) AND status<>'DELETED';
        IF NOT FOUND THEN RAISE EXCEPTION USING ERRCODE='P0001', MESSAGE='HU-010.1 unavailable option'; END IF;
    END IF;
    UPDATE public.attribute_definition SET version=version+1,updated_at=v_time
     WHERE (tenant_id,attribute_id,version)=(p_tenant,p_id,p_version);
    IF NOT FOUND THEN RAISE EXCEPTION USING ERRCODE='P0001', MESSAGE='HU-010.1 definition CAS conflict'; END IF;
    RETURN p_version+1;
END $$;

CREATE FUNCTION public.hu010_write_association(
    p_tenant uuid,p_id uuid,p_version bigint,p_category uuid,p_required boolean
) RETURNS bigint
LANGUAGE plpgsql SECURITY DEFINER SET search_path=pg_catalog,pg_temp AS $$
DECLARE
    d public.attribute_definition%ROWTYPE;
    v_time timestamptz;
BEGIN
    PERFORM public.hu010_lock_catalog(p_tenant);
    SELECT * INTO d FROM public.attribute_definition WHERE (tenant_id,attribute_id)=(p_tenant,p_id);
    IF NOT FOUND OR p_version IS DISTINCT FROM d.version OR d.status='DELETED' THEN
        RAISE EXCEPTION USING ERRCODE='P0001', MESSAGE='HU-010.1 definition version/state conflict';
    END IF;
    IF p_required IS NOT NULL AND EXISTS (SELECT 1 FROM public.category
            WHERE (tenant_id,category_id)=(p_tenant,p_category) AND status='DELETED') THEN
        RAISE EXCEPTION USING ERRCODE='P0001', MESSAGE='HU-010.1 unavailable category';
    END IF;
    SELECT greatest(clock_timestamp(),d.updated_at,
        max(greatest(recorded_at,ended_at)) + interval '1 microsecond') INTO v_time
    FROM public.category_attribute WHERE (tenant_id,category_id,attribute_id)=(p_tenant,p_category,p_id);
    UPDATE public.category_attribute SET ended_at=v_time
    WHERE (tenant_id,category_id,attribute_id)=(p_tenant,p_category,p_id) AND ended_at IS NULL;
    IF NOT FOUND AND p_required IS NULL THEN
        RAISE EXCEPTION USING ERRCODE='P0001', MESSAGE='HU-010.1 no live association to close';
    END IF;
    IF p_required IS NOT NULL THEN
        INSERT INTO public.category_attribute(tenant_id,category_id,attribute_id,required,recorded_at)
        VALUES (p_tenant,p_category,p_id,p_required,v_time);
    END IF;
    UPDATE public.attribute_definition SET version=version+1,updated_at=v_time
     WHERE (tenant_id,attribute_id,version)=(p_tenant,p_id,p_version);
    IF NOT FOUND THEN RAISE EXCEPTION USING ERRCODE='P0001', MESSAGE='HU-010.1 definition CAS conflict'; END IF;
    RETURN p_version+1;
END $$;

CREATE FUNCTION public.hu010_write_value(
    p_tenant uuid,p_product uuid,p_version bigint,p_id uuid,p_scalar text,p_options uuid[]
) RETURNS uuid
LANGUAGE plpgsql SECURITY DEFINER SET search_path=pg_catalog,pg_temp AS $$
DECLARE
    d public.attribute_definition%ROWTYPE;
    p public.product%ROWTYPE;
    v_current uuid;
    v_id uuid;
    v_time timestamptz;
    v_withdraw boolean;
    v_option_count integer := coalesce(cardinality(p_options),0);
BEGIN
    PERFORM public.hu010_lock_catalog(p_tenant);
    SELECT * INTO p FROM public.product WHERE (tenant_id,product_id)=(p_tenant,p_product);
    IF NOT FOUND OR p_version IS DISTINCT FROM p.version OR p.status='ARCHIVED' OR p.structure_type='VARIANT' THEN
        RAISE EXCEPTION USING ERRCODE='P0001', MESSAGE='HU-010.1 product version/state conflict';
    END IF;
    SELECT * INTO d FROM public.attribute_definition WHERE (tenant_id,attribute_id)=(p_tenant,p_id);
    IF NOT FOUND OR d.status='DELETED' THEN
        RAISE EXCEPTION USING ERRCODE='P0001', MESSAGE='HU-010.1 unavailable definition';
    END IF;
    v_withdraw := p_scalar IS NULL AND (p_options IS NULL OR (d.data_type='MULTI_SELECT' AND v_option_count=0));
    IF NOT v_withdraw THEN
        IF d.status<>'ACTIVE' THEN RAISE EXCEPTION USING ERRCODE='P0001', MESSAGE='HU-010.1 inactive definition'; END IF;
        IF NOT (CASE d.data_type
            WHEN 'SINGLE_SELECT' THEN p_scalar IS NULL AND v_option_count=1
            WHEN 'MULTI_SELECT' THEN p_scalar IS NULL AND v_option_count>0
            WHEN 'TEXT' THEN p_options IS NULL AND p_scalar ~ '[^[:space:]]' AND char_length(p_scalar)<=2000
            WHEN 'BOOLEAN' THEN p_options IS NULL AND p_scalar IN ('true','false')
            ELSE p_options IS NULL AND p_scalar IS NOT NULL END) THEN
            RAISE EXCEPTION USING ERRCODE='22023', MESSAGE='HU-010.1 value shape mismatch';
        END IF;
        IF v_option_count <> (SELECT count(DISTINCT option_id) FROM unnest(p_options) o(option_id)) THEN
            RAISE EXCEPTION USING ERRCODE='22023', MESSAGE='HU-010.1 duplicate or null selected option';
        END IF;
    END IF;

    SELECT value_id INTO v_current FROM public.product_attribute_value
    WHERE (tenant_id,product_id,attribute_id)=(p_tenant,p_product,p_id) AND ended_at IS NULL;
    IF EXISTS (
        SELECT 1 FROM unnest(p_options) o(option_id)
        LEFT JOIN public.attribute_option a ON (a.tenant_id,a.attribute_id,a.option_id)=(p_tenant,p_id,o.option_id)
        WHERE a.option_id IS NULL OR a.status='DELETED' OR (a.status='INACTIVE'
          AND NOT EXISTS (SELECT 1 FROM public.product_attribute_value v
              WHERE (v.tenant_id,v.value_id,v.single_option_id)=(p_tenant,v_current,o.option_id))
          AND NOT EXISTS (SELECT 1 FROM public.product_attribute_value_option v
              WHERE (v.tenant_id,v.value_id,v.option_id)=(p_tenant,v_current,o.option_id)))
    ) THEN RAISE EXCEPTION USING ERRCODE='P0001', MESSAGE='HU-010.1 unavailable selection option'; END IF;

    SELECT greatest(clock_timestamp(),p.updated_at,
        max(greatest(recorded_at,ended_at)) + interval '1 microsecond') INTO v_time
      FROM public.product_attribute_value WHERE (tenant_id,product_id,attribute_id)=(p_tenant,p_product,p_id);
    UPDATE public.product_attribute_value SET ended_at=v_time
    WHERE (tenant_id,product_id,attribute_id)=(p_tenant,p_product,p_id) AND ended_at IS NULL;
    IF NOT FOUND AND v_withdraw THEN RAISE EXCEPTION USING ERRCODE='P0001', MESSAGE='HU-010.1 no live value to close'; END IF;
    IF NOT v_withdraw THEN
        INSERT INTO public.product_attribute_value
            (tenant_id,product_id,attribute_id,data_type,product_structure_type,unit_code_snapshot,
             text_value,integer_value,decimal_value,boolean_value,date_value,single_option_id,recorded_at)
        VALUES (p_tenant,p_product,p_id,d.data_type,p.structure_type,d.unit_code,
                CASE WHEN d.data_type='TEXT' THEN p_scalar END,
                CASE WHEN d.data_type='INTEGER' THEN public.hu010_parse_integer(p_scalar) END,
                CASE WHEN d.data_type='DECIMAL' THEN public.hu010_parse_decimal(p_scalar) END,
                CASE WHEN d.data_type='BOOLEAN' THEN p_scalar::boolean END,
                CASE WHEN d.data_type='DATE' THEN public.hu010_parse_date(p_scalar) END,
                CASE WHEN d.data_type='SINGLE_SELECT' THEN (array(SELECT unnest(p_options)))[1] END,v_time)
        RETURNING value_id INTO v_id;
        IF d.data_type='MULTI_SELECT' THEN
            INSERT INTO public.product_attribute_value_option(tenant_id,value_id,attribute_id,option_id)
            SELECT p_tenant,v_id,p_id,option_id FROM unnest(p_options) AS sel(option_id) ORDER BY option_id;
        END IF;
    END IF;
    UPDATE public.product SET version=version+1,updated_at=v_time
    WHERE (tenant_id,product_id,version)=(p_tenant,p_product,p_version);
    IF NOT FOUND THEN RAISE EXCEPTION USING ERRCODE='P0001', MESSAGE='HU-010.1 product CAS conflict'; END IF;
    RETURN v_id;
END $$;

-- Deferred assertion protects a split INSERT even for privileged diagnostics.
-- Payload/member changes are unavailable to ordinary and fixture runtime; the
-- only mutation surface builds the whole value in the same function call.
CREATE FUNCTION public.hu010_nonempty_multi() RETURNS trigger
LANGUAGE plpgsql SECURITY DEFINER SET search_path=pg_catalog,pg_temp AS $$
DECLARE v_tenant uuid; v_id uuid;
BEGIN
    IF TG_TABLE_NAME='product_attribute_value' THEN
        v_tenant := NEW.tenant_id; v_id := NEW.value_id;
    ELSE
        v_tenant := OLD.tenant_id; v_id := OLD.value_id;
    END IF;
    IF EXISTS (SELECT 1 FROM public.product_attribute_value
               WHERE (tenant_id,value_id)=(v_tenant,v_id) AND data_type='MULTI_SELECT')
       AND NOT EXISTS (SELECT 1 FROM public.product_attribute_value_option
                       WHERE (tenant_id,value_id)=(v_tenant,v_id)) THEN
        RAISE EXCEPTION USING ERRCODE='23514', MESSAGE='HU-010.1 multi selection requires members';
    END IF;
    RETURN NULL;
END $$;
CREATE CONSTRAINT TRIGGER hu010_multi_value_shape
AFTER INSERT ON public.product_attribute_value DEFERRABLE INITIALLY DEFERRED
FOR EACH ROW EXECUTE FUNCTION public.hu010_nonempty_multi();
CREATE CONSTRAINT TRIGGER hu010_multi_member_shape
AFTER UPDATE OR DELETE ON public.product_attribute_value_option DEFERRABLE INITIALLY DEFERRED
FOR EACH ROW EXECUTE FUNCTION public.hu010_nonempty_multi();

REVOKE ALL ON public.attribute_definition,public.attribute_option,public.category_attribute,
    public.product_attribute_value,public.product_attribute_value_option,public.attribute_definition_legacy,
    public.product_attribute_value_legacy,public.attribute_legacy_option_use FROM PUBLIC, commercecore_runtime;
REVOKE ALL ON FUNCTION public.hu010_parse_integer(text),public.hu010_parse_decimal(text),public.hu010_parse_date(text),
    public.hu010_lock_catalog(uuid),
    public.hu010_create_definition(uuid,uuid,text,text,text,text,text,integer,boolean,boolean),
    public.hu010_edit_definition(uuid,uuid,bigint,text,text,text,integer,boolean,boolean,text),
    public.hu010_write_option(uuid,uuid,bigint,uuid,text,integer,text,boolean),
    public.hu010_write_association(uuid,uuid,bigint,uuid,boolean),
    public.hu010_write_value(uuid,uuid,bigint,uuid,text,uuid[]),
    public.hu010_nonempty_multi() FROM PUBLIC, commercecore_runtime;

INSERT INTO public.permission(permission_code,description) VALUES
    ('ATTRIBUTE_READ','Consultar atributos y opciones'),
    ('ATTRIBUTE_CREATE','Crear definiciones de atributos'),
    ('ATTRIBUTE_UPDATE','Modificar definiciones, características y asociaciones de atributos'),
    ('ATTRIBUTE_DELETE','Dar de baja atributos y opciones autorizadas');

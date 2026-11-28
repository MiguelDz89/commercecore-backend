-- Candidate only, installed as commercecore_owner after V9 in isolated tests.
-- Business guards use SQLSTATE and fixed DETAIL tokens. Native errors retain
-- their original diagnostic fields (in particular constraint name and 55P03).

CREATE FUNCTION public.hu010_definition_for_write(p_tenant uuid,p_id uuid,p_version bigint)
RETURNS public.attribute_definition
LANGUAGE plpgsql SET search_path=pg_catalog,pg_temp AS $$
DECLARE d public.attribute_definition%ROWTYPE;
BEGIN
    IF p_id IS NULL OR p_version IS NULL OR p_version<0 THEN
        RAISE EXCEPTION USING ERRCODE='22023', MESSAGE='Invalid definition mutation key or version';
    END IF;
    PERFORM public.hu010_lock_catalog(p_tenant);
    SELECT * INTO d FROM public.attribute_definition WHERE (tenant_id,attribute_id)=(p_tenant,p_id);
    IF NOT FOUND THEN
        RAISE EXCEPTION USING ERRCODE='CC101', MESSAGE='Definition not found', DETAIL='DEFINITION_MISSING';
    ELSIF p_version<>d.version THEN
        RAISE EXCEPTION USING ERRCODE='CC102', MESSAGE='Definition version conflict', DETAIL='DEFINITION_VERSION';
    ELSIF d.status='DELETED' THEN
        RAISE EXCEPTION USING ERRCODE='CC103', MESSAGE='Definition is deleted', DETAIL='DEFINITION_DELETED';
    END IF;
    RETURN d;
END $$;

CREATE OR REPLACE FUNCTION public.hu010_edit_definition(
    p_tenant uuid,p_id uuid,p_version bigint,p_name text,p_description text,p_unit text,
    p_order integer,p_public boolean,p_filter boolean,p_status text
) RETURNS bigint
LANGUAGE plpgsql SECURITY DEFINER SET search_path=pg_catalog,pg_temp AS $$
DECLARE d public.attribute_definition%ROWTYPE;
BEGIN
    d := public.hu010_definition_for_write(p_tenant,p_id,p_version);
    -- The historical VARIANT archive also protects the original unit rule.
    IF p_unit IS DISTINCT FROM d.unit_code AND (
        EXISTS (SELECT 1 FROM public.product_attribute_value WHERE (tenant_id,attribute_id)=(p_tenant,p_id))
        OR EXISTS (SELECT 1 FROM public.product_attribute_value_legacy WHERE (tenant_id,attribute_id)=(p_tenant,p_id))) THEN
        RAISE EXCEPTION USING ERRCODE='CC104', MESSAGE='Unit has historical values', DETAIL='UNIT_HISTORY';
    END IF;
    IF p_status='DELETED' AND (
        EXISTS (SELECT 1 FROM public.category_attribute a JOIN public.category c USING (tenant_id,category_id)
                 WHERE (a.tenant_id,a.attribute_id)=(p_tenant,p_id) AND a.ended_at IS NULL AND c.status<>'DELETED')
        OR EXISTS (SELECT 1 FROM public.product_attribute_value v JOIN public.product p USING (tenant_id,product_id)
                 WHERE (v.tenant_id,v.attribute_id)=(p_tenant,p_id) AND v.ended_at IS NULL AND p.status<>'ARCHIVED')) THEN
        RAISE EXCEPTION USING ERRCODE='CC104', MESSAGE='Definition has live references', DETAIL='DEFINITION_LIVE_REFERENCES';
    END IF;
    UPDATE public.attribute_definition SET name=p_name,description=p_description,unit_code=p_unit,
        presentation_order=p_order,public_visible=p_public,public_filter=p_filter,status=p_status,
        version=version+1,updated_at=greatest(clock_timestamp(),d.updated_at)
    WHERE (tenant_id,attribute_id,version)=(p_tenant,p_id,p_version);
    IF NOT FOUND THEN
        RAISE EXCEPTION USING ERRCODE='CC106', MESSAGE='Definition compare and set failed', DETAIL='DEFINITION_CAS';
    END IF;
    RETURN p_version+1;
END $$;

CREATE OR REPLACE FUNCTION public.hu010_write_option(
    p_tenant uuid,p_id uuid,p_version bigint,p_option uuid,p_label text,
    p_order integer,p_status text,p_create boolean
) RETURNS bigint
LANGUAGE plpgsql SECURITY DEFINER SET search_path=pg_catalog,pg_temp AS $$
DECLARE
    d public.attribute_definition%ROWTYPE;
    v_status text;
    v_time timestamptz;
BEGIN
    d := public.hu010_definition_for_write(p_tenant,p_id,p_version);
    IF p_create IS NULL OR (p_create AND p_status IS DISTINCT FROM 'ACTIVE') THEN
        RAISE EXCEPTION USING ERRCODE='22023', MESSAGE='New option must be active';
    END IF;
    v_time := greatest(clock_timestamp(),d.updated_at);
    IF p_create THEN
        INSERT INTO public.attribute_option(tenant_id,attribute_id,option_id,data_type,label,presentation_order,created_at,updated_at)
        VALUES (p_tenant,p_id,p_option,d.data_type,regexp_replace(p_label,'^[[:space:]]+|[[:space:]]+$','','g'),
                p_order,v_time,v_time);
    ELSE
        SELECT status INTO v_status FROM public.attribute_option
        WHERE (tenant_id,attribute_id,option_id)=(p_tenant,p_id,p_option);
        IF NOT FOUND THEN
            RAISE EXCEPTION USING ERRCODE='CC101', MESSAGE='Option not found', DETAIL='OPTION_MISSING';
        ELSIF v_status='DELETED' THEN
            RAISE EXCEPTION USING ERRCODE='CC103', MESSAGE='Option is deleted', DETAIL='OPTION_DELETED';
        END IF;
        IF p_status='DELETED' AND (
            EXISTS (SELECT 1 FROM public.product_attribute_value
                     WHERE (tenant_id,attribute_id,single_option_id)=(p_tenant,p_id,p_option))
            OR EXISTS (SELECT 1 FROM public.product_attribute_value_option
                     WHERE (tenant_id,attribute_id,option_id)=(p_tenant,p_id,p_option))
            OR EXISTS (SELECT 1 FROM public.attribute_legacy_option_use
                     WHERE (tenant_id,attribute_id,option_id)=(p_tenant,p_id,p_option))) THEN
            RAISE EXCEPTION USING ERRCODE='CC104', MESSAGE='Option has historical usage', DETAIL='OPTION_HISTORY';
        END IF;
        UPDATE public.attribute_option SET label=regexp_replace(p_label,'^[[:space:]]+|[[:space:]]+$','','g'),
            presentation_order=p_order,status=p_status,updated_at=v_time
        WHERE (tenant_id,attribute_id,option_id)=(p_tenant,p_id,p_option) AND status<>'DELETED';
        IF NOT FOUND THEN
            RAISE EXCEPTION USING ERRCODE='CC106', MESSAGE='Option update failed', DETAIL='OPTION_WRITE';
        END IF;
    END IF;
    UPDATE public.attribute_definition SET version=version+1,updated_at=v_time
    WHERE (tenant_id,attribute_id,version)=(p_tenant,p_id,p_version);
    IF NOT FOUND THEN
        RAISE EXCEPTION USING ERRCODE='CC106', MESSAGE='Definition compare and set failed', DETAIL='DEFINITION_CAS';
    END IF;
    RETURN p_version+1;
END $$;

CREATE OR REPLACE FUNCTION public.hu010_write_association(
    p_tenant uuid,p_id uuid,p_version bigint,p_category uuid,p_required boolean
) RETURNS bigint
LANGUAGE plpgsql SECURITY DEFINER SET search_path=pg_catalog,pg_temp AS $$
DECLARE
    d public.attribute_definition%ROWTYPE;
    v_time timestamptz;
BEGIN
    d := public.hu010_definition_for_write(p_tenant,p_id,p_version);
    IF p_required IS NOT NULL AND EXISTS (SELECT 1 FROM public.category
            WHERE (tenant_id,category_id)=(p_tenant,p_category) AND status='DELETED') THEN
        RAISE EXCEPTION USING ERRCODE='CC103', MESSAGE='Category is deleted', DETAIL='CATEGORY_DELETED';
    END IF;
    SELECT greatest(clock_timestamp(),d.updated_at,
        max(greatest(recorded_at,ended_at)) + interval '1 microsecond') INTO v_time
    FROM public.category_attribute WHERE (tenant_id,category_id,attribute_id)=(p_tenant,p_category,p_id);
    UPDATE public.category_attribute SET ended_at=v_time
    WHERE (tenant_id,category_id,attribute_id)=(p_tenant,p_category,p_id) AND ended_at IS NULL;
    IF NOT FOUND AND p_required IS NULL THEN
        RAISE EXCEPTION USING ERRCODE='CC101', MESSAGE='Live association not found', DETAIL='ASSOCIATION_MISSING';
    END IF;
    IF p_required IS NOT NULL THEN
        INSERT INTO public.category_attribute(tenant_id,category_id,attribute_id,required,recorded_at)
        VALUES (p_tenant,p_category,p_id,p_required,v_time);
    END IF;
    UPDATE public.attribute_definition SET version=version+1,updated_at=v_time
    WHERE (tenant_id,attribute_id,version)=(p_tenant,p_id,p_version);
    IF NOT FOUND THEN
        RAISE EXCEPTION USING ERRCODE='CC106', MESSAGE='Definition compare and set failed', DETAIL='DEFINITION_CAS';
    END IF;
    RETURN p_version+1;
END $$;

-- Private transaction step. Acquires the Catalog lock and validates the product
-- before touching values. A caller must perform the aggregate CAS in the same
-- transaction. A future owner-only orchestrator can include other Product
-- changes in that same CAS. Never grant this function to an application role.
CREATE FUNCTION public.hu010_apply_value_changes(
    p_tenant uuid,p_product uuid,p_version bigint,p_changes jsonb
) RETURNS TABLE (attribute_id uuid,revision_id uuid,mutation_at timestamptz)
LANGUAGE plpgsql SET search_path=pg_catalog,pg_temp AS $$
DECLARE
    d public.attribute_definition%ROWTYPE;
    p public.product%ROWTYPE;
    v_change record;
    v_current uuid;
    v_scalar text;
    v_options uuid[];
    v_option_count integer;
    v_option_error text;
    v_withdraw boolean;
BEGIN
    IF p_product IS NULL OR p_version IS NULL OR p_version<0 THEN
        RAISE EXCEPTION USING ERRCODE='22023', MESSAGE='Invalid product mutation key or version';
    END IF;
    IF jsonb_typeof(p_changes) IS DISTINCT FROM 'array' THEN
        RAISE EXCEPTION USING ERRCODE='22023', MESSAGE='Value changes must be an array';
    END IF;
    IF jsonb_array_length(p_changes)=0 THEN
        RAISE EXCEPTION USING ERRCODE='22023', MESSAGE='Value change command is empty', DETAIL='EMPTY_CHANGES';
    END IF;
    IF EXISTS (SELECT 1 FROM jsonb_array_elements(p_changes) c(entry)
        WHERE CASE WHEN jsonb_typeof(c.entry)='object' THEN
             NOT (c.entry ?| ARRAY['scalar','optionIds'])
             OR c.entry - ARRAY['attributeId','scalar','optionIds'] <> '{}'::jsonb
             OR jsonb_typeof(c.entry->'attributeId') IS DISTINCT FROM 'string'
             OR NOT pg_input_is_valid(c.entry->>'attributeId','uuid')
             OR coalesce(jsonb_typeof(c.entry->'scalar'),'null') NOT IN ('string','null')
             OR coalesce(jsonb_typeof(c.entry->'optionIds'),'null') NOT IN ('array','null')
        ELSE true END) THEN
        RAISE EXCEPTION USING ERRCODE='22023', MESSAGE='Invalid value change shape', DETAIL='CHANGE_SHAPE';
    END IF;
    IF EXISTS (SELECT 1 FROM jsonb_array_elements(p_changes) c(entry)
        GROUP BY (c.entry->>'attributeId')::uuid HAVING count(*)>1) THEN
        RAISE EXCEPTION USING ERRCODE='22023', MESSAGE='Duplicate attribute change', DETAIL='DUPLICATE_ATTRIBUTE';
    END IF;

    PERFORM public.hu010_lock_catalog(p_tenant);
    SELECT * INTO p FROM public.product WHERE (tenant_id,product_id)=(p_tenant,p_product);
    IF NOT FOUND THEN
        RAISE EXCEPTION USING ERRCODE='CC101', MESSAGE='Product not found', DETAIL='PRODUCT_MISSING';
    ELSIF p_version<>p.version THEN
        RAISE EXCEPTION USING ERRCODE='CC102', MESSAGE='Product version conflict', DETAIL='PRODUCT_VERSION';
    ELSIF p.status='ARCHIVED' THEN
        RAISE EXCEPTION USING ERRCODE='CC103', MESSAGE='Product is archived', DETAIL='PRODUCT_ARCHIVED';
    ELSIF p.structure_type='VARIANT' THEN
        RAISE EXCEPTION USING ERRCODE='CC103', MESSAGE='Product is a variant', DETAIL='PRODUCT_VARIANT';
    END IF;

    SELECT greatest(clock_timestamp(),p.updated_at + interval '1 microsecond',
        max(greatest(v.recorded_at,v.ended_at)) + interval '1 microsecond') INTO mutation_at
    FROM jsonb_array_elements(p_changes) c(entry)
    JOIN public.product_attribute_value v ON (v.tenant_id,v.product_id,v.attribute_id)=
        (p_tenant,p_product,(c.entry->>'attributeId')::uuid);

    FOR v_change IN
        SELECT (c.entry->>'attributeId')::uuid AS id,c.entry->>'scalar' AS scalar,c.entry->'optionIds' AS options
        FROM jsonb_array_elements(p_changes) c(entry) ORDER BY id
    LOOP
        SELECT * INTO d FROM public.attribute_definition a WHERE (a.tenant_id,a.attribute_id)=(p_tenant,v_change.id);
        IF NOT FOUND THEN
            RAISE EXCEPTION USING ERRCODE='CC101', MESSAGE='Definition not found', DETAIL='DEFINITION_MISSING';
        ELSIF d.status='DELETED' THEN
            RAISE EXCEPTION USING ERRCODE='CC103', MESSAGE='Definition is deleted', DETAIL='DEFINITION_DELETED';
        END IF;

        v_scalar := v_change.scalar;
        v_options := NULL;
        IF jsonb_typeof(v_change.options)='array' THEN
            IF EXISTS (SELECT 1 FROM jsonb_array_elements(v_change.options) o(item)
                WHERE jsonb_typeof(o.item)<>'string' OR NOT pg_input_is_valid(o.item#>>'{}','uuid')) THEN
                RAISE EXCEPTION USING ERRCODE='22023', MESSAGE='Options must be UUID strings', DETAIL='OPTION_SHAPE';
            END IF;
            v_options := ARRAY(SELECT (o.item#>>'{}')::uuid FROM jsonb_array_elements(v_change.options) o(item));
        END IF;
        v_option_count := coalesce(cardinality(v_options),0);
        v_withdraw := v_scalar IS NULL AND (v_options IS NULL OR (d.data_type='MULTI_SELECT' AND v_option_count=0));
        IF NOT v_withdraw THEN
            IF d.status<>'ACTIVE' THEN
                RAISE EXCEPTION USING ERRCODE='CC103', MESSAGE='Definition is inactive', DETAIL='DEFINITION_INACTIVE';
            END IF;
            IF NOT (CASE d.data_type
                WHEN 'SINGLE_SELECT' THEN v_scalar IS NULL AND v_option_count=1
                WHEN 'MULTI_SELECT' THEN v_scalar IS NULL AND v_option_count>0
                WHEN 'TEXT' THEN v_options IS NULL AND v_scalar ~ '[^[:space:]]' AND char_length(v_scalar)<=2000
                WHEN 'BOOLEAN' THEN v_options IS NULL AND v_scalar IN ('true','false')
                ELSE v_options IS NULL AND v_scalar IS NOT NULL END) THEN
                RAISE EXCEPTION USING ERRCODE='22023', MESSAGE='Invalid typed value shape', DETAIL='VALUE_SHAPE';
            END IF;
            IF v_option_count <> (SELECT count(DISTINCT option_id) FROM unnest(v_options) o(option_id)) THEN
                RAISE EXCEPTION USING ERRCODE='22023', MESSAGE='Duplicate selected option', DETAIL='DUPLICATE_OPTION';
            END IF;
        END IF;

        SELECT v.value_id INTO v_current FROM public.product_attribute_value v
        WHERE (v.tenant_id,v.product_id,v.attribute_id)=(p_tenant,p_product,v_change.id) AND v.ended_at IS NULL;
        IF v_withdraw AND v_current IS NULL THEN
            RAISE EXCEPTION USING ERRCODE='CC101', MESSAGE='Live value not found', DETAIL='VALUE_MISSING';
        END IF;

        SELECT CASE
            WHEN bool_or(a.option_id IS NULL) THEN 'SELECTION_OPTION_MISSING'
            WHEN bool_or(a.status='DELETED') THEN 'SELECTION_OPTION_DELETED'
            WHEN bool_or(a.status='INACTIVE'
                AND NOT EXISTS (SELECT 1 FROM public.product_attribute_value v
                    WHERE (v.tenant_id,v.value_id,v.single_option_id)=(p_tenant,v_current,o.option_id))
                AND NOT EXISTS (SELECT 1 FROM public.product_attribute_value_option v
                    WHERE (v.tenant_id,v.value_id,v.option_id)=(p_tenant,v_current,o.option_id)))
                THEN 'SELECTION_OPTION_INACTIVE'
        END INTO v_option_error
        FROM unnest(v_options) o(option_id)
        LEFT JOIN public.attribute_option a ON (a.tenant_id,a.attribute_id,a.option_id)=(p_tenant,v_change.id,o.option_id);
        IF v_option_error IS NOT NULL THEN
            RAISE EXCEPTION USING ERRCODE='CC105', MESSAGE='Unavailable selection option', DETAIL=v_option_error;
        END IF;

        UPDATE public.product_attribute_value v SET ended_at=mutation_at
        WHERE (v.tenant_id,v.value_id)=(p_tenant,v_current) AND v.ended_at IS NULL;
        revision_id := NULL;
        IF NOT v_withdraw THEN
            INSERT INTO public.product_attribute_value
                (tenant_id,product_id,attribute_id,data_type,product_structure_type,unit_code_snapshot,
                 text_value,integer_value,decimal_value,boolean_value,date_value,single_option_id,recorded_at)
            VALUES (p_tenant,p_product,v_change.id,d.data_type,p.structure_type,d.unit_code,
                    CASE WHEN d.data_type='TEXT' THEN v_scalar END,
                    CASE WHEN d.data_type='INTEGER' THEN public.hu010_parse_integer(v_scalar) END,
                    CASE WHEN d.data_type='DECIMAL' THEN public.hu010_parse_decimal(v_scalar) END,
                    CASE WHEN d.data_type='BOOLEAN' THEN v_scalar::boolean END,
                    CASE WHEN d.data_type='DATE' THEN public.hu010_parse_date(v_scalar) END,
                    CASE WHEN d.data_type='SINGLE_SELECT' THEN v_options[1] END,mutation_at)
            RETURNING value_id INTO revision_id;
            IF d.data_type='MULTI_SELECT' THEN
                INSERT INTO public.product_attribute_value_option(tenant_id,value_id,attribute_id,option_id)
                SELECT p_tenant,revision_id,v_change.id,option_id FROM unnest(v_options) o(option_id) ORDER BY option_id;
            END IF;
        END IF;
        attribute_id := v_change.id;
        RETURN NEXT;
    END LOOP;
END $$;

-- A nonempty array supplies one entry per changed attribute. An absent attribute
-- is untouched; null payload and MULTI_SELECT [] close the live revision.
-- An explicit assignment creates a new revision even for an identical payload.
CREATE FUNCTION public.hu010_write_values(
    p_tenant uuid,p_product uuid,p_version bigint,p_changes jsonb
) RETURNS TABLE (version bigint,attribute_id uuid,revision_id uuid)
LANGUAGE plpgsql SECURITY DEFINER SET search_path=pg_catalog,pg_temp AS $$
DECLARE
    v_change record;
    v_time timestamptz;
BEGIN
    FOR v_change IN SELECT * FROM public.hu010_apply_value_changes(p_tenant,p_product,p_version,p_changes)
    LOOP
        v_time := v_change.mutation_at;
        version := p_version+1;
        attribute_id := v_change.attribute_id;
        revision_id := v_change.revision_id;
        RETURN NEXT;
    END LOOP;

    UPDATE public.product p SET version=p.version+1,updated_at=v_time
    WHERE (p.tenant_id,p.product_id,p.version)=(p_tenant,p_product,p_version);
    IF NOT FOUND THEN
        RAISE EXCEPTION USING ERRCODE='CC106', MESSAGE='Product compare and set failed', DETAIL='PRODUCT_CAS';
    END IF;
END $$;

-- Preserve the original signature, scalar/array bind semantics and revision id
-- result. The batch writer owns the only value-mutation CAS.
CREATE OR REPLACE FUNCTION public.hu010_write_value(
    p_tenant uuid,p_product uuid,p_version bigint,p_id uuid,p_scalar text,p_options uuid[]
) RETURNS uuid
LANGUAGE sql SECURITY DEFINER SET search_path=pg_catalog,pg_temp AS $$
    SELECT r.revision_id FROM public.hu010_write_values(p_tenant,p_product,p_version,
        jsonb_build_array(jsonb_build_object('attributeId',p_id,'scalar',p_scalar,
            'optionIds',CASE WHEN p_options IS NOT NULL THEN ARRAY(SELECT unnest(p_options)) END))) r;
$$;

REVOKE ALL ON FUNCTION public.hu010_definition_for_write(uuid,uuid,bigint),
    public.hu010_apply_value_changes(uuid,uuid,bigint,jsonb),
    public.hu010_write_values(uuid,uuid,bigint,jsonb),
    public.hu010_edit_definition(uuid,uuid,bigint,text,text,text,integer,boolean,boolean,text),
    public.hu010_write_option(uuid,uuid,bigint,uuid,text,integer,text,boolean),
    public.hu010_write_association(uuid,uuid,bigint,uuid,boolean),
    public.hu010_write_value(uuid,uuid,bigint,uuid,text,uuid[]) FROM PUBLIC, commercecore_runtime;

CREATE TABLE entornos_demostracion (
    numero      smallint    PRIMARY KEY CHECK (numero BETWEEN 1 AND 99),
    entorno_id  varchar(36),
    estado      varchar(12) NOT NULL CHECK (estado IN ('LIBRE', 'PREPARANDO', 'EN_USO')),
    cambio_en   timestamptz NOT NULL,
    vence_en    timestamptz
);

CREATE TABLE creaciones_demostracion (
    id        uuid        PRIMARY KEY DEFAULT gen_random_uuid(),
    origen    varchar(64) NOT NULL,
    creada_en timestamptz NOT NULL
);

CREATE INDEX creaciones_demostracion_por_fecha ON creaciones_demostracion (creada_en);

CREATE FUNCTION demostracion_reiniciar(numero integer) RETURNS void
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = pg_catalog, pg_temp
AS $funcion$
DECLARE
    origen constant text := 'demo_plantilla';
    destino text;
    pendientes text[];
    insertadas text[] := ARRAY[]::text[];
    tabla text;
    bloqueada boolean;
    avance boolean;
BEGIN
    IF numero IS NULL OR numero < 1 OR numero > 99 THEN
        RAISE EXCEPTION 'Número de entorno de demostración no válido';
    END IF;
    destino := 'demo_' || lpad(numero::text, 2, '0');
    IF NOT EXISTS (SELECT 1 FROM pg_namespace WHERE nspname = destino) THEN
        RAISE EXCEPTION 'El entorno de demostración % no está aprovisionado', destino;
    END IF;
    SELECT array_agg(c.relname::text ORDER BY c.relname) INTO pendientes
    FROM pg_class c
    JOIN pg_namespace n ON n.oid = c.relnamespace
    WHERE n.nspname = origen AND c.relkind = 'r' AND c.relname <> 'flyway_schema_history'
      AND EXISTS (SELECT 1 FROM pg_class d JOIN pg_namespace m ON m.oid = d.relnamespace
                  WHERE m.nspname = destino AND d.relname = c.relname AND d.relkind = 'r');
    IF pendientes IS NULL THEN
        RAISE EXCEPTION 'La plantilla de demostración no está aprovisionada';
    END IF;
    EXECUTE 'TRUNCATE ' || (SELECT string_agg(format('%I.%I', destino, t), ', ') FROM unnest(pendientes) AS t)
            || ' RESTART IDENTITY CASCADE';
    WHILE cardinality(pendientes) > 0 LOOP
        avance := false;
        FOREACH tabla IN ARRAY pendientes LOOP
            SELECT EXISTS (
                SELECT 1
                FROM pg_constraint k
                JOIN pg_class r ON r.oid = k.confrelid
                WHERE k.contype = 'f'
                  AND k.conrelid = format('%I.%I', origen, tabla)::regclass
                  AND k.confrelid <> k.conrelid
                  AND r.relname::text = ANY (pendientes)
            ) INTO bloqueada;
            IF NOT bloqueada THEN
                EXECUTE format('INSERT INTO %I.%I SELECT * FROM %I.%I', destino, tabla, origen, tabla);
                insertadas := insertadas || tabla;
                pendientes := array_remove(pendientes, tabla);
                avance := true;
            END IF;
        END LOOP;
        IF NOT avance THEN
            RAISE EXCEPTION 'Dependencias circulares en la plantilla de demostración';
        END IF;
    END LOOP;
END
$funcion$;

REVOKE ALL ON FUNCTION demostracion_reiniciar(integer) FROM PUBLIC;

DO $permisos$
DECLARE
    rol_app text := current_database() || '_app';
BEGIN
    IF EXISTS (SELECT 1 FROM pg_roles WHERE rolname = rol_app) THEN
        EXECUTE format('GRANT EXECUTE ON FUNCTION demostracion_reiniciar(integer) TO %I', rol_app);
    END IF;
END
$permisos$;

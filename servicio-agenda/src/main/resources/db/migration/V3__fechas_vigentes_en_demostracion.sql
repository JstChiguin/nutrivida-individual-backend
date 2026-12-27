ALTER FUNCTION demostracion_reiniciar(integer) RENAME TO demostracion_copiar_plantilla;

CREATE FUNCTION demostracion_reiniciar(numero integer) RETURNS void
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = pg_catalog, pg_temp
SET timezone = 'America/Santiago'
AS $funcion$
DECLARE
    destino text;
    semanas integer;
    fila record;
BEGIN
    PERFORM public.demostracion_copiar_plantilla(numero);
    destino := 'demo_' || lpad(numero::text, 2, '0');
    EXECUTE format('SELECT ceil(extract(epoch FROM (now() + interval ''1 day'' - min(inicio))) / 604800)::integer '
                   'FROM %I.citas WHERE estado IN (''SOLICITADA'', ''CONFIRMADA'')', destino) INTO semanas;
    IF semanas IS NULL OR semanas <= 0 THEN
        RETURN;
    END IF;
    FOR fila IN EXECUTE format('SELECT id FROM %I.citas ORDER BY inicio DESC', destino) LOOP
        EXECUTE format('UPDATE %I.citas SET inicio = inicio + make_interval(weeks => $1), '
                       'fin = fin + make_interval(weeks => $1) WHERE id = $2', destino) USING semanas, fila.id;
    END LOOP;
    FOR fila IN EXECUTE format('SELECT nutricionista_id, bloque_inicio FROM %I.ocupaciones_agenda '
                               'ORDER BY bloque_inicio DESC', destino) LOOP
        EXECUTE format('UPDATE %I.ocupaciones_agenda SET bloque_inicio = bloque_inicio + make_interval(weeks => $1) '
                       'WHERE nutricionista_id = $2 AND bloque_inicio = $3', destino)
            USING semanas, fila.nutricionista_id, fila.bloque_inicio;
    END LOOP;
    EXECUTE format('UPDATE %I.agenda_bloqueos SET inicio = inicio + make_interval(weeks => $1), '
                   'fin = fin + make_interval(weeks => $1)', destino) USING semanas;
END
$funcion$;

REVOKE ALL ON FUNCTION demostracion_reiniciar(integer) FROM PUBLIC;
REVOKE ALL ON FUNCTION demostracion_copiar_plantilla(integer) FROM PUBLIC;

DO $permisos$
DECLARE
    rol_app text := current_database() || '_app';
BEGIN
    IF EXISTS (SELECT 1 FROM pg_roles WHERE rolname = rol_app) THEN
        EXECUTE format('REVOKE ALL ON FUNCTION demostracion_copiar_plantilla(integer) FROM %I', rol_app);
        EXECUTE format('GRANT EXECUTE ON FUNCTION demostracion_reiniciar(integer) TO %I', rol_app);
    END IF;
END
$permisos$;

DO $$
BEGIN
    IF EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'nutrivida_autenticacion_app') THEN
        REVOKE UPDATE, DELETE ON auditorias FROM nutrivida_autenticacion_app;
        REVOKE INSERT, UPDATE, DELETE ON flyway_schema_history FROM nutrivida_autenticacion_app;
    END IF;
END
$$;

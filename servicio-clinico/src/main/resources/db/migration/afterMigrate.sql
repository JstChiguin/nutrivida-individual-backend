DO $$
BEGIN
    IF EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'nutrivida_clinico_app') THEN
        REVOKE UPDATE, DELETE ON auditorias FROM nutrivida_clinico_app;
        REVOKE INSERT, UPDATE, DELETE ON flyway_schema_history FROM nutrivida_clinico_app;
    END IF;
END
$$;

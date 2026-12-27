DO $$
BEGIN
    IF EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'nutrivida_agenda_app') THEN
        REVOKE UPDATE, DELETE ON auditorias FROM nutrivida_agenda_app;
        REVOKE INSERT, UPDATE, DELETE ON flyway_schema_history FROM nutrivida_agenda_app;
    END IF;
END
$$;

#!/bin/sh
set -eu

for dominio in autenticacion clinico agenda; do
    base="nutrivida_${dominio}"
    for funcion in migrador app respaldo restauracion; do
        psql -v ON_ERROR_STOP=1 --username postgres --dbname postgres \
            -v rol="${base}_${funcion}" -v contrasena="$(cat "/run/secrets/${dominio}_${funcion}")" <<'SQL'
CREATE ROLE :"rol" LOGIN PASSWORD :'contrasena' NOSUPERUSER NOCREATEDB NOCREATEROLE;
SQL
    done
    psql -v ON_ERROR_STOP=1 --username postgres --dbname postgres \
        -v base="$base" -v migrador="${base}_migrador" -v app="${base}_app" \
        -v respaldo="${base}_respaldo" -v restauracion="${base}_restauracion" <<'SQL'
CREATE DATABASE :"base" OWNER :"migrador";
REVOKE ALL ON DATABASE :"base" FROM PUBLIC;
GRANT CONNECT ON DATABASE :"base" TO :"app", :"respaldo", :"restauracion";
GRANT :"migrador" TO :"restauracion";
SQL
    psql -v ON_ERROR_STOP=1 --username postgres --dbname "$base" \
        -v migrador="${base}_migrador" -v app="${base}_app" -v respaldo="${base}_respaldo" <<'SQL'
ALTER SCHEMA public OWNER TO :"migrador";
REVOKE ALL ON SCHEMA public FROM PUBLIC;
GRANT USAGE ON SCHEMA public TO :"app", :"respaldo";
ALTER DEFAULT PRIVILEGES FOR ROLE :"migrador" IN SCHEMA public GRANT SELECT, INSERT, UPDATE, DELETE ON TABLES TO :"app";
ALTER DEFAULT PRIVILEGES FOR ROLE :"migrador" IN SCHEMA public GRANT SELECT ON TABLES TO :"respaldo";
SQL
done

psql -v ON_ERROR_STOP=1 --username postgres --dbname postgres -c "REVOKE CONNECT ON DATABASE postgres FROM PUBLIC"
psql -v ON_ERROR_STOP=1 --username postgres --dbname postgres -c "REVOKE CONNECT ON DATABASE template1 FROM PUBLIC"

#!/bin/sh
set -u

contenedor="${NUTRIVIDA_PG_CONTENEDOR:-nutrivida-pg-postgresql-1}"
fallas=0

ejecutar() {
    docker exec "$contenedor" psql -v ON_ERROR_STOP=1 -q -t -A -U "$1" -d "$2" -c "$3" >/dev/null 2>&1
}

debe_permitir() {
    if ejecutar "$2" "$3" "$4"; then echo "CORRECTO  $1"; else echo "FALLA     $1"; fallas=$((fallas + 1)); fi
}

debe_negar() {
    if ejecutar "$2" "$3" "$4"; then echo "FALLA     $1"; fallas=$((fallas + 1)); else echo "CORRECTO  $1"; fi
}

for dominio in autenticacion clinico agenda; do
    base="nutrivida_$dominio"
    app="${base}_app"
    debe_permitir "$dominio: la aplicación lee sus datos" "$app" "$base" "SELECT count(*) FROM auditorias"
    debe_negar "$dominio: la aplicación no crea tablas" "$app" "$base" "CREATE TABLE intrusa (id int)"
    debe_negar "$dominio: la aplicación no elimina tablas" "$app" "$base" "DROP TABLE auditorias"
    debe_negar "$dominio: la aplicación no altera la bitácora" "$app" "$base" "UPDATE auditorias SET operacion = operacion"
    debe_negar "$dominio: la aplicación no borra la bitácora" "$app" "$base" "DELETE FROM auditorias"
    debe_negar "$dominio: la aplicación no modifica el historial de migraciones" "$app" "$base" "DELETE FROM flyway_schema_history"
    debe_permitir "$dominio: el respaldo lee" "${base}_respaldo" "$base" "SELECT count(*) FROM auditorias"
    debe_negar "$dominio: el respaldo no escribe" "${base}_respaldo" "$base" "DELETE FROM auditorias"
    for otro in autenticacion clinico agenda; do
        [ "$otro" = "$dominio" ] && continue
        debe_negar "$dominio: la aplicación no se conecta a $otro" "$app" "nutrivida_$otro" "SELECT 1"
        debe_negar "$dominio: el respaldo no se conecta a $otro" "${base}_respaldo" "nutrivida_$otro" "SELECT 1"
    done
    debe_negar "$dominio: la aplicación no se conecta a la base administrativa" "$app" postgres "SELECT 1"
done

echo "Comprobaciones fallidas: $fallas"
[ "$fallas" -eq 0 ]

package cl.nutrivida.comun.pruebas;

import org.springframework.jdbc.core.JdbcTemplate;

import java.util.List;

public final class BaseDatosPruebas {

    private BaseDatosPruebas() {
    }

    public static void vaciar(JdbcTemplate plantilla) {
        List<String> tablas = plantilla.queryForList(
                "select tablename from pg_tables where schemaname = 'public' and tablename <> 'flyway_schema_history'",
                String.class);
        plantilla.execute("truncate table " + String.join(", ", tablas) + " cascade");
    }

    public static long contar(JdbcTemplate plantilla, String tablaYCondicion, Object... parametros) {
        return plantilla.queryForObject("select count(*) from " + tablaYCondicion, Long.class, parametros);
    }
}

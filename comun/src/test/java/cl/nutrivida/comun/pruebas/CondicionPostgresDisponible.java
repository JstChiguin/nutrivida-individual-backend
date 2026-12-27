package cl.nutrivida.comun.pruebas;

import org.junit.jupiter.api.extension.ConditionEvaluationResult;
import org.junit.jupiter.api.extension.ExecutionCondition;
import org.junit.jupiter.api.extension.ExtensionContext;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;

public class CondicionPostgresDisponible implements ExecutionCondition {

    private static final String SERVIDOR_POR_DEFECTO = "jdbc:postgresql://localhost:55432";

    @Override
    public ConditionEvaluationResult evaluateExecutionCondition(ExtensionContext contexto) {
        String servidor = System.getenv().getOrDefault("NUTRIVIDA_PG_SERVIDOR_PRUEBAS", SERVIDOR_POR_DEFECTO);
        String usuario = System.getenv().getOrDefault("NUTRIVIDA_PG_USUARIO_PRUEBAS", "postgres");
        String contrasena = System.getenv().getOrDefault("NUTRIVIDA_PG_CONTRASENA_PRUEBAS", "");
        DriverManager.setLoginTimeout(3);
        try (Connection conexion = DriverManager.getConnection(servidor + "/postgres", usuario, contrasena)) {
            return ConditionEvaluationResult.enabled("PostgreSQL disponible: " + conexion.getMetaData().getDatabaseProductVersion());
        } catch (SQLException excepcion) {
            return ConditionEvaluationResult.disabled("PostgreSQL no disponible en " + servidor);
        }
    }
}

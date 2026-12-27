package cl.nutrivida.comun.demostracion;

import org.springframework.jdbc.core.simple.JdbcClient;

public record AccesoPublico(JdbcClient cliente) {
}

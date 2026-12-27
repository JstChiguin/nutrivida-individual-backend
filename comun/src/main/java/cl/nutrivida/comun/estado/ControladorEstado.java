package cl.nutrivida.comun.estado;

import io.swagger.v3.oas.annotations.Hidden;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.Map;

@Hidden
@RestController
@RequestMapping("/api/v1/estado")
public class ControladorEstado {

    private static final int ESPERA_VALIDACION_SEGUNDOS = 2;

    private final DataSource fuenteDeDatos;

    public ControladorEstado(DataSource fuenteDeDatos) {
        this.fuenteDeDatos = fuenteDeDatos;
    }

    @GetMapping
    public ResponseEntity<Map<String, String>> consultar() {
        boolean disponible = baseDeDatosDisponible();
        return ResponseEntity.status(disponible ? HttpStatus.OK : HttpStatus.SERVICE_UNAVAILABLE)
                .cacheControl(CacheControl.noStore())
                .body(Map.of("estado", disponible ? "disponible" : "iniciando"));
    }

    private boolean baseDeDatosDisponible() {
        try (Connection conexion = fuenteDeDatos.getConnection()) {
            return conexion.isValid(ESPERA_VALIDACION_SEGUNDOS);
        } catch (SQLException excepcion) {
            return false;
        }
    }
}

package cl.nutrivida.comun.demostracion;

import io.swagger.v3.oas.annotations.Hidden;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Hidden
@RestController
@ConditionalOnProperty(name = "nutrivida.demostracion.habilitada", havingValue = "true")
@RequestMapping("/api/v1/internos/demostracion")
public class ControladorReinicioDemostracion {

    private final ServicioReinicioEntorno servicio;

    public ControladorReinicioDemostracion(ServicioReinicioEntorno servicio) {
        this.servicio = servicio;
    }

    @PostMapping("/{numero}/reinicio")
    @PreAuthorize("hasRole('SERVICIO_INTERNO') and hasAuthority('PERMISO_DEMOSTRACION_REINICIAR')")
    public ResponseEntity<Void> reiniciar(@PathVariable int numero) {
        String solicitado;
        try {
            solicitado = ContextoInquilino.nombreDe(numero);
        } catch (IllegalArgumentException excepcion) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST).build();
        }
        if (!ContextoInquilino.actual().filter(solicitado::equals).isPresent()) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
        }
        servicio.reiniciar(solicitado);
        return ResponseEntity.noContent().build();
    }
}

package cl.nutrivida.autenticacion.controlador;

import cl.nutrivida.autenticacion.demostracion.ServicioEntornosDemostracion;
import cl.nutrivida.autenticacion.repositorio.AlmacenRevocaciones;
import cl.nutrivida.comun.demostracion.ContextoInquilino;
import org.springframework.beans.factory.ObjectProvider;
import io.swagger.v3.oas.annotations.Hidden;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.Map;

@Hidden
@RestController
@RequestMapping("/api/v1/internos/revocaciones")
@PreAuthorize("hasRole('SERVICIO_INTERNO') and hasAuthority('PERMISO_REVOCACIONES_CONSULTAR')")
public class ControladorRevocacionesInternas {

    private final AlmacenRevocaciones almacenRevocaciones;

    private final ServicioEntornosDemostracion entornos;

    public ControladorRevocacionesInternas(AlmacenRevocaciones almacenRevocaciones,
                                           ObjectProvider<ServicioEntornosDemostracion> entornos) {
        this.almacenRevocaciones = almacenRevocaciones;
        this.entornos = entornos.getIfAvailable();
    }

    @GetMapping
    public Map<String, Boolean> consultar(@RequestParam String usuarioId, @RequestParam String identificadorToken,
                                          @RequestParam long emitidoMs,
                                          @RequestParam(required = false) String entorno) {
        if (entornos != null) {
            String inquilino = ContextoInquilino.actual().orElse(null);
            if (!entornos.estaVigente(inquilino, entorno)) {
                return Map.of("revocado", true);
            }
        }
        return Map.of("revocado",
                almacenRevocaciones.estaRevocado(identificadorToken, usuarioId, Instant.ofEpochMilli(emitidoMs)));
    }
}

package cl.nutrivida.autenticacion.demostracion;

import cl.nutrivida.autenticacion.dto.RespuestaSesion;
import cl.nutrivida.comun.seguridad.UsuarioAutenticado;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Optional;

@RestController
@ConditionalOnProperty(name = "nutrivida.demostracion.habilitada", havingValue = "true")
@RequestMapping("/api/v1/demostracion")
public class ControladorDemostracion {

    private final ServicioEntornosDemostracion servicio;
    private final VerificadorTurnstile verificador;

    public ControladorDemostracion(ServicioEntornosDemostracion servicio, VerificadorTurnstile verificador) {
        this.servicio = servicio;
        this.verificador = verificador;
    }

    @GetMapping("/estado")
    public RespuestaEstadoDemostracion estado() {
        return servicio.estado();
    }

    @PostMapping("/sesiones")
    public RespuestaSesion iniciar(@Valid @RequestBody SolicitudSesionDemostracion solicitud,
                                   HttpServletRequest peticion) {
        Optional<UsuarioAutenticado> sesion = sesionActual();
        if (sesion.isEmpty()) {
            verificador.exigir(solicitud.tokenVerificacion(), peticion.getRemoteAddr());
        }
        return servicio.iniciar(solicitud.rol(), peticion.getRemoteAddr(), sesion);
    }

    @DeleteMapping("/sesiones/actual")
    public ResponseEntity<Void> cerrar() {
        sesionActual().ifPresent(servicio::cerrar);
        return ResponseEntity.noContent().build();
    }

    private Optional<UsuarioAutenticado> sesionActual() {
        Authentication autenticacion = SecurityContextHolder.getContext().getAuthentication();
        if (autenticacion != null && autenticacion.getPrincipal() instanceof UsuarioAutenticado usuario) {
            return Optional.of(usuario);
        }
        return Optional.empty();
    }
}

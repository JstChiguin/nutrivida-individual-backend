package cl.nutrivida.comun.auditoria;

import io.swagger.v3.oas.annotations.Hidden;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;

@Hidden
@RestController
@RequestMapping("/api/v1/internos/auditorias")
@PreAuthorize("hasRole('SERVICIO_INTERNO') and hasAuthority('PERMISO_AUDITORIAS_CONSULTAR')")
public class ControladorAuditoriasInternas {

    private final ConsultaAuditorias consultaAuditorias;

    public ControladorAuditoriasInternas(ConsultaAuditorias consultaAuditorias) {
        this.consultaAuditorias = consultaAuditorias;
    }

    @GetMapping
    public ConsultaAuditorias.Lote consultar(
            @RequestParam(required = false) String entidad,
            @RequestParam(required = false) String entidadId,
            @RequestParam(required = false) String operacion,
            @RequestParam(required = false) String usuarioId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant desde,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant hasta,
            @RequestParam(defaultValue = "20") int limite) {
        return consultaAuditorias.masRecientes(
                new ConsultaAuditorias.Filtro(entidad, entidadId, operacion, usuarioId, desde, hasta), limite);
    }
}

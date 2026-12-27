package cl.nutrivida.clinico.controlador;

import cl.nutrivida.clinico.servicio.ServicioAuditoriaFederada;
import cl.nutrivida.comun.auditoria.ConsultaAuditorias;
import cl.nutrivida.comun.auditoria.RegistroAuditoria;
import cl.nutrivida.comun.paginacion.PaginaRespuesta;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;

@RestController
@RequestMapping("/api/v1/auditorias")
@PreAuthorize("hasRole('ADMINISTRADOR')")
@Tag(name = "Auditorías", description = "Consulta de la bitácora de operaciones importantes")
public class ControladorAuditorias {

    private final ServicioAuditoriaFederada servicioAuditoriaFederada;

    public ControladorAuditorias(ServicioAuditoriaFederada servicioAuditoriaFederada) {
        this.servicioAuditoriaFederada = servicioAuditoriaFederada;
    }

    @GetMapping
    @Operation(summary = "Lista las auditorías de los tres servicios, de la más reciente a la más antigua")
    public PaginaRespuesta<RegistroAuditoria> listarAuditorias(
            @RequestParam(required = false) String entidad,
            @RequestParam(required = false) String entidadId,
            @RequestParam(required = false) String operacion,
            @RequestParam(required = false) String usuarioId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant desde,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant hasta,
            @RequestParam(defaultValue = "0") int pagina,
            @RequestParam(defaultValue = "20") int tamano) {
        return servicioAuditoriaFederada.listar(
                new ConsultaAuditorias.Filtro(entidad, entidadId, operacion, usuarioId, desde, hasta), pagina, tamano);
    }
}

package cl.nutrivida.comun.auditoria;

import java.time.Instant;
import java.util.Map;

public record RegistroAuditoria(
        String id,
        String servicioOrigen,
        String entidad,
        String entidadId,
        String operacion,
        String usuarioId,
        String rol,
        Map<String, Object> detalle,
        Instant fecha) {
}

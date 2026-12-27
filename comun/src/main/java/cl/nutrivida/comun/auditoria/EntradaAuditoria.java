package cl.nutrivida.comun.auditoria;

import cl.nutrivida.comun.persistencia.GeneradorIdentificadores;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

@Entity
@Table(name = "auditorias")
public class EntradaAuditoria {

    @Id
    private String id;
    private String servicioOrigen;
    private String entidad;
    private String entidadId;
    private String operacion;
    private String usuarioId;
    private String rol;
    @JdbcTypeCode(SqlTypes.JSON)
    private Map<String, Object> detalle;
    private Instant fecha;

    protected EntradaAuditoria() {
    }

    public EntradaAuditoria(String servicioOrigen, String entidad, String entidadId, String operacion, String usuarioId,
                            String rol, Map<String, Object> detalle, Instant fecha) {
        this.id = GeneradorIdentificadores.nuevo();
        this.servicioOrigen = servicioOrigen;
        this.entidad = entidad;
        this.entidadId = entidadId;
        this.operacion = operacion;
        this.usuarioId = usuarioId;
        this.rol = rol;
        this.detalle = detalle == null ? new LinkedHashMap<>() : new LinkedHashMap<>(detalle);
        this.fecha = fecha;
    }

    public RegistroAuditoria comoRegistro() {
        return new RegistroAuditoria(id, servicioOrigen, entidad, entidadId, operacion, usuarioId, rol, detalle, fecha);
    }
}

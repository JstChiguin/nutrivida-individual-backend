package cl.nutrivida.clinico.modelo;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;

@Entity
@Table(name = "solicitudes_contacto")
public class SolicitudContacto {

    @Id
    private String id;

    private String nombre;

    private String correo;

    private String telefono;

    private String mensaje;

    @Enumerated(EnumType.STRING)
    private EstadoSolicitud estado;

    private String claveDuplicado;

    private Instant creadoEn;

    private Instant actualizadoEn;

    protected SolicitudContacto() {
    }

    public SolicitudContacto(String id,
            String nombre,
            String correo,
            String telefono,
            String mensaje,
            EstadoSolicitud estado,
            String claveDuplicado,
            Instant creadoEn,
            Instant actualizadoEn) {
        this.id = id;
        this.nombre = nombre;
        this.correo = correo;
        this.telefono = telefono;
        this.mensaje = mensaje;
        this.estado = estado;
        this.claveDuplicado = claveDuplicado;
        this.creadoEn = creadoEn;
        this.actualizadoEn = actualizadoEn;
    }

    public String id() {
        return id;
    }

    public String nombre() {
        return nombre;
    }

    public String correo() {
        return correo;
    }

    public String telefono() {
        return telefono;
    }

    public String mensaje() {
        return mensaje;
    }

    public EstadoSolicitud estado() {
        return estado;
    }

    public String claveDuplicado() {
        return claveDuplicado;
    }

    public Instant creadoEn() {
        return creadoEn;
    }

    public Instant actualizadoEn() {
        return actualizadoEn;
    }

    public enum EstadoSolicitud {
        PENDIENTE,
        EN_REVISION,
        RESUELTA
    }

    public SolicitudContacto conEstado(EstadoSolicitud nuevoEstado) {
        return new SolicitudContacto(id, nombre, correo, telefono, mensaje, nuevoEstado, claveDuplicado, creadoEn,
                Instant.now());
    }
}

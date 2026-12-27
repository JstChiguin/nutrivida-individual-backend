package cl.nutrivida.autenticacion.modelo;

import cl.nutrivida.comun.seguridad.Rol;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.time.Instant;

@Entity
@Table(name = "usuarios")
public class Usuario {

    @Id
    private String id;
    private String correo;
    private String hashContrasena;
    private String nombreCompleto;
    @Enumerated(EnumType.STRING)
    private Rol rol;
    private boolean activo;
    private Instant creadoEn;
    private Instant actualizadoEn;
    private Instant ultimoAcceso;
    @Version
    private Long version;

    protected Usuario() {
    }

    public Usuario(String id,
                   String correo,
                   String hashContrasena,
                   String nombreCompleto,
                   Rol rol,
                   boolean activo,
                   Instant creadoEn,
                   Instant actualizadoEn,
                   Instant ultimoAcceso,
                   Long version) {
        this.id = id;
        this.correo = correo;
        this.hashContrasena = hashContrasena;
        this.nombreCompleto = nombreCompleto;
        this.rol = rol;
        this.activo = activo;
        this.creadoEn = creadoEn;
        this.actualizadoEn = actualizadoEn;
        this.ultimoAcceso = ultimoAcceso;
        this.version = version;
    }

    public String id() {
        return id;
    }

    public String correo() {
        return correo;
    }

    public String hashContrasena() {
        return hashContrasena;
    }

    public String nombreCompleto() {
        return nombreCompleto;
    }

    public Rol rol() {
        return rol;
    }

    public boolean activo() {
        return activo;
    }

    public Instant creadoEn() {
        return creadoEn;
    }

    public Instant actualizadoEn() {
        return actualizadoEn;
    }

    public Instant ultimoAcceso() {
        return ultimoAcceso;
    }

    public Long version() {
        return version;
    }

    public static final String HASH_BLOQUEADO = "!CUENTA-BLOQUEADA-SIN-CONTRASENA";

    public Usuario conDatosPersonales(String nuevoNombreCompleto, String nuevoCorreo) {
        return new Usuario(id, nuevoCorreo, hashContrasena, nuevoNombreCompleto, rol, activo, creadoEn, Instant.now(),
                ultimoAcceso, version);
    }

    public Usuario conEstado(boolean nuevoEstado) {
        return new Usuario(id, correo, hashContrasena, nombreCompleto, rol, nuevoEstado, creadoEn, Instant.now(),
                ultimoAcceso, version);
    }

    public Usuario conRol(Rol nuevoRol) {
        return new Usuario(id, correo, hashContrasena, nombreCompleto, nuevoRol, activo, creadoEn, Instant.now(),
                ultimoAcceso, version);
    }

    public Usuario conHashContrasena(String nuevoHash) {
        return new Usuario(id, correo, nuevoHash, nombreCompleto, rol, activo, creadoEn, Instant.now(), ultimoAcceso,
                version);
    }

    public Usuario conUltimoAcceso(Instant instante) {
        return new Usuario(id, correo, hashContrasena, nombreCompleto, rol, activo, creadoEn, actualizadoEn, instante,
                version);
    }
}

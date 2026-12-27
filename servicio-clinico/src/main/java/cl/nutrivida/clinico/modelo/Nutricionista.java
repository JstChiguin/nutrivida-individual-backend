package cl.nutrivida.clinico.modelo;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OrderColumn;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import org.hibernate.annotations.Fetch;
import org.hibernate.annotations.FetchMode;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "nutricionistas")
public class Nutricionista {

    @Id
    private String id;

    private String usuarioId;

    private String nombreCompleto;

    private String titulo;

    @ElementCollection(fetch = FetchType.EAGER)
    @Fetch(FetchMode.SUBSELECT)
    @CollectionTable(name = "nutricionista_especialidades", joinColumns = @JoinColumn(name = "nutricionista_id"))
    @OrderColumn(name = "posicion")
    @Column(name = "especialidad")
    private List<String> especialidades;

    private String biografia;

    private String fotoUrl;

    @ElementCollection(fetch = FetchType.EAGER)
    @Fetch(FetchMode.SUBSELECT)
    @CollectionTable(name = "nutricionista_servicios", joinColumns = @JoinColumn(name = "nutricionista_id"))
    @OrderColumn(name = "posicion")
    @Column(name = "servicio_id")
    private List<String> serviciosIds;

    private boolean activo;

    private Instant creadoEn;

    private Instant actualizadoEn;

    @Version
    private Long version;

    protected Nutricionista() {
    }

    public Nutricionista(String id,
            String usuarioId,
            String nombreCompleto,
            String titulo,
            List<String> especialidades,
            String biografia,
            String fotoUrl,
            List<String> serviciosIds,
            boolean activo,
            Instant creadoEn,
            Instant actualizadoEn,
            Long version) {
        this.id = id;
        this.usuarioId = usuarioId;
        this.nombreCompleto = nombreCompleto;
        this.titulo = titulo;
        this.especialidades = especialidades == null ? new ArrayList<>() : new ArrayList<>(especialidades);
        this.biografia = biografia;
        this.fotoUrl = fotoUrl;
        this.serviciosIds = serviciosIds == null ? new ArrayList<>() : new ArrayList<>(serviciosIds);
        this.activo = activo;
        this.creadoEn = creadoEn;
        this.actualizadoEn = actualizadoEn;
        this.version = version;
    }

    public String id() {
        return id;
    }

    public String usuarioId() {
        return usuarioId;
    }

    public String nombreCompleto() {
        return nombreCompleto;
    }

    public String titulo() {
        return titulo;
    }

    public List<String> especialidades() {
        return especialidades;
    }

    public String biografia() {
        return biografia;
    }

    public String fotoUrl() {
        return fotoUrl;
    }

    public List<String> serviciosIds() {
        return serviciosIds;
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

    public Long version() {
        return version;
    }

    public Nutricionista conPerfil(String nuevoNombre, String nuevoTitulo, List<String> nuevasEspecialidades,
                                   String nuevaBiografia, String nuevaFotoUrl, List<String> nuevosServicios) {
        return new Nutricionista(id, usuarioId, nuevoNombre, nuevoTitulo, nuevasEspecialidades, nuevaBiografia,
                nuevaFotoUrl, nuevosServicios, activo, creadoEn, Instant.now(), version);
    }

    public Nutricionista conEstado(boolean nuevoEstado) {
        return new Nutricionista(id, usuarioId, nombreCompleto, titulo, especialidades, biografia, fotoUrl,
                serviciosIds, nuevoEstado, creadoEn, Instant.now(), version);
    }
}

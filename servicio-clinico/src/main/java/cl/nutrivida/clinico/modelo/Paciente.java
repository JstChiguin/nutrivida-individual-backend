package cl.nutrivida.clinico.modelo;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.Convert;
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
@Table(name = "pacientes")
public class Paciente {

    @Id
    private String id;

    private String usuarioId;

    private String nombreCompleto;

    private String rut;

    private String correo;

    private String telefono;

    @Convert(converter = ConversorFechaIso.class)
    private String fechaNacimiento;

    private String sexo;

    private String direccion;

    private boolean activo;

    @ElementCollection(fetch = FetchType.EAGER)
    @Fetch(FetchMode.SUBSELECT)
    @CollectionTable(name = "paciente_nutricionistas", joinColumns = @JoinColumn(name = "paciente_id"))
    @OrderColumn(name = "posicion")
    @Column(name = "nutricionista_id")
    private List<String> nutricionistasAutorizados;

    private Instant creadoEn;

    private Instant actualizadoEn;

    @Version
    private Long version;

    protected Paciente() {
    }

    public Paciente(String id,
            String usuarioId,
            String nombreCompleto,
            String rut,
            String correo,
            String telefono,
            String fechaNacimiento,
            String sexo,
            String direccion,
            boolean activo,
            List<String> nutricionistasAutorizados,
            Instant creadoEn,
            Instant actualizadoEn,
            Long version) {
        this.id = id;
        this.usuarioId = usuarioId;
        this.nombreCompleto = nombreCompleto;
        this.rut = rut;
        this.correo = correo;
        this.telefono = telefono;
        this.fechaNacimiento = fechaNacimiento;
        this.sexo = sexo;
        this.direccion = direccion;
        this.activo = activo;
        this.nutricionistasAutorizados = nutricionistasAutorizados == null ? new ArrayList<>() : new ArrayList<>(nutricionistasAutorizados);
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

    public String rut() {
        return rut;
    }

    public String correo() {
        return correo;
    }

    public String telefono() {
        return telefono;
    }

    public String fechaNacimiento() {
        return fechaNacimiento;
    }

    public String sexo() {
        return sexo;
    }

    public String direccion() {
        return direccion;
    }

    public boolean activo() {
        return activo;
    }

    public List<String> nutricionistasAutorizados() {
        return nutricionistasAutorizados;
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

    public boolean tieneAutorizado(String nutricionistaId) {
        return nutricionistasAutorizados.contains(nutricionistaId);
    }

    public Paciente conDatosPersonales(String nuevoNombre, String nuevoRut, String nuevoTelefono,
                                       String nuevaFechaNacimiento, String nuevoSexo, String nuevaDireccion) {
        return new Paciente(id, usuarioId, nuevoNombre, nuevoRut, correo, nuevoTelefono, nuevaFechaNacimiento,
                nuevoSexo, nuevaDireccion, activo, nutricionistasAutorizados, creadoEn, Instant.now(), version);
    }

    public Paciente conEstado(boolean nuevoEstado) {
        return new Paciente(id, usuarioId, nombreCompleto, rut, correo, telefono, fechaNacimiento, sexo, direccion,
                nuevoEstado, nutricionistasAutorizados, creadoEn, Instant.now(), version);
    }

    public void autorizar(String nutricionistaId) {
        if (!nutricionistasAutorizados.contains(nutricionistaId)) {
            nutricionistasAutorizados.add(nutricionistaId);
        }
    }

    public void retirarAutorizacion(String nutricionistaId) {
        nutricionistasAutorizados.remove(nutricionistaId);
    }
}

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
@Table(name = "servicios")
public class ServicioNutricional {

    @Id
    private String id;

    private String nombre;

    private String descripcion;

    private String categoria;

    private int duracionMinutos;

    private int precioReferencial;

    private boolean activo;

    private Instant creadoEn;

    private Instant actualizadoEn;

    @Version
    private Long version;

    @Column(name = "dirigido_a")
    private String dirigidoA;

    private String desarrollo;

    private String preparacion;

    @ElementCollection(fetch = FetchType.EAGER)
    @Fetch(FetchMode.SUBSELECT)
    @CollectionTable(name = "servicio_incluye", joinColumns = @JoinColumn(name = "servicio_id"))
    @OrderColumn(name = "posicion")
    @Column(name = "elemento")
    private List<String> incluye = new ArrayList<>();

    protected ServicioNutricional() {
    }

    public ServicioNutricional(String id,
            String nombre,
            String descripcion,
            String categoria,
            int duracionMinutos,
            int precioReferencial,
            boolean activo,
            Instant creadoEn,
            Instant actualizadoEn,
            Long version) {
        this.id = id;
        this.nombre = nombre;
        this.descripcion = descripcion;
        this.categoria = categoria;
        this.duracionMinutos = duracionMinutos;
        this.precioReferencial = precioReferencial;
        this.activo = activo;
        this.creadoEn = creadoEn;
        this.actualizadoEn = actualizadoEn;
        this.version = version;
    }

    public String id() {
        return id;
    }

    public String nombre() {
        return nombre;
    }

    public String descripcion() {
        return descripcion;
    }

    public String categoria() {
        return categoria;
    }

    public int duracionMinutos() {
        return duracionMinutos;
    }

    public int precioReferencial() {
        return precioReferencial;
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

    public String dirigidoA() {
        return dirigidoA;
    }

    public String desarrollo() {
        return desarrollo;
    }

    public String preparacion() {
        return preparacion;
    }

    public List<String> incluye() {
        return incluye == null ? List.of() : List.copyOf(incluye);
    }

    public ServicioNutricional conFicha(String nuevoDirigidoA, List<String> nuevoIncluye, String nuevoDesarrollo,
                                        String nuevaPreparacion) {
        ServicioNutricional copia = new ServicioNutricional(id, nombre, descripcion, categoria, duracionMinutos,
                precioReferencial, activo, creadoEn, actualizadoEn, version);
        copia.dirigidoA = nuevoDirigidoA;
        copia.desarrollo = nuevoDesarrollo;
        copia.preparacion = nuevaPreparacion;
        copia.incluye = nuevoIncluye == null ? new ArrayList<>() : new ArrayList<>(nuevoIncluye);
        return copia;
    }

    public ServicioNutricional conDatos(String nuevoNombre, String nuevaDescripcion, String nuevaCategoria,
                                        int nuevaDuracion, int nuevoPrecio) {
        return new ServicioNutricional(id, nuevoNombre, nuevaDescripcion, nuevaCategoria, nuevaDuracion, nuevoPrecio,
                activo, creadoEn, Instant.now(), version).conFicha(dirigidoA, incluye, desarrollo, preparacion);
    }

    public ServicioNutricional conEstado(boolean nuevoEstado) {
        return new ServicioNutricional(id, nombre, descripcion, categoria, duracionMinutos, precioReferencial,
                nuevoEstado, creadoEn, Instant.now(), version).conFicha(dirigidoA, incluye, desarrollo, preparacion);
    }
}

package cl.nutrivida.clinico.modelo;

import jakarta.persistence.CascadeType;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderColumn;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import org.hibernate.annotations.Fetch;
import org.hibernate.annotations.FetchMode;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "planes_alimentarios")
public class PlanAlimentario {

    @Id
    private String id;
    private String pacienteId;
    private String nutricionistaId;
    private int numeroVersion;
    @Enumerated(EnumType.STRING)
    private EstadoPlan estado;
    @Convert(converter = ConversorFechaIso.class)
    private String vigenteDesde;
    @Convert(converter = ConversorFechaIso.class)
    private String vigenteHasta;
    @ElementCollection(fetch = FetchType.EAGER)
    @Fetch(FetchMode.SUBSELECT)
    @CollectionTable(name = "plan_objetivos", joinColumns = @JoinColumn(name = "plan_id"))
    @OrderColumn(name = "posicion")
    @Column(name = "objetivo")
    private List<String> objetivos;
    @OneToMany(cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.EAGER)
    @Fetch(FetchMode.SUBSELECT)
    @JoinColumn(name = "plan_id", nullable = false, updatable = false)
    @OrderColumn(name = "posicion")
    private List<ComidaDePlan> comidas;
    private String recomendacionesGenerales;
    private String planAnteriorId;
    private Instant creadoEn;
    @Version
    private Long version;

    protected PlanAlimentario() {
    }

    public PlanAlimentario(String id, String pacienteId, String nutricionistaId, int numeroVersion, EstadoPlan estado,
                           String vigenteDesde, String vigenteHasta, List<String> objetivos, List<Comida> comidas,
                           String recomendacionesGenerales, String planAnteriorId, Instant creadoEn, Long version) {
        this.id = id;
        this.pacienteId = pacienteId;
        this.nutricionistaId = nutricionistaId;
        this.numeroVersion = numeroVersion;
        this.estado = estado;
        this.vigenteDesde = vigenteDesde;
        this.vigenteHasta = vigenteHasta;
        this.objetivos = objetivos == null ? new ArrayList<>() : new ArrayList<>(objetivos);
        this.comidas = new ArrayList<>();
        if (comidas != null) {
            comidas.forEach(comida -> this.comidas.add(new ComidaDePlan(comida)));
        }
        this.recomendacionesGenerales = recomendacionesGenerales;
        this.planAnteriorId = planAnteriorId;
        this.creadoEn = creadoEn;
        this.version = version;
    }

    public enum EstadoPlan {
        VIGENTE,
        REEMPLAZADO,
        FINALIZADO
    }

    public record Comida(String nombre, String horario, List<AlimentoPorcion> alimentos, String recomendaciones) {
    }

    public record AlimentoPorcion(String alimento, double cantidad, String unidad) {
    }

    public void cambiarEstado(EstadoPlan nuevoEstado) {
        estado = nuevoEstado;
    }

    public String id() {
        return id;
    }

    public String pacienteId() {
        return pacienteId;
    }

    public String nutricionistaId() {
        return nutricionistaId;
    }

    public int numeroVersion() {
        return numeroVersion;
    }

    public EstadoPlan estado() {
        return estado;
    }

    public String vigenteDesde() {
        return vigenteDesde;
    }

    public String vigenteHasta() {
        return vigenteHasta;
    }

    public List<String> objetivos() {
        return objetivos;
    }

    public List<Comida> comidas() {
        return comidas.stream().map(ComidaDePlan::comoComida).toList();
    }

    public String recomendacionesGenerales() {
        return recomendacionesGenerales;
    }

    public String planAnteriorId() {
        return planAnteriorId;
    }

    public Instant creadoEn() {
        return creadoEn;
    }
}

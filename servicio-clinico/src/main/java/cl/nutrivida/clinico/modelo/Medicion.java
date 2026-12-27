package cl.nutrivida.clinico.modelo;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.MapKeyColumn;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import org.hibernate.annotations.Fetch;
import org.hibernate.annotations.FetchMode;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

@Entity
@Table(name = "mediciones")
public class Medicion {

    @Id
    private String id;
    private String pacienteId;
    private String nutricionistaId;
    private Instant fecha;
    private double pesoKg;
    private double estaturaCm;
    private double imc;
    private Double cinturaCm;
    @ElementCollection(fetch = FetchType.EAGER)
    @Fetch(FetchMode.SUBSELECT)
    @CollectionTable(name = "medicion_otras", joinColumns = @JoinColumn(name = "medicion_id"))
    @MapKeyColumn(name = "nombre")
    @Column(name = "valor")
    private Map<String, Double> otrasMediciones;
    private String observaciones;
    @Enumerated(EnumType.STRING)
    private EstadoMedicion estado;
    private String motivoAnulacion;
    private Instant creadoEn;
    @Version
    private Long version;

    protected Medicion() {
    }

    public Medicion(String id, String pacienteId, String nutricionistaId, Instant fecha, double pesoKg,
                    double estaturaCm, double imc, Double cinturaCm, Map<String, Double> otrasMediciones,
                    String observaciones, EstadoMedicion estado, String motivoAnulacion, Instant creadoEn,
                    Long version) {
        this.id = id;
        this.pacienteId = pacienteId;
        this.nutricionistaId = nutricionistaId;
        this.fecha = fecha;
        this.pesoKg = pesoKg;
        this.estaturaCm = estaturaCm;
        this.imc = imc;
        this.cinturaCm = cinturaCm;
        this.otrasMediciones = otrasMediciones == null ? new LinkedHashMap<>() : new LinkedHashMap<>(otrasMediciones);
        this.observaciones = observaciones;
        this.estado = estado;
        this.motivoAnulacion = motivoAnulacion;
        this.creadoEn = creadoEn;
        this.version = version;
    }

    public enum EstadoMedicion {
        VIGENTE,
        ANULADA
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

    public Instant fecha() {
        return fecha;
    }

    public double pesoKg() {
        return pesoKg;
    }

    public double estaturaCm() {
        return estaturaCm;
    }

    public double imc() {
        return imc;
    }

    public Double cinturaCm() {
        return cinturaCm;
    }

    public Map<String, Double> otrasMediciones() {
        return otrasMediciones.isEmpty() ? null : otrasMediciones;
    }

    public String observaciones() {
        return observaciones;
    }

    public EstadoMedicion estado() {
        return estado;
    }

    public String motivoAnulacion() {
        return motivoAnulacion;
    }

    public Medicion anulada(String motivo) {
        return new Medicion(id, pacienteId, nutricionistaId, fecha, pesoKg, estaturaCm, imc, cinturaCm,
                otrasMediciones, observaciones, EstadoMedicion.ANULADA, motivo, creadoEn, version);
    }
}

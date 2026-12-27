package cl.nutrivida.agenda.modelo;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Embeddable;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OrderColumn;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import org.hibernate.annotations.Fetch;
import org.hibernate.annotations.FetchMode;
import org.hibernate.annotations.Formula;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "citas")
public class Cita {

    @Id
    private String id;
    private String pacienteId;
    private String nombrePaciente;
    private String nutricionistaId;
    private String nombreNutricionista;
    private String servicioId;
    private String nombreServicio;
    private int duracionMinutos;
    private int precioReferencial;
    private Instant inicio;
    private Instant fin;
    private String motivoConsulta;
    @Enumerated(EnumType.STRING)
    private EstadoCita estado;
    @Formula("(exists (select 1 from pagos p where p.cita_id = id and p.estado = 'APROBADO_SIMULADO'))")
    private boolean pagada;
    @ElementCollection(fetch = FetchType.EAGER)
    @Fetch(FetchMode.SUBSELECT)
    @CollectionTable(name = "cita_eventos", joinColumns = @JoinColumn(name = "cita_id"))
    @OrderColumn(name = "posicion")
    private List<CambioEstado> historialEstados;
    private Instant creadaEn;
    private Instant actualizadaEn;
    @Version
    private Long version;

    protected Cita() {
    }

    public Cita(String id,
                String pacienteId,
                String nombrePaciente,
                String nutricionistaId,
                String nombreNutricionista,
                String servicioId,
                String nombreServicio,
                int duracionMinutos,
                int precioReferencial,
                Instant inicio,
                Instant fin,
                String motivoConsulta,
                EstadoCita estado,
                boolean pagada,
                List<CambioEstado> historialEstados,
                Instant creadaEn,
                Instant actualizadaEn,
                Long version) {
        this.id = id;
        this.pacienteId = pacienteId;
        this.nombrePaciente = nombrePaciente;
        this.nutricionistaId = nutricionistaId;
        this.nombreNutricionista = nombreNutricionista;
        this.servicioId = servicioId;
        this.nombreServicio = nombreServicio;
        this.duracionMinutos = duracionMinutos;
        this.precioReferencial = precioReferencial;
        this.inicio = inicio;
        this.fin = fin;
        this.motivoConsulta = motivoConsulta;
        this.estado = estado;
        this.pagada = pagada;
        this.historialEstados = historialEstados == null ? new ArrayList<>() : new ArrayList<>(historialEstados);
        this.creadaEn = creadaEn;
        this.actualizadaEn = actualizadaEn;
        this.version = version;
    }

    public enum EstadoCita {
        SOLICITADA,
        CONFIRMADA,
        RECHAZADA,
        CANCELADA,
        REALIZADA,
        INASISTENCIA;

        public boolean estaActiva() {
            return this == SOLICITADA || this == CONFIRMADA;
        }

        public boolean puedeCambiarA(EstadoCita destino) {
            return switch (this) {
                case SOLICITADA -> destino == CONFIRMADA || destino == RECHAZADA || destino == CANCELADA;
                case CONFIRMADA -> destino == CANCELADA || destino == REALIZADA || destino == INASISTENCIA;
                default -> false;
            };
        }
    }

    public enum EventoCita {
        SOLICITUD,
        CONFIRMACION,
        RECHAZO,
        CANCELACION,
        REPROGRAMACION,
        ATENCION_REALIZADA,
        INASISTENCIA
    }

    @Embeddable
    public record CambioEstado(@Enumerated(EnumType.STRING) EventoCita evento,
                               @Enumerated(EnumType.STRING) EstadoCita estado, Instant fecha, String usuarioId,
                               String detalle) {
    }

    public String id() {
        return id;
    }

    public String pacienteId() {
        return pacienteId;
    }

    public String nombrePaciente() {
        return nombrePaciente;
    }

    public String nutricionistaId() {
        return nutricionistaId;
    }

    public String nombreNutricionista() {
        return nombreNutricionista;
    }

    public String servicioId() {
        return servicioId;
    }

    public String nombreServicio() {
        return nombreServicio;
    }

    public int duracionMinutos() {
        return duracionMinutos;
    }

    public int precioReferencial() {
        return precioReferencial;
    }

    public Instant inicio() {
        return inicio;
    }

    public Instant fin() {
        return fin;
    }

    public String motivoConsulta() {
        return motivoConsulta;
    }

    public EstadoCita estado() {
        return estado;
    }

    public boolean pagada() {
        return pagada;
    }

    public List<CambioEstado> historialEstados() {
        return historialEstados;
    }

    public Instant creadaEn() {
        return creadaEn;
    }

    public Instant actualizadaEn() {
        return actualizadaEn;
    }

    public Long version() {
        return version;
    }

    public Cita conCambio(EstadoCita nuevoEstado, CambioEstado cambio) {
        return new Cita(id, pacienteId, nombrePaciente, nutricionistaId, nombreNutricionista, servicioId,
                nombreServicio, duracionMinutos, precioReferencial, inicio, fin, motivoConsulta, nuevoEstado, pagada,
                agregarCambio(cambio), creadaEn, Instant.now(), version);
    }

    public Cita reprogramada(Instant nuevoInicio, Instant nuevoFin, EstadoCita nuevoEstado, CambioEstado cambio) {
        return new Cita(id, pacienteId, nombrePaciente, nutricionistaId, nombreNutricionista, servicioId,
                nombreServicio, duracionMinutos, precioReferencial, nuevoInicio, nuevoFin, motivoConsulta, nuevoEstado,
                pagada, agregarCambio(cambio), creadaEn, Instant.now(), version);
    }

    private List<CambioEstado> agregarCambio(CambioEstado cambio) {
        List<CambioEstado> historial = new ArrayList<>(historialEstados);
        historial.add(cambio);
        return historial;
    }
}

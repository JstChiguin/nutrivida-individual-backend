package cl.nutrivida.agenda.modelo;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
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
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import org.hibernate.annotations.Fetch;
import org.hibernate.annotations.FetchMode;

import java.time.DayOfWeek;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "agendas")
public class Agenda {

    @Id
    @Column(name = "nutricionista_id")
    private String id;

    @ElementCollection(fetch = FetchType.EAGER)
    @Fetch(FetchMode.SUBSELECT)
    @CollectionTable(name = "agenda_horarios", joinColumns = @JoinColumn(name = "nutricionista_id"))
    @OrderColumn(name = "posicion")
    private List<BloqueHorario> horariosSemanales;
    @ElementCollection(fetch = FetchType.EAGER)
    @Fetch(FetchMode.SUBSELECT)
    @CollectionTable(name = "agenda_bloqueos", joinColumns = @JoinColumn(name = "nutricionista_id"))
    @OrderColumn(name = "posicion")
    private List<BloqueoAgenda> bloqueos;
    private boolean activa;
    private Instant actualizadaEn;
    @Version
    private Long version;

    protected Agenda() {
    }

    public Agenda(String id, List<BloqueHorario> horariosSemanales, List<BloqueoAgenda> bloqueos, boolean activa,
                  Instant actualizadaEn, Long version) {
        this.id = id;
        this.horariosSemanales = horariosSemanales == null ? new ArrayList<>() : new ArrayList<>(horariosSemanales);
        this.bloqueos = bloqueos == null ? new ArrayList<>() : new ArrayList<>(bloqueos);
        this.activa = activa;
        this.actualizadaEn = actualizadaEn;
        this.version = version;
    }

    public enum TipoBloqueo {
        BLOQUEO,
        AUSENCIA
    }

    @Embeddable
    public record BloqueHorario(
            @NotNull @Enumerated(EnumType.STRING) DayOfWeek dia,
            @NotNull @Pattern(regexp = "^([01]\\d|2[0-3]):[0-5]\\d$", message = "Use el formato HH:mm") String horaInicio,
            @NotNull @Pattern(regexp = "^([01]\\d|2[0-3]):[0-5]\\d$", message = "Use el formato HH:mm") String horaFin) {
    }

    @Embeddable
    public record BloqueoAgenda(String identificador, Instant inicio, Instant fin, String motivo,
                                @Enumerated(EnumType.STRING) TipoBloqueo tipo) {
    }

    public String id() {
        return id;
    }

    public List<BloqueHorario> horariosSemanales() {
        return horariosSemanales;
    }

    public List<BloqueoAgenda> bloqueos() {
        return bloqueos;
    }

    public boolean activa() {
        return activa;
    }

    public Instant actualizadaEn() {
        return actualizadaEn;
    }

    public Long version() {
        return version;
    }

    public Agenda conHorarios(List<BloqueHorario> nuevosHorarios) {
        return new Agenda(id, nuevosHorarios, bloqueos, activa, Instant.now(), version);
    }

    public Agenda conBloqueos(List<BloqueoAgenda> nuevosBloqueos) {
        return new Agenda(id, horariosSemanales, nuevosBloqueos, activa, Instant.now(), version);
    }
}

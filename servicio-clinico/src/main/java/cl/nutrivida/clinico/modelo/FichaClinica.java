package cl.nutrivida.clinico.modelo;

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
import org.hibernate.annotations.Fetch;
import org.hibernate.annotations.FetchMode;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "fichas_clinicas")
public class FichaClinica {

    @Id
    private String id;
    private String pacienteId;
    private String nutricionistaResponsableId;
    private Instant fechaApertura;
    private String motivoConsulta;
    private boolean registraAntecedentes;

    @ElementCollection(fetch = FetchType.EAGER)
    @Fetch(FetchMode.SUBSELECT)
    @CollectionTable(name = "ficha_antecedentes_morbidos", joinColumns = @JoinColumn(name = "ficha_id"))
    @OrderColumn(name = "posicion")
    @Column(name = "valor")
    private List<String> morbidos;

    @ElementCollection(fetch = FetchType.EAGER)
    @Fetch(FetchMode.SUBSELECT)
    @CollectionTable(name = "ficha_antecedentes_quirurgicos", joinColumns = @JoinColumn(name = "ficha_id"))
    @OrderColumn(name = "posicion")
    @Column(name = "valor")
    private List<String> quirurgicos;

    @ElementCollection(fetch = FetchType.EAGER)
    @Fetch(FetchMode.SUBSELECT)
    @CollectionTable(name = "ficha_antecedentes_familiares", joinColumns = @JoinColumn(name = "ficha_id"))
    @OrderColumn(name = "posicion")
    @Column(name = "valor")
    private List<String> familiares;

    @ElementCollection(fetch = FetchType.EAGER)
    @Fetch(FetchMode.SUBSELECT)
    @CollectionTable(name = "ficha_antecedentes_farmacos", joinColumns = @JoinColumn(name = "ficha_id"))
    @OrderColumn(name = "posicion")
    @Column(name = "valor")
    private List<String> farmacos;

    @ElementCollection(fetch = FetchType.EAGER)
    @Fetch(FetchMode.SUBSELECT)
    @CollectionTable(name = "ficha_alergias", joinColumns = @JoinColumn(name = "ficha_id"))
    @OrderColumn(name = "posicion")
    @Column(name = "valor")
    private List<String> alergias;

    @ElementCollection(fetch = FetchType.EAGER)
    @Fetch(FetchMode.SUBSELECT)
    @CollectionTable(name = "ficha_intolerancias", joinColumns = @JoinColumn(name = "ficha_id"))
    @OrderColumn(name = "posicion")
    @Column(name = "valor")
    private List<String> intolerancias;

    @ElementCollection(fetch = FetchType.EAGER)
    @Fetch(FetchMode.SUBSELECT)
    @CollectionTable(name = "ficha_objetivos", joinColumns = @JoinColumn(name = "ficha_id"))
    @OrderColumn(name = "posicion")
    @Column(name = "valor")
    private List<String> objetivosNutricionales;

    private String habitosAlimentarios;
    @Enumerated(EnumType.STRING)
    private NivelActividad actividadNivel;
    private String actividadDescripcion;
    private Integer actividadSesionesPorSemana;
    private boolean registraActividadFisica;
    private String evaluacion;
    private String diagnosticoNutricional;
    private String planIntervencion;
    private String indicaciones;
    @Enumerated(EnumType.STRING)
    private EstadoFicha estado;

    @ElementCollection(fetch = FetchType.EAGER)
    @Fetch(FetchMode.SUBSELECT)
    @CollectionTable(name = "evoluciones", joinColumns = @JoinColumn(name = "ficha_id"))
    @OrderColumn(name = "posicion")
    private List<Evolucion> evoluciones;

    @ElementCollection(fetch = FetchType.EAGER)
    @Fetch(FetchMode.SUBSELECT)
    @CollectionTable(name = "correcciones_ficha", joinColumns = @JoinColumn(name = "ficha_id"))
    @OrderColumn(name = "posicion")
    private List<CorreccionFicha> correcciones;

    private Instant actualizadoEn;
    @Version
    private Long version;

    protected FichaClinica() {
    }

    public FichaClinica(String id, String pacienteId, String nutricionistaResponsableId, Instant fechaApertura,
                        String motivoConsulta, Antecedentes antecedentes, List<String> alergias,
                        List<String> intolerancias, String habitosAlimentarios, ActividadFisica actividadFisica,
                        List<String> objetivosNutricionales, String evaluacion, String diagnosticoNutricional,
                        String planIntervencion, String indicaciones, EstadoFicha estado, List<Evolucion> evoluciones,
                        List<CorreccionFicha> correcciones, Instant actualizadoEn, Long version) {
        this.id = id;
        this.pacienteId = pacienteId;
        this.nutricionistaResponsableId = nutricionistaResponsableId;
        this.fechaApertura = fechaApertura;
        this.motivoConsulta = motivoConsulta;
        this.registraAntecedentes = antecedentes != null;
        this.morbidos = copia(antecedentes == null ? null : antecedentes.morbidos());
        this.quirurgicos = copia(antecedentes == null ? null : antecedentes.quirurgicos());
        this.familiares = copia(antecedentes == null ? null : antecedentes.familiares());
        this.farmacos = copia(antecedentes == null ? null : antecedentes.farmacos());
        this.alergias = copia(alergias);
        this.intolerancias = copia(intolerancias);
        this.habitosAlimentarios = habitosAlimentarios;
        this.registraActividadFisica = actividadFisica != null;
        this.actividadNivel = actividadFisica == null ? null : actividadFisica.nivel();
        this.actividadDescripcion = actividadFisica == null ? null : actividadFisica.descripcion();
        this.actividadSesionesPorSemana = actividadFisica == null ? null : actividadFisica.sesionesPorSemana();
        this.objetivosNutricionales = copia(objetivosNutricionales);
        this.evaluacion = evaluacion;
        this.diagnosticoNutricional = diagnosticoNutricional;
        this.planIntervencion = planIntervencion;
        this.indicaciones = indicaciones;
        this.estado = estado;
        this.evoluciones = copia(evoluciones);
        this.correcciones = copia(correcciones);
        this.actualizadoEn = actualizadoEn;
        this.version = version;
    }

    public enum EstadoFicha {
        ABIERTA,
        CERRADA
    }

    public enum NivelActividad {
        SEDENTARIO,
        LIGERO,
        MODERADO,
        INTENSO
    }

    public record Antecedentes(List<String> morbidos, List<String> quirurgicos, List<String> familiares,
                               List<String> farmacos) {
    }

    public record ActividadFisica(NivelActividad nivel, String descripcion, Integer sesionesPorSemana) {
    }

    @Embeddable
    public record Evolucion(
            String identificador,
            Instant fecha,
            String nutricionistaId,
            String citaId,
            String descripcion,
            String indicaciones,
            String corrigeEvolucionId,
            String motivoCorreccion,
            boolean corregida) {

        Evolucion marcadaComoCorregida() {
            return new Evolucion(identificador, fecha, nutricionistaId, citaId, descripcion, indicaciones,
                    corrigeEvolucionId, motivoCorreccion, true);
        }
    }

    @Embeddable
    public record CorreccionFicha(Instant fecha, String usuarioId, String motivo, String valorAnterior) {
    }

    public void agregarEvolucion(Evolucion evolucion) {
        evoluciones.add(evolucion);
        actualizadoEn = Instant.now();
    }

    public void marcarComoCorregida(String evolucionId) {
        for (int posicion = 0; posicion < evoluciones.size(); posicion++) {
            if (evoluciones.get(posicion).identificador().equals(evolucionId)) {
                evoluciones.set(posicion, evoluciones.get(posicion).marcadaComoCorregida());
            }
        }
    }

    public void cambiarEstado(EstadoFicha nuevoEstado) {
        estado = nuevoEstado;
        actualizadoEn = Instant.now();
    }

    public String id() {
        return id;
    }

    public String pacienteId() {
        return pacienteId;
    }

    public String nutricionistaResponsableId() {
        return nutricionistaResponsableId;
    }

    public Instant fechaApertura() {
        return fechaApertura;
    }

    public String motivoConsulta() {
        return motivoConsulta;
    }

    public Antecedentes antecedentes() {
        return registraAntecedentes ? new Antecedentes(morbidos, quirurgicos, familiares, farmacos) : null;
    }

    public List<String> alergias() {
        return alergias;
    }

    public List<String> intolerancias() {
        return intolerancias;
    }

    public String habitosAlimentarios() {
        return habitosAlimentarios;
    }

    public ActividadFisica actividadFisica() {
        return registraActividadFisica
                ? new ActividadFisica(actividadNivel, actividadDescripcion, actividadSesionesPorSemana) : null;
    }

    public List<String> objetivosNutricionales() {
        return objetivosNutricionales;
    }

    public String evaluacion() {
        return evaluacion;
    }

    public String diagnosticoNutricional() {
        return diagnosticoNutricional;
    }

    public String planIntervencion() {
        return planIntervencion;
    }

    public String indicaciones() {
        return indicaciones;
    }

    public EstadoFicha estado() {
        return estado;
    }

    public List<Evolucion> evoluciones() {
        return evoluciones;
    }

    public List<CorreccionFicha> correcciones() {
        return correcciones;
    }

    public Instant actualizadoEn() {
        return actualizadoEn;
    }

    public Long version() {
        return version;
    }

    private static <T> List<T> copia(List<T> origen) {
        return origen == null ? new ArrayList<>() : new ArrayList<>(origen);
    }
}

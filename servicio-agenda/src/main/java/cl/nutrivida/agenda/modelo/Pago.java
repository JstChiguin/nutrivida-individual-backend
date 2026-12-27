package cl.nutrivida.agenda.modelo;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import org.hibernate.annotations.Formula;

import java.time.Instant;

@Entity
@Table(name = "pagos")
public class Pago {

    public static final String GLOSA_SIMULACION = "COMPROBANTE FICTICIO - PAGO SIMULADO SIN VALOR TRIBUTARIO";

    @Id
    private String id;
    private String citaId;
    @Formula("(select c.paciente_id from citas c where c.id = cita_id)")
    private String pacienteId;
    private int monto;
    @Enumerated(EnumType.STRING)
    private EstadoPago estado;
    @Enumerated(EnumType.STRING)
    private MetodoSimulado metodo;
    @Embedded
    private Comprobante comprobante;
    private Instant creadoEn;
    @Version
    private Long version;

    protected Pago() {
    }

    public Pago(String id, String citaId, String pacienteId, int monto, EstadoPago estado, MetodoSimulado metodo,
                Comprobante comprobante, Instant creadoEn, Long version) {
        this.id = id;
        this.citaId = citaId;
        this.pacienteId = pacienteId;
        this.monto = monto;
        this.estado = estado;
        this.metodo = metodo;
        this.comprobante = comprobante;
        this.creadoEn = creadoEn;
        this.version = version;
    }

    public enum EstadoPago {
        APROBADO_SIMULADO,
        RECHAZADO_SIMULADO,
        ANULADO
    }

    public enum MetodoSimulado {
        TARJETA_SIMULADA,
        TRANSFERENCIA_SIMULADA,
        EFECTIVO_SIMULADO
    }

    @Embeddable
    public record Comprobante(@Column(name = "comprobante_numero") String numero,
                              @Column(name = "comprobante_emitido_en") Instant emitidoEn,
                              @Column(name = "comprobante_glosa") String glosa) {
    }

    public String id() {
        return id;
    }

    public String citaId() {
        return citaId;
    }

    public String pacienteId() {
        return pacienteId;
    }

    public int monto() {
        return monto;
    }

    public EstadoPago estado() {
        return estado;
    }

    public MetodoSimulado metodo() {
        return metodo;
    }

    public Comprobante comprobante() {
        return comprobante;
    }

    public Instant creadoEn() {
        return creadoEn;
    }

    public Pago anulado() {
        return new Pago(id, citaId, pacienteId, monto, EstadoPago.ANULADO, metodo, comprobante, creadoEn, version);
    }
}

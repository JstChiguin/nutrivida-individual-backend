package cl.nutrivida.autenticacion.demostracion;

import org.springframework.jdbc.core.simple.JdbcClient;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.Optional;

public class RepositorioEntornosDemostracion {

    private final JdbcClient cliente;

    public RepositorioEntornosDemostracion(JdbcClient cliente) {
        this.cliente = cliente;
    }

    public void asegurarEntornos(int cantidad, Instant ahora) {
        for (int numero = 1; numero <= cantidad; numero++) {
            cliente.sql("insert into entornos_demostracion (numero, estado, cambio_en) values (?, 'LIBRE', ?) "
                            + "on conflict (numero) do nothing")
                    .params(numero, Timestamp.from(ahora))
                    .update();
        }
        cliente.sql("update entornos_demostracion set estado = 'LIBRE', entorno_id = null, vence_en = null, cambio_en = ? "
                        + "where numero > ? and estado <> 'LIBRE'")
                .params(Timestamp.from(ahora), cantidad)
                .update();
    }

    public Optional<Integer> reservarDisponible(int cantidad, String entornoId, Instant ahora, Instant limitePreparacion) {
        return cliente.sql("""
                        update entornos_demostracion set estado = 'PREPARANDO', entorno_id = ?, cambio_en = ?, vence_en = null
                        where numero = (
                            select numero from entornos_demostracion
                            where numero <= ?
                              and (estado = 'LIBRE'
                                   or (estado = 'EN_USO' and vence_en <= ?)
                                   or (estado = 'PREPARANDO' and cambio_en <= ?))
                            order by (estado = 'LIBRE') desc, numero
                            for update skip locked
                            limit 1)
                        returning numero
                        """)
                .params(entornoId, Timestamp.from(ahora), cantidad, Timestamp.from(ahora), Timestamp.from(limitePreparacion))
                .query(Integer.class)
                .optional();
    }

    public boolean activar(int numero, String entornoId, Instant vence, Instant ahora) {
        return cliente.sql("update entornos_demostracion set estado = 'EN_USO', vence_en = ?, cambio_en = ? "
                        + "where numero = ? and entorno_id = ? and estado = 'PREPARANDO'")
                .params(Timestamp.from(vence), Timestamp.from(ahora), numero, entornoId)
                .update() == 1;
    }

    public void liberar(int numero, String entornoId, Instant ahora) {
        cliente.sql("update entornos_demostracion set estado = 'LIBRE', entorno_id = null, vence_en = null, cambio_en = ? "
                        + "where numero = ? and entorno_id = ?")
                .params(Timestamp.from(ahora), numero, entornoId)
                .update();
    }

    public Optional<Instant> vencimientoVigente(int numero, String entornoId, Instant ahora) {
        return cliente.sql("select vence_en from entornos_demostracion "
                        + "where numero = ? and entorno_id = ? and estado = 'EN_USO' and vence_en > ?")
                .params(numero, entornoId, Timestamp.from(ahora))
                .query((conjunto, fila) -> conjunto.getTimestamp(1).toInstant())
                .optional();
    }

    public int contarOcupados(int cantidad, Instant ahora) {
        return cliente.sql("select count(*) from entornos_demostracion where numero <= ? "
                        + "and ((estado = 'EN_USO' and vence_en > ?) or (estado = 'PREPARANDO' and cambio_en > ?))")
                .params(cantidad, Timestamp.from(ahora), Timestamp.from(ahora.minusSeconds(120)))
                .query(Integer.class)
                .single();
    }

    public void registrarCreacion(String origen, Instant ahora) {
        cliente.sql("delete from creaciones_demostracion where creada_en < ?")
                .param(Timestamp.from(ahora.minusSeconds(7200)))
                .update();
        cliente.sql("insert into creaciones_demostracion (origen, creada_en) values (?, ?)")
                .params(origen, Timestamp.from(ahora))
                .update();
    }

    public int contarCreacionesDeOrigen(String origen, Instant desde) {
        return cliente.sql("select count(*) from creaciones_demostracion where origen = ? and creada_en >= ?")
                .params(origen, Timestamp.from(desde))
                .query(Integer.class)
                .single();
    }

    public int contarCreaciones(Instant desde) {
        return cliente.sql("select count(*) from creaciones_demostracion where creada_en >= ?")
                .param(Timestamp.from(desde))
                .query(Integer.class)
                .single();
    }
}

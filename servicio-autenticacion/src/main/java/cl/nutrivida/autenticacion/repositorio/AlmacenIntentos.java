package cl.nutrivida.autenticacion.repositorio;

import cl.nutrivida.autenticacion.modelo.ContadorIntentos;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.sql.Timestamp;
import java.time.Instant;

@Repository
public class AlmacenIntentos {

    private final JdbcClient clienteSql;

    public AlmacenIntentos(JdbcClient clienteSql) {
        this.clienteSql = clienteSql;
    }

    public ContadorIntentos incrementar(String id, Instant ahora, Instant expiraSiEsNuevo) {
        return clienteSql.sql("insert into intentos_acceso (id, intentos, inicio, expira_en) values (:id, 1, :ahora, :expira) "
                        + "on conflict (id) do update set "
                        + "intentos = case when intentos_acceso.expira_en > :ahora then intentos_acceso.intentos + 1 else 1 end, "
                        + "inicio = case when intentos_acceso.expira_en > :ahora then intentos_acceso.inicio else excluded.inicio end, "
                        + "expira_en = case when intentos_acceso.expira_en > :ahora then intentos_acceso.expira_en else excluded.expira_en end "
                        + "returning id, intentos, inicio, expira_en")
                .param("id", id)
                .param("ahora", Timestamp.from(ahora))
                .param("expira", Timestamp.from(expiraSiEsNuevo))
                .query((fila, numero) -> new ContadorIntentos(fila.getString("id"), fila.getInt("intentos"),
                        fila.getTimestamp("inicio").toInstant(), fila.getTimestamp("expira_en").toInstant()))
                .single();
    }

    public void devolver(String id, Instant ahora) {
        clienteSql.sql("update intentos_acceso set intentos = intentos - 1 where id = ? and intentos > 0 and expira_en > ?")
                .params(id, Timestamp.from(ahora))
                .update();
    }

    public void eliminar(String id) {
        clienteSql.sql("delete from intentos_acceso where id = ?").param(id).update();
    }

    public int eliminarExpiradas(Instant ahora) {
        return clienteSql.sql("delete from intentos_acceso where expira_en <= ?").param(Timestamp.from(ahora)).update();
    }
}

package cl.nutrivida.autenticacion.repositorio;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.sql.Timestamp;
import java.time.Instant;

@Repository
public class AlmacenRevocaciones {

    private final JdbcClient clienteSql;

    public AlmacenRevocaciones(JdbcClient clienteSql) {
        this.clienteSql = clienteSql;
    }

    public void revocarToken(String identificadorToken, String usuarioId, Instant revocadoEn, Instant expiraEn) {
        clienteSql.sql("insert into tokens_revocados (identificador_token, usuario_id, revocado_en, expira_en) "
                        + "values (?, ?, ?, ?) on conflict (identificador_token) do nothing")
                .params(identificadorToken, usuarioId, Timestamp.from(revocadoEn), Timestamp.from(expiraEn))
                .update();
    }

    public void invalidarUsuario(String usuarioId, Instant desde, Instant expiraEn) {
        clienteSql.sql("insert into usuarios_invalidados (usuario_id, desde, expira_en) values (?, ?, ?) "
                        + "on conflict (usuario_id) do update set "
                        + "desde = greatest(usuarios_invalidados.desde, excluded.desde), "
                        + "expira_en = greatest(usuarios_invalidados.expira_en, excluded.expira_en)")
                .params(usuarioId, Timestamp.from(desde), Timestamp.from(expiraEn))
                .update();
    }

    public boolean estaRevocado(String identificadorToken, String usuarioId, Instant emitidoEn) {
        return clienteSql.sql("select exists (select 1 from tokens_revocados where identificador_token = ?) "
                        + "or exists (select 1 from usuarios_invalidados where usuario_id = ? and desde >= ?)")
                .params(identificadorToken, usuarioId, Timestamp.from(emitidoEn))
                .query(Boolean.class)
                .single();
    }

    public int eliminarExpiradas(Instant ahora) {
        return clienteSql.sql("delete from tokens_revocados where expira_en <= ?").param(Timestamp.from(ahora)).update()
                + clienteSql.sql("delete from usuarios_invalidados where expira_en <= ?")
                .param(Timestamp.from(ahora)).update();
    }
}

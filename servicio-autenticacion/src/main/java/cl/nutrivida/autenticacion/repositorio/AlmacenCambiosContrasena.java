package cl.nutrivida.autenticacion.repositorio;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.sql.Timestamp;
import java.time.Instant;

@Repository
public class AlmacenCambiosContrasena {

    private final JdbcClient clienteSql;

    public AlmacenCambiosContrasena(JdbcClient clienteSql) {
        this.clienteSql = clienteSql;
    }

    public boolean marcar(String usuarioId, Instant ahora, Instant expiraEn) {
        return clienteSql.sql("insert into cambios_contrasena (usuario_id, desde, expira_en) values (?, ?, ?) "
                        + "on conflict (usuario_id) do update set desde = excluded.desde, expira_en = excluded.expira_en "
                        + "where cambios_contrasena.expira_en <= excluded.desde")
                .params(usuarioId, Timestamp.from(ahora), Timestamp.from(expiraEn))
                .update() == 1;
    }

    public void liberar(String usuarioId) {
        clienteSql.sql("delete from cambios_contrasena where usuario_id = ?").param(usuarioId).update();
    }

    public boolean estaMarcado(String usuarioId, Instant ahora) {
        return clienteSql.sql("select exists (select 1 from cambios_contrasena where usuario_id = ? and expira_en > ?)")
                .params(usuarioId, Timestamp.from(ahora))
                .query(Boolean.class)
                .single();
    }

    public int eliminarExpiradas(Instant ahora) {
        return clienteSql.sql("delete from cambios_contrasena where expira_en <= ?").param(Timestamp.from(ahora)).update();
    }
}

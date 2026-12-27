package cl.nutrivida.autenticacion.repositorio;

import cl.nutrivida.autenticacion.modelo.TokenRefresco;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.Optional;

@Repository
public class AlmacenSesiones {

    private static final String COLUMNAS = "t.huella, s.usuario_id, s.familia, t.creado_en, t.usado_en, s.revocada, "
            + "s.sesion_expira_en, s.huella_credencial";

    private static final RowMapper<TokenRefresco> CONVERSOR = (fila, numero) -> new TokenRefresco(
            fila.getString("huella"), fila.getString("usuario_id"), fila.getString("familia"),
            instante(fila, "creado_en"), instante(fila, "usado_en"), fila.getBoolean("revocada"),
            instante(fila, "sesion_expira_en"), fila.getString("huella_credencial"));

    private final JdbcClient clienteSql;

    public AlmacenSesiones(JdbcClient clienteSql) {
        this.clienteSql = clienteSql;
    }

    @Transactional
    public void crearSesion(TokenRefresco token) {
        clienteSql.sql("insert into sesiones_refresco (familia, usuario_id, sesion_expira_en, huella_credencial, revocada) "
                        + "values (?, ?, ?, ?, ?)")
                .params(token.familia(), token.usuarioId(), Timestamp.from(token.sesionExpiraEn()),
                        token.huellaCredencial(), token.revocado())
                .update();
        agregarToken(token.huella(), token.familia(), token.creadoEn());
    }

    public void agregarToken(String huella, String familia, Instant creadoEn) {
        clienteSql.sql("insert into tokens_refresco (huella, familia, creado_en) values (?, ?, ?)")
                .params(huella, familia, Timestamp.from(creadoEn))
                .update();
    }

    public Optional<TokenRefresco> consumir(String huella, Instant ahora) {
        return clienteSql.sql("update tokens_refresco t set usado_en = ? from sesiones_refresco s "
                        + "where t.huella = ? and t.usado_en is null and s.familia = t.familia "
                        + "and not s.revocada and s.sesion_expira_en > ? returning " + COLUMNAS)
                .params(Timestamp.from(ahora), huella, Timestamp.from(ahora))
                .query(CONVERSOR)
                .optional();
    }

    public Optional<TokenRefresco> buscar(String huella) {
        return clienteSql.sql("select " + COLUMNAS + " from tokens_refresco t "
                        + "join sesiones_refresco s on s.familia = t.familia where t.huella = ?")
                .param(huella)
                .query(CONVERSOR)
                .optional();
    }

    public void revocarFamilia(String familia) {
        clienteSql.sql("update sesiones_refresco set revocada = true where familia = ?").param(familia).update();
    }

    public void revocarDelUsuario(String usuarioId) {
        clienteSql.sql("update sesiones_refresco set revocada = true where usuario_id = ?").param(usuarioId).update();
    }

    public int eliminarExpiradas(Instant ahora) {
        return clienteSql.sql("delete from sesiones_refresco where sesion_expira_en <= ?")
                .param(Timestamp.from(ahora))
                .update();
    }

    private static Instant instante(ResultSet fila, String columna) throws SQLException {
        Timestamp valor = fila.getTimestamp(columna);
        return valor == null ? null : valor.toInstant();
    }
}

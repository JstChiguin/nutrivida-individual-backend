package cl.nutrivida.agenda.servicio;

import cl.nutrivida.comun.excepciones.ConflictoDeNegocio;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

@Component
public class ReservaDeBloques {

    private final JdbcClient clienteSql;

    public ReservaDeBloques(JdbcClient clienteSql) {
        this.clienteSql = clienteSql;
    }

    public List<Instant> calcularBloques(Instant inicio, Instant fin) {
        List<Instant> bloques = new ArrayList<>();
        for (Instant bloque = inicio; bloque.isBefore(fin); bloque = Calendario.sumarMinutos(bloque, Calendario.BLOQUE_MINUTOS)) {
            bloques.add(bloque);
        }
        return bloques;
    }

    public void reservar(String citaId, String nutricionistaId, Instant inicio, Instant fin) {
        reservarBloques(citaId, nutricionistaId, calcularBloques(inicio, fin));
    }

    public void reubicar(String citaId, String nutricionistaId, Instant inicioNuevo, Instant finNuevo) {
        liberar(citaId);
        reservar(citaId, nutricionistaId, inicioNuevo, finNuevo);
    }

    public void liberar(String citaId) {
        clienteSql.sql("delete from ocupaciones_agenda where cita_id = ?").param(citaId).update();
    }

    public Set<Instant> consultarBloquesOcupados(String nutricionistaId, Instant desde, Instant hasta,
                                                 String citaIgnoradaId) {
        return clienteSql.sql("select bloque_inicio from ocupaciones_agenda where nutricionista_id = ? "
                        + "and bloque_inicio >= ? and bloque_inicio < ? and cita_id <> ?")
                .params(nutricionistaId, Timestamp.from(desde), Timestamp.from(hasta),
                        citaIgnoradaId == null ? "" : citaIgnoradaId)
                .query((fila, numero) -> fila.getTimestamp("bloque_inicio").toInstant())
                .list()
                .stream()
                .collect(Collectors.toSet());
    }

    private void reservarBloques(String citaId, String nutricionistaId, List<Instant> bloques) {
        try {
            for (Instant bloque : bloques) {
                clienteSql.sql("insert into ocupaciones_agenda (nutricionista_id, bloque_inicio, cita_id) values (?, ?, ?)")
                        .params(nutricionistaId, Timestamp.from(bloque), citaId)
                        .update();
            }
        } catch (DuplicateKeyException excepcion) {
            throw new ConflictoDeNegocio("El horario seleccionado ya fue reservado por otra solicitud");
        }
    }
}

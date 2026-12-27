package cl.nutrivida.agenda.servicio;

import cl.nutrivida.agenda.configuracion.PropiedadesAgenda;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

@Service
public class ServicioReportesAgenda {

    private final JdbcClient clienteSql;
    private final String zonaHoraria;

    public ServicioReportesAgenda(JdbcClient clienteSql, PropiedadesAgenda propiedades) {
        this.clienteSql = clienteSql;
        this.zonaHoraria = propiedades.zonaHoraria();
    }

    public List<CantidadPorEstado> contarCitasPorEstado(Instant desde, Instant hasta, String nutricionistaId) {
        Filtro filtro = filtrar(desde, hasta, nutricionistaId);
        return consultar("select estado, count(*) as cantidad from citas " + filtro.condicion()
                        + " group by estado order by estado", filtro.parametros(),
                (fila, numero) -> new CantidadPorEstado(fila.getString("estado"), fila.getInt("cantidad")));
    }

    public List<AtencionesPorNutricionista> resumirAtencionesPorNutricionista(Instant desde, Instant hasta) {
        Filtro filtro = filtrar(desde, hasta, null);
        return consultar("select nutricionista_id, min(nombre_nutricionista) as nombre, count(*) as total, "
                        + "count(*) filter (where estado = 'REALIZADA') as realizadas, "
                        + "count(*) filter (where estado = 'INASISTENCIA') as inasistencias, "
                        + "count(*) filter (where estado = 'CANCELADA') as canceladas from citas " + filtro.condicion()
                        + " group by nutricionista_id order by total desc, nombre", filtro.parametros(),
                (fila, numero) -> new AtencionesPorNutricionista(fila.getString("nutricionista_id"),
                        fila.getString("nombre"), fila.getInt("total"), fila.getInt("realizadas"),
                        fila.getInt("inasistencias"), fila.getInt("canceladas")));
    }

    public List<ServicioSolicitado> listarServiciosMasSolicitados(Instant desde, Instant hasta, int limite) {
        Filtro filtro = filtrar(desde, hasta, null);
        List<Object> parametros = new ArrayList<>(filtro.parametros());
        parametros.add(Math.max(1, Math.min(limite, 50)));
        return consultar("select servicio_id, min(nombre_servicio) as nombre, count(*) as solicitudes from citas "
                        + filtro.condicion() + " group by servicio_id order by solicitudes desc, nombre limit ?",
                parametros, (fila, numero) -> new ServicioSolicitado(fila.getString("servicio_id"),
                        fila.getString("nombre"), fila.getInt("solicitudes")));
    }

    public List<ActividadDiaria> resumirActividadPorDia(Instant desde, Instant hasta, String nutricionistaId) {
        Filtro filtro = filtrar(desde, hasta, nutricionistaId);
        List<Object> parametros = new ArrayList<>();
        parametros.add(zonaHoraria);
        parametros.addAll(filtro.parametros());
        return consultar("select to_char(inicio at time zone ?, 'YYYY-MM-DD') as fecha, count(*) as citas from citas "
                        + filtro.condicion() + " group by 1 order by 1", parametros,
                (fila, numero) -> new ActividadDiaria(fila.getString("fecha"), fila.getInt("citas")));
    }

    public List<CantidadPorEvento> contarEventosDelHistorial(Instant desde, Instant hasta) {
        Filtro filtro = filtrar(desde, hasta, null);
        return consultar("select evento.evento, count(*) as cantidad from citas "
                        + "join cita_eventos evento on evento.cita_id = citas.id " + filtro.condicion()
                        + " group by evento.evento order by cantidad desc, evento.evento", filtro.parametros(),
                (fila, numero) -> new CantidadPorEvento(fila.getString("evento"), fila.getInt("cantidad")));
    }

    public PacientesAtendidos contarPacientesAtendidos(Instant desde, Instant hasta) {
        Filtro filtro = filtrar(desde, hasta, null);
        return consultar("select count(distinct paciente_id) as pacientes, count(*) as atenciones from citas "
                        + filtro.condicion() + " and citas.estado = 'REALIZADA'", filtro.parametros(),
                (fila, numero) -> new PacientesAtendidos(fila.getInt("pacientes"), fila.getInt("atenciones")))
                .getFirst();
    }

    private <T> List<T> consultar(String consulta, List<Object> parametros, RowMapper<T> conversor) {
        return clienteSql.sql(consulta).params(parametros).query(conversor).list();
    }

    private Filtro filtrar(Instant desde, Instant hasta, String nutricionistaId) {
        StringBuilder condicion = new StringBuilder("where true");
        List<Object> parametros = new ArrayList<>();
        if (desde != null) {
            condicion.append(" and citas.inicio >= ?");
            parametros.add(Timestamp.from(desde));
        }
        if (hasta != null) {
            condicion.append(" and citas.inicio < ?");
            parametros.add(Timestamp.from(hasta));
        }
        if (nutricionistaId != null) {
            condicion.append(" and citas.nutricionista_id = ?");
            parametros.add(nutricionistaId);
        }
        return new Filtro(condicion.toString(), parametros);
    }

    private record Filtro(String condicion, List<Object> parametros) {
    }

    public record CantidadPorEstado(String estado, int cantidad) {
    }

    public record AtencionesPorNutricionista(String nutricionistaId, String nombreNutricionista, int total,
                                             int realizadas, int inasistencias, int canceladas) {
    }

    public record ServicioSolicitado(String servicioId, String nombreServicio, int solicitudes) {
    }

    public record ActividadDiaria(String fecha, int citas) {
    }

    public record CantidadPorEvento(String evento, int cantidad) {
    }

    public record PacientesAtendidos(int pacientes, int atenciones) {
    }
}

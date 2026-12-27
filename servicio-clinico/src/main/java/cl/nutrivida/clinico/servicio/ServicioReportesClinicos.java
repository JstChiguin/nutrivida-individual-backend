package cl.nutrivida.clinico.servicio;

import cl.nutrivida.clinico.repositorio.RepositorioPacientes;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

@Service
public class ServicioReportesClinicos {

    private final RepositorioPacientes repositorioPacientes;
    private final JdbcClient clienteSql;

    public ServicioReportesClinicos(RepositorioPacientes repositorioPacientes, JdbcClient clienteSql) {
        this.repositorioPacientes = repositorioPacientes;
        this.clienteSql = clienteSql;
    }

    public ResumenPacientes resumirPacientes(Instant desde, Instant hasta) {
        long total = repositorioPacientes.count();
        long activos = repositorioPacientes.countByActivoTrue();
        return new ResumenPacientes(total, activos, total - activos, contarRegistrosPorMes(desde, hasta));
    }

    private List<RegistroMensual> contarRegistrosPorMes(Instant desde, Instant hasta) {
        StringBuilder consulta = new StringBuilder(
                "select to_char(creado_en at time zone 'UTC', 'YYYY-MM') as mes, count(*) as cantidad "
                        + "from pacientes where true");
        List<Object> parametros = new ArrayList<>();
        if (desde != null) {
            consulta.append(" and creado_en >= ?");
            parametros.add(Timestamp.from(desde));
        }
        if (hasta != null) {
            consulta.append(" and creado_en < ?");
            parametros.add(Timestamp.from(hasta));
        }
        consulta.append(" group by 1 order by 1");
        return clienteSql.sql(consulta.toString())
                .params(parametros)
                .query((fila, numero) -> new RegistroMensual(fila.getString("mes"), fila.getInt("cantidad")))
                .list();
    }

    public record ResumenPacientes(long totalRegistrados, long activos, long inactivos,
                                   List<RegistroMensual> registradosPorMes) {
    }

    public record RegistroMensual(String mes, int cantidad) {
    }
}

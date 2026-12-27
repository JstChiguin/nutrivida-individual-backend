package cl.nutrivida.comun.auditoria;

import cl.nutrivida.comun.paginacion.ConstructorConsulta;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.List;

@Component
public class ConsultaAuditorias {

    public static final int LIMITE_MAXIMO = 10_000;

    private final RepositorioAuditorias repositorioAuditorias;

    public ConsultaAuditorias(RepositorioAuditorias repositorioAuditorias) {
        this.repositorioAuditorias = repositorioAuditorias;
    }

    public record Filtro(String entidad, String entidadId, String operacion, String usuarioId, Instant desde,
                         Instant hasta) {
    }

    public record Lote(long total, List<RegistroAuditoria> registros) {
    }

    public Lote masRecientes(Filtro filtro, int limite) {
        int tamano = Math.min(Math.max(limite, 1), LIMITE_MAXIMO);
        Page<EntradaAuditoria> pagina = ConstructorConsulta.nuevo()
                .igual("entidad", filtro.entidad())
                .igual("entidadId", filtro.entidadId())
                .igual("operacion", filtro.operacion())
                .igual("usuarioId", filtro.usuarioId())
                .entreFechas("fecha", filtro.desde(), filtro.hasta())
                .paginar(repositorioAuditorias, PageRequest.of(0, tamano, Sort.by("fecha").descending()));
        return new Lote(pagina.getTotalElements(),
                pagina.getContent().stream().map(EntradaAuditoria::comoRegistro).toList());
    }
}

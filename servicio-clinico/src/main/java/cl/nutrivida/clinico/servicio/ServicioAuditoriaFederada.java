package cl.nutrivida.clinico.servicio;

import cl.nutrivida.comun.auditoria.ConsultaAuditorias;
import cl.nutrivida.comun.auditoria.RegistroAuditoria;
import cl.nutrivida.comun.excepciones.ServicioNoDisponible;
import cl.nutrivida.comun.excepciones.SolicitudInvalida;
import cl.nutrivida.comun.paginacion.PaginaRespuesta;
import cl.nutrivida.comun.seguridad.PermisosInternos;
import cl.nutrivida.comun.seguridad.ServicioTokens;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.util.UriBuilder;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

@Service
public class ServicioAuditoriaFederada {

    private static final int TAMANO_MAXIMO = 100;

    private final ConsultaAuditorias consultaLocal;
    private final ServicioTokens servicioTokens;
    private final List<FuenteAuditoria> fuentes;

    private record FuenteAuditoria(String destino, String url) {
    }

    public ServicioAuditoriaFederada(ConsultaAuditorias consultaLocal, ServicioTokens servicioTokens,
                                     @Value("${nutrivida.auditoria.fuentes:}") List<String> fuentes) {
        this.consultaLocal = consultaLocal;
        this.servicioTokens = servicioTokens;
        this.fuentes = fuentes.stream().map(String::trim).filter(fuente -> !fuente.isEmpty())
                .map(ServicioAuditoriaFederada::interpretarFuente).toList();
    }

    public PaginaRespuesta<RegistroAuditoria> listar(ConsultaAuditorias.Filtro filtro, int pagina, int tamano) {
        int paginaSegura = Math.max(pagina, 0);
        int tamanoSeguro = Math.min(Math.max(tamano, 1), TAMANO_MAXIMO);
        long requeridos = (paginaSegura + 1L) * tamanoSeguro;
        if (requeridos > ConsultaAuditorias.LIMITE_MAXIMO) {
            throw new SolicitudInvalida("Acote la búsqueda con filtros o fechas para consultar registros más antiguos");
        }
        List<ConsultaAuditorias.Lote> lotes = new ArrayList<>();
        lotes.add(consultaLocal.masRecientes(filtro, (int) requeridos));
        fuentes.forEach(fuente -> lotes.add(consultarRemoto(fuente, filtro, (int) requeridos)));
        long total = lotes.stream().mapToLong(ConsultaAuditorias.Lote::total).sum();
        List<RegistroAuditoria> contenido = lotes.stream()
                .flatMap(lote -> lote.registros().stream())
                .sorted(Comparator.comparing(RegistroAuditoria::fecha).thenComparing(RegistroAuditoria::id).reversed())
                .skip((long) paginaSegura * tamanoSeguro)
                .limit(tamanoSeguro)
                .toList();
        int totalPaginas = (int) Math.ceil((double) total / tamanoSeguro);
        return new PaginaRespuesta<>(contenido, paginaSegura, tamanoSeguro, total, totalPaginas);
    }

    private static FuenteAuditoria interpretarFuente(String entrada) {
        int separador = entrada.indexOf('=');
        if (separador > 0 && !entrada.substring(0, separador).contains("/") && !entrada.substring(0, separador).contains(":")) {
            return new FuenteAuditoria(entrada.substring(0, separador).trim(), entrada.substring(separador + 1).trim());
        }
        try {
            String servidor = java.net.URI.create(entrada).getHost();
            return new FuenteAuditoria(servidor == null ? entrada : servidor, entrada);
        } catch (IllegalArgumentException excepcion) {
            return new FuenteAuditoria(entrada, entrada);
        }
    }

    private ConsultaAuditorias.Lote consultarRemoto(FuenteAuditoria fuente, ConsultaAuditorias.Filtro filtro, int limite) {
        String tokenInterno = servicioTokens.generarInterno(fuente.destino(),
                PermisosInternos.AUDITORIAS_CONSULTAR);
        try {
            ConsultaAuditorias.Lote lote = RestClient.create(fuente.url()).get()
                    .uri(constructor -> {
                        constructor.path("/api/v1/internos/auditorias").queryParam("limite", limite);
                        List<Object> valores = new ArrayList<>();
                        agregar(constructor, valores, "entidad", filtro.entidad());
                        agregar(constructor, valores, "entidadId", filtro.entidadId());
                        agregar(constructor, valores, "operacion", filtro.operacion());
                        agregar(constructor, valores, "usuarioId", filtro.usuarioId());
                        agregar(constructor, valores, "desde", filtro.desde());
                        agregar(constructor, valores, "hasta", filtro.hasta());
                        return constructor.build(valores.toArray());
                    })
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenInterno)
                    .retrieve()
                    .body(ConsultaAuditorias.Lote.class);
            if (lote == null) {
                throw new ServicioNoDisponible("No fue posible reunir la bitácora completa");
            }
            return lote;
        } catch (RestClientException excepcion) {
            throw new ServicioNoDisponible("No fue posible reunir la bitácora completa");
        }
    }

    private static void agregar(UriBuilder constructor, List<Object> valores, String nombre, Object valor) {
        if (valor != null) {
            constructor.queryParam(nombre, "{" + nombre + "}");
            valores.add(valor.toString());
        }
    }
}

package cl.nutrivida.comun.seguridad;

import cl.nutrivida.comun.excepciones.ServicioNoDisponible;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpHeaders;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.time.Duration;

@Component
@ConditionalOnProperty(name = "nutrivida.revocacion.url")
public class VerificadorRevocacionRemoto implements VerificadorRevocacion {

    private static final long ESPERA_PREDETERMINADA_MS = 3000;
    private static final long ESPERA_MINIMA_MS = 500;
    private static final long ESPERA_MAXIMA_MS = 60000;
    private static final int REINTENTOS_MAXIMOS = 3;

    private final RestClient clienteRest;
    private final ServicioTokens servicioTokens;
    private final int reintentos;

    public record EstadoRevocacion(boolean revocado) {
    }

    public VerificadorRevocacionRemoto(ServicioTokens servicioTokens, String urlAutenticacion, String nombreServicio) {
        this(servicioTokens, urlAutenticacion, nombreServicio, ESPERA_PREDETERMINADA_MS, ESPERA_PREDETERMINADA_MS, 0);
    }

    @Autowired
    public VerificadorRevocacionRemoto(ServicioTokens servicioTokens,
                                       @Value("${nutrivida.revocacion.url}") String urlAutenticacion,
                                       @Value("${spring.application.name}") String nombreServicio,
                                       @Value("${nutrivida.revocacion.espera-conexion-ms:3000}") long esperaConexionMs,
                                       @Value("${nutrivida.revocacion.espera-lectura-ms:3000}") long esperaLecturaMs,
                                       @Value("${nutrivida.revocacion.reintentos:0}") int reintentos) {
        SimpleClientHttpRequestFactory fabrica = new SimpleClientHttpRequestFactory();
        fabrica.setConnectTimeout(Duration.ofMillis(acotarEspera(esperaConexionMs)));
        fabrica.setReadTimeout(Duration.ofMillis(acotarEspera(esperaLecturaMs)));
        this.clienteRest = RestClient.builder().baseUrl(urlAutenticacion).requestFactory(fabrica).build();
        this.servicioTokens = servicioTokens;
        this.reintentos = Math.max(0, Math.min(reintentos, REINTENTOS_MAXIMOS));
    }

    private static long acotarEspera(long esperaMs) {
        return Math.max(ESPERA_MINIMA_MS, Math.min(esperaMs, ESPERA_MAXIMA_MS));
    }

    @Override
    public boolean estaRevocado(UsuarioAutenticado usuario) {
        String tokenInterno = servicioTokens.generarInterno(PermisosInternos.SERVICIO_AUTENTICACION,
                PermisosInternos.REVOCACIONES_CONSULTAR);
        for (int intento = 0; intento <= reintentos; intento++) {
            try {
                EstadoRevocacion estado = clienteRest.get()
                        .uri(constructor -> constructor.path("/api/v1/internos/revocaciones")
                                .queryParam("usuarioId", "{usuario}")
                                .queryParam("identificadorToken", "{token}")
                                .queryParam("emitidoMs", "{emitido}")
                                .queryParamIfPresent("entorno", java.util.Optional.ofNullable(usuario.entorno()))
                                .build(usuario.usuarioId(), usuario.identificadorToken(),
                                        usuario.emitidoEn().toEpochMilli()))
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenInterno)
                        .retrieve()
                        .body(EstadoRevocacion.class);
                if (estado == null) {
                    throw new ServicioNoDisponible("No fue posible verificar la sesión");
                }
                return estado.revocado();
            } catch (RestClientException excepcion) {
                continue;
            }
        }
        throw new ServicioNoDisponible("No fue posible verificar la sesión");
    }
}

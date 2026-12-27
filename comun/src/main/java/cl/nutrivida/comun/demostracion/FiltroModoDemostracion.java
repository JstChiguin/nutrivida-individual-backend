package cl.nutrivida.comun.demostracion;

import cl.nutrivida.comun.excepciones.RespuestaError;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.filter.OncePerRequestFilter;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.time.Clock;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

public class FiltroModoDemostracion extends OncePerRequestFilter {

    private static final Set<String> METODOS_SEGUROS = Set.of("GET", "HEAD", "OPTIONS");
    private static final String RUTA_DEMOSTRACION = "/api/v1/demostracion/";
    private static final int TAMANO_MAXIMO_CUERPO = 65536;
    private static final long VENTANA_MS = 60_000;

    private final PropiedadesDemostracion propiedades;
    private final ObjectMapper convertidorJson;
    private final Clock reloj;
    private final Map<String, long[]> ventanas = new ConcurrentHashMap<>();

    public FiltroModoDemostracion(PropiedadesDemostracion propiedades, ObjectMapper convertidorJson) {
        this(propiedades, convertidorJson, Clock.systemUTC());
    }

    FiltroModoDemostracion(PropiedadesDemostracion propiedades, ObjectMapper convertidorJson, Clock reloj) {
        this.propiedades = propiedades;
        this.convertidorJson = convertidorJson;
        this.reloj = reloj;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest peticion, HttpServletResponse respuesta, FilterChain cadena)
            throws ServletException, IOException {
        Optional<String> inquilino = ContextoInquilino.actual();
        boolean modifica = !METODOS_SEGUROS.contains(peticion.getMethod());
        if (inquilino.isEmpty()) {
            if (modifica && !peticion.getRequestURI().substring(peticion.getContextPath().length()).startsWith(RUTA_DEMOSTRACION)) {
                rechazar(peticion, respuesta, HttpStatus.FORBIDDEN, "NO_DISPONIBLE_EN_DEMOSTRACION",
                        "Esta operación solo está disponible dentro de un entorno de demostración");
                return;
            }
            cadena.doFilter(peticion, respuesta);
            return;
        }
        if (superaLimite(inquilino.get())) {
            respuesta.setHeader("Retry-After", "60");
            rechazar(peticion, respuesta, HttpStatus.TOO_MANY_REQUESTS, "LIMITE_DEMOSTRACION",
                    "Se superó el límite de solicitudes del entorno de demostración; espere un minuto");
            return;
        }
        if (!modifica || !esJson(peticion)) {
            cadena.doFilter(peticion, respuesta);
            return;
        }
        byte[] cuerpo = peticion.getInputStream().readNBytes(TAMANO_MAXIMO_CUERPO + 1);
        if (cuerpo.length > TAMANO_MAXIMO_CUERPO) {
            rechazar(peticion, respuesta, HttpStatus.PAYLOAD_TOO_LARGE, "CUERPO_DEMASIADO_GRANDE",
                    "La solicitud supera el tamaño permitido en la demostración");
            return;
        }
        Optional<String> motivo = cuerpo.length == 0 ? Optional.empty() : revisar(cuerpo);
        if (motivo.isPresent()) {
            rechazar(peticion, respuesta, HttpStatus.UNPROCESSABLE_ENTITY, "DATOS_NO_PERMITIDOS_EN_DEMOSTRACION",
                    motivo.get());
            return;
        }
        cadena.doFilter(new CuerpoReutilizable(peticion, cuerpo), respuesta);
    }

    private boolean esJson(HttpServletRequest peticion) {
        String tipo = peticion.getContentType();
        return tipo != null && tipo.toLowerCase().contains("json");
    }

    private Optional<String> revisar(byte[] cuerpo) {
        try {
            return revisarNodo(convertidorJson.readTree(cuerpo));
        } catch (RuntimeException excepcion) {
            return Optional.of("El cuerpo de la solicitud no es un JSON válido");
        }
    }

    private Optional<String> revisarNodo(JsonNode nodo) {
        if (nodo.isString()) {
            return DetectorDatosPersonales.motivoDeRechazo(nodo.asString(), propiedades.longitudMaximaTexto());
        }
        if (nodo.isObject() || nodo.isArray()) {
            for (JsonNode hijo : nodo) {
                Optional<String> motivo = revisarNodo(hijo);
                if (motivo.isPresent()) {
                    return motivo;
                }
            }
        }
        return Optional.empty();
    }

    private boolean superaLimite(String inquilino) {
        long ahora = reloj.millis();
        long[] ventana = ventanas.computeIfAbsent(inquilino, clave -> new long[]{ahora, 0});
        synchronized (ventana) {
            if (ahora - ventana[0] >= VENTANA_MS) {
                ventana[0] = ahora;
                ventana[1] = 0;
            }
            ventana[1]++;
            return ventana[1] > propiedades.solicitudesPorMinutoYEntorno();
        }
    }

    private void rechazar(HttpServletRequest peticion, HttpServletResponse respuesta, HttpStatus estado, String codigo,
                          String mensaje) throws IOException {
        respuesta.setStatus(estado.value());
        respuesta.setContentType(MediaType.APPLICATION_JSON_VALUE);
        respuesta.setCharacterEncoding("UTF-8");
        convertidorJson.writeValue(respuesta.getOutputStream(),
                RespuestaError.de(estado.value(), codigo, mensaje, peticion.getRequestURI(), List.of()));
    }
}

package cl.nutrivida.comun.seguridad;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 10)
public class FiltroPasarela extends OncePerRequestFilter {

    public static final String CABECERA_PASARELA = "X-Nutrivida-Pasarela";
    static final int LONGITUD_MINIMA_SECRETO = 32;
    private static final String PREFIJO_RUTAS_INTERNAS = "/api/v1/internos/";
    private static final String RUTA_ESTADO = "/api/v1/estado";

    private final byte[] secretoEsperado;

    public FiltroPasarela(@Value("${nutrivida.seguridad.secreto-pasarela:}") String secretoPasarela) {
        String secreto = secretoPasarela == null ? "" : secretoPasarela.trim();
        if (!secreto.isEmpty() && secreto.length() < LONGITUD_MINIMA_SECRETO) {
            throw new IllegalStateException("El secreto de la pasarela debe tener al menos " + LONGITUD_MINIMA_SECRETO + " caracteres");
        }
        this.secretoEsperado = secreto.isEmpty() ? null : secreto.getBytes(StandardCharsets.UTF_8);
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest solicitud) {
        String ruta = solicitud.getRequestURI().substring(solicitud.getContextPath().length());
        return secretoEsperado == null || ruta.startsWith(PREFIJO_RUTAS_INTERNAS) || ruta.equals(RUTA_ESTADO);
    }

    @Override
    protected void doFilterInternal(HttpServletRequest solicitud, HttpServletResponse respuesta, FilterChain cadena)
            throws ServletException, IOException {
        String recibido = solicitud.getHeader(CABECERA_PASARELA);
        boolean valido = recibido != null
                && MessageDigest.isEqual(recibido.getBytes(StandardCharsets.UTF_8), secretoEsperado);
        if (!valido) {
            respuesta.setStatus(HttpServletResponse.SC_FORBIDDEN);
            return;
        }
        cadena.doFilter(solicitud, respuesta);
    }
}

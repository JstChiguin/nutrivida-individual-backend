package cl.nutrivida.autenticacion.servicio;

import cl.nutrivida.autenticacion.repositorio.AlmacenCambiosContrasena;
import cl.nutrivida.comun.excepciones.ConflictoDeNegocio;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.HexFormat;

@Service
public class ServicioCredenciales {

    private static final Logger registro = LoggerFactory.getLogger(ServicioCredenciales.class);
    private static final Duration VIGENCIA_MAXIMA_DEL_CAMBIO = Duration.ofSeconds(60);

    private final AlmacenCambiosContrasena almacenCambios;
    private final Clock reloj;

    public ServicioCredenciales(AlmacenCambiosContrasena almacenCambios, Clock reloj) {
        this.almacenCambios = almacenCambios;
        this.reloj = reloj;
    }

    public void iniciarCambio(String usuarioId) {
        Instant ahora = reloj.instant();
        if (!almacenCambios.marcar(usuarioId, ahora, ahora.plus(VIGENCIA_MAXIMA_DEL_CAMBIO))) {
            throw new ConflictoDeNegocio("Ya hay un cambio de contraseña en curso para esta cuenta. Inténtelo nuevamente en unos segundos");
        }
    }

    public void finalizarCambio(String usuarioId) {
        for (int intento = 0; intento < 2; intento++) {
            try {
                almacenCambios.liberar(usuarioId);
                return;
            } catch (RuntimeException excepcion) {
                registro.warn("No se pudo liberar la marca de cambio de contraseña; expira sola en {} segundos",
                        VIGENCIA_MAXIMA_DEL_CAMBIO.toSeconds());
            }
        }
    }

    public boolean hayCambioEnCurso(String usuarioId) {
        return almacenCambios.estaMarcado(usuarioId, reloj.instant());
    }

    public static String huella(String hashContrasena) {
        try {
            byte[] resumen = MessageDigest.getInstance("SHA-256").digest(hashContrasena.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(resumen, 0, 16);
        } catch (NoSuchAlgorithmException excepcion) {
            throw new IllegalStateException("SHA-256 no disponible", excepcion);
        }
    }
}

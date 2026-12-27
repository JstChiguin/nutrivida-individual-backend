package cl.nutrivida.autenticacion.servicio;

import cl.nutrivida.autenticacion.repositorio.AlmacenIntentos;
import cl.nutrivida.autenticacion.configuracion.PropiedadesLimiteAcceso;
import cl.nutrivida.autenticacion.modelo.ContadorIntentos;
import cl.nutrivida.comun.excepciones.DemasiadosIntentos;
import cl.nutrivida.comun.seguridad.PropiedadesSeguridad;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.HexFormat;
import java.util.Locale;

@Service
public class ServicioLimiteAcceso {

    public static final String MENSAJE_BLOQUEO =
            "Demasiados intentos de inicio de sesión. Espere unos minutos e inténtelo nuevamente";

    public record Reserva(String idPar, String idOrigen, String idCuenta) {
    }

    private static final Logger registro = LoggerFactory.getLogger(ServicioLimiteAcceso.class);
    private static final String ALGORITMO = "HmacSHA256";

    private final AlmacenIntentos almacenIntentos;
    private final Clock reloj;
    private final PropiedadesLimiteAcceso propiedades;
    private final byte[] sal;

    public ServicioLimiteAcceso(AlmacenIntentos almacenIntentos, Clock reloj, PropiedadesLimiteAcceso propiedades,
                                PropiedadesSeguridad propiedadesSeguridad) {
        this.almacenIntentos = almacenIntentos;
        this.reloj = reloj;
        this.propiedades = propiedades;
        this.sal = ("limite-acceso|" + propiedadesSeguridad.secretoJwt()).getBytes(StandardCharsets.UTF_8);
    }

    public Reserva reservarInicioDeSesion(String correo, String origen) {
        String huellaCuenta = huella("cuenta", normalizar(correo));
        String huellaOrigen = huella("origen", normalizar(origen));
        return reservar("acceso", huellaCuenta, huellaOrigen);
    }

    public Reserva reservarCambioDeContrasena(String usuarioId, String origen) {
        String huellaCuenta = huella("usuario", normalizar(usuarioId));
        String huellaOrigen = huella("origen", normalizar(origen));
        return reservar("cambio", huellaCuenta, huellaOrigen);
    }

    public void registrarExito(Reserva reserva) {
        if (reserva == null) {
            return;
        }
        almacenIntentos.eliminar(reserva.idPar());
        devolver(reserva.idOrigen());
        devolver(reserva.idCuenta());
    }

    private Reserva reservar(String ambito, String huellaCuenta, String huellaOrigen) {
        if (!propiedades.habilitado()) {
            return null;
        }
        Reserva reserva = new Reserva(ambito + ":par:" + huellaCuenta + ":" + huellaOrigen,
                ambito + ":origen:" + huellaOrigen, ambito + ":cuenta:" + huellaCuenta);
        verificar(incrementar(reserva.idPar()), propiedades.intentosPorCuentaYOrigen(), "cuenta y origen", reserva.idPar());
        verificar(incrementar(reserva.idOrigen()), propiedades.intentosPorOrigen(), "origen", reserva.idOrigen());
        verificar(incrementar(reserva.idCuenta()), propiedades.intentosPorCuenta(), "cuenta", reserva.idCuenta());
        return reserva;
    }

    private void verificar(ContadorIntentos contador, int limite, String ambito, String id) {
        if (contador.intentos() <= limite) {
            return;
        }
        if (contador.intentos() == limite + 1) {
            registro.warn("Límite de intentos alcanzado: ámbito={} referencia={} ventanaMinutos={}", ambito,
                    id.substring(id.length() - 8), propiedades.ventanaMinutos());
        }
        long espera = Math.max(1, Duration.between(reloj.instant(), contador.expiraEn()).toSeconds());
        throw new DemasiadosIntentos(MENSAJE_BLOQUEO, espera);
    }

    private ContadorIntentos incrementar(String id) {
        Instant ahora = reloj.instant();
        return almacenIntentos.incrementar(id, ahora, ahora.plus(propiedades.ventana()));
    }

    private void devolver(String id) {
        almacenIntentos.devolver(id, reloj.instant());
    }

    private String huella(String tipo, String valor) {
        try {
            Mac mac = Mac.getInstance(ALGORITMO);
            mac.init(new SecretKeySpec(sal, ALGORITMO));
            byte[] resumen = mac.doFinal((tipo + "|" + valor).getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(resumen, 0, 16);
        } catch (GeneralSecurityException excepcion) {
            throw new IllegalStateException("HMAC-SHA256 no disponible", excepcion);
        }
    }

    private static String normalizar(String valor) {
        return valor == null ? "" : valor.trim().toLowerCase(Locale.ROOT);
    }
}

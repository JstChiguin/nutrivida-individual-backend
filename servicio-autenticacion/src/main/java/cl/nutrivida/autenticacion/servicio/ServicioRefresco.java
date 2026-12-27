package cl.nutrivida.autenticacion.servicio;

import cl.nutrivida.autenticacion.repositorio.AlmacenRevocaciones;
import cl.nutrivida.autenticacion.repositorio.AlmacenSesiones;
import cl.nutrivida.autenticacion.modelo.TokenRefresco;
import cl.nutrivida.comun.excepciones.CredencialesInvalidas;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.UUID;

@Service
public class ServicioRefresco {

    public record Emitido(String valor, Instant expiraEn) {
    }

    public record Rotacion(String usuarioId, String huellaCredencial, Emitido emitido) {
    }

    private static final int BYTES_ALEATORIOS = 32;
    private static final Duration VIGENCIA_INVALIDACION = Duration.ofDays(1);

    private final AlmacenSesiones almacenSesiones;
    private final AlmacenRevocaciones almacenRevocaciones;
    private final Clock reloj;
    private final Duration sesionMaxima;
    private final SecureRandom generadorAleatorio = new SecureRandom();

    public ServicioRefresco(AlmacenSesiones almacenSesiones, AlmacenRevocaciones almacenRevocaciones, Clock reloj,
                            @Value("${nutrivida.sesion.maxima-horas:8}") long sesionMaximaHoras) {
        this.almacenSesiones = almacenSesiones;
        this.almacenRevocaciones = almacenRevocaciones;
        this.reloj = reloj;
        this.sesionMaxima = Duration.ofHours(sesionMaximaHoras <= 0 ? 8 : sesionMaximaHoras);
    }

    public Emitido emitirNuevaSesion(String usuarioId, String huellaCredencial) {
        Instant ahora = reloj.instant();
        Instant sesionExpiraEn = ahora.plus(sesionMaxima);
        String valor = generarValor();
        almacenSesiones.crearSesion(new TokenRefresco(calcularHuella(valor), usuarioId, UUID.randomUUID().toString(),
                ahora, null, false, sesionExpiraEn, huellaCredencial));
        return new Emitido(valor, sesionExpiraEn);
    }

    public Rotacion rotar(String valorPlano) {
        if (valorPlano == null || valorPlano.isBlank()) {
            throw sesionInvalida();
        }
        Instant ahora = reloj.instant();
        String huella = calcularHuella(valorPlano);
        TokenRefresco consumido = almacenSesiones.consumir(huella, ahora).orElse(null);
        if (consumido == null) {
            almacenSesiones.buscar(huella)
                    .filter(existente -> existente.usadoEn() != null)
                    .ifPresent(existente -> revocarFamilia(existente.familia()));
            throw sesionInvalida();
        }
        if (consumido.huellaCredencial() == null) {
            revocarFamilia(consumido.familia());
            throw sesionInvalida();
        }
        String valor = generarValor();
        almacenSesiones.agregarToken(calcularHuella(valor), consumido.familia(), ahora);
        return new Rotacion(consumido.usuarioId(), consumido.huellaCredencial(),
                new Emitido(valor, consumido.sesionExpiraEn()));
    }

    public void revocarSesionDe(String valorPlano) {
        if (valorPlano == null || valorPlano.isBlank()) {
            return;
        }
        almacenSesiones.buscar(calcularHuella(valorPlano))
                .ifPresent(existente -> revocarFamilia(existente.familia()));
    }

    public void revocarFamilia(String familia) {
        almacenSesiones.revocarFamilia(familia);
    }

    public void revocarSesionesDelUsuario(String usuarioId) {
        almacenSesiones.revocarDelUsuario(usuarioId);
        Instant ahora = reloj.instant();
        almacenRevocaciones.invalidarUsuario(usuarioId, ahora, ahora.plus(VIGENCIA_INVALIDACION));
    }

    private String generarValor() {
        byte[] aleatorio = new byte[BYTES_ALEATORIOS];
        generadorAleatorio.nextBytes(aleatorio);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(aleatorio);
    }

    private static String calcularHuella(String valor) {
        try {
            byte[] resumen = MessageDigest.getInstance("SHA-256").digest(valor.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(resumen);
        } catch (NoSuchAlgorithmException excepcion) {
            throw new IllegalStateException("SHA-256 no disponible", excepcion);
        }
    }

    private static CredencialesInvalidas sesionInvalida() {
        return new CredencialesInvalidas("La sesión expiró o ya no es válida. Inicie sesión nuevamente");
    }
}

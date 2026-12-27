package cl.nutrivida.comun.seguridad;

import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

import java.util.Arrays;
import java.util.Locale;
import java.util.regex.Pattern;

@Component
public class ValidacionExposicionPublica {

    static final String VARIABLE_PASARELA_OBLIGATORIA = "NUTRIVIDA_PASARELA_OBLIGATORIA";
    private static final Pattern ORIGEN_EXPLICITO = Pattern.compile("https://[a-z0-9-]+(\\.[a-z0-9-]+)+(:\\d+)?");
    private static final Pattern CONEXION_CIFRADA = Pattern.compile("[?&]sslmode=(require|verify-ca|verify-full)(&|$)");
    private static final Pattern CLAVE_DE_PRUEBA_TURNSTILE = Pattern.compile("[123]x0{20,}[0-9A-Z]+");

    public ValidacionExposicionPublica(Environment entorno) {
        if (!Boolean.parseBoolean(entorno.getProperty(VARIABLE_PASARELA_OBLIGATORIA, "false"))) {
            return;
        }
        exigir(leer(entorno, "nutrivida.seguridad.secreto-pasarela").length() >= FiltroPasarela.LONGITUD_MINIMA_SECRETO,
                "falta el secreto de la pasarela");
        String origenes = leer(entorno, "nutrivida.seguridad.origenes-permitidos");
        exigir(!origenes.isEmpty() && Arrays.stream(origenes.split(","))
                        .allMatch(origen -> ORIGEN_EXPLICITO.matcher(origen.trim().toLowerCase(Locale.ROOT)).matches()),
                "los orígenes permitidos deben ser direcciones https explícitas, sin comodines");
        exigir(CONEXION_CIFRADA.matcher(leer(entorno, "spring.datasource.url")).find(),
                "la conexión a PostgreSQL debe exigir TLS");
        exigir(!CLAVE_DE_PRUEBA_TURNSTILE.matcher(leer(entorno, "nutrivida.demostracion.turnstile.clave-secreta")).matches(),
                "la clave secreta de Turnstile es una clave de prueba");
    }

    private static String leer(Environment entorno, String nombre) {
        return entorno.getProperty(nombre, "").trim();
    }

    private static void exigir(boolean condicion, String motivo) {
        if (!condicion) {
            throw new IllegalStateException("Configuración insegura para exposición pública: " + motivo);
        }
    }
}

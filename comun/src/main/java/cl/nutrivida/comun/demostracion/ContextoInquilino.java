package cl.nutrivida.comun.demostracion;

import java.util.Optional;
import java.util.function.Supplier;
import java.util.regex.Pattern;

public final class ContextoInquilino {

    public static final String PLANTILLA = "demo_plantilla";
    public static final String PREFIJO_ENTORNO = "demo_";
    public static final int ENTORNOS_MAXIMOS = 99;

    private static final Pattern FORMATO = Pattern.compile("^demo_[0-9]{2}$");
    private static final ThreadLocal<String> ACTUAL = new ThreadLocal<>();

    private ContextoInquilino() {
    }

    public static boolean esValido(String inquilino) {
        if (inquilino == null || !FORMATO.matcher(inquilino).matches()) {
            return false;
        }
        int numero = numeroDe(inquilino);
        return numero >= 1 && numero <= ENTORNOS_MAXIMOS;
    }

    public static int numeroDe(String inquilino) {
        return Integer.parseInt(inquilino.substring(PREFIJO_ENTORNO.length()));
    }

    public static String nombreDe(int numero) {
        if (numero < 1 || numero > ENTORNOS_MAXIMOS) {
            throw new IllegalArgumentException("Número de entorno fuera de rango");
        }
        return PREFIJO_ENTORNO + String.format("%02d", numero);
    }

    public static Optional<String> actual() {
        return Optional.ofNullable(ACTUAL.get());
    }

    public static void fijar(String inquilino) {
        if (!esValido(inquilino)) {
            throw new IllegalArgumentException("Identificador de entorno no válido");
        }
        ACTUAL.set(inquilino);
    }

    public static void limpiar() {
        ACTUAL.remove();
    }

    public static <T> T ejecutarEn(String inquilino, Supplier<T> accion) {
        String anterior = ACTUAL.get();
        fijar(inquilino);
        try {
            return accion.get();
        } finally {
            if (anterior == null) {
                ACTUAL.remove();
            } else {
                ACTUAL.set(anterior);
            }
        }
    }
}

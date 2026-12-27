package cl.nutrivida.comun.demostracion;

import java.util.Optional;
import java.util.regex.Pattern;

public final class DetectorDatosPersonales {

    private static final Pattern IDENTIFICADOR = Pattern.compile("^[A-Za-z0-9_\\-:]{1,64}$");
    private static final Pattern FECHA_HORA = Pattern.compile("^\\d{4}-\\d{2}-\\d{2}([T ][0-9:.]+(Z|[+-]\\d{2}:?\\d{2})?)?$");
    private static final Pattern CORREO = Pattern.compile("[A-Za-z0-9._%+-]+@[A-Za-z0-9-]+(\\.[A-Za-z0-9-]+)+");
    private static final Pattern RUT = Pattern.compile("(?<![0-9A-Za-z])\\d{1,2}\\.?\\d{3}\\.?\\d{3}-?[0-9kK](?![0-9A-Za-z])");
    private static final Pattern TELEFONO = Pattern.compile("(?<![0-9])(\\+?\\d{1,3}[\\s.-]?)?\\(?\\d{1,3}\\)?([\\s.-]?\\d){7,10}(?![0-9])");
    private static final Pattern ENLACE = Pattern.compile("(?i)(https?://|www\\.)");
    private static final Pattern DOMINIO_FICTICIO = Pattern.compile("(?i)@nutrivida\\.demo$");

    private DetectorDatosPersonales() {
    }

    public static Optional<String> motivoDeRechazo(String texto, int longitudMaxima) {
        if (texto == null || texto.isBlank()) {
            return Optional.empty();
        }
        if (IDENTIFICADOR.matcher(texto).matches() && !CORREO.matcher(texto).matches() && !RUT.matcher(texto).find()) {
            return Optional.empty();
        }
        if (FECHA_HORA.matcher(texto).matches()) {
            return Optional.empty();
        }
        if (texto.length() > longitudMaxima) {
            return Optional.of("El texto supera la longitud permitida en la demostración");
        }
        if (CORREO.matcher(texto).find() && !DOMINIO_FICTICIO.matcher(texto).find()) {
            return Optional.of("No se aceptan correos electrónicos en la demostración");
        }
        if (RUT.matcher(texto).find()) {
            return Optional.of("No se aceptan RUT en la demostración");
        }
        if (ENLACE.matcher(texto).find()) {
            return Optional.of("No se aceptan enlaces en la demostración");
        }
        if (TELEFONO.matcher(texto).find()) {
            return Optional.of("No se aceptan números de teléfono ni de identificación en la demostración");
        }
        return Optional.empty();
    }
}

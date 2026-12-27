package cl.nutrivida.comun.pruebas;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class VersionDelProyecto {

    private static final Pattern VERSION_RAIZ = Pattern.compile(
            "<artifactId>nutrivida-backend</artifactId>\\s*<version>([^<]+)</version>");

    private VersionDelProyecto() {
    }

    public static String leer() {
        return leerDe(Path.of("..", "pom.xml"));
    }

    public static String leerDe(Path pom) {
        try {
            Matcher coincidencia = VERSION_RAIZ.matcher(Files.readString(pom));
            if (!coincidencia.find()) {
                throw new IllegalStateException("No se encontró la versión del proyecto en " + pom);
            }
            return coincidencia.group(1).trim();
        } catch (IOException excepcion) {
            throw new UncheckedIOException(excepcion);
        }
    }
}

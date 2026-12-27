package cl.nutrivida.autenticacion;

import cl.nutrivida.autenticacion.modelo.Usuario;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

class SemillasSinContrasenasPruebas {

    private static final Path RAIZ = Path.of("..").toAbsolutePath().normalize();
    private static final Pattern HASH_BCRYPT = Pattern.compile("\\$2[aby]\\$\\d{2}\\$[./A-Za-z0-9]{53}");

    private String leer(Path ruta) throws IOException {
        return Files.readString(ruta, StandardCharsets.UTF_8);
    }

    @Test
    void ningunScriptDeMongoNiDeAyudaIncorporaUnHashBcryptFijo() throws IOException {
        try (Stream<Path> archivos = Stream.concat(Files.list(RAIZ.resolve("mongodb")), Files.list(RAIZ.resolve("scripts")))) {
            for (Path archivo : archivos.filter(Files::isRegularFile).toList()) {
                assertThat(HASH_BCRYPT.matcher(leer(archivo)).find()).as(archivo.getFileName().toString()).isFalse();
            }
        }
    }

    @Test
    void lasSemillasCreanCuentasBloqueadasYSeNiegaAEjecutarseContraLaBaseReal() throws IOException {
        String semillas = leer(RAIZ.resolve("mongodb").resolve("02_semillas_ficticias.js"));

        assertThat(semillas).contains("'" + Usuario.HASH_BLOQUEADO + "'").contains("hashContrasena: HASH_BLOQUEADO")
                .contains("db.getName() === 'nutrivida'").doesNotContain("HASH_DEMO");
    }
}

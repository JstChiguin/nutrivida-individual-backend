package cl.nutrivida.comun;

import cl.nutrivida.comun.pruebas.VersionDelProyecto;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;

class ConsistenciaDeVersionPruebas {

    private static final List<String> MODULOS = List.of("comun", "servicio-autenticacion", "servicio-clinico", "servicio-agenda");
    private static final List<String> SERVICIOS = List.of("servicio-autenticacion", "servicio-clinico", "servicio-agenda");
    private static final Pattern VERSION_DEL_PADRE = Pattern.compile(
            "<parent>\\s*<groupId>cl.nutrivida</groupId>\\s*<artifactId>nutrivida-backend</artifactId>\\s*<version>([^<]+)</version>");
    private static final Pattern JAR_DEL_DOCKERFILE = Pattern.compile("nutrivida-\\$\\{SERVICIO\\}-([^/\\s]+)\\.jar");

    private static String leer(String relativa) throws IOException {
        return Files.readString(Path.of("..", relativa));
    }

    @Test
    void laVersionDelProyectoTieneElFormatoSemanticoEsperado() {
        assertThat(VersionDelProyecto.leer()).matches("\\d+\\.\\d+\\.\\d+");
    }

    @Test
    void todosLosModulosDeclaranLaMismaVersionQueElProyectoRaiz() throws IOException {
        String version = VersionDelProyecto.leer();

        for (String modulo : MODULOS) {
            Matcher coincidencia = VERSION_DEL_PADRE.matcher(leer(modulo + "/pom.xml"));
            assertThat(coincidencia.find()).as("pom de " + modulo).isTrue();
            assertThat(coincidencia.group(1).trim()).as("versión del padre en " + modulo).isEqualTo(version);
        }
    }

    @Test
    void elDockerfileCopiaElJarConLaVersionDelProyecto() throws IOException {
        Matcher coincidencia = JAR_DEL_DOCKERFILE.matcher(leer("Dockerfile"));

        assertThat(coincidencia.find()).isTrue();
        assertThat(coincidencia.group(1)).isEqualTo(VersionDelProyecto.leer());
    }

    @Test
    void losServiciosTomanLaVersionDeSwaggerDeLaConfiguracionFiltradaPorMaven() throws IOException {
        for (String servicio : SERVICIOS) {
            assertThat(leer(servicio + "/src/main/resources/application.yml")).contains("version: \"@project.version@\"");
            assertThat(leer(servicio + "/src/test/resources/application.yml")).contains("version: \"@project.version@\"");
        }
        assertThat(leer("comun/src/main/java/cl/nutrivida/comun/ConfiguracionOpenApi.java"))
                .contains("@Value(\"${nutrivida.version}\")")
                .doesNotContain(".version(\"");
    }
}

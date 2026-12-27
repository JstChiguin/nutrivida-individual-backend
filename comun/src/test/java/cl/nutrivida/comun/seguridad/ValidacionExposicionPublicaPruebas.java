package cl.nutrivida.comun.seguridad;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.mock.env.MockEnvironment;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ValidacionExposicionPublicaPruebas {

    private static MockEnvironment entornoSeguro() {
        return new MockEnvironment()
                .withProperty("NUTRIVIDA_PASARELA_OBLIGATORIA", "true")
                .withProperty("nutrivida.seguridad.secreto-pasarela", "x".repeat(40))
                .withProperty("nutrivida.seguridad.origenes-permitidos", "https://piloto.pages.dev,https://nutrivida.chiguin.com")
                .withProperty("spring.datasource.url", "jdbc:postgresql://servidor.ejemplo/base?sslmode=verify-full");
    }

    @Test
    void aceptaUnaConfiguracionSeguraYNoActuaSinLaObligacion() {
        assertThatCode(() -> new ValidacionExposicionPublica(entornoSeguro())).doesNotThrowAnyException();
        assertThatCode(() -> new ValidacionExposicionPublica(new MockEnvironment())).doesNotThrowAnyException();
    }

    @ParameterizedTest
    @CsvSource({
            "nutrivida.seguridad.secreto-pasarela, corto",
            "nutrivida.seguridad.origenes-permitidos, https://*.pages.dev",
            "nutrivida.seguridad.origenes-permitidos, *",
            "nutrivida.seguridad.origenes-permitidos, http://piloto.pages.dev",
            "spring.datasource.url, jdbc:postgresql://servidor.ejemplo/base",
            "spring.datasource.url, jdbc:postgresql://servidor.ejemplo/base?sslmode=prefer",
            "nutrivida.demostracion.turnstile.clave-secreta, 1x0000000000000000000000000000000AA"
    })
    void impideArrancarConUnaConfiguracionInsegura(String propiedad, String valor) {
        MockEnvironment entorno = entornoSeguro().withProperty(propiedad, valor);
        assertThatThrownBy(() -> new ValidacionExposicionPublica(entorno)).isInstanceOf(IllegalStateException.class);
    }
}

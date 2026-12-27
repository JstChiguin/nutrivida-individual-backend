package cl.nutrivida.comun.demostracion;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ContextoInquilinoPruebas {

    @AfterEach
    void limpiar() {
        ContextoInquilino.limpiar();
    }

    @ParameterizedTest
    @ValueSource(strings = {"demo_01", "demo_08", "demo_99"})
    void aceptaSoloIdentificadoresDeEntornoGenerados(String valor) {
        assertThat(ContextoInquilino.esValido(valor)).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {"public", "demo_plantilla", "demo_00", "demo_100", "demo_1", "DEMO_01", "demo_01; drop schema public",
            "demo_01 ", " demo_01", "demo_0a", "pg_catalog", "information_schema", "demo_01,public", "\"demo_01\"", ""})
    void rechazaCualquierOtroEsquema(String valor) {
        assertThat(ContextoInquilino.esValido(valor)).isFalse();
        assertThatThrownBy(() -> ContextoInquilino.fijar(valor)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void rechazaNulo() {
        assertThat(ContextoInquilino.esValido(null)).isFalse();
    }

    @Test
    void convierteEntreNumeroYNombre() {
        assertThat(ContextoInquilino.nombreDe(7)).isEqualTo("demo_07");
        assertThat(ContextoInquilino.numeroDe("demo_07")).isEqualTo(7);
        assertThatThrownBy(() -> ContextoInquilino.nombreDe(0)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> ContextoInquilino.nombreDe(100)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void ejecutarEnRestauraElInquilinoAnterior() {
        ContextoInquilino.fijar("demo_01");
        String dentro = ContextoInquilino.ejecutarEn("demo_02", () -> ContextoInquilino.actual().orElseThrow());
        assertThat(dentro).isEqualTo("demo_02");
        assertThat(ContextoInquilino.actual()).contains("demo_01");
    }

    @Test
    void ejecutarEnLimpiaElContextoSiNoHabiaInquilino() {
        assertThatThrownBy(() -> ContextoInquilino.ejecutarEn("demo_02", () -> {
            throw new IllegalStateException("falla");
        })).isInstanceOf(IllegalStateException.class);
        assertThat(ContextoInquilino.actual()).isEmpty();
    }

    @Test
    void cadaHiloTieneSuPropioInquilino() throws InterruptedException {
        ContextoInquilino.fijar("demo_01");
        String[] otro = new String[1];
        Thread hilo = new Thread(() -> otro[0] = ContextoInquilino.actual().orElse("ninguno"));
        hilo.start();
        hilo.join();
        assertThat(otro[0]).isEqualTo("ninguno");
    }
}

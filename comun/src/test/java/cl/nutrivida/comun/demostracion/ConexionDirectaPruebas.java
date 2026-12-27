package cl.nutrivida.comun.demostracion;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ConexionDirectaPruebas {

    @Test
    void rechazaLosPuntosDeAccesoConAgrupadorDeConexiones() {
        assertThatThrownBy(() -> ConfiguracionDemostracion.validarConexionDirecta(
                "jdbc:postgresql://ep-ejemplo-123-pooler.region.aws.neon.tech/base?sslmode=require"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("conexión directa");
        assertThatThrownBy(() -> ConfiguracionDemostracion.validarConexionDirecta("jdbc:postgresql://host/base?pgbouncer=true"))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void aceptaLasConexionesDirectas() {
        assertThatCode(() -> ConfiguracionDemostracion.validarConexionDirecta(
                "jdbc:postgresql://ep-ejemplo-123.region.aws.neon.tech/base?sslmode=require")).doesNotThrowAnyException();
        assertThatCode(() -> ConfiguracionDemostracion.validarConexionDirecta(null)).doesNotThrowAnyException();
    }
}

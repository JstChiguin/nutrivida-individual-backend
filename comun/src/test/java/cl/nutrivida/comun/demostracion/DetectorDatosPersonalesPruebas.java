package cl.nutrivida.comun.demostracion;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;

class DetectorDatosPersonalesPruebas {

    private static final int LIMITE = 400;

    @ParameterizedTest
    @ValueSource(strings = {"maria.perez@gmail.com", "12.345.678-5", "12345678-5", "+56 9 1234 5678", "912345678",
            "https://ejemplo.cl/perfil", "www.ejemplo.cl", "Llámame al 22 123 4567", "mi rut es 9.876.543-K"})
    void rechazaDatosQueIdentificanAPersonasReales(String texto) {
        assertThat(DetectorDatosPersonales.motivoDeRechazo(texto, LIMITE)).isPresent();
    }

    @ParameterizedTest
    @ValueSource(strings = {"Control nutricional", "Consulta de seguimiento por objetivos de peso", "Dolor leve",
            "2026-12-18T10:00:00Z", "2026-12-18", "2026-12-18T10:00:00-03:00", "usuario.demo@nutrivida.demo",
            "c1a2b3d4-e5f6-7890-abcd-ef1234567890", "ABCDEFGHJKLMNPQRSTUVWXYZ", "PACIENTE", "75.5", "12"})
    void aceptaTextosFicticiosIdentificadoresYFechas(String texto) {
        assertThat(DetectorDatosPersonales.motivoDeRechazo(texto, LIMITE)).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {"a b c d e f g h i j k l m n o p q r s t u v w x y z a b c d e f g h i j k l m n o p q r s t u v w x y z a b c d e f g h i j k l m n o p q r s t u v w x y z a b c d e f g h i j k l m n o p q r s t u v w x y z a b c d e f g h i j k l m n o p q r s t u v w x y z a b c d e f g h i j k l m n o p q r s t u v w x y z a b c d e f g h i j k l m n o p q r s t u v w x y z a b c d e f g h i j k l m n o p q r s t u v w x y z a b c d e f g h i j k l m n o p q r s t u v w x y z a b c d e f g h i j k l m n o p q r s t u v w x y z"})
    void rechazaTextosLargos(String texto) {
        assertThat(DetectorDatosPersonales.motivoDeRechazo(texto, LIMITE)).isPresent();
    }

    @org.junit.jupiter.api.Test
    void ignoraNuloYVacio() {
        assertThat(DetectorDatosPersonales.motivoDeRechazo(null, LIMITE)).isEmpty();
        assertThat(DetectorDatosPersonales.motivoDeRechazo("   ", LIMITE)).isEmpty();
    }
}

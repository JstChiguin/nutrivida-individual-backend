package cl.nutrivida.autenticacion;

import cl.nutrivida.autenticacion.repositorio.AlmacenIntentos;
import cl.nutrivida.autenticacion.configuracion.PropiedadesLimiteAcceso;
import cl.nutrivida.autenticacion.servicio.ServicioLimiteAcceso;
import cl.nutrivida.comun.seguridad.PropiedadesSeguridad;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

import java.time.Clock;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class ServicioLimiteAccesoUnitariasPruebas {

    private final AlmacenIntentos almacen = mock(AlmacenIntentos.class);
    private final PropiedadesSeguridad seguridad = new PropiedadesSeguridad("s".repeat(40), 15, "nutrivida", List.of(), List.of(), List.of());

    @Test
    void deshabilitadoNoConsultaNiRegistraNada() {
        ServicioLimiteAcceso servicio = new ServicioLimiteAcceso(almacen, Clock.systemUTC(),
                new PropiedadesLimiteAcceso(false, null, null, null, null), seguridad);

        assertThat(servicio.reservarInicioDeSesion("a@example.invalid", "10.0.0.1")).isNull();
        assertThat(servicio.reservarCambioDeContrasena("u1", "10.0.0.1")).isNull();
        servicio.registrarExito(null);

        verifyNoInteractions(almacen);
    }

    @Test
    void siElAlmacenFallaSeInformaUnErrorInternoSinBloquear() {
        when(almacen.incrementar(anyString(), any(), any())).thenThrow(new IllegalStateException("fallo simulado"));
        ServicioLimiteAcceso servicio = new ServicioLimiteAcceso(almacen, Clock.systemUTC(),
                new PropiedadesLimiteAcceso(true, null, null, null, null), seguridad);

        assertThatThrownBy(() -> servicio.reservarInicioDeSesion("a@example.invalid", "10.0.0.1"))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void losValoresNoPositivosVuelvenALosPorDefecto() {
        PropiedadesLimiteAcceso propiedades = new PropiedadesLimiteAcceso(null, 0, -3, 0, 0);

        assertThat(propiedades.habilitado()).isTrue();
        assertThat(propiedades.intentosPorCuentaYOrigen()).isEqualTo(5);
        assertThat(propiedades.intentosPorOrigen()).isEqualTo(40);
        assertThat(propiedades.intentosPorCuenta()).isEqualTo(40);
        assertThat(propiedades.ventanaMinutos()).isEqualTo(15);
    }
}

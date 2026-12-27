package cl.nutrivida.autenticacion;

import cl.nutrivida.autenticacion.repositorio.AlmacenCambiosContrasena;
import cl.nutrivida.autenticacion.servicio.ServicioCredenciales;
import cl.nutrivida.comun.excepciones.ConflictoDeNegocio;
import org.junit.jupiter.api.Test;

import java.time.Clock;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ServicioCredencialesPruebas {

    private final AlmacenCambiosContrasena almacen = mock(AlmacenCambiosContrasena.class);
    private final ServicioCredenciales servicio = new ServicioCredenciales(almacen, Clock.systemUTC());

    @Test
    void liberarLaMarcaSinFallosEliminaUnaVez() {
        servicio.finalizarCambio("u1");

        verify(almacen, times(1)).liberar("u1");
    }

    @Test
    void siLiberarLaMarcaFallaSeReintentaUnaVezYNoSePropagaElError() {
        doThrow(new IllegalStateException("fallo simulado")).when(almacen).liberar("u1");

        assertThatCode(() -> servicio.finalizarCambio("u1")).doesNotThrowAnyException();

        verify(almacen, times(2)).liberar("u1");
    }

    @Test
    void unaMarcaVigenteDeOtroCambioProduceUnConflicto() {
        when(almacen.marcar(eq("u1"), any(), any())).thenReturn(false);

        assertThatThrownBy(() -> servicio.iniciarCambio("u1")).isInstanceOf(ConflictoDeNegocio.class);
    }

    @Test
    void sinMarcaPrevistaElCambioPuedeIniciarse() {
        when(almacen.marcar(eq("u1"), any(), any())).thenReturn(true);

        assertThatCode(() -> servicio.iniciarCambio("u1")).doesNotThrowAnyException();
    }

    @Test
    void laConsultaDeCambioEnCursoReflejaLaExistenciaDeLaMarca() {
        when(almacen.estaMarcado(eq("u1"), any())).thenReturn(true, false);

        assertThat(servicio.hayCambioEnCurso("u1")).isTrue();
        assertThat(servicio.hayCambioEnCurso("u1")).isFalse();
    }

    @Test
    void laHuellaEsEstableDistintaPorHashYNoContieneElHash() {
        String hash = "$2a$10$abcdefghijklmnopqrstuvABCDEFGHIJKLMNOPQRSTUVWXYZ0123456";

        assertThat(ServicioCredenciales.huella(hash)).isEqualTo(ServicioCredenciales.huella(hash)).hasSize(32);
        assertThat(ServicioCredenciales.huella(hash)).isNotEqualTo(ServicioCredenciales.huella(hash + "x"));
        assertThat(ServicioCredenciales.huella(hash)).doesNotContain("abcdef");
    }
}

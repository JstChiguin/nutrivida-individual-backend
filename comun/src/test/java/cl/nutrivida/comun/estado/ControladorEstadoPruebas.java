package cl.nutrivida.comun.estado;

import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.http.HttpStatus;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.SQLException;

import static org.assertj.core.api.Assertions.assertThat;

class ControladorEstadoPruebas {

    @Test
    void informaDisponibleCuandoLaBaseDeDatosResponde() throws SQLException {
        DataSource fuente = Mockito.mock(DataSource.class);
        Connection conexion = Mockito.mock(Connection.class);
        Mockito.when(fuente.getConnection()).thenReturn(conexion);
        Mockito.when(conexion.isValid(Mockito.anyInt())).thenReturn(true);

        var respuesta = new ControladorEstado(fuente).consultar();

        assertThat(respuesta.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(respuesta.getBody()).containsEntry("estado", "disponible").hasSize(1);
        assertThat(respuesta.getHeaders().getCacheControl()).contains("no-store");
    }

    @Test
    void informaIniciandoSinDetallesInternosCuandoLaBaseDeDatosNoResponde() throws SQLException {
        DataSource fuente = Mockito.mock(DataSource.class);
        Mockito.when(fuente.getConnection()).thenThrow(new SQLException("detalle interno de conexión"));

        var respuesta = new ControladorEstado(fuente).consultar();

        assertThat(respuesta.getStatusCode()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
        assertThat(respuesta.getBody()).containsEntry("estado", "iniciando").hasSize(1);
        assertThat(respuesta.getBody().toString()).doesNotContain("detalle interno");
    }
}

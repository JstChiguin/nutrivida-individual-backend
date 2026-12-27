package cl.nutrivida.comun.seguridad;

import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

class FiltroPasarelaPruebas {

    private static final String SECRETO = "s".repeat(40);

    private MockHttpServletResponse ejecutar(FiltroPasarela filtro, String ruta, String cabecera, FilterChain cadena)
            throws Exception {
        MockHttpServletRequest solicitud = new MockHttpServletRequest("GET", ruta);
        if (cabecera != null) {
            solicitud.addHeader(FiltroPasarela.CABECERA_PASARELA, cabecera);
        }
        MockHttpServletResponse respuesta = new MockHttpServletResponse();
        filtro.doFilter(solicitud, respuesta, cadena);
        return respuesta;
    }

    @Test
    void sinSecretoConfiguradoNoExigeLaCabecera() throws Exception {
        FilterChain cadena = mock(FilterChain.class);

        MockHttpServletResponse respuesta = ejecutar(new FiltroPasarela(""), "/api/v1/servicios", null, cadena);

        assertThat(respuesta.getStatus()).isEqualTo(200);
        verify(cadena).doFilter(org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any());
    }

    @Test
    void rechazaSolicitudesSinCabeceraOConUnaCabeceraIncorrecta() throws Exception {
        FiltroPasarela filtro = new FiltroPasarela(SECRETO);
        FilterChain cadena = mock(FilterChain.class);

        assertThat(ejecutar(filtro, "/api/v1/servicios", null, cadena).getStatus()).isEqualTo(403);
        assertThat(ejecutar(filtro, "/api/v1/servicios", "x".repeat(40), cadena).getStatus()).isEqualTo(403);
        assertThat(ejecutar(filtro, "/api/v1/servicios", SECRETO + "x", cadena).getStatus()).isEqualTo(403);
        verifyNoInteractions(cadena);
    }

    @Test
    void permiteSolicitudesConLaCabeceraCorrecta() throws Exception {
        FilterChain cadena = mock(FilterChain.class);

        MockHttpServletResponse respuesta = ejecutar(new FiltroPasarela(SECRETO), "/api/v1/servicios", SECRETO, cadena);

        assertThat(respuesta.getStatus()).isEqualTo(200);
        verify(cadena).doFilter(org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any());
    }

    @Test
    void lasRutasInternasSeProtegenConSuPropioTokenYNoExigenLaCabecera() throws Exception {
        FilterChain cadena = mock(FilterChain.class);

        ejecutar(new FiltroPasarela(SECRETO), "/api/v1/internos/revocaciones", null, cadena);

        verify(cadena).doFilter(org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any());
    }

    @Test
    void laRutaDeEstadoNoExigeLaCabeceraParaLasComprobacionesDeSalud() throws Exception {
        FilterChain cadena = mock(FilterChain.class);

        ejecutar(new FiltroPasarela(SECRETO), "/api/v1/estado", null, cadena);

        verify(cadena).doFilter(org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any());
    }

    @Test
    void unPrefijoReenviadoNoPermiteDisfrazarUnaRutaComoInterna() throws Exception {
        FilterChain cadena = mock(FilterChain.class);
        MockHttpServletRequest solicitud = new MockHttpServletRequest("GET", "/api/v1/internos/x/api/v1/servicios");
        solicitud.setContextPath("/api/v1/internos/x");
        MockHttpServletResponse respuesta = new MockHttpServletResponse();

        new FiltroPasarela(SECRETO).doFilter(solicitud, respuesta, cadena);

        assertThat(respuesta.getStatus()).isEqualTo(403);
        verifyNoInteractions(cadena);
    }

    @Test
    void noAceptaSecretosCortos() {
        assertThatThrownBy(() -> new FiltroPasarela("corto")).isInstanceOf(IllegalStateException.class);
    }
}

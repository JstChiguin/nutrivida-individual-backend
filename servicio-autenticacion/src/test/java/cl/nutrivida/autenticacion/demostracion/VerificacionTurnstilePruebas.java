package cl.nutrivida.autenticacion.demostracion;

import cl.nutrivida.autenticacion.dto.RespuestaSesion;
import cl.nutrivida.comun.seguridad.Rol;
import com.sun.net.httpserver.HttpServer;
import jakarta.servlet.http.HttpServletRequest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.RestClient;

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.Optional;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class VerificacionTurnstilePruebas {

    private HttpServer servidor;
    private final List<String> recibidos = new CopyOnWriteArrayList<>();
    private volatile String respuesta = "{\"success\":true}";
    private volatile int estado = 200;

    @BeforeEach
    void iniciar() throws Exception {
        servidor = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        servidor.createContext("/", intercambio -> {
            recibidos.add(new String(intercambio.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            byte[] cuerpo = respuesta.getBytes(StandardCharsets.UTF_8);
            intercambio.getResponseHeaders().add("Content-Type", "application/json");
            intercambio.sendResponseHeaders(estado, cuerpo.length);
            intercambio.getResponseBody().write(cuerpo);
            intercambio.close();
        });
        servidor.start();
    }

    @AfterEach
    void detener() {
        servidor.stop(0);
    }

    private VerificadorTurnstile verificador(String clave) {
        return new VerificadorTurnstile(RestClient.builder().baseUrl("http://127.0.0.1:" + servidor.getAddress().getPort()).build(), clave);
    }

    @Test
    void sinClaveConfiguradaNoExigeVerificacionNiConsultaAlProveedor() {
        assertThatCode(() -> verificador("").exigir(null, "203.0.113.5")).doesNotThrowAnyException();
        assertThat(recibidos).isEmpty();
    }

    @Test
    void sinTokenOTokenDemasiadoLargoSeRechazaSinConsultarAlProveedor() {
        VerificadorTurnstile verificador = verificador("1x0000000000000000000000000000000AA");
        assertThatThrownBy(() -> verificador.exigir(null, "203.0.113.5")).isInstanceOf(ErrorDemostracion.class)
                .hasMessageContaining("verificación");
        assertThatThrownBy(() -> verificador.exigir(" ", "203.0.113.5")).isInstanceOf(ErrorDemostracion.class);
        assertThatThrownBy(() -> verificador.exigir("x".repeat(2049), "203.0.113.5")).isInstanceOf(ErrorDemostracion.class);
        assertThat(recibidos).isEmpty();
    }

    @Test
    void aceptaUnTokenValidoYEnviaLaClaveSecretaSoloAlProveedor() {
        verificador("1x0000000000000000000000000000000AA").exigir("token-de-prueba", "203.0.113.5");
        assertThat(recibidos).hasSize(1);
        assertThat(recibidos.get(0)).contains("secret=1x0000000000000000000000000000000AA", "response=token-de-prueba",
                "remoteip=203.0.113.5");
    }

    @Test
    void rechazaUnTokenInvalidoOYaUsado() {
        respuesta = "{\"success\":false,\"error-codes\":[\"invalid-input-response\"]}";
        assertThatThrownBy(() -> verificador("2x0000000000000000000000000000000AA").exigir("token", "203.0.113.5"))
                .isInstanceOf(ErrorDemostracion.class).hasMessageContaining("verificación");
    }

    @Test
    void fallaCerradoSiElProveedorNoResponde() {
        estado = 500;
        assertThatThrownBy(() -> verificador("1x0000000000000000000000000000000AA").exigir("token", "203.0.113.5"))
                .isInstanceOf(ErrorDemostracion.class).hasMessageContaining("No fue posible");
    }

    @Test
    void elControladorNoCreaEntornosSinVerificacionPeroPermiteElCambioDeRolDeUnaSesion() {
        ServicioEntornosDemostracion servicio = mock(ServicioEntornosDemostracion.class);
        RespuestaSesion resultado = mock(RespuestaSesion.class);
        when(servicio.iniciar(any(), any(), any())).thenReturn(resultado);
        ControladorDemostracion controlador = new ControladorDemostracion(servicio, verificador("1x0000000000000000000000000000000AA"));
        HttpServletRequest peticion = mock(HttpServletRequest.class);
        when(peticion.getRemoteAddr()).thenReturn("203.0.113.5");

        assertThatThrownBy(() -> controlador.iniciar(new SolicitudSesionDemostracion(Rol.PACIENTE, null), peticion))
                .isInstanceOf(ErrorDemostracion.class);
        verify(servicio, never()).iniciar(any(), any(), any());

        assertThat(controlador.iniciar(new SolicitudSesionDemostracion(Rol.PACIENTE, "token-de-prueba"), peticion)).isSameAs(resultado);
        verify(servicio).iniciar(any(), any(), any(Optional.class));
    }
}

package cl.nutrivida.comun.seguridad;

import cl.nutrivida.comun.excepciones.ServicioNoDisponible;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.eq;

class VerificadorRevocacionRemotoPruebas {

    private final AtomicReference<String> autorizacionRecibida = new AtomicReference<>();
    private final AtomicReference<String> consultaRecibida = new AtomicReference<>();
    private final ServicioTokens servicioTokens = Mockito.mock(ServicioTokens.class);
    private HttpServer servidor;
    private volatile int estado = 200;
    private volatile String cuerpo = "{\"revocado\":false}";

    @BeforeEach
    void iniciarServidor() throws IOException {
        Mockito.when(servicioTokens.generarInterno(eq(PermisosInternos.SERVICIO_AUTENTICACION),
                        eq(PermisosInternos.REVOCACIONES_CONSULTAR)))
                .thenReturn("token-interno-de-prueba");
        servidor = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        servidor.createContext("/api/v1/internos/revocaciones", intercambio -> {
            autorizacionRecibida.set(intercambio.getRequestHeaders().getFirst("Authorization"));
            consultaRecibida.set(intercambio.getRequestURI().getQuery());
            byte[] respuesta = cuerpo.getBytes(StandardCharsets.UTF_8);
            intercambio.getResponseHeaders().add("Content-Type", "application/json");
            intercambio.sendResponseHeaders(estado, respuesta.length);
            intercambio.getResponseBody().write(respuesta);
            intercambio.close();
        });
        servidor.start();
    }

    @AfterEach
    void detenerServidor() {
        servidor.stop(0);
    }

    private VerificadorRevocacionRemoto verificador() {
        return new VerificadorRevocacionRemoto(servicioTokens,
                "http://127.0.0.1:" + servidor.getAddress().getPort(), "servicio-de-prueba");
    }

    private UsuarioAutenticado usuario() {
        UsuarioAutenticado usuario = Mockito.mock(UsuarioAutenticado.class);
        Mockito.when(usuario.usuarioId()).thenReturn("usuario-de-prueba");
        Mockito.when(usuario.identificadorToken()).thenReturn("token-de-prueba");
        Mockito.when(usuario.emitidoEn()).thenReturn(Instant.ofEpochMilli(1000));
        return usuario;
    }

    @Test
    void informaElEstadoEntregadoPorElServicioDeAutenticacion() {
        UsuarioAutenticado usuario = usuario();

        assertThat(verificador().estaRevocado(usuario)).isFalse();
        cuerpo = "{\"revocado\":true}";
        assertThat(verificador().estaRevocado(usuario)).isTrue();

        assertThat(autorizacionRecibida.get()).isEqualTo("Bearer token-interno-de-prueba");
        assertThat(consultaRecibida.get()).contains("usuarioId=usuario-de-prueba", "emitidoMs=1000");
    }

    @Test
    void noDaPorValidaUnaSesionSiElServicioRespondeConError() {
        estado = 500;
        UsuarioAutenticado usuario = usuario();

        assertThatThrownBy(() -> verificador().estaRevocado(usuario)).isInstanceOf(ServicioNoDisponible.class);
    }

    @Test
    void noDaPorValidaUnaSesionSiElServicioNoResponde() {
        VerificadorRevocacionRemoto verificador = verificador();
        UsuarioAutenticado usuario = usuario();
        servidor.stop(0);

        assertThatThrownBy(() -> verificador.estaRevocado(usuario)).isInstanceOf(ServicioNoDisponible.class);
    }

    @Test
    void reintentaUnaVezAntesDeRechazarYAceptaLaRespuestaPosterior() {
        AtomicInteger consultas = new AtomicInteger();
        servidor.removeContext("/api/v1/internos/revocaciones");
        servidor.createContext("/api/v1/internos/revocaciones", intercambio -> {
            byte[] respuesta = "{\"revocado\":false}".getBytes(StandardCharsets.UTF_8);
            intercambio.getResponseHeaders().add("Content-Type", "application/json");
            intercambio.sendResponseHeaders(consultas.incrementAndGet() == 1 ? 503 : 200, respuesta.length);
            intercambio.getResponseBody().write(respuesta);
            intercambio.close();
        });
        VerificadorRevocacionRemoto verificador = new VerificadorRevocacionRemoto(servicioTokens,
                "http://127.0.0.1:" + servidor.getAddress().getPort(), "servicio-de-prueba", 1000, 1000, 1);

        assertThat(verificador.estaRevocado(usuario())).isFalse();
        assertThat(consultas.get()).isEqualTo(2);
    }

    @Test
    void rechazaCuandoSeAgotanLosReintentosAunqueLaConfiguracionPidaMuchos() {
        AtomicInteger consultas = new AtomicInteger();
        servidor.removeContext("/api/v1/internos/revocaciones");
        servidor.createContext("/api/v1/internos/revocaciones", intercambio -> {
            consultas.incrementAndGet();
            intercambio.sendResponseHeaders(503, -1);
            intercambio.close();
        });
        VerificadorRevocacionRemoto verificador = new VerificadorRevocacionRemoto(servicioTokens,
                "http://127.0.0.1:" + servidor.getAddress().getPort(), "servicio-de-prueba", 1000, 1000, 50);
        UsuarioAutenticado usuario = usuario();

        assertThatThrownBy(() -> verificador.estaRevocado(usuario)).isInstanceOf(ServicioNoDisponible.class);
        assertThat(consultas.get()).isEqualTo(4);
    }

    @Test
    void sinReintentosConfiguradosConsultaUnaSolaVez() {
        AtomicInteger consultas = new AtomicInteger();
        servidor.removeContext("/api/v1/internos/revocaciones");
        servidor.createContext("/api/v1/internos/revocaciones", intercambio -> {
            consultas.incrementAndGet();
            intercambio.sendResponseHeaders(503, -1);
            intercambio.close();
        });
        UsuarioAutenticado usuario = usuario();

        assertThatThrownBy(() -> verificador().estaRevocado(usuario)).isInstanceOf(ServicioNoDisponible.class);
        assertThat(consultas.get()).isEqualTo(1);
    }
}

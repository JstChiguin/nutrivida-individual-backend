package cl.nutrivida.comun.demostracion;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import tools.jackson.databind.ObjectMapper;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;

class FiltroModoDemostracionPruebas {

    private final ObjectMapper json = new ObjectMapper();
    private final PropiedadesDemostracion propiedades = new PropiedadesDemostracion(true, 4, 30, 3, 6, 60, 400, null, null, null);

    @AfterEach
    void limpiar() {
        ContextoInquilino.limpiar();
    }

    private MockHttpServletResponse ejecutar(FiltroModoDemostracion filtro, String metodo, String ruta, String cuerpo)
            throws Exception {
        MockHttpServletRequest peticion = new MockHttpServletRequest(metodo, ruta);
        if (cuerpo != null) {
            peticion.setContentType("application/json");
            peticion.setContent(cuerpo.getBytes(StandardCharsets.UTF_8));
        }
        MockHttpServletResponse respuesta = new MockHttpServletResponse();
        filtro.doFilter(peticion, respuesta, new MockFilterChain());
        return respuesta;
    }

    @Test
    void detrasDeLaPasarelaConPrefijoSigueAdmitiendoLaCreacionDeSesion() throws Exception {
        MockHttpServletRequest peticion = new MockHttpServletRequest("POST", "/autenticacion/api/v1/demostracion/sesiones");
        peticion.setContextPath("/autenticacion");
        MockHttpServletResponse respuesta = new MockHttpServletResponse();

        new FiltroModoDemostracion(propiedades, json).doFilter(peticion, respuesta, new org.springframework.mock.web.MockFilterChain());

        org.assertj.core.api.Assertions.assertThat(respuesta.getStatus()).isEqualTo(200);
    }

    @Test
    void sinEntornoBloqueaLasEscriturasSalvoLaCreacionDeSesionDeDemostracion() throws Exception {
        FiltroModoDemostracion filtro = new FiltroModoDemostracion(propiedades, json);
        assertThat(ejecutar(filtro, "POST", "/api/v1/autenticacion/registro", "{}").getStatus()).isEqualTo(403);
        assertThat(ejecutar(filtro, "POST", "/api/v1/autenticacion/iniciar-sesion", "{}").getStatus()).isEqualTo(403);
        assertThat(ejecutar(filtro, "DELETE", "/api/v1/usuarios/x", null).getStatus()).isEqualTo(403);
        assertThat(ejecutar(filtro, "POST", "/api/v1/demostracion/sesiones", "{}").getStatus()).isEqualTo(200);
        assertThat(ejecutar(filtro, "GET", "/api/v1/servicios", null).getStatus()).isEqualTo(200);
    }

    @Test
    void conEntornoRechazaDatosPersonalesEnCualquierCampoAnidado() throws Exception {
        FiltroModoDemostracion filtro = new FiltroModoDemostracion(propiedades, json);
        ContextoInquilino.fijar("demo_01");
        assertThat(ejecutar(filtro, "POST", "/api/v1/citas", "{\"motivo\":\"Control\",\"datos\":{\"contacto\":[\"a@b.cl\"]}}")
                .getStatus()).isEqualTo(422);
        assertThat(ejecutar(filtro, "POST", "/api/v1/citas", "{\"motivo\":\"Control nutricional\"}").getStatus())
                .isEqualTo(200);
        assertThat(ejecutar(filtro, "POST", "/api/v1/citas", "{no es json").getStatus()).isEqualTo(422);
    }

    @Test
    void conEntornoLimitaLasSolicitudesPorMinutoYSeReiniciaLaVentana() throws Exception {
        long[] ahora = {Instant.parse("2026-12-18T12:00:00Z").toEpochMilli()};
        Clock reloj = new Clock() {
            @Override
            public java.time.ZoneId getZone() {
                return ZoneOffset.UTC;
            }

            @Override
            public Clock withZone(java.time.ZoneId zona) {
                return this;
            }

            @Override
            public Instant instant() {
                return Instant.ofEpochMilli(ahora[0]);
            }
        };
        FiltroModoDemostracion filtro = new FiltroModoDemostracion(propiedades, json, reloj);
        ContextoInquilino.fijar("demo_02");
        for (int i = 0; i < 3; i++) {
            assertThat(ejecutar(filtro, "GET", "/api/v1/servicios", null).getStatus()).isEqualTo(200);
        }
        MockHttpServletResponse limitada = ejecutar(filtro, "GET", "/api/v1/servicios", null);
        assertThat(limitada.getStatus()).isEqualTo(429);
        assertThat(limitada.getHeader("Retry-After")).isEqualTo("60");
        ContextoInquilino.fijar("demo_03");
        assertThat(ejecutar(filtro, "GET", "/api/v1/servicios", null).getStatus()).isEqualTo(200);
        ContextoInquilino.fijar("demo_02");
        ahora[0] += 61_000;
        assertThat(ejecutar(filtro, "GET", "/api/v1/servicios", null).getStatus()).isEqualTo(200);
    }

    @Test
    void rechazaCuerposMayoresAlMaximo() throws Exception {
        FiltroModoDemostracion filtro = new FiltroModoDemostracion(propiedades, json);
        ContextoInquilino.fijar("demo_01");
        String grande = "{\"a\":\"" + "x".repeat(70000) + "\"}";
        assertThat(ejecutar(filtro, "POST", "/api/v1/citas", grande).getStatus()).isEqualTo(413);
    }
}

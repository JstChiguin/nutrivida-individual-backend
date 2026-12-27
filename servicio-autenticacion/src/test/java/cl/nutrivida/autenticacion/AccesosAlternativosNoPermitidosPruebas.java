package cl.nutrivida.autenticacion;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationContext;
import org.springframework.http.HttpHeaders;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.authentication.AuthenticationManager;

import java.nio.charset.StandardCharsets;
import java.util.Base64;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@cl.nutrivida.comun.pruebas.RequierePostgresDisponible
@org.springframework.boot.test.context.SpringBootTest
@org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc
class AccesosAlternativosNoPermitidosPruebas {
    @Autowired
    private ApplicationContext contexto;
    @Autowired
    private org.springframework.test.web.servlet.MockMvc mockMvc;

    private static String cabeceraBasica(String usuario, String contrasena) {
        return "Basic " + Base64.getEncoder().encodeToString((usuario + ":" + contrasena).getBytes(StandardCharsets.UTF_8));
    }

    @Test
    void noExisteUnaIdentidadAutomaticaDeSpringSecurity() {
        assertThat(contexto.getBeansOfType(UserDetailsService.class)).isEmpty();
        assertThat(contexto.getBeansOfType(AuthenticationManager.class)).hasSize(1);
    }

    @Test
    void laAutenticacionBasicaNoPermiteAccederNiConElUsuarioPorDefecto() throws Exception {
        for (String usuario : new String[] {"user", "admin", "nutrivida"}) {
            mockMvc.perform(get("/api/v1/pacientes/yo").header(HttpHeaders.AUTHORIZATION, cabeceraBasica(usuario, "cualquier-valor")))
                    .andExpect(status().isUnauthorized());
            mockMvc.perform(get("/api/v1/usuarios").header(HttpHeaders.AUTHORIZATION, cabeceraBasica(usuario, "cualquier-valor")))
                    .andExpect(status().isUnauthorized());
        }
    }

    @Test
    void noHayFormularioDeAccesoNiRutaDeCierreDeSesionDeSpringSecurity() throws Exception {
        mockMvc.perform(get("/login")).andExpect(status().isUnauthorized());
        mockMvc.perform(post("/login").param("username", "user").param("password", "cualquier-valor")).andExpect(status().isUnauthorized());
        mockMvc.perform(post("/logout")).andExpect(status().isUnauthorized());
    }

    @Test
    void ningunaRespuestaDeRechazoCreaUnaSesionHttp() throws Exception {
        mockMvc.perform(get("/api/v1/pacientes/yo").header(HttpHeaders.AUTHORIZATION, cabeceraBasica("user", "cualquier-valor")))
                .andExpect(status().isUnauthorized())
                .andExpect(header().doesNotExist(HttpHeaders.SET_COOKIE))
                .andExpect(header().doesNotExist(HttpHeaders.WWW_AUTHENTICATE));
    }
}

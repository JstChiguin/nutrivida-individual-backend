package cl.nutrivida.autenticacion;

import cl.nutrivida.autenticacion.repositorio.RepositorioUsuarios;
import cl.nutrivida.comun.persistencia.GeneradorIdentificadores;
import cl.nutrivida.comun.pruebas.BaseDatosPruebas;
import cl.nutrivida.autenticacion.modelo.Usuario;
import cl.nutrivida.autenticacion.servicio.ClienteServicioClinico;
import cl.nutrivida.comun.pruebas.RequierePostgresDisponible;
import cl.nutrivida.comun.seguridad.Rol;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

@RequierePostgresDisponible
@SpringBootTest
@AutoConfigureMockMvc
class LimiteAccesoHerramientaRotacionPruebas {

    private static final String ACTUAL = "Actual1234";
    private static final String NUEVA = "Rotada5678";

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private ObjectMapper convertidorJson;
    @Autowired
    private JdbcTemplate plantillaSql;
    @Autowired
    private RepositorioUsuarios repositorioUsuarios;
    @MockitoBean
    private ClienteServicioClinico clienteServicioClinico;

    @BeforeEach
    void limpiar() {
        BaseDatosPruebas.vaciar(plantillaSql);
    }

    private MvcResult iniciar(String correo, String contrasena) throws Exception {
        return mockMvc.perform(post("/api/autenticacion/iniciar-sesion").contentType(MediaType.APPLICATION_JSON)
                .content(convertidorJson.writeValueAsString(Map.of("correo", correo, "contrasena", contrasena)))).andReturn();
    }

    @Test
    void la_secuencia_de_la_herramienta_de_rotacion_para_nueve_cuentas_no_recibe_nunca_429() throws Exception {
        List<Integer> estados = new ArrayList<>();
        for (int cuenta = 0; cuenta < 9; cuenta++) {
            String correo = "cuenta" + cuenta + "@nutrivida.test";
            repositorioUsuarios.save(new Usuario(GeneradorIdentificadores.nuevo(), correo, new BCryptPasswordEncoder(4).encode(ACTUAL), "Cuenta Ficticia",
                    Rol.PACIENTE, true, Instant.now(), Instant.now(), null, null));

            estados.add(iniciar(correo, NUEVA).getResponse().getStatus());
            MvcResult conActual = iniciar(correo, ACTUAL);
            estados.add(conActual.getResponse().getStatus());
            JsonNode sesion = convertidorJson.readTree(conActual.getResponse().getContentAsString());
            estados.add(mockMvc.perform(patch("/api/usuarios/yo/contrasena")
                            .header("Authorization", "Bearer " + sesion.get("token").asText())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(convertidorJson.writeValueAsString(Map.of("contrasenaActual", ACTUAL, "contrasenaNueva", NUEVA))))
                    .andReturn().getResponse().getStatus());
            estados.add(mockMvc.perform(post("/api/autenticacion/cerrar-sesion")
                    .header("Authorization", "Bearer " + sesion.get("token").asText())).andReturn().getResponse().getStatus());
            estados.add(iniciar(correo, NUEVA).getResponse().getStatus());
            estados.add(iniciar(correo, ACTUAL).getResponse().getStatus());
        }

        assertThat(estados).doesNotContain(429);
        assertThat(estados).filteredOn(estado -> estado == 204).hasSize(9);
        assertThat(estados).filteredOn(estado -> estado == 401).hasSize(9 * 3);
    }
}

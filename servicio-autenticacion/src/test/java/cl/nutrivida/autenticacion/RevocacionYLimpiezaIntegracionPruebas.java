package cl.nutrivida.autenticacion;

import cl.nutrivida.autenticacion.servicio.LimpiezaDatosTemporales;
import cl.nutrivida.comun.pruebas.BaseDatosPruebas;
import cl.nutrivida.comun.pruebas.RequierePostgresDisponible;
import cl.nutrivida.comun.seguridad.Rol;
import cl.nutrivida.comun.seguridad.ServicioTokens;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@RequierePostgresDisponible
@SpringBootTest
@AutoConfigureMockMvc
class RevocacionYLimpiezaIntegracionPruebas {

    private static final String RUTA = "/api/v1/internos/revocaciones";

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private JdbcTemplate plantillaSql;
    @Autowired
    private ServicioTokens servicioTokens;
    @Autowired
    private LimpiezaDatosTemporales limpieza;

    @BeforeEach
    void limpiar() {
        BaseDatosPruebas.vaciar(plantillaSql);
    }

    private String autorizacion(Rol rol) {
        return "Bearer " + servicioTokens.generar("identidad-de-prueba", "prueba@nutrivida.test", rol);
    }

    private void revocar(String identificador, Instant expira) {
        plantillaSql.update("insert into tokens_revocados (identificador_token, usuario_id, revocado_en, expira_en) "
                + "values (?, ?, ?, ?)", identificador, "usuario-de-prueba", Timestamp.from(Instant.now()),
                Timestamp.from(expira));
    }

    private org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder consulta(String identificador) {
        return get(RUTA).param("usuarioId", "usuario-de-prueba").param("identificadorToken", identificador)
                .param("emitidoMs", String.valueOf(Instant.now().toEpochMilli()));
    }

    @Test
    void soloUnServicioInternoPuedeConsultarRevocaciones() throws Exception {
        mockMvc.perform(consulta("cualquiera")).andExpect(status().isUnauthorized());
        for (Rol rol : new Rol[] {Rol.ADMINISTRADOR, Rol.NUTRICIONISTA, Rol.PACIENTE}) {
            mockMvc.perform(consulta("cualquiera").header("Authorization", autorizacion(rol)))
                    .andExpect(status().isForbidden());
        }
    }

    @Test
    void informaSiElTokenFueRevocado() throws Exception {
        revocar("token-revocado", Instant.now().plus(Duration.ofHours(1)));

        mockMvc.perform(consulta("token-revocado").header("Authorization", autorizacion(Rol.SERVICIO_INTERNO)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.revocado").value(true));
        mockMvc.perform(consulta("token-vigente").header("Authorization", autorizacion(Rol.SERVICIO_INTERNO)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.revocado").value(false));
    }

    @Test
    void laLimpiezaEliminaSoloLosRegistrosVencidos() {
        revocar("vencido", Instant.now().minus(Duration.ofHours(1)));
        revocar("vigente", Instant.now().plus(Duration.ofDays(3650)));

        limpieza.eliminarExpirados();

        assertThat(plantillaSql.queryForList("select identificador_token from tokens_revocados", String.class))
                .containsExactly("vigente");
    }
}

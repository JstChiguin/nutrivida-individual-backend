package cl.nutrivida.autenticacion;

import cl.nutrivida.autenticacion.repositorio.RepositorioUsuarios;
import cl.nutrivida.comun.persistencia.GeneradorIdentificadores;
import cl.nutrivida.comun.pruebas.BaseDatosPruebas;
import cl.nutrivida.autenticacion.configuracion.PropiedadesLimiteAcceso;
import cl.nutrivida.autenticacion.modelo.Usuario;
import cl.nutrivida.autenticacion.servicio.ClienteServicioClinico;
import cl.nutrivida.comun.pruebas.RequierePostgresDisponible;
import cl.nutrivida.comun.seguridad.Rol;
import tools.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

@RequierePostgresDisponible
@SpringBootTest
@AutoConfigureMockMvc
class LimiteAccesoValoresPorDefectoPruebas {

    private static final String CONTRASENA = "Clave1234";

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private ObjectMapper convertidorJson;
    @Autowired
    private JdbcTemplate plantillaSql;
    @Autowired
    private RepositorioUsuarios repositorioUsuarios;
    @Autowired
    private PropiedadesLimiteAcceso propiedades;
    @MockitoBean
    private ClienteServicioClinico clienteServicioClinico;

    @BeforeEach
    void limpiar() {
        BaseDatosPruebas.vaciar(plantillaSql);
    }

    private MvcResult intentar(String correo, String contrasena, String origen) throws Exception {
        return mockMvc.perform(post("/api/autenticacion/iniciar-sesion").contentType(MediaType.APPLICATION_JSON)
                .content(convertidorJson.writeValueAsString(Map.of("correo", correo, "contrasena", contrasena)))
                .with(solicitud -> {
                    solicitud.setRemoteAddr(origen);
                    return solicitud;
                })).andReturn();
    }

    @Test
    void losValoresPorDefectoSonLosDocumentados() {
        assertThat(propiedades.habilitado()).isTrue();
        assertThat(propiedades.intentosPorCuentaYOrigen()).isEqualTo(5);
        assertThat(propiedades.intentosPorOrigen()).isEqualTo(40);
        assertThat(propiedades.intentosPorCuenta()).isEqualTo(40);
        assertThat(propiedades.ventanaMinutos()).isEqualTo(15);
        assertThat(propiedades.ventana()).isEqualTo(Duration.ofMinutes(15));
    }

    @Test
    void cincoIntentosPorCuentaYOrigenYElSextoRecibeCuatrocientosVeintinueveConVentanaDeQuinceMinutos() throws Exception {
        repositorioUsuarios.save(new Usuario(GeneradorIdentificadores.nuevo(), "defecto@nutrivida.test", new BCryptPasswordEncoder(4).encode(CONTRASENA),
                "Usuario Ficticio", Rol.PACIENTE, true, Instant.now(), Instant.now(), null, null));
        for (int i = 0; i < 5; i++) {
            assertThat(intentar("defecto@nutrivida.test", "Equivocada" + i + "99", "10.1.1.1").getResponse().getStatus()).isEqualTo(401);
        }

        MvcResult bloqueado = intentar("defecto@nutrivida.test", CONTRASENA, "10.1.1.1");

        assertThat(bloqueado.getResponse().getStatus()).isEqualTo(429);
        long espera = Long.parseLong(bloqueado.getResponse().getHeader(HttpHeaders.RETRY_AFTER));
        assertThat(espera).isBetween(890L, 900L);
        Map<String, Object> contador = plantillaSql.queryForMap(
                "select inicio, expira_en from intentos_acceso where id like 'acceso:par:%'");
        Instant inicio = ((java.sql.Timestamp) contador.get("inicio")).toInstant();
        Instant expira = ((java.sql.Timestamp) contador.get("expira_en")).toInstant();
        assertThat(Duration.between(inicio, expira)).isEqualTo(Duration.ofMinutes(15));
    }

    @Test
    void cuarentaIntentosPorOrigenYElCuadragesimoPrimeroRecibeCuatrocientosVeintinueve() throws Exception {
        for (int i = 1; i <= 40; i++) {
            assertThat(intentar("rociado" + i + "@nutrivida.test", "Equivocada99", "10.2.2.2").getResponse().getStatus()).isEqualTo(401);
        }

        assertThat(intentar("rociado41@nutrivida.test", "Equivocada99", "10.2.2.2").getResponse().getStatus()).isEqualTo(429);
        assertThat(intentar("rociado41@nutrivida.test", "Equivocada99", "10.2.2.3").getResponse().getStatus()).isEqualTo(401);
    }

    @Test
    void cuarentaIntentosPorCuentaDesdeOrigenesDistintosYElCuadragesimoPrimeroRecibeCuatrocientosVeintinueve() throws Exception {
        repositorioUsuarios.save(new Usuario(GeneradorIdentificadores.nuevo(), "distribuida@nutrivida.test", new BCryptPasswordEncoder(4).encode(CONTRASENA),
                "Usuario Ficticio", Rol.PACIENTE, true, Instant.now(), Instant.now(), null, null));
        for (int i = 1; i <= 40; i++) {
            assertThat(intentar("distribuida@nutrivida.test", "Equivocada99", "192.0.2." + i).getResponse().getStatus()).isEqualTo(401);
        }

        assertThat(intentar("distribuida@nutrivida.test", CONTRASENA, "192.0.2.200").getResponse().getStatus()).isEqualTo(429);
    }
}

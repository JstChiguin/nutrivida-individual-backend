package cl.nutrivida.autenticacion;

import cl.nutrivida.autenticacion.repositorio.RepositorioUsuarios;
import cl.nutrivida.comun.pruebas.BaseDatosPruebas;
import cl.nutrivida.autenticacion.modelo.Usuario;
import cl.nutrivida.autenticacion.servicio.ClienteServicioClinico;
import cl.nutrivida.autenticacion.servicio.ServicioRefresco;
import cl.nutrivida.comun.pruebas.RequierePostgresDisponible;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@RequierePostgresDisponible
@SpringBootTest
@AutoConfigureMockMvc
class CambioContrasenaSesionesIntegracionPruebas {

    private static final String CONTRASENA = "Clave1234";
    private static final String NUEVA = "Nueva5678";
    private static final String COOKIE = "nutrivida_refresco";
    private static final String CABECERA = "X-Nutrivida-Csrf";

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
    @MockitoSpyBean
    private ServicioRefresco servicioRefresco;

    private record Sesion(String token, String refresco, String usuarioId) {
    }

    @BeforeEach
    void limpiar() {
        BaseDatosPruebas.vaciar(plantillaSql);
    }

    private Sesion abrir(String ruta, String contenido, int estadoEsperado) throws Exception {
        MvcResult resultado = mockMvc.perform(post(ruta).contentType(MediaType.APPLICATION_JSON).content(contenido))
                .andExpect(status().is(estadoEsperado)).andReturn();
        JsonNode cuerpo = convertidorJson.readTree(resultado.getResponse().getContentAsString());
        String cabecera = resultado.getResponse().getHeader(HttpHeaders.SET_COOKIE);
        String cookie = cabecera.substring(cabecera.indexOf('=') + 1, cabecera.indexOf(';'));
        return new Sesion(cuerpo.get("token").asText(), cookie, cuerpo.get("usuario").get("id").asText());
    }

    private Sesion registrar(String correo) throws Exception {
        return abrir("/api/autenticacion/registro", convertidorJson.writeValueAsString(Map.of(
                "nombreCompleto", "Paciente Ficticio Cambio", "correo", correo, "contrasena", CONTRASENA,
                "rut", "12345678-5", "telefono", "56912345678")), 201);
    }

    private Sesion iniciarSesion(String correo, String contrasena) throws Exception {
        return abrir("/api/autenticacion/iniciar-sesion",
                convertidorJson.writeValueAsString(Map.of("correo", correo, "contrasena", contrasena)), 200);
    }

    private int iniciarSesionEstado(String correo, String contrasena) throws Exception {
        return mockMvc.perform(post("/api/autenticacion/iniciar-sesion").contentType(MediaType.APPLICATION_JSON)
                        .content(convertidorJson.writeValueAsString(Map.of("correo", correo, "contrasena", contrasena))))
                .andReturn().getResponse().getStatus();
    }

    private MvcResult cambiar(Sesion sesion, String actual, String nueva, int estadoEsperado) throws Exception {
        return mockMvc.perform(patch("/api/usuarios/yo/contrasena").header("Authorization", "Bearer " + sesion.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(convertidorJson.writeValueAsString(Map.of("contrasenaActual", actual, "contrasenaNueva", nueva))))
                .andExpect(status().is(estadoEsperado)).andReturn();
    }

    private int estadoYo(String token) throws Exception {
        return mockMvc.perform(get("/api/autenticacion/yo").header("Authorization", "Bearer " + token))
                .andReturn().getResponse().getStatus();
    }

    private int estadoRefresco(String refresco) throws Exception {
        return mockMvc.perform(post("/api/autenticacion/refrescar").header(CABECERA, "1").cookie(new Cookie(COOKIE, refresco)))
                .andReturn().getResponse().getStatus();
    }

    @Test
    void elCambioInvalidaLosTokensDeAccesoAnterioresDeTodasLasSesionesDelUsuario() throws Exception {
        Sesion primera = registrar("acceso@nutrivida.test");
        Sesion segunda = iniciarSesion("acceso@nutrivida.test", CONTRASENA);
        assertThat(estadoYo(primera.token())).isEqualTo(200);

        cambiar(primera, CONTRASENA, NUEVA, 204);

        assertThat(estadoYo(primera.token())).isEqualTo(401);
        assertThat(estadoYo(segunda.token())).isEqualTo(401);
    }

    @Test
    void unTokenObtenidoPorRenovacionTambienQuedaInvalidadoTrasElCambio() throws Exception {
        Sesion primera = registrar("renovado@nutrivida.test");
        MvcResult renovacion = mockMvc.perform(post("/api/autenticacion/refrescar").header(CABECERA, "1")
                .cookie(new Cookie(COOKIE, primera.refresco()))).andExpect(status().isOk()).andReturn();
        String tokenRenovado = convertidorJson.readTree(renovacion.getResponse().getContentAsString()).get("token").asText();
        Sesion segunda = iniciarSesion("renovado@nutrivida.test", CONTRASENA);
        assertThat(estadoYo(tokenRenovado)).isEqualTo(200);

        cambiar(segunda, CONTRASENA, NUEVA, 204);

        assertThat(estadoYo(tokenRenovado)).isEqualTo(401);
        assertThat(estadoYo(primera.token())).isEqualTo(401);
        assertThat(estadoYo(segunda.token())).isEqualTo(401);
    }

    @Test
    void unRefrescoSinHuellaDeCredencialEmitidoPorLaVersionAnteriorSeRechazaYSeRevocaSuFamilia() throws Exception {
        Sesion sesion = registrar("heredado@nutrivida.test");
        plantillaSql.update("update sesiones_refresco set huella_credencial = null");

        assertThat(estadoRefresco(sesion.refresco())).isEqualTo(401);
        assertThat(BaseDatosPruebas.contar(plantillaSql, "sesiones_refresco where not revocada")).isZero();
        Sesion nueva = iniciarSesion("heredado@nutrivida.test", CONTRASENA);
        assertThat(estadoRefresco(nueva.refresco())).isEqualTo(200);
    }

    @Test
    void elCambioRevocaLosTokensDeRefrescoYExpiraLaCookie() throws Exception {
        Sesion primera = registrar("refresco@nutrivida.test");
        Sesion segunda = iniciarSesion("refresco@nutrivida.test", CONTRASENA);

        MvcResult resultado = cambiar(primera, CONTRASENA, NUEVA, 204);

        assertThat(estadoRefresco(primera.refresco())).isEqualTo(401);
        assertThat(estadoRefresco(segunda.refresco())).isEqualTo(401);
        assertThat(BaseDatosPruebas.contar(plantillaSql, "sesiones_refresco where usuario_id = ? and not revocada",
                primera.usuarioId())).isZero();
        assertThat(resultado.getResponse().getHeader(HttpHeaders.SET_COOKIE))
                .contains(COOKIE + "=;").contains("Max-Age=0").contains("HttpOnly").contains("Path=/api/v1/autenticacion");
    }

    @Test
    void elCambioNoAfectaLasSesionesDeOtrosUsuarios() throws Exception {
        Sesion cambia = registrar("cambia@nutrivida.test");
        Sesion otra = registrar("otra@nutrivida.test");

        cambiar(cambia, CONTRASENA, NUEVA, 204);

        assertThat(estadoYo(otra.token())).isEqualTo(200);
        assertThat(estadoRefresco(otra.refresco())).isEqualTo(200);
        assertThat(BaseDatosPruebas.contar(plantillaSql, "usuarios_invalidados where usuario_id = ?", otra.usuarioId())).isZero();
    }

    @Test
    void unInicioDeSesionInmediatoConLaContrasenaNuevaEsValidoYLaAnteriorEsRechazada() throws Exception {
        Sesion sesion = registrar("inmediato@nutrivida.test");

        cambiar(sesion, CONTRASENA, NUEVA, 204);
        Sesion nueva = iniciarSesion("inmediato@nutrivida.test", NUEVA);

        assertThat(estadoYo(nueva.token())).isEqualTo(200);
        assertThat(estadoRefresco(nueva.refresco())).isEqualTo(200);
        assertThat(iniciarSesionEstado("inmediato@nutrivida.test", CONTRASENA)).isEqualTo(401);
    }

    @Test
    void unaContrasenaActualIncorrectaNoRevocaNiCambiaNada() throws Exception {
        Sesion sesion = registrar("incorrecta@nutrivida.test");
        String hashAntes = repositorioUsuarios.findById(sesion.usuarioId()).orElseThrow().hashContrasena();

        cambiar(sesion, "Equivocada99", NUEVA, 401);

        assertThat(estadoYo(sesion.token())).isEqualTo(200);
        assertThat(estadoRefresco(sesion.refresco())).isEqualTo(200);
        assertThat(repositorioUsuarios.findById(sesion.usuarioId()).orElseThrow().hashContrasena()).isEqualTo(hashAntes);
        assertThat(BaseDatosPruebas.contar(plantillaSql, "usuarios_invalidados")).isZero();
    }

    @Test
    void elCambioConservaLaAuditoriaPrevia() throws Exception {
        Sesion sesion = registrar("auditoria@nutrivida.test");
        long antes = BaseDatosPruebas.contar(plantillaSql, "auditorias");

        cambiar(sesion, CONTRASENA, NUEVA, 204);

        List<Map<String, Object>> registros = plantillaSql.queryForList(
                "select operacion, entidad_id, detalle::text as detalle from auditorias");
        assertThat(registros).hasSize((int) antes + 1);
        assertThat(registros).anySatisfy(registro -> assertThat(registro.get("operacion")).isEqualTo("REGISTRO_PACIENTE"));
        Map<String, Object> cambio = registros.stream().filter(registro -> "CAMBIAR_CONTRASENA".equals(registro.get("operacion")))
                .findFirst().orElseThrow();
        assertThat(cambio.get("entidad_id")).isEqualTo(sesion.usuarioId());
        assertThat(cambio.toString()).doesNotContain(CONTRASENA).doesNotContain(NUEVA).doesNotContain("$2");
    }

    @Test
    void siFallaLaPrimeraRevocacionLaContrasenaNoCambia() throws Exception {
        Sesion sesion = registrar("falla1@nutrivida.test");
        String hashAntes = repositorioUsuarios.findById(sesion.usuarioId()).orElseThrow().hashContrasena();
        Mockito.doThrow(new IllegalStateException("fallo simulado")).when(servicioRefresco)
                .revocarSesionesDelUsuario(sesion.usuarioId());

        cambiar(sesion, CONTRASENA, NUEVA, 500);
        Mockito.reset(servicioRefresco);

        assertThat(repositorioUsuarios.findById(sesion.usuarioId()).orElseThrow().hashContrasena()).isEqualTo(hashAntes);
        assertThat(iniciarSesionEstado("falla1@nutrivida.test", CONTRASENA)).isEqualTo(200);
        assertThat(iniciarSesionEstado("falla1@nutrivida.test", NUEVA)).isEqualTo(401);
    }

    @Test
    void siFallaLaRevocacionNoQuedaMarcaDeCambioYUnIntentoPosteriorFunciona() throws Exception {
        Sesion sesion = registrar("falla2@nutrivida.test");
        Mockito.doThrow(new IllegalStateException("fallo simulado")).when(servicioRefresco)
                .revocarSesionesDelUsuario(sesion.usuarioId());

        cambiar(sesion, CONTRASENA, NUEVA, 500);
        Mockito.reset(servicioRefresco);

        assertThat(BaseDatosPruebas.contar(plantillaSql, "cambios_contrasena")).isZero();
        assertThat(estadoYo(sesion.token())).isEqualTo(200);
        cambiar(sesion, CONTRASENA, NUEVA, 204);
        assertThat(estadoYo(sesion.token())).isEqualTo(401);
        assertThat(iniciarSesionEstado("falla2@nutrivida.test", NUEVA)).isEqualTo(200);
    }

    @Test
    void unCambioConMarcaVigenteDeOtroCambioResponde409YUnaMarcaVencidaNoBloquea() throws Exception {
        Sesion sesion = registrar("marca@nutrivida.test");
        plantillaSql.update("insert into cambios_contrasena (usuario_id, desde, expira_en) values (?, ?, ?)",
                sesion.usuarioId(), new java.sql.Timestamp(System.currentTimeMillis()),
                new java.sql.Timestamp(System.currentTimeMillis() + 60000));

        cambiar(sesion, CONTRASENA, NUEVA, 409);
        assertThat(iniciarSesionEstado("marca@nutrivida.test", CONTRASENA)).isEqualTo(401);

        plantillaSql.update("update cambios_contrasena set expira_en = ?",
                new java.sql.Timestamp(System.currentTimeMillis() - 1000));

        assertThat(iniciarSesionEstado("marca@nutrivida.test", CONTRASENA)).isEqualTo(200);
        cambiar(sesion, CONTRASENA, NUEVA, 204);
    }

    @Test
    void cambiosSimultaneosAplicanUnoSoloYDejanUnaContrasenaCoherente() throws Exception {
        Sesion sesion = registrar("concurrente@nutrivida.test");
        ExecutorService ejecutor = Executors.newFixedThreadPool(2);
        List<Callable<Integer>> tareas = new ArrayList<>();
        for (String nueva : List.of("Primera1234", "Segunda1234")) {
            tareas.add(() -> mockMvc.perform(patch("/api/usuarios/yo/contrasena")
                            .header("Authorization", "Bearer " + sesion.token()).contentType(MediaType.APPLICATION_JSON)
                            .content(convertidorJson.writeValueAsString(Map.of("contrasenaActual", CONTRASENA, "contrasenaNueva", nueva))))
                    .andReturn().getResponse().getStatus());
        }
        List<Integer> estados = new ArrayList<>();
        for (Future<Integer> futuro : ejecutor.invokeAll(tareas)) {
            estados.add(futuro.get());
        }
        ejecutor.shutdown();

        assertThat(estados).filteredOn(estado -> estado == 204).hasSize(1);
        assertThat(estados).filteredOn(estado -> estado == 409 || estado == 401).hasSize(1);
        int aceptadas = (iniciarSesionEstado("concurrente@nutrivida.test", "Primera1234") == 200 ? 1 : 0)
                + (iniciarSesionEstado("concurrente@nutrivida.test", "Segunda1234") == 200 ? 1 : 0);
        assertThat(aceptadas).isEqualTo(1);
        assertThat(iniciarSesionEstado("concurrente@nutrivida.test", CONTRASENA)).isEqualTo(401);
    }

    @Test
    void losIntentosRepetidosDeCambioConContrasenaActualIncorrectaSeLimitan() throws Exception {
        Sesion sesion = registrar("limite@nutrivida.test");
        for (int i = 0; i < 5; i++) {
            cambiar(sesion, "Equivocada" + i + "99", NUEVA, 401);
        }

        MvcResult bloqueado = cambiar(sesion, CONTRASENA, NUEVA, 429);

        assertThat(bloqueado.getResponse().getHeader(HttpHeaders.RETRY_AFTER)).isNotBlank();
        assertThat(estadoYo(sesion.token())).isEqualTo(200);
    }
}

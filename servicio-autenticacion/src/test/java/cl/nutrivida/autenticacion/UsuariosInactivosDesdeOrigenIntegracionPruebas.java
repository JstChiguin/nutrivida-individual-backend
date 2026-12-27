package cl.nutrivida.autenticacion;

import cl.nutrivida.comun.persistencia.GeneradorIdentificadores;
import cl.nutrivida.comun.pruebas.BaseDatosPruebas;
import cl.nutrivida.autenticacion.dto.SolicitudPerfilPaciente;
import cl.nutrivida.autenticacion.modelo.Usuario;
import cl.nutrivida.autenticacion.repositorio.RepositorioUsuarios;
import cl.nutrivida.autenticacion.servicio.ClienteServicioClinico;
import cl.nutrivida.comun.excepciones.ConflictoDeNegocio;
import cl.nutrivida.comun.pruebas.RequierePostgresDisponible;
import cl.nutrivida.comun.seguridad.Rol;
import cl.nutrivida.comun.seguridad.ServicioTokens;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@RequierePostgresDisponible
@SpringBootTest
@AutoConfigureMockMvc
class UsuariosInactivosDesdeOrigenIntegracionPruebas {

    private static final String CONTRASENA = "Clave1234";

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private ObjectMapper convertidorJson;
    @Autowired
    private JdbcTemplate plantillaSql;
    @Autowired
    private ServicioTokens servicioTokens;
    @MockitoBean
    private ClienteServicioClinico clienteServicioClinico;
    @MockitoSpyBean
    private RepositorioUsuarios repositorioUsuarios;

    @BeforeEach
    void limpiar() {
        BaseDatosPruebas.vaciar(plantillaSql);
        clearInvocations(repositorioUsuarios, clienteServicioClinico);
    }

    private String tokenAdministrador() {
        Usuario administrador = repositorioUsuarios.save(new Usuario(GeneradorIdentificadores.nuevo(), "admin@nutrivida.test",
                new BCryptPasswordEncoder(4).encode(CONTRASENA), "Administrador Ficticio", Rol.ADMINISTRADOR, true,
                Instant.now(), Instant.now(), null, null));
        return servicioTokens.generar(administrador.id(), administrador.correo(), Rol.ADMINISTRADOR);
    }

    private MvcResult crear(String token, Map<String, Object> cuerpo) throws Exception {
        var solicitud = post("/api/v1/usuarios").contentType(MediaType.APPLICATION_JSON)
                .content(convertidorJson.writeValueAsString(cuerpo));
        if (token != null) {
            solicitud = solicitud.header("Authorization", "Bearer " + token);
        }
        return mockMvc.perform(solicitud).andReturn();
    }

    private Map<String, Object> usuario(String correo, String rol, Boolean activo) {
        Map<String, Object> cuerpo = new java.util.HashMap<>(Map.of("nombreCompleto", "Usuario Ficticio Origen", "correo", correo,
                "contrasena", CONTRASENA, "rol", rol));
        if (activo != null) {
            cuerpo.put("activo", activo);
        }
        return cuerpo;
    }

    private Map<String, Object> documentoDe(String correo) {
        return plantillaSql.queryForList("select * from usuarios where correo = ?", correo).stream().findFirst().orElse(null);
    }

    private Map<String, Object> auditoriaDe(String operacion) {
        return plantillaSql.queryForMap(
                "select operacion, entidad_id, detalle::text as detalle from auditorias where operacion = ?", operacion);
    }

    private int iniciarSesion(String correo, String contrasena) throws Exception {
        return mockMvc.perform(post("/api/v1/autenticacion/iniciar-sesion").contentType(MediaType.APPLICATION_JSON)
                .content(convertidorJson.writeValueAsString(Map.of("correo", correo, "contrasena", contrasena))))
                .andReturn().getResponse().getStatus();
    }

    @Test
    void elAdministradorSigueCreandoUsuariosActivosPorOmision() throws Exception {
        String administrador = tokenAdministrador();

        MvcResult sinCampo = crear(administrador, usuario("omision@nutrivida.test", "NUTRICIONISTA", null));
        MvcResult explicito = crear(administrador, usuario("explicito@nutrivida.test", "NUTRICIONISTA", true));

        assertThat(sinCampo.getResponse().getStatus()).isEqualTo(201);
        assertThat(explicito.getResponse().getStatus()).isEqualTo(201);
        assertThat(documentoDe("omision@nutrivida.test").get("activo")).isEqualTo(true);
        assertThat(documentoDe("explicito@nutrivida.test").get("activo")).isEqualTo(true);
        assertThat(iniciarSesion("omision@nutrivida.test", CONTRASENA)).isEqualTo(200);
    }

    @Test
    void elAdministradorCreaUsuariosInactivosSinTokensNiSesiones() throws Exception {
        String administrador = tokenAdministrador();

        MvcResult resultado = crear(administrador, usuario("inactivo@nutrivida.test", "NUTRICIONISTA", false));

        assertThat(resultado.getResponse().getStatus()).isEqualTo(201);
        JsonNode respuesta = convertidorJson.readTree(resultado.getResponse().getContentAsString());
        assertThat(respuesta.get("activo").asBoolean()).isFalse();
        assertThat(respuesta.has("token")).isFalse();
        assertThat(respuesta.toString()).doesNotContain("hashContrasena").doesNotContain("refresco");
        assertThat(resultado.getResponse().getHeader("Set-Cookie")).isNull();
        assertThat(BaseDatosPruebas.contar(plantillaSql, "tokens_refresco")).isZero();
        assertThat(documentoDe("inactivo@nutrivida.test").get("activo")).isEqualTo(false);
    }

    @Test
    void elUsuarioInactivoSeGuardaUnaSolaVezYDesdeElPrimerMomentoInactivo() throws Exception {
        String administrador = tokenAdministrador();
        clearInvocations(repositorioUsuarios);

        crear(administrador, usuario("primera@nutrivida.test", "NUTRICIONISTA", false));

        ArgumentCaptor<Usuario> guardados = ArgumentCaptor.forClass(Usuario.class);
        verify(repositorioUsuarios).saveAndFlush(guardados.capture());
        assertThat(guardados.getAllValues()).hasSize(1);
        assertThat(guardados.getValue().activo()).isFalse();
        assertThat(guardados.getValue().correo()).isEqualTo("primera@nutrivida.test");
    }

    @Test
    void unaCuentaInactivaNoPuedeIniciarSesionAunConSuContrasenaCorrecta() throws Exception {
        String administrador = tokenAdministrador();
        crear(administrador, usuario("sinacceso@nutrivida.test", "NUTRICIONISTA", false));

        MvcResult intento = mockMvc.perform(post("/api/v1/autenticacion/iniciar-sesion").contentType(MediaType.APPLICATION_JSON)
                .content(convertidorJson.writeValueAsString(Map.of("correo", "sinacceso@nutrivida.test", "contrasena", CONTRASENA))))
                .andReturn();

        assertThat(intento.getResponse().getStatus()).isEqualTo(403);
        assertThat(intento.getResponse().getContentAsString()).doesNotContain("token");
        assertThat(intento.getResponse().getHeader("Set-Cookie")).isNull();
        assertThat(BaseDatosPruebas.contar(plantillaSql, "tokens_refresco")).isZero();
        assertThat(documentoDe("sinacceso@nutrivida.test").get("ultimo_acceso")).isNull();
    }

    @Test
    void sinAutenticacionSeRechazaLaCreacionDeUsuarios() throws Exception {
        assertThat(crear(null, usuario("anonimo@nutrivida.test", "NUTRICIONISTA", false)).getResponse().getStatus()).isEqualTo(401);
        assertThat(crear("token-falso", usuario("falso@nutrivida.test", "NUTRICIONISTA", false)).getResponse().getStatus()).isEqualTo(401);
        assertThat(BaseDatosPruebas.contar(plantillaSql, "usuarios")).isZero();
    }

    @Test
    void pacientesYNutricionistasNoPuedenCrearUsuariosNiActivarlos() throws Exception {
        String administrador = tokenAdministrador();
        MvcResult creado = crear(administrador, usuario("objetivo@nutrivida.test", "NUTRICIONISTA", false));
        String objetivoId = convertidorJson.readTree(creado.getResponse().getContentAsString()).get("id").asText();
        String paciente = servicioTokens.generar("p1", "paciente@nutrivida.test", Rol.PACIENTE);
        String nutricionista = servicioTokens.generar("n1", "nutri@nutrivida.test", Rol.NUTRICIONISTA);

        for (String token : List.of(paciente, nutricionista)) {
            assertThat(crear(token, usuario("intruso" + token.length() + "@nutrivida.test", "NUTRICIONISTA", false)).getResponse().getStatus()).isEqualTo(403);
            assertThat(mockMvc.perform(patch("/api/v1/usuarios/" + objetivoId + "/estado").header("Authorization", "Bearer " + token)
                    .contentType(MediaType.APPLICATION_JSON).content("{\"activo\":true}")).andReturn().getResponse().getStatus()).isEqualTo(403);
        }
        assertThat(documentoDe("objetivo@nutrivida.test").get("activo")).isEqualTo(false);
        assertThat(BaseDatosPruebas.contar(plantillaSql, "usuarios")).isEqualTo(2);
    }

    @Test
    void elRegistroPublicoIgnoraEstadoRolPermisosIdentificadoresYAtributosDeSeguridad() throws Exception {
        Map<String, Object> cuerpo = new java.util.HashMap<>();
        cuerpo.put("nombreCompleto", "Intento Manipulado");
        cuerpo.put("correo", "manipulado@nutrivida.test");
        cuerpo.put("contrasena", CONTRASENA);
        cuerpo.put("rut", "12345678-5");
        cuerpo.put("activo", false);
        cuerpo.put("rol", "ADMINISTRADOR");
        cuerpo.put("roles", List.of("ADMINISTRADOR"));
        cuerpo.put("permisos", List.of("*"));
        cuerpo.put("id", "000000000000000000000001");
        cuerpo.put("hashContrasena", "$2a$10$ficticio");
        cuerpo.put("version", 99);
        cuerpo.put("ultimoAcceso", "2020-01-01T00:00:00Z");
        cuerpo.put("creadoEn", "2020-01-01T00:00:00Z");

        MvcResult resultado = mockMvc.perform(post("/api/v1/autenticacion/registro").contentType(MediaType.APPLICATION_JSON)
                .content(convertidorJson.writeValueAsString(cuerpo))).andReturn();

        assertThat(resultado.getResponse().getStatus()).isEqualTo(201);
        Map<String, Object> guardado = documentoDe("manipulado@nutrivida.test");
        assertThat(guardado.get("activo")).isEqualTo(true);
        assertThat(guardado.get("rol")).isEqualTo("PACIENTE");
        assertThat((String) guardado.get("id")).isNotEqualTo("000000000000000000000001");
        assertThat((String) guardado.get("hash_contrasena")).startsWith("$2").isNotEqualTo("$2a$10$ficticio");
        assertThat(guardado.containsKey("permisos")).isFalse();
        assertThat(guardado.containsKey("roles")).isFalse();
        assertThat(((java.sql.Timestamp) guardado.get("creado_en")).toInstant()).isAfter(Instant.parse("2021-01-01T00:00:00Z"));
        assertThat(guardado.get("ultimo_acceso")).isNull();
    }

    @Test
    void laActivacionPosteriorSoloOcurreConLaOperacionAdministrativaYQuedaAuditada() throws Exception {
        String administrador = tokenAdministrador();
        MvcResult creado = crear(administrador, usuario("activable@nutrivida.test", "NUTRICIONISTA", false));
        String id = convertidorJson.readTree(creado.getResponse().getContentAsString()).get("id").asText();
        assertThat(iniciarSesion("activable@nutrivida.test", CONTRASENA)).isEqualTo(403);

        int activacion = mockMvc.perform(patch("/api/v1/usuarios/" + id + "/estado").header("Authorization", "Bearer " + administrador)
                .contentType(MediaType.APPLICATION_JSON).content("{\"activo\":true}")).andReturn().getResponse().getStatus();

        assertThat(activacion).isEqualTo(200);
        assertThat(documentoDe("activable@nutrivida.test").get("activo")).isEqualTo(true);
        assertThat(iniciarSesion("activable@nutrivida.test", CONTRASENA)).isEqualTo(200);
        Map<String, Object> auditoriaCreacion = auditoriaDe("CREAR_USUARIO");
        Map<String, Object> auditoriaActivacion = auditoriaDe("ACTIVAR_USUARIO");
        assertThat((String) auditoriaCreacion.get("detalle")).contains("\"activo\": false");
        assertThat(auditoriaCreacion.toString()).doesNotContain(CONTRASENA).doesNotContain("$2");
        assertThat(auditoriaActivacion.get("entidad_id")).isEqualTo(id);
    }

    @Test
    void crearUnPacienteInactivoCreaSuPerfilClinicoYConservaLaCuentaBloqueada() throws Exception {
        String administrador = tokenAdministrador();
        Map<String, Object> cuerpo = usuario("paciente.inactivo@nutrivida.test", "PACIENTE", false);
        cuerpo.put("rut", "12345678-5");
        cuerpo.put("telefono", "56912345678");

        MvcResult resultado = crear(administrador, cuerpo);

        assertThat(resultado.getResponse().getStatus()).isEqualTo(201);
        ArgumentCaptor<SolicitudPerfilPaciente> perfil = ArgumentCaptor.forClass(SolicitudPerfilPaciente.class);
        verify(clienteServicioClinico).crearPerfilPaciente(perfil.capture());
        assertThat(perfil.getValue().rut()).isEqualTo("12345678-5");
        assertThat(perfil.getValue().correo()).isEqualTo("paciente.inactivo@nutrivida.test");
        assertThat(documentoDe("paciente.inactivo@nutrivida.test").get("activo")).isEqualTo(false);
        assertThat(iniciarSesion("paciente.inactivo@nutrivida.test", CONTRASENA)).isEqualTo(403);
    }

    @Test
    void siFallaElPerfilClinicoElUsuarioNoQuedaHuerfano() throws Exception {
        String administrador = tokenAdministrador();
        doThrow(new ConflictoDeNegocio("El RUT ya existe")).when(clienteServicioClinico).crearPerfilPaciente(any());
        Map<String, Object> cuerpo = usuario("huerfano@nutrivida.test", "PACIENTE", false);
        cuerpo.put("rut", "12345678-5");

        MvcResult resultado = crear(administrador, cuerpo);

        assertThat(resultado.getResponse().getStatus()).isEqualTo(409);
        assertThat(documentoDe("huerfano@nutrivida.test")).isNull();
    }

    @Test
    void rechazaDatosDePacienteParaOtrosRolesRutInvalidoYUsuariosDuplicados() throws Exception {
        String administrador = tokenAdministrador();
        Map<String, Object> otroRol = usuario("otrorol@nutrivida.test", "NUTRICIONISTA", false);
        otroRol.put("rut", "12345678-5");
        Map<String, Object> rutMalo = usuario("rutmalo@nutrivida.test", "PACIENTE", false);
        rutMalo.put("rut", "12345678-9");
        Map<String, Object> sinRut = usuario("sinrut@nutrivida.test", "PACIENTE", false);
        sinRut.put("telefono", "56912345678");

        assertThat(crear(administrador, otroRol).getResponse().getStatus()).isEqualTo(400);
        assertThat(crear(administrador, rutMalo).getResponse().getStatus()).isEqualTo(400);
        assertThat(crear(administrador, sinRut).getResponse().getStatus()).isEqualTo(400);
        assertThat(crear(administrador, usuario("duplicado@nutrivida.test", "NUTRICIONISTA", false)).getResponse().getStatus()).isEqualTo(201);
        assertThat(crear(administrador, usuario("duplicado@nutrivida.test", "NUTRICIONISTA", true)).getResponse().getStatus()).isEqualTo(409);
        assertThat(documentoDe("duplicado@nutrivida.test").get("activo")).isEqualTo(false);
        verify(clienteServicioClinico, never()).crearPerfilPaciente(any());
    }

    @Test
    void elAdministradorSigueSinPoderAsignarElRolDeServicioInternoComoInactivo() throws Exception {
        String administrador = tokenAdministrador();

        assertThat(crear(administrador, usuario("interno@nutrivida.test", "SERVICIO_INTERNO", false)).getResponse().getStatus()).isEqualTo(400);
        assertThat(documentoDe("interno@nutrivida.test")).isNull();
    }
}

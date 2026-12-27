package cl.nutrivida.autenticacion;

import cl.nutrivida.autenticacion.demostracion.ClienteReinicioDemostracion;
import cl.nutrivida.comun.demostracion.ContextoInquilino;
import cl.nutrivida.comun.pruebas.RequierePostgresDisponible;
import cl.nutrivida.comun.seguridad.PermisosInternos;
import cl.nutrivida.comun.seguridad.Rol;
import cl.nutrivida.comun.seguridad.ServicioTokens;
import io.jsonwebtoken.Jwts;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Date;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@RequierePostgresDisponible
@SpringBootTest
@AutoConfigureMockMvc
class DemostracionIntegracionPruebas {

    private static final int ENTORNOS = 3;
    private static final KeyPair USUARIOS = generar();
    private static final KeyPair INTRUSA = generar();
    private static final KeyPair INTERNA = generar();
    private static final KeyPair INTERNA_CLINICO = generar();

    private static KeyPair generar() {
        try {
            KeyPairGenerator generador = KeyPairGenerator.getInstance("RSA");
            generador.initialize(2048);
            return generador.generateKeyPair();
        } catch (java.security.GeneralSecurityException excepcion) {
            throw new IllegalStateException(excepcion);
        }
    }

    private static String pem(String tipo, byte[] contenido) {
        return "-----BEGIN " + tipo + "-----\n"
                + Base64.getMimeEncoder(64, "\n".getBytes(StandardCharsets.UTF_8)).encodeToString(contenido)
                + "\n-----END " + tipo + "-----";
    }

    private static String servidor() {
        String base = System.getenv().getOrDefault("NUTRIVIDA_PG_SERVIDOR_PRUEBAS", "jdbc:postgresql://localhost:55432");
        return base + "/nutrivida_pruebas_autenticacion";
    }

    private static Connection conectar() throws Exception {
        return DriverManager.getConnection(servidor(), System.getenv().getOrDefault("NUTRIVIDA_PG_USUARIO_PRUEBAS", "postgres"),
                System.getenv().getOrDefault("NUTRIVIDA_PG_CONTRASENA_PRUEBAS", ""));
    }

    @DynamicPropertySource
    static void configurar(DynamicPropertyRegistry registro) throws Exception {
        registro.add("spring.flyway.enabled", () -> "false");
        registro.add("nutrivida.demostracion.habilitada", () -> "true");
        registro.add("nutrivida.demostracion.entornos", () -> String.valueOf(ENTORNOS));
        registro.add("nutrivida.demostracion.creaciones-por-origen-y-hora", () -> "1000");
        registro.add("nutrivida.demostracion.creaciones-globales-por-hora", () -> "1000");
        registro.add("nutrivida.tokens.modo", () -> "RS256");
        registro.add("nutrivida.tokens.servicio", () -> PermisosInternos.SERVICIO_AUTENTICACION);
        registro.add("nutrivida.tokens.clave-privada-usuarios", () -> pem("PRIVATE KEY", USUARIOS.getPrivate().getEncoded()));
        registro.add("nutrivida.tokens.claves-publicas-usuarios[0]", () -> pem("PUBLIC KEY", USUARIOS.getPublic().getEncoded()));
        registro.add("nutrivida.tokens.clave-privada-interna", () -> pem("PRIVATE KEY", INTERNA.getPrivate().getEncoded()));
        registro.add("nutrivida.tokens.claves-publicas-internas.servicio-clinico",
                () -> pem("PUBLIC KEY", INTERNA_CLINICO.getPublic().getEncoded()));
        registro.add("nutrivida.servicios.agenda-url", () -> "http://localhost:65001");
        prepararEsquemas();
    }

    private static void prepararEsquemas() throws Exception {
        Flyway.configure().dataSource(servidor(), System.getenv().getOrDefault("NUTRIVIDA_PG_USUARIO_PRUEBAS", "postgres"),
                System.getenv().getOrDefault("NUTRIVIDA_PG_CONTRASENA_PRUEBAS", "")).cleanDisabled(false).load().migrate();
        try (Connection conexion = conectar(); Statement sentencia = conexion.createStatement()) {
            List<String> tablas = new ArrayList<>();
            try (ResultSet resultado = sentencia.executeQuery("select tablename from pg_tables where schemaname = 'public' "
                    + "and tablename not in ('flyway_schema_history', 'entornos_demostracion', 'creaciones_demostracion')")) {
                while (resultado.next()) {
                    tablas.add(resultado.getString(1));
                }
            }
            List<String> esquemas = new ArrayList<>(List.of("demo_plantilla"));
            for (int numero = 1; numero <= ENTORNOS; numero++) {
                esquemas.add(ContextoInquilino.nombreDe(numero));
            }
            for (String esquema : esquemas) {
                sentencia.execute("create schema if not exists " + esquema);
                for (String tabla : tablas) {
                    sentencia.execute("create table if not exists " + esquema + "." + tabla
                            + " (like public." + tabla + " including all)");
                }
                sentencia.execute("truncate " + String.join(", ", tablas.stream().map(t -> esquema + "." + t).toList()));
            }
            for (String[] semilla : new String[][] {{"usr-demo-admin", "admin@nutrivida.demo", "Administrador Demo", "ADMINISTRADOR"},
                    {"usr-demo-nutri", "daniela.morales@nutrivida.demo", "Nutricionista Demo", "NUTRICIONISTA"},
                    {"usr-demo-pac", "valentina.rojas@nutrivida.demo", "Paciente Demo", "PACIENTE"}}) {
                sentencia.execute("insert into demo_plantilla.usuarios (id, correo, hash_contrasena, nombre_completo, rol, activo, "
                        + "creado_en, actualizado_en, version) values ('" + semilla[0] + "', '" + semilla[1]
                        + "', '!CUENTA-BLOQUEADA-SIN-CONTRASENA', '" + semilla[2] + "', '" + semilla[3]
                        + "', true, now(), now(), 0)");
            }
            sentencia.execute("update entornos_demostracion set estado = 'LIBRE', entorno_id = null, vence_en = null");
            sentencia.execute("truncate creaciones_demostracion");
        }
    }

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private ObjectMapper json;
    @Autowired
    private JdbcTemplate plantilla;
    @Autowired
    private ServicioTokens servicioTokens;
    @MockitoBean
    private ClienteReinicioDemostracion reinicioRemoto;

    @BeforeEach
    void reiniciar() throws Exception {
        prepararEsquemas();
    }

    private JsonNode abrir(String rol, String portador) throws Exception {
        var peticion = post("/api/v1/demostracion/sesiones").contentType("application/json").content("{\"rol\":\"" + rol + "\"}");
        if (portador != null) {
            peticion.header("Authorization", "Bearer " + portador);
        }
        MvcResult resultado = mockMvc.perform(peticion).andExpect(status().isOk()).andReturn();
        return json.readTree(resultado.getResponse().getContentAsString());
    }

    private String token(JsonNode sesion) {
        return sesion.get("token").asString();
    }

    private JsonNode reclamos(String token) throws Exception {
        return json.readTree(Base64.getUrlDecoder().decode(token.split("\\.")[1]));
    }

    private org.springframework.test.web.servlet.ResultActions listar(String token) throws Exception {
        return mockMvc.perform(get("/api/v1/usuarios").header("Authorization", "Bearer " + token));
    }

    private void crearUsuario(String token, String correo) throws Exception {
        mockMvc.perform(post("/api/v1/usuarios").header("Authorization", "Bearer " + token).contentType("application/json")
                .content("{\"nombreCompleto\":\"Usuario Ficticio\",\"correo\":\"" + correo
                        + "\",\"contrasena\":\"Demostracion2026\",\"rol\":\"NUTRICIONISTA\"}")).andExpect(status().isCreated());
    }

    @Test
    void elEstadoEsPublicoYInformaLaCapacidad() throws Exception {
        mockMvc.perform(get("/api/v1/demostracion/estado")).andExpect(status().isOk())
                .andExpect(jsonPath("$.capacidad").value(ENTORNOS)).andExpect(jsonPath("$.disponibles").value(ENTORNOS))
                .andExpect(jsonPath("$.vigenciaMinutos").value(30));
    }

    @Test
    void cadaVisitanteRecibeUnEntornoPropioConTokenRs256VinculadoAlServidor() throws Exception {
        JsonNode a = abrir("PACIENTE", null);
        JsonNode b = abrir("NUTRICIONISTA", null);
        JsonNode cargaA = reclamos(token(a));
        JsonNode cargaB = reclamos(token(b));
        assertThat(cargaA.get("inq").asString()).matches("demo_0[1-3]");
        assertThat(cargaA.get("inq").asString()).isNotEqualTo(cargaB.get("inq").asString());
        assertThat(cargaA.get("ent").asString()).isNotEqualTo(cargaB.get("ent").asString());
        assertThat(cargaA.get("exp").asLong() - cargaA.get("iat").asLong()).isLessThanOrEqualTo(1800);
        assertThat(a.get("usuario").get("rol").asString()).isEqualTo("PACIENTE");
        mockMvc.perform(get("/api/v1/autenticacion/yo").header("Authorization", "Bearer " + token(a))).andExpect(status().isOk());
        verify(reinicioRemoto, org.mockito.Mockito.times(2)).reiniciar(org.mockito.ArgumentMatchers.anyInt());
    }

    @Test
    void lasEscriturasDeUnVisitanteNoSeVenDesdeOtroNiDesdeElPublico() throws Exception {
        String admA = token(abrir("ADMINISTRADOR", null));
        String admB = token(abrir("ADMINISTRADOR", null));
        long enPublicoAntes = plantilla.queryForObject("select count(*) from public.usuarios", Long.class);
        crearUsuario(admA, "solo.en.a@nutrivida.demo");
        listar(admA).andExpect(status().isOk()).andExpect(jsonPath("$.contenido[?(@.correo=='solo.en.a@nutrivida.demo')]").isNotEmpty());
        listar(admB).andExpect(status().isOk()).andExpect(jsonPath("$.contenido[?(@.correo=='solo.en.a@nutrivida.demo')]").isEmpty());
        assertThat(plantilla.queryForObject("select count(*) from demo_plantilla.usuarios where correo = 'solo.en.a@nutrivida.demo'",
                Long.class)).isZero();
        assertThat(plantilla.queryForObject("select count(*) from public.usuarios", Long.class)).isEqualTo(enPublicoAntes);
    }

    @Test
    void unVisitanteNoPuedeLeerNiModificarUnUsuarioDeOtroEntornoPorIdentificador() throws Exception {
        String admA = token(abrir("ADMINISTRADOR", null));
        String admB = token(abrir("ADMINISTRADOR", null));
        crearUsuario(admA, "objetivo@nutrivida.demo");
        MvcResult lista = listar(admA).andReturn();
        String idAjeno = json.readTree(lista.getResponse().getContentAsString()).get("contenido").valueStream()
                .filter(u -> "objetivo@nutrivida.demo".equals(u.get("correo").asString())).findFirst().orElseThrow().get("id").asString();
        mockMvc.perform(get("/api/v1/usuarios/" + idAjeno).header("Authorization", "Bearer " + admB)).andExpect(status().isNotFound());
        mockMvc.perform(delete("/api/v1/usuarios/" + idAjeno).header("Authorization", "Bearer " + admB)).andExpect(status().isNotFound());
        mockMvc.perform(get("/api/v1/usuarios/" + idAjeno).header("Authorization", "Bearer " + admA)).andExpect(status().isOk());
    }

    @Test
    void cambiarDeRolConservaElMismoEntornoYNuncaAccedeAOtro() throws Exception {
        JsonNode admin = abrir("ADMINISTRADOR", null);
        JsonNode paciente = abrir("PACIENTE", token(admin));
        JsonNode nutricionista = abrir("NUTRICIONISTA", token(paciente));
        assertThat(reclamos(token(paciente)).get("inq")).isEqualTo(reclamos(token(admin)).get("inq"));
        assertThat(reclamos(token(nutricionista)).get("ent")).isEqualTo(reclamos(token(admin)).get("ent"));
        assertThat(reclamos(token(nutricionista)).get("exp")).isEqualTo(reclamos(token(admin)).get("exp"));
        assertThat(paciente.get("usuario").get("rol").asString()).isEqualTo("PACIENTE");
        listar(token(paciente)).andExpect(status().isForbidden());
    }

    @Test
    void laCapacidadSeAgotaConUnMensajeClaroYSeRecuperaAlCerrar() throws Exception {
        List<String> tokens = new ArrayList<>();
        for (int i = 0; i < ENTORNOS; i++) {
            tokens.add(token(abrir("PACIENTE", null)));
        }
        mockMvc.perform(post("/api/v1/demostracion/sesiones").contentType("application/json").content("{\"rol\":\"PACIENTE\"}"))
                .andExpect(status().isServiceUnavailable()).andExpect(jsonPath("$.codigo").value("CAPACIDAD_DEMOSTRACION_AGOTADA"));
        mockMvc.perform(get("/api/v1/demostracion/estado")).andExpect(jsonPath("$.disponibles").value(0));
        mockMvc.perform(delete("/api/v1/demostracion/sesiones/actual").header("Authorization", "Bearer " + tokens.get(0)))
                .andExpect(status().isNoContent());
        abrir("PACIENTE", null);
    }

    @Test
    void alCerrarSeRevocaElTokenAunqueNoHayaExpirado() throws Exception {
        String token = token(abrir("ADMINISTRADOR", null));
        listar(token).andExpect(status().isOk());
        mockMvc.perform(delete("/api/v1/demostracion/sesiones/actual").header("Authorization", "Bearer " + token))
                .andExpect(status().isNoContent());
        listar(token).andExpect(status().isUnauthorized());
        String otro = token(abrir("ADMINISTRADOR", null));
        listar(token).andExpect(status().isUnauthorized());
        listar(otro).andExpect(status().isOk());
    }

    @Test
    void alExpirarElEntornoLosTokensDejanDeValerYElEspacioSeReasignaLimpio() throws Exception {
        String tokenAnterior = token(abrir("ADMINISTRADOR", null));
        crearUsuario(tokenAnterior, "residuo@nutrivida.demo");
        String inquilino = reclamos(tokenAnterior).get("inq").asString();
        try (Connection conexion = conectar(); Statement sentencia = conexion.createStatement()) {
            sentencia.executeUpdate("update entornos_demostracion set vence_en = now() - interval '5 seconds' where numero = "
                    + ContextoInquilino.numeroDe(inquilino));
        }
        listar(tokenAnterior).andExpect(status().isUnauthorized());
        for (int i = 0; i < ENTORNOS; i++) {
            abrir("ADMINISTRADOR", null);
        }
        assertThat(plantilla.queryForObject("select count(*) from " + inquilino + ".usuarios where correo = 'residuo@nutrivida.demo'",
                Long.class)).isZero();
        listar(tokenAnterior).andExpect(status().isUnauthorized());
    }

    @Test
    void unEntornoRecuperadoNoReviveLosTokensDelAnterior() throws Exception {
        String anterior = token(abrir("ADMINISTRADOR", null));
        String inquilino = reclamos(anterior).get("inq").asString();
        mockMvc.perform(delete("/api/v1/demostracion/sesiones/actual").header("Authorization", "Bearer " + anterior))
                .andExpect(status().isNoContent());
        for (int i = 0; i < ENTORNOS; i++) {
            abrir("ADMINISTRADOR", null);
        }
        try (Connection conexion = conectar(); Statement sentencia = conexion.createStatement();
             ResultSet resultado = sentencia.executeQuery("select count(*) from entornos_demostracion where estado = 'EN_USO'")) {
            resultado.next();
            assertThat(resultado.getLong(1)).isEqualTo(ENTORNOS);
        }
        assertThat(inquilino).startsWith("demo_");
        listar(anterior).andExpect(status().isUnauthorized());
    }

    @Test
    void rechazaTokensManipuladosForjadosOSinEntorno() throws Exception {
        String valido = token(abrir("ADMINISTRADOR", null));
        String[] partes = valido.split("\\.");
        String carga = new String(Base64.getUrlDecoder().decode(partes[1]), StandardCharsets.UTF_8);
        String inquilino = reclamos(valido).get("inq").asString();
        String otro = inquilino.equals("demo_01") ? "demo_02" : "demo_01";
        String manipulado = partes[0] + "." + Base64.getUrlEncoder().withoutPadding()
                .encodeToString(carga.replace(inquilino, otro).getBytes(StandardCharsets.UTF_8)) + "." + partes[2];
        listar(manipulado).andExpect(status().isUnauthorized());

        String forjado = Jwts.builder().id(UUID.randomUUID().toString()).issuer("nutrivida").subject("usr-demo-admin")
                .claim("correo", "admin@nutrivida.demo").claim("rol", "ADMINISTRADOR").claim("emitidoMs", System.currentTimeMillis())
                .claim("prop", "usuario").claim("inq", inquilino).claim("ent", reclamos(valido).get("ent").asString())
                .audience().add("nutrivida-usuarios").and().issuedAt(new Date()).expiration(new Date(System.currentTimeMillis() + 60000))
                .signWith(INTRUSA.getPrivate(), Jwts.SIG.RS256).compact();
        listar(forjado).andExpect(status().isUnauthorized());

        String sinEntorno = servicioTokens.generar("usr-demo-admin", "admin@nutrivida.demo", Rol.ADMINISTRADOR);
        listar(sinEntorno).andExpect(status().isUnauthorized());
    }

    @Test
    void sinEntornoNoSePuedeRegistrarNiIniciarSesionNiEscribir() throws Exception {
        mockMvc.perform(post("/api/v1/autenticacion/registro").contentType("application/json").content("{}"))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.codigo").value("NO_DISPONIBLE_EN_DEMOSTRACION"));
        mockMvc.perform(post("/api/v1/autenticacion/iniciar-sesion").contentType("application/json").content("{}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void noAceptaDatosPersonalesEnLosFormulariosDelEntorno() throws Exception {
        String admin = token(abrir("ADMINISTRADOR", null));
        for (String correo : new String[] {"persona.real@gmail.com", "otra@empresa.cl"}) {
            mockMvc.perform(post("/api/v1/usuarios").header("Authorization", "Bearer " + admin).contentType("application/json")
                    .content("{\"nombreCompleto\":\"Usuario Ficticio\",\"correo\":\"" + correo
                            + "\",\"contrasena\":\"Demostracion2026\",\"rol\":\"NUTRICIONISTA\"}"))
                    .andExpect(status().isUnprocessableEntity()).andExpect(jsonPath("$.codigo").value("DATOS_NO_PERMITIDOS_EN_DEMOSTRACION"));
        }
        mockMvc.perform(post("/api/v1/usuarios").header("Authorization", "Bearer " + admin).contentType("application/json")
                .content("{\"nombreCompleto\":\"Usuario Ficticio\",\"correo\":\"x@nutrivida.demo\",\"contrasena\":\"Demostracion2026\","
                        + "\"rol\":\"PACIENTE\",\"rut\":\"12.345.678-5\"}")).andExpect(status().isUnprocessableEntity());
    }

    @Test
    void elVisitanteNoPuedeUsarLosEndpointsInternosNiElReinicio() throws Exception {
        String admin = token(abrir("ADMINISTRADOR", null));
        mockMvc.perform(get("/api/v1/internos/revocaciones").header("Authorization", "Bearer " + admin)
                .param("usuarioId", "x").param("identificadorToken", "x").param("emitidoMs", "1")).andExpect(status().isForbidden());
        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/api/v1/internos/demostracion/1/reinicio")
                .header("Authorization", "Bearer " + admin)).andExpect(status().isForbidden());
    }

    @Test
    void conRolDeServicioInternoNoSeEmiteSesion() throws Exception {
        mockMvc.perform(post("/api/v1/demostracion/sesiones").contentType("application/json").content("{\"rol\":\"SERVICIO_INTERNO\"}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(post("/api/v1/demostracion/sesiones").contentType("application/json").content("{\"rol\":\"SUPERUSUARIO\"}"))
                .andExpect(status().isBadRequest());
    }
}

package cl.nutrivida.autenticacion;

import cl.nutrivida.autenticacion.repositorio.RepositorioUsuarios;
import cl.nutrivida.comun.persistencia.GeneradorIdentificadores;
import cl.nutrivida.comun.pruebas.BaseDatosPruebas;
import cl.nutrivida.autenticacion.configuracion.PropiedadesLimiteAcceso;
import cl.nutrivida.autenticacion.modelo.Usuario;
import cl.nutrivida.autenticacion.servicio.ClienteServicioClinico;
import cl.nutrivida.autenticacion.servicio.ServicioLimiteAcceso;
import cl.nutrivida.comun.excepciones.DemasiadosIntentos;
import cl.nutrivida.comun.pruebas.RequierePostgresDisponible;
import cl.nutrivida.comun.seguridad.PropiedadesSeguridad;
import cl.nutrivida.comun.seguridad.Rol;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

@RequierePostgresDisponible
@ExtendWith(OutputCaptureExtension.class)
@SpringBootTest(properties = {
        "nutrivida.limite-acceso.intentos-por-cuenta-y-origen=5",
        "nutrivida.limite-acceso.intentos-por-origen=8",
        "nutrivida.limite-acceso.intentos-por-cuenta=6",
        "nutrivida.limite-acceso.ventana-minutos=15"})
@AutoConfigureMockMvc
class LimiteAccesoIntegracionPruebas {

    private static final String CONTRASENA = "Clave1234";
    private static final String ORIGEN = "10.20.30.40";

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private ObjectMapper convertidorJson;
    @Autowired
    private JdbcTemplate plantillaSql;
    @Autowired
    private RepositorioUsuarios repositorioUsuarios;
    @Autowired
    private PropiedadesSeguridad propiedadesSeguridad;
    @Autowired
    private cl.nutrivida.autenticacion.repositorio.AlmacenIntentos almacenIntentos;
    @MockitoBean
    private ClienteServicioClinico clienteServicioClinico;

    @BeforeEach
    void limpiar() {
        BaseDatosPruebas.vaciar(plantillaSql);
    }

    private void crearUsuario(String correo) {
        repositorioUsuarios.save(new Usuario(GeneradorIdentificadores.nuevo(), correo, new BCryptPasswordEncoder(4).encode(CONTRASENA),
                "Usuario Ficticio Limite", Rol.PACIENTE, true, Instant.now(), Instant.now(), null, null));
    }

    private static RequestPostProcessor desde(String origen) {
        return solicitud -> {
            solicitud.setRemoteAddr(origen);
            return solicitud;
        };
    }

    private MvcResult intentar(String correo, String contrasena, String origen) throws Exception {
        return mockMvc.perform(post("/api/autenticacion/iniciar-sesion").contentType(MediaType.APPLICATION_JSON)
                .content(convertidorJson.writeValueAsString(Map.of("correo", correo, "contrasena", contrasena)))
                .with(desde(origen))).andReturn();
    }

    private int estado(String correo, String contrasena, String origen) throws Exception {
        return intentar(correo, contrasena, origen).getResponse().getStatus();
    }

    private void fallar(String correo, String origen, int veces) throws Exception {
        for (int i = 0; i < veces; i++) {
            assertThat(estado(correo, "Equivocada" + i + "99", origen)).isEqualTo(401);
        }
    }

    private void vencerContadores() {
        plantillaSql.update("update intentos_acceso set expira_en = ?",
                java.sql.Timestamp.from(Instant.now().minusSeconds(1)));
    }

    private Instant expiracionDelPar() {
        return plantillaSql.queryForObject("select expira_en from intentos_acceso where id like 'acceso:par:%' limit 1",
                java.sql.Timestamp.class).toInstant();
    }

    @Test
    void tras_cinco_fallos_de_la_misma_cuenta_y_origen_responde_429_incluso_con_la_contrasena_correcta() throws Exception {
        crearUsuario("bloqueo@nutrivida.test");
        fallar("bloqueo@nutrivida.test", ORIGEN, 5);

        MvcResult resultado = intentar("bloqueo@nutrivida.test", CONTRASENA, ORIGEN);

        assertThat(resultado.getResponse().getStatus()).isEqualTo(429);
        long espera = Long.parseLong(resultado.getResponse().getHeader(HttpHeaders.RETRY_AFTER));
        assertThat(espera).isBetween(1L, 900L);
        JsonNode cuerpo = convertidorJson.readTree(resultado.getResponse().getContentAsString());
        assertThat(cuerpo.get("codigo").asText()).isEqualTo("DEMASIADOS_INTENTOS");
        assertThat(cuerpo.get("mensaje").asText()).isEqualTo(ServicioLimiteAcceso.MENSAJE_BLOQUEO);
    }

    @Test
    void una_cuenta_inexistente_se_comporta_igual_que_una_existente() throws Exception {
        crearUsuario("existe@nutrivida.test");
        MvcResult fallaExistente = intentar("existe@nutrivida.test", "Equivocada99", "10.0.0.1");
        MvcResult fallaInexistente = intentar("fantasma@nutrivida.test", "Equivocada99", "10.0.0.2");
        assertThat(convertidorJson.readTree(fallaExistente.getResponse().getContentAsString()).get("mensaje"))
                .isEqualTo(convertidorJson.readTree(fallaInexistente.getResponse().getContentAsString()).get("mensaje"));
        assertThat(fallaExistente.getResponse().getStatus()).isEqualTo(fallaInexistente.getResponse().getStatus());

        fallar("existe@nutrivida.test", ORIGEN, 4);
        fallar("fantasma@nutrivida.test", "10.0.0.9", 4);
        assertThat(estado("existe@nutrivida.test", "Equivocada99", ORIGEN)).isEqualTo(401);
        assertThat(estado("fantasma@nutrivida.test", "Equivocada99", "10.0.0.9")).isEqualTo(401);

        MvcResult bloqueoExistente = intentar("existe@nutrivida.test", "Equivocada99", ORIGEN);
        MvcResult bloqueoInexistente = intentar("fantasma@nutrivida.test", "Equivocada99", "10.0.0.9");

        assertThat(bloqueoExistente.getResponse().getStatus()).isEqualTo(429).isEqualTo(bloqueoInexistente.getResponse().getStatus());
        String patron = "\"(fecha|ruta)\":\"[^\"]*\",?";
        assertThat(bloqueoExistente.getResponse().getContentAsString().replaceAll(patron, ""))
                .isEqualTo(bloqueoInexistente.getResponse().getContentAsString().replaceAll(patron, ""));
    }

    @Test
    void otro_origen_y_otra_cuenta_no_quedan_bloqueados() throws Exception {
        crearUsuario("victima@nutrivida.test");
        crearUsuario("vecina@nutrivida.test");
        fallar("victima@nutrivida.test", "203.0.113.9", 5);
        assertThat(estado("victima@nutrivida.test", CONTRASENA, "203.0.113.9")).isEqualTo(429);

        assertThat(estado("victima@nutrivida.test", CONTRASENA, "198.51.100.7")).isEqualTo(200);
        assertThat(estado("vecina@nutrivida.test", CONTRASENA, "203.0.113.9")).isEqualTo(200);
    }

    @Test
    void el_bloqueo_se_levanta_solo_al_terminar_la_ventana() throws Exception {
        crearUsuario("recupera@nutrivida.test");
        fallar("recupera@nutrivida.test", ORIGEN, 5);
        assertThat(estado("recupera@nutrivida.test", CONTRASENA, ORIGEN)).isEqualTo(429);

        vencerContadores();

        assertThat(estado("recupera@nutrivida.test", CONTRASENA, ORIGEN)).isEqualTo(200);
    }

    @Test
    void un_inicio_de_sesion_correcto_reinicia_el_contador_de_la_cuenta_y_el_origen() throws Exception {
        crearUsuario("reinicio@nutrivida.test");
        fallar("reinicio@nutrivida.test", ORIGEN, 3);
        assertThat(estado("reinicio@nutrivida.test", CONTRASENA, ORIGEN)).isEqualTo(200);

        fallar("reinicio@nutrivida.test", ORIGEN, 3);
    }

    @Test
    void falsear_la_cabecera_x_forwarded_for_no_evita_el_limite() throws Exception {
        crearUsuario("spoof@nutrivida.test");
        for (int i = 0; i < 5; i++) {
            mockMvc.perform(post("/api/autenticacion/iniciar-sesion").contentType(MediaType.APPLICATION_JSON)
                    .header("X-Forwarded-For", "9.9.9." + i).with(desde(ORIGEN))
                    .content(convertidorJson.writeValueAsString(Map.of("correo", "spoof@nutrivida.test", "contrasena", "Mala1234" + i))));
        }

        MvcResult resultado = mockMvc.perform(post("/api/autenticacion/iniciar-sesion").contentType(MediaType.APPLICATION_JSON)
                .header("X-Forwarded-For", "8.8.8.8").with(desde(ORIGEN))
                .content(convertidorJson.writeValueAsString(Map.of("correo", "spoof@nutrivida.test", "contrasena", CONTRASENA)))).andReturn();

        assertThat(resultado.getResponse().getStatus()).isEqualTo(429);
    }

    @Test
    void el_correo_se_normaliza_para_contar_los_intentos() throws Exception {
        crearUsuario("normal@nutrivida.test");
        String[] variantes = {"normal@nutrivida.test", "NORMAL@nutrivida.test", "Normal@Nutrivida.test",
                "normal@nutrivida.test", "NORMAL@NUTRIVIDA.TEST"};
        for (int i = 0; i < variantes.length; i++) {
            assertThat(estado(variantes[i], "Equivocada" + i + "99", ORIGEN)).isEqualTo(401);
        }

        assertThat(estado("normal@nutrivida.test", CONTRASENA, ORIGEN)).isEqualTo(429);
    }

    @Test
    void el_limite_por_origen_frena_el_rociado_de_contrasenas_entre_cuentas() throws Exception {
        for (int i = 0; i < 8; i++) {
            assertThat(estado("rociado" + i + "@nutrivida.test", "Equivocada99", "192.0.2.50")).isEqualTo(401);
        }

        assertThat(estado("rociado9@nutrivida.test", "Equivocada99", "192.0.2.50")).isEqualTo(429);
        assertThat(estado("rociado9@nutrivida.test", "Equivocada99", "192.0.2.51")).isEqualTo(401);
    }

    @Test
    void el_limite_por_cuenta_frena_los_intentos_distribuidos_y_termina_solo() throws Exception {
        crearUsuario("distribuido@nutrivida.test");
        for (int i = 0; i < 6; i++) {
            assertThat(estado("distribuido@nutrivida.test", "Equivocada99", "172.16.0." + i)).isEqualTo(401);
        }

        assertThat(estado("distribuido@nutrivida.test", CONTRASENA, "172.16.9.9")).isEqualTo(429);
        vencerContadores();
        assertThat(estado("distribuido@nutrivida.test", CONTRASENA, "172.16.9.9")).isEqualTo(200);
    }

    @Test
    void la_ventana_es_fija_y_los_intentos_bloqueados_no_la_extienden() throws Exception {
        crearUsuario("fija@nutrivida.test");
        fallar("fija@nutrivida.test", ORIGEN, 5);
        Instant primera = expiracionDelPar();

        for (int i = 0; i < 10; i++) {
            assertThat(estado("fija@nutrivida.test", "Equivocada99", ORIGEN)).isEqualTo(429);
        }

        assertThat(expiracionDelPar()).isEqualTo(primera);
    }

    @Test
    void los_intentos_bloqueados_de_un_origen_no_agotan_el_contador_de_la_cuenta() throws Exception {
        crearUsuario("aislada@nutrivida.test");
        fallar("aislada@nutrivida.test", ORIGEN, 5);
        for (int i = 0; i < 30; i++) {
            assertThat(estado("aislada@nutrivida.test", "Equivocada99", ORIGEN)).isEqualTo(429);
        }

        assertThat(estado("aislada@nutrivida.test", CONTRASENA, "198.51.100.77")).isEqualTo(200);
    }

    @Test
    void intentos_simultaneos_se_evaluan_como_maximo_el_limite() throws Exception {
        crearUsuario("paralelo@nutrivida.test");
        ExecutorService ejecutor = Executors.newFixedThreadPool(10);
        List<Callable<Integer>> tareas = new ArrayList<>();
        for (int i = 0; i < 20; i++) {
            int numero = i;
            tareas.add(() -> estado("paralelo@nutrivida.test", "Equivocada" + numero + "99", ORIGEN));
        }
        List<Integer> estados = new ArrayList<>();
        for (Future<Integer> futuro : ejecutor.invokeAll(tareas)) {
            estados.add(futuro.get());
        }
        ejecutor.shutdown();

        assertThat(estados).filteredOn(estado -> estado == 401).hasSize(5);
        assertThat(estados).filteredOn(estado -> estado == 429).hasSize(15);
    }

    @Test
    void el_estado_vive_en_postgresql_y_los_vencidos_se_eliminan() throws Exception {
        crearUsuario("persistente@nutrivida.test");
        fallar("persistente@nutrivida.test", ORIGEN, 5);

        ServicioLimiteAcceso reiniciado = new ServicioLimiteAcceso(almacenIntentos, Clock.systemUTC(),
                new PropiedadesLimiteAcceso(true, 5, 8, 6, 15), propiedadesSeguridad);

        assertThatThrownBy(() -> reiniciado.reservarInicioDeSesion("persistente@nutrivida.test", ORIGEN))
                .isInstanceOf(DemasiadosIntentos.class);
        assertThat(almacenIntentos.eliminarExpiradas(Instant.now())).isZero();
        assertThat(almacenIntentos.eliminarExpiradas(Instant.now().plusSeconds(3600))).isEqualTo(3);
    }

    @Test
    void ni_la_base_ni_los_registros_contienen_correos_origenes_ni_contrasenas(CapturedOutput salida) throws Exception {
        String correo = "secreto.unico@nutrivida.test";
        String contrasena = "ContrasenaUnica7788";
        String origen = "100.64.77.88";
        crearUsuario(correo);
        for (int i = 0; i < 7; i++) {
            estado(correo, contrasena + i, origen);
        }

        String documentos = plantillaSql.queryForList("select * from intentos_acceso").toString();
        assertThat(documentos).isNotBlank().doesNotContain("secreto.unico").doesNotContain(origen).doesNotContain(contrasena);
        assertThat(salida.getAll()).contains("Límite de intentos alcanzado")
                .doesNotContain("secreto.unico").doesNotContain(origen).doesNotContain(contrasena);
    }

    @Test
    void la_respuesta_del_limite_no_expone_detalles_internos() throws Exception {
        crearUsuario("opaco@nutrivida.test");
        fallar("opaco@nutrivida.test", ORIGEN, 5);

        String cuerpo = intentar("opaco@nutrivida.test", CONTRASENA, ORIGEN).getResponse().getContentAsString();

        assertThat(cuerpo).doesNotContain("opaco@").doesNotContain(ORIGEN).doesNotContain("cuenta").doesNotContain("origen");
    }
}

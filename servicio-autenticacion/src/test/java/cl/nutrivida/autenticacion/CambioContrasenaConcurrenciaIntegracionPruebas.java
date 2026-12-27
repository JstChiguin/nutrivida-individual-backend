package cl.nutrivida.autenticacion;

import cl.nutrivida.comun.pruebas.BaseDatosPruebas;
import cl.nutrivida.autenticacion.servicio.ClienteServicioClinico;
import cl.nutrivida.autenticacion.servicio.ServicioRefresco;
import cl.nutrivida.comun.pruebas.RequierePostgresDisponible;
import cl.nutrivida.comun.seguridad.Rol;
import cl.nutrivida.comun.seguridad.ServicioTokens;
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
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

@RequierePostgresDisponible
@SpringBootTest(properties = {
        "nutrivida.limite-acceso.intentos-por-cuenta-y-origen=100000",
        "nutrivida.limite-acceso.intentos-por-origen=100000",
        "nutrivida.limite-acceso.intentos-por-cuenta=100000"})
@AutoConfigureMockMvc
class CambioContrasenaConcurrenciaIntegracionPruebas {

    private static final String ANTIGUA = "Antigua1234";
    private static final String NUEVA = "Nueva5678";
    private static final String COOKIE = "nutrivida_refresco";

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private ObjectMapper convertidorJson;
    @Autowired
    private JdbcTemplate plantillaSql;
    @MockitoBean
    private ClienteServicioClinico clienteServicioClinico;
    @MockitoSpyBean
    private ServicioRefresco servicioRefresco;
    @MockitoSpyBean
    private ServicioTokens servicioTokens;

    private record Sesion(String token, String refresco, String usuarioId) {
    }

    @BeforeEach
    void limpiar() {
        BaseDatosPruebas.vaciar(plantillaSql);
    }

    private Sesion leer(MvcResult resultado) throws Exception {
        JsonNode cuerpo = convertidorJson.readTree(resultado.getResponse().getContentAsString());
        String cabecera = resultado.getResponse().getHeader(HttpHeaders.SET_COOKIE);
        return new Sesion(cuerpo.get("token").asText(), cabecera.substring(cabecera.indexOf('=') + 1, cabecera.indexOf(';')),
                cuerpo.get("usuario").get("id").asText());
    }

    private Sesion registrar(String correo) throws Exception {
        return leer(mockMvc.perform(post("/api/autenticacion/registro").contentType(MediaType.APPLICATION_JSON)
                .content(convertidorJson.writeValueAsString(Map.of("nombreCompleto", "Paciente Ficticio Carrera", "correo", correo,
                        "contrasena", ANTIGUA, "rut", "12345678-5", "telefono", "56912345678")))).andReturn());
    }

    private MvcResult iniciar(String correo, String contrasena) throws Exception {
        return mockMvc.perform(post("/api/autenticacion/iniciar-sesion").contentType(MediaType.APPLICATION_JSON)
                .content(convertidorJson.writeValueAsString(Map.of("correo", correo, "contrasena", contrasena)))).andReturn();
    }

    private MvcResult cambiar(String token, String actual, String nueva) throws Exception {
        return mockMvc.perform(patch("/api/usuarios/yo/contrasena").header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(convertidorJson.writeValueAsString(Map.of("contrasenaActual", actual, "contrasenaNueva", nueva)))).andReturn();
    }

    private MvcResult refrescar(String refresco) throws Exception {
        return mockMvc.perform(post("/api/autenticacion/refrescar").header("X-Nutrivida-Csrf", "1")
                .cookie(new Cookie(COOKIE, refresco))).andReturn();
    }

    private int estadoYo(String token) throws Exception {
        return mockMvc.perform(get("/api/autenticacion/yo").header("Authorization", "Bearer " + token))
                .andReturn().getResponse().getStatus();
    }

    @Test
    void unInicioDeSesionConLaContrasenaAntiguaDuranteElCambioEsRechazado() throws Exception {
        Sesion sesion = registrar("durante@nutrivida.test");
        List<Integer> estadosDuranteElCambio = new CopyOnWriteArrayList<>();
        Mockito.doAnswer(invocacion -> {
            Object resultado = invocacion.callRealMethod();
            estadosDuranteElCambio.add(iniciar("durante@nutrivida.test", ANTIGUA).getResponse().getStatus());
            return resultado;
        }).when(servicioRefresco).revocarSesionesDelUsuario(sesion.usuarioId());

        assertThat(cambiar(sesion.token(), ANTIGUA, NUEVA).getResponse().getStatus()).isEqualTo(204);
        Mockito.reset(servicioRefresco);

        assertThat(estadosDuranteElCambio).containsExactly(401);
        assertThat(BaseDatosPruebas.contar(plantillaSql, "cambios_contrasena")).isZero();
        assertThat(iniciar("durante@nutrivida.test", NUEVA).getResponse().getStatus()).isEqualTo(200);
    }

    @Test
    void unaSesionEmitidaConLaContrasenaAntiguaJustoAntesDelCambioQuedaInvalidada() throws Exception {
        Sesion sesion = registrar("emitida@nutrivida.test");
        List<String> accesos = new CopyOnWriteArrayList<>();
        List<String> refrescos = new CopyOnWriteArrayList<>();
        AtomicBoolean cambiado = new AtomicBoolean(false);
        Mockito.doAnswer(invocacion -> {
            String token = (String) invocacion.callRealMethod();
            accesos.add(token);
            return token;
        }).when(servicioTokens).generar(Mockito.anyString(), Mockito.anyString(), Mockito.any(Rol.class));
        Mockito.doAnswer(invocacion -> {
            Object emitido = invocacion.callRealMethod();
            refrescos.add(((ServicioRefresco.Emitido) emitido).valor());
            if (cambiado.compareAndSet(false, true)) {
                assertThat(cambiar(sesion.token(), ANTIGUA, NUEVA).getResponse().getStatus()).isEqualTo(204);
            }
            return emitido;
        }).when(servicioRefresco).emitirNuevaSesion(Mockito.eq(sesion.usuarioId()), Mockito.anyString());

        MvcResult inicio = iniciar("emitida@nutrivida.test", ANTIGUA);
        Mockito.reset(servicioRefresco, servicioTokens);

        assertThat(inicio.getResponse().getStatus()).isEqualTo(401);
        assertThat(accesos).isNotEmpty();
        for (String acceso : accesos) {
            assertThat(estadoYo(acceso)).isEqualTo(401);
        }
        for (String refresco : refrescos) {
            assertThat(refrescar(refresco).getResponse().getStatus()).isEqualTo(401);
        }
        assertThat(iniciar("emitida@nutrivida.test", NUEVA).getResponse().getStatus()).isEqualTo(200);
    }

    @Test
    void unaRenovacionEnCursoCuandoCambiaLaContrasenaNoDejaSesionUtilizable() throws Exception {
        Sesion sesion = registrar("renovando@nutrivida.test");
        Sesion otraSesion = leer(iniciar("renovando@nutrivida.test", ANTIGUA));
        List<String> accesos = new CopyOnWriteArrayList<>();
        List<String> refrescos = new CopyOnWriteArrayList<>();
        AtomicBoolean cambiado = new AtomicBoolean(false);
        Mockito.doAnswer(invocacion -> {
            String token = (String) invocacion.callRealMethod();
            accesos.add(token);
            return token;
        }).when(servicioTokens).generar(Mockito.anyString(), Mockito.anyString(), Mockito.any(Rol.class));
        Mockito.doAnswer(invocacion -> {
            Object rotacion = invocacion.callRealMethod();
            refrescos.add(((ServicioRefresco.Rotacion) rotacion).emitido().valor());
            if (cambiado.compareAndSet(false, true)) {
                assertThat(cambiar(sesion.token(), ANTIGUA, NUEVA).getResponse().getStatus()).isEqualTo(204);
            }
            return rotacion;
        }).when(servicioRefresco).rotar(otraSesion.refresco());

        MvcResult renovacion = refrescar(otraSesion.refresco());
        Mockito.reset(servicioRefresco, servicioTokens);

        assertThat(renovacion.getResponse().getStatus()).isEqualTo(401);
        for (String acceso : accesos) {
            assertThat(estadoYo(acceso)).isEqualTo(401);
        }
        for (String refresco : refrescos) {
            assertThat(refrescar(refresco).getResponse().getStatus()).isEqualTo(401);
        }
        assertThat(refrescar(sesion.refresco()).getResponse().getStatus()).isEqualTo(401);
        assertThat(estadoYo(sesion.token())).isEqualTo(401);
    }

    @Test
    void conCargaSimultaneaNingunaSesionEmitidaConLaContrasenaAntiguaSobreviveAlCambio() throws Exception {
        Sesion base = registrar("estres@nutrivida.test");
        List<Sesion> emitidas = Collections.synchronizedList(new ArrayList<>());
        emitidas.add(base);
        AtomicBoolean cambioTerminado = new AtomicBoolean(false);
        ExecutorService ejecutor = Executors.newFixedThreadPool(10);
        List<Callable<Void>> tareas = new ArrayList<>();
        for (int i = 0; i < 6; i++) {
            tareas.add(() -> {
                int despues = 0;
                while (despues < 6) {
                    MvcResult resultado = iniciar("estres@nutrivida.test", ANTIGUA);
                    if (resultado.getResponse().getStatus() == 200) {
                        emitidas.add(leer(resultado));
                    }
                    if (cambioTerminado.get()) {
                        despues++;
                    }
                }
                return null;
            });
        }
        for (int i = 0; i < 3; i++) {
            Sesion propia = leer(iniciar("estres@nutrivida.test", ANTIGUA));
            emitidas.add(propia);
            tareas.add(() -> {
                String refresco = propia.refresco();
                int despues = 0;
                while (despues < 6) {
                    MvcResult resultado = refrescar(refresco);
                    if (resultado.getResponse().getStatus() == 200) {
                        Sesion nueva = leer(resultado);
                        emitidas.add(nueva);
                        refresco = nueva.refresco();
                    }
                    if (cambioTerminado.get()) {
                        despues++;
                    }
                }
                return null;
            });
        }
        tareas.add(() -> {
            Thread.sleep(150);
            MvcResult cambio = cambiar(base.token(), ANTIGUA, NUEVA);
            cambioTerminado.set(true);
            assertThat(cambio.getResponse().getStatus()).as(cambio.getResponse().getContentAsString()).isEqualTo(204);
            return null;
        });
        for (Future<Void> futuro : ejecutor.invokeAll(tareas)) {
            futuro.get();
        }
        ejecutor.shutdown();

        assertThat(emitidas.size()).isGreaterThan(5);
        for (Sesion sesion : emitidas) {
            assertThat(estadoYo(sesion.token())).as("acceso emitido con la contraseña antigua").isEqualTo(401);
            assertThat(refrescar(sesion.refresco()).getResponse().getStatus()).as("refresco emitido con la contraseña antigua").isEqualTo(401);
        }
        assertThat(iniciar("estres@nutrivida.test", ANTIGUA).getResponse().getStatus()).isEqualTo(401);
        Sesion legitima = leer(iniciar("estres@nutrivida.test", NUEVA));
        assertThat(estadoYo(legitima.token())).isEqualTo(200);
        assertThat(refrescar(legitima.refresco()).getResponse().getStatus()).isEqualTo(200);
    }
}

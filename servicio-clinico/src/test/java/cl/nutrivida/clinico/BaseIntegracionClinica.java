package cl.nutrivida.clinico;

import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Bean;
import org.springframework.boot.test.context.TestConfiguration;
import cl.nutrivida.comun.pruebas.VerificadorRevocacionControlable;
import cl.nutrivida.comun.pruebas.BaseDatosPruebas;
import cl.nutrivida.comun.persistencia.GeneradorIdentificadores;
import cl.nutrivida.clinico.modelo.Nutricionista;
import cl.nutrivida.clinico.modelo.Paciente;
import cl.nutrivida.clinico.modelo.ServicioNutricional;
import cl.nutrivida.clinico.repositorio.RepositorioNutricionistas;
import cl.nutrivida.clinico.repositorio.RepositorioPacientes;
import cl.nutrivida.clinico.repositorio.RepositorioServicios;
import cl.nutrivida.comun.pruebas.RequierePostgresDisponible;
import cl.nutrivida.comun.seguridad.Rol;
import cl.nutrivida.comun.seguridad.ServicioTokens;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.time.Instant;
import java.util.List;

@RequierePostgresDisponible
@SpringBootTest
@AutoConfigureMockMvc
@Import(BaseIntegracionClinica.ConfiguracionRevocacion.class)
abstract class BaseIntegracionClinica {

    @TestConfiguration
    static class ConfiguracionRevocacion {

        @Bean
        VerificadorRevocacionControlable verificadorRevocacionControlable() {
            return new VerificadorRevocacionControlable();
        }
    }

    @Autowired
    protected VerificadorRevocacionControlable verificadorRevocacion;
    @Autowired
    protected MockMvc mockMvc;
    @Autowired
    protected ObjectMapper convertidorJson;
    @Autowired
    protected JdbcTemplate plantillaSql;
    @Autowired
    protected ServicioTokens servicioTokens;
    @Autowired
    protected RepositorioPacientes repositorioPacientes;
    @Autowired
    protected RepositorioNutricionistas repositorioNutricionistas;
    @Autowired
    protected RepositorioServicios repositorioServicios;

    protected Persona administrador;
    protected Persona nutricionistaAna;
    protected Persona nutricionistaBruno;
    protected Persona pacientePedro;
    protected Persona pacientePaula;
    protected ServicioNutricional servicioControl;

    protected record Persona(String usuarioId, String perfilId, String token) {
    }

    @BeforeEach
    void prepararDatosBase() {
        BaseDatosPruebas.vaciar(plantillaSql);
        verificadorRevocacion.limpiar();
        administrador = new Persona(GeneradorIdentificadores.nuevo(), null, null);
        administrador = new Persona(administrador.usuarioId(), null,
                servicioTokens.generar(administrador.usuarioId(), "admin@nutrivida.test", Rol.ADMINISTRADOR));
        servicioControl = repositorioServicios.save(new ServicioNutricional(GeneradorIdentificadores.nuevo(), "Control nutricional",
                "Control de seguimiento", "Seguimiento", 30, 25000, true, Instant.now(), Instant.now(), null));
        nutricionistaAna = crearNutricionista("Ana Ficticia", "ana@nutrivida.test");
        nutricionistaBruno = crearNutricionista("Bruno Ficticio", "bruno@nutrivida.test");
        pacientePedro = crearPaciente("Pedro Ficticio", "pedro@nutrivida.test", "11111111-1");
        pacientePaula = crearPaciente("Paula Ficticia", "paula@nutrivida.test", "22222222-2");
    }

    protected Persona crearNutricionista(String nombre, String correo) {
        String usuarioId = GeneradorIdentificadores.nuevo();
        Nutricionista guardado = repositorioNutricionistas.save(new Nutricionista(GeneradorIdentificadores.nuevo(), usuarioId, nombre,
                "Nutricionista", List.of("Nutrición clínica"), "Perfil ficticio", null, List.of(servicioControl.id()),
                true, Instant.now(), Instant.now(), null));
        return new Persona(usuarioId, guardado.id(), servicioTokens.generar(usuarioId, correo, Rol.NUTRICIONISTA));
    }

    protected Persona crearPaciente(String nombre, String correo, String rut) {
        String usuarioId = GeneradorIdentificadores.nuevo();
        Paciente guardado = repositorioPacientes.save(new Paciente(GeneradorIdentificadores.nuevo(), usuarioId, nombre, rut, correo, "56911112222",
                "1990-05-20", "OTRO", null, true, null, Instant.now(), Instant.now(), null));
        return new Persona(usuarioId, guardado.id(), servicioTokens.generar(usuarioId, correo, Rol.PACIENTE));
    }

    protected void autorizar(Persona nutricionista, Persona paciente) {
        Paciente registrado = repositorioPacientes.findById(paciente.perfilId()).orElseThrow();
        registrado.autorizar(nutricionista.perfilId());
        repositorioPacientes.save(registrado);
    }

    protected ResultActions ejecutar(MockHttpServletRequestBuilder peticion, Persona persona, Object cuerpo) throws Exception {
        if (persona != null) {
            peticion.header("Authorization", "Bearer " + persona.token());
        }
        if (cuerpo != null) {
            peticion.contentType(MediaType.APPLICATION_JSON).content(convertidorJson.writeValueAsString(cuerpo));
        }
        return mockMvc.perform(peticion);
    }

    protected JsonNode leer(ResultActions resultado) throws Exception {
        return convertidorJson.readTree(resultado.andReturn().getResponse().getContentAsString());
    }
}

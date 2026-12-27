package cl.nutrivida.clinico;

import cl.nutrivida.comun.persistencia.GeneradorIdentificadores;
import cl.nutrivida.comun.seguridad.PermisosInternos;
import cl.nutrivida.comun.seguridad.PropiedadesSeguridad;
import cl.nutrivida.comun.seguridad.PropiedadesTokens;
import cl.nutrivida.comun.seguridad.Rol;
import cl.nutrivida.comun.seguridad.ServicioTokens;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.time.Instant;
import java.util.Base64;
import java.util.Date;
import java.util.List;
import java.util.Map;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class ComunicacionInternaRs256IntegracionPruebas extends BaseIntegracionClinica {

    private static final KeyPair USUARIOS = generar();
    private static final KeyPair INTERNA_CLINICO = generar();
    private static final KeyPair INTERNA_AUTENTICACION = generar();
    private static final KeyPair INTERNA_AGENDA = generar();
    private static final KeyPair INTERNA_INTRUSA = generar();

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

    private static String privada(KeyPair par) {
        return pem("PRIVATE KEY", par.getPrivate().getEncoded());
    }

    private static String publica(KeyPair par) {
        return pem("PUBLIC KEY", par.getPublic().getEncoded());
    }

    @DynamicPropertySource
    static void configurarTokensAsimetricos(DynamicPropertyRegistry registro) {
        registro.add("nutrivida.tokens.modo", () -> "RS256");
        registro.add("nutrivida.tokens.servicio", () -> PermisosInternos.SERVICIO_CLINICO);
        registro.add("nutrivida.tokens.clave-privada-usuarios", () -> privada(USUARIOS));
        registro.add("nutrivida.tokens.claves-publicas-usuarios[0]", () -> publica(USUARIOS));
        registro.add("nutrivida.tokens.clave-privada-interna", () -> privada(INTERNA_CLINICO));
        registro.add("nutrivida.tokens.claves-publicas-internas.servicio-autenticacion", () -> publica(INTERNA_AUTENTICACION));
        registro.add("nutrivida.tokens.claves-publicas-internas.servicio-agenda", () -> publica(INTERNA_AGENDA));
    }

    private ServicioTokens par(String servicio, KeyPair interna) {
        PropiedadesTokens propiedades = new PropiedadesTokens("RS256", servicio, null, null,
                List.of(publica(USUARIOS)), privada(interna),
                Map.of(PermisosInternos.SERVICIO_CLINICO, publica(INTERNA_CLINICO)), null, 0);
        return new ServicioTokens(new PropiedadesSeguridad(null, 15, "nutrivida", List.of(), List.of(), List.of()),
                propiedades);
    }

    private Map<String, Object> perfil() {
        return Map.of("usuarioId", GeneradorIdentificadores.nuevo(), "nombreCompleto", "Paciente Ficticio",
                "correo", "interno.rs256@nutrivida.test", "rut", "12345678-5");
    }

    private org.springframework.test.web.servlet.ResultActions crearPerfil(String token) throws Exception {
        var peticion = post("/api/internos/pacientes").contentType("application/json")
                .content(convertidorJson.writeValueAsString(perfil()));
        if (token != null) {
            peticion.header("Authorization", "Bearer " + token);
        }
        return mockMvc.perform(peticion);
    }

    @Test
    void aceptaElTokenInternoDeAutenticacionConElPermisoDeCrearPerfiles() throws Exception {
        String token = par(PermisosInternos.SERVICIO_AUTENTICACION, INTERNA_AUTENTICACION)
                .generarInterno(PermisosInternos.SERVICIO_CLINICO, PermisosInternos.PACIENTES_CREAR);

        crearPerfil(token).andExpect(status().isCreated());
    }

    @Test
    void rechazaUnTokenInternoSinElPermisoDelEndpoint() throws Exception {
        String token = par(PermisosInternos.SERVICIO_AGENDA, INTERNA_AGENDA)
                .generarInterno(PermisosInternos.SERVICIO_CLINICO, PermisosInternos.AUTORIZACION_CONSULTAR);

        crearPerfil(token).andExpect(status().isForbidden());
    }

    @Test
    void rechazaUnTokenInternoDeUnEmisorQueNoTieneEsePermisoConcedido() throws Exception {
        String token = par(PermisosInternos.SERVICIO_AGENDA, INTERNA_AGENDA)
                .generarInterno(PermisosInternos.SERVICIO_CLINICO, PermisosInternos.PACIENTES_CREAR);

        crearPerfil(token).andExpect(status().isUnauthorized());
    }

    @Test
    void rechazaUnTokenInternoDirigidoAOtroServicio() throws Exception {
        String token = par(PermisosInternos.SERVICIO_AUTENTICACION, INTERNA_AUTENTICACION)
                .generarInterno(PermisosInternos.SERVICIO_AGENDA, PermisosInternos.PACIENTES_CREAR);

        crearPerfil(token).andExpect(status().isUnauthorized());
    }

    @Test
    void rechazaUnTokenInternoFirmadoPorUnServicioNoRegistrado() throws Exception {
        String token = par(PermisosInternos.SERVICIO_AUTENTICACION, INTERNA_INTRUSA)
                .generarInterno(PermisosInternos.SERVICIO_CLINICO, PermisosInternos.PACIENTES_CREAR);

        crearPerfil(token).andExpect(status().isUnauthorized());
    }

    @Test
    void unTokenDeAdministradorNoSirveEnLosEndpointsInternos() throws Exception {
        String tokenAdministrador = servicioTokens.generar(GeneradorIdentificadores.nuevo(), "admin@nutrivida.test",
                Rol.ADMINISTRADOR);

        crearPerfil(tokenAdministrador).andExpect(status().isForbidden());
    }

    @Test
    void unTokenSimetricoConRolInternoNoSirveEnModoAsimetrico() throws Exception {
        String falso = Jwts.builder().id("1").issuer("nutrivida").subject("servicio-autenticacion")
                .claim("correo", "interno@nutrivida.local").claim("rol", "SERVICIO_INTERNO")
                .expiration(Date.from(Instant.now().plusSeconds(60)))
                .signWith(Keys.hmacShaKeyFor("secreto-solo-para-pruebas-automatizadas-0123456789".getBytes(StandardCharsets.UTF_8)))
                .compact();

        crearPerfil(falso).andExpect(status().isUnauthorized());
    }

    @Test
    void sinTokenElEndpointInternoExigeAutenticacion() throws Exception {
        crearPerfil(null).andExpect(status().isUnauthorized());
    }
}

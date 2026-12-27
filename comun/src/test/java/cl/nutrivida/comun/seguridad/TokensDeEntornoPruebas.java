package cl.nutrivida.comun.seguridad;

import cl.nutrivida.comun.demostracion.ContextoInquilino;
import io.jsonwebtoken.Jwts;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.time.Duration;
import java.util.Base64;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class TokensDeEntornoPruebas {

    private static KeyPair usuarios;
    private static KeyPair internaAutenticacion;
    private static KeyPair internaClinico;

    @BeforeAll
    static void generarClaves() throws Exception {
        KeyPairGenerator generador = KeyPairGenerator.getInstance("RSA");
        generador.initialize(2048);
        usuarios = generador.generateKeyPair();
        internaAutenticacion = generador.generateKeyPair();
        internaClinico = generador.generateKeyPair();
    }

    @AfterEach
    void limpiar() {
        ContextoInquilino.limpiar();
    }

    private static String pem(String tipo, byte[] contenido) {
        return "-----BEGIN " + tipo + "-----\n"
                + Base64.getMimeEncoder(64, "\n".getBytes(StandardCharsets.UTF_8)).encodeToString(contenido)
                + "\n-----END " + tipo + "-----";
    }

    private static ServicioTokens servicio(String nombre, KeyPair interna, boolean emiteUsuarios, Map<String, KeyPair> pares) {
        Map<String, String> publicas = new java.util.HashMap<>();
        pares.forEach((clave, par) -> publicas.put(clave, pem("PUBLIC KEY", par.getPublic().getEncoded())));
        PropiedadesTokens propiedades = new PropiedadesTokens("RS256", nombre, null,
                emiteUsuarios ? pem("PRIVATE KEY", usuarios.getPrivate().getEncoded()) : null,
                List.of(pem("PUBLIC KEY", usuarios.getPublic().getEncoded())),
                pem("PRIVATE KEY", interna.getPrivate().getEncoded()), publicas, null, 60);
        return new ServicioTokens(new PropiedadesSeguridad(null, 15, "nutrivida", List.of(), List.of(), List.of()), propiedades);
    }

    private ServicioTokens autenticacion() {
        return servicio(PermisosInternos.SERVICIO_AUTENTICACION, internaAutenticacion, true, Map.of());
    }

    private ServicioTokens clinico() {
        return servicio(PermisosInternos.SERVICIO_CLINICO, internaClinico, false,
                Map.of(PermisosInternos.SERVICIO_AUTENTICACION, internaAutenticacion));
    }

    @Test
    void elTokenDeUsuarioLlevaElEntornoYElIdentificadorYSeValida() {
        String token = autenticacion().generar("u1", "a@nutrivida.demo", Rol.PACIENTE, Duration.ofMinutes(5), "demo_03", "ent-1");
        UsuarioAutenticado usuario = clinico().validar(token).orElseThrow();
        assertThat(usuario.inquilino()).isEqualTo("demo_03");
        assertThat(usuario.entorno()).isEqualTo("ent-1");
    }

    @Test
    void unTokenNormalNoLlevaEntorno() {
        String token = autenticacion().generar("u1", "a@nutrivida.demo", Rol.PACIENTE);
        assertThat(clinico().validar(token).orElseThrow().inquilino()).isNull();
    }

    @Test
    void noSePuedeEmitirUnTokenDeEntornoInvalido() {
        ServicioTokens servicio = autenticacion();
        for (String invalido : new String[] {"public", "demo_plantilla", "demo_00", "demo_01;x"}) {
            assertThatThrownBy(() -> servicio.generar("u1", "a@nutrivida.demo", Rol.PACIENTE, Duration.ofMinutes(5), invalido, "e"))
                    .isInstanceOf(IllegalArgumentException.class);
        }
        assertThatThrownBy(() -> servicio.generar("u1", "a@nutrivida.demo", Rol.PACIENTE, Duration.ofMinutes(5), "demo_01", null))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void noSePuedeEmitirUnTokenDeEntornoConAlgoritmoSimetrico() {
        ServicioTokens simetrico = new ServicioTokens(new PropiedadesSeguridad(
                "secreto-solo-para-pruebas-automatizadas-0123456789", 15, "nutrivida", List.of(), List.of(), List.of()));
        assertThatThrownBy(() -> simetrico.generar("u1", "a@nutrivida.demo", Rol.PACIENTE, Duration.ofMinutes(5), "demo_01", "e"))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void unTokenFirmadoConLaClaveCorrectaPeroConEntornoAjenoAlFormatoSeRechaza() {
        for (String inquilino : new String[] {"public", "demo_plantilla", "pg_catalog", "demo_01,public"}) {
            String forjado = Jwts.builder().id(UUID.randomUUID().toString()).issuer("nutrivida").subject("u1")
                    .claim("correo", "a@nutrivida.demo").claim("rol", "ADMINISTRADOR").claim("emitidoMs", System.currentTimeMillis())
                    .claim("prop", "usuario").claim("inq", inquilino).claim("ent", "e")
                    .audience().add("nutrivida-usuarios").and()
                    .header().keyId(kid()).and()
                    .issuedAt(new Date()).expiration(new Date(System.currentTimeMillis() + 60000))
                    .signWith(usuarios.getPrivate(), Jwts.SIG.RS256).compact();
            assertThat(clinico().validar(forjado)).as(inquilino).isEmpty();
        }
    }

    private static String kid() {
        return "usuarios:" + AlmacenClavesPem.huella(usuarios.getPublic());
    }

    @Test
    void cambiarElEntornoDeUnTokenInvalidaLaFirma() {
        String token = autenticacion().generar("u1", "a@nutrivida.demo", Rol.PACIENTE, Duration.ofMinutes(5), "demo_03", "e");
        String[] partes = token.split("\\.");
        String carga = new String(Base64.getUrlDecoder().decode(partes[1]), StandardCharsets.UTF_8).replace("demo_03", "demo_04");
        String manipulado = partes[0] + "." + Base64.getUrlEncoder().withoutPadding().encodeToString(carga.getBytes(StandardCharsets.UTF_8))
                + "." + partes[2];
        assertThat(clinico().validar(manipulado)).isEmpty();
    }

    @Test
    void elTokenInternoLlevaElEntornoDelContextoYElReceptorLoLee() {
        ServicioTokens emisor = autenticacion();
        String token = ContextoInquilino.ejecutarEn("demo_05", () ->
                emisor.generarInterno(PermisosInternos.SERVICIO_CLINICO, PermisosInternos.PACIENTES_CREAR));
        assertThat(clinico().validarInterno(token).orElseThrow().inquilino()).isEqualTo("demo_05");
    }

    @Test
    void unTokenInternoSinContextoNoLlevaEntorno() {
        String token = autenticacion().generarInterno(PermisosInternos.SERVICIO_CLINICO, PermisosInternos.PACIENTES_CREAR);
        assertThat(clinico().validarInterno(token).orElseThrow().inquilino()).isNull();
    }

    @Test
    void laReutilizacionDeTokensInternosNoMezclaEntornosNiPermisosNiDestinos() {
        ServicioTokens emisor = autenticacion();
        String a = ContextoInquilino.ejecutarEn("demo_01", () ->
                emisor.generarInterno(PermisosInternos.SERVICIO_CLINICO, PermisosInternos.PACIENTES_CREAR));
        String aOtraVez = ContextoInquilino.ejecutarEn("demo_01", () ->
                emisor.generarInterno(PermisosInternos.SERVICIO_CLINICO, PermisosInternos.PACIENTES_CREAR));
        String b = ContextoInquilino.ejecutarEn("demo_02", () ->
                emisor.generarInterno(PermisosInternos.SERVICIO_CLINICO, PermisosInternos.PACIENTES_CREAR));
        String sinEntorno = emisor.generarInterno(PermisosInternos.SERVICIO_CLINICO, PermisosInternos.PACIENTES_CREAR);
        String otroPermiso = ContextoInquilino.ejecutarEn("demo_01", () ->
                emisor.generarInterno(PermisosInternos.SERVICIO_CLINICO, PermisosInternos.DEMOSTRACION_REINICIAR));
        String otroDestino = ContextoInquilino.ejecutarEn("demo_01", () ->
                emisor.generarInterno(PermisosInternos.SERVICIO_AGENDA, PermisosInternos.PACIENTES_CREAR));
        assertThat(aOtraVez).isEqualTo(a);
        assertThat(java.util.Set.of(a, b, sinEntorno, otroPermiso, otroDestino)).hasSize(5);
    }

    @Test
    void elReceptorNoConcedeElPermisoDeReinicioAUnEmisorQueNoLoTiene() {
        ServicioTokens clinicoEmisor = servicio(PermisosInternos.SERVICIO_CLINICO, internaClinico, false, Map.of());
        ServicioTokens agendaReceptora = servicio(PermisosInternos.SERVICIO_AGENDA, internaAutenticacion, false,
                Map.of(PermisosInternos.SERVICIO_CLINICO, internaClinico));
        String token = ContextoInquilino.ejecutarEn("demo_01", () ->
                clinicoEmisor.generarInterno(PermisosInternos.SERVICIO_AGENDA, PermisosInternos.DEMOSTRACION_REINICIAR));
        assertThat(agendaReceptora.validarInterno(token)).isEmpty();
    }
}

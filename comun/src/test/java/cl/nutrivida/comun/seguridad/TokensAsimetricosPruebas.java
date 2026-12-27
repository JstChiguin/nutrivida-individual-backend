package cl.nutrivida.comun.seguridad;

import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class TokensAsimetricosPruebas {

    private static final String SECRETO_SIMETRICO = "secreto-solo-para-pruebas-automatizadas-0123456789";

    private static KeyPair usuarios;
    private static KeyPair usuariosAjenos;
    private static KeyPair internaAutenticacion;
    private static KeyPair internaClinico;
    private static KeyPair internaAgenda;
    private static KeyPair internaIntrusa;

    @BeforeAll
    static void generarClavesDeLaboratorio() throws Exception {
        KeyPairGenerator generador = KeyPairGenerator.getInstance("RSA");
        generador.initialize(2048);
        usuarios = generador.generateKeyPair();
        usuariosAjenos = generador.generateKeyPair();
        internaAutenticacion = generador.generateKeyPair();
        internaClinico = generador.generateKeyPair();
        internaAgenda = generador.generateKeyPair();
        internaIntrusa = generador.generateKeyPair();
    }

    private static String pemPrivada(KeyPair par) {
        return pem("PRIVATE KEY", par.getPrivate().getEncoded());
    }

    private static String pemPublica(KeyPair par) {
        return pem("PUBLIC KEY", par.getPublic().getEncoded());
    }

    private static String pem(String tipo, byte[] contenido) {
        return "-----BEGIN " + tipo + "-----\n"
                + Base64.getMimeEncoder(64, "\n".getBytes(StandardCharsets.UTF_8)).encodeToString(contenido)
                + "\n-----END " + tipo + "-----";
    }

    private static Map<String, String> publicasInternas() {
        return Map.of(
                PermisosInternos.SERVICIO_AUTENTICACION, pemPublica(internaAutenticacion),
                PermisosInternos.SERVICIO_CLINICO, pemPublica(internaClinico),
                PermisosInternos.SERVICIO_AGENDA, pemPublica(internaAgenda));
    }

    private static ServicioTokens servicio(String nombre, KeyPair privadaUsuarios, KeyPair privadaInterna) {
        PropiedadesTokens propiedades = new PropiedadesTokens("RS256", nombre, null,
                privadaUsuarios == null ? null : pemPrivada(privadaUsuarios),
                List.of(pemPublica(usuarios)),
                privadaInterna == null ? null : pemPrivada(privadaInterna),
                publicasInternas(), null, 0);
        return new ServicioTokens(
                new PropiedadesSeguridad(null, 15, "nutrivida", List.of(), List.of(), List.of()), propiedades);
    }

    private static ServicioTokens autenticacion() {
        return servicio(PermisosInternos.SERVICIO_AUTENTICACION, usuarios, internaAutenticacion);
    }

    private static ServicioTokens clinico() {
        return servicio(PermisosInternos.SERVICIO_CLINICO, null, internaClinico);
    }

    private static ServicioTokens agenda() {
        return servicio(PermisosInternos.SERVICIO_AGENDA, null, internaAgenda);
    }

    @Test
    void autenticacionEmiteTokensDeUsuarioQueOtrosServiciosVerificanConLaClavePublica() {
        String token = autenticacion().generar("u1", "ana@correo.cl", Rol.ADMINISTRADOR);

        UsuarioAutenticado usuario = clinico().validar(token).orElseThrow();

        assertThat(usuario.usuarioId()).isEqualTo("u1");
        assertThat(usuario.rol()).isEqualTo(Rol.ADMINISTRADOR);
        assertThat(token.split("\\.")[0]).isNotEmpty();
        String encabezado = new String(Base64.getUrlDecoder().decode(token.split("\\.")[0]), StandardCharsets.UTF_8);
        assertThat(encabezado).contains("\"alg\":\"RS256\"");
    }

    @Test
    void unMicroservicioSinClavePrivadaDeUsuariosNoPuedeEmitirTokensDeAdministrador() {
        assertThatThrownBy(() -> clinico().generar("u1", "ana@correo.cl", Rol.ADMINISTRADOR))
                .isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> agenda().generar("u1", "ana@correo.cl", Rol.ADMINISTRADOR))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void autenticacionNoEmiteTokensDeUsuarioConElRolDeServicioInterno() {
        assertThatThrownBy(() -> autenticacion().generar("x", "x@correo.cl", Rol.SERVICIO_INTERNO))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void rechazaUnTokenDeUsuarioFirmadoConOtraClave() {
        PropiedadesTokens ajenas = new PropiedadesTokens("RS256", "servicio-autenticacion", null,
                pemPrivada(usuariosAjenos), List.of(pemPublica(usuariosAjenos)), null, Map.of(), null, 0);
        String tokenAjeno = new ServicioTokens(
                new PropiedadesSeguridad(null, 15, "nutrivida", List.of(), List.of(), List.of()), ajenas)
                .generar("u1", "ana@correo.cl", Rol.ADMINISTRADOR);

        assertThat(clinico().validar(tokenAjeno)).isEmpty();
    }

    @Test
    void rechazaUnTokenHs256FirmadoConLaClavePublicaComoSecreto() {
        byte[] secretoFalso = pemPublica(usuarios).getBytes(StandardCharsets.UTF_8);
        String token = Jwts.builder()
                .id("1").issuer("nutrivida").subject("u1")
                .claim("correo", "a@b.cl").claim("rol", "ADMINISTRADOR").claim("prop", "usuario")
                .audience().add("nutrivida-usuarios").and()
                .expiration(Date.from(Instant.now().plusSeconds(300)))
                .signWith(Keys.hmacShaKeyFor(secretoFalso)).compact();

        assertThat(clinico().validar(token)).isEmpty();
    }

    @Test
    void rechazaUnTokenSimetricoAntiguoEnModoAsimetrico() {
        ServicioTokens simetrico = new ServicioTokens(
                new PropiedadesSeguridad(SECRETO_SIMETRICO, 15, "nutrivida", List.of(), List.of(), List.of()));
        String token = simetrico.generar("u1", "ana@correo.cl", Rol.ADMINISTRADOR);

        assertThat(clinico().validar(token)).isEmpty();
    }

    @Test
    void rechazaUnTokenSinAlgoritmo() {
        String token = Jwts.builder().id("1").issuer("nutrivida").subject("u1")
                .claim("rol", "ADMINISTRADOR").claim("correo", "a@b.cl").compact();

        assertThat(clinico().validar(token)).isEmpty();
    }

    @Test
    void rechazaUnTokenDeUsuarioConAudienciaOPropositoIncorrectos() throws Exception {
        String audienciaIncorrecta = Jwts.builder()
                .id("1").issuer("nutrivida").subject("u1")
                .claim("correo", "a@b.cl").claim("rol", "ADMINISTRADOR").claim("prop", "usuario")
                .audience().add("otra-audiencia").and()
                .expiration(Date.from(Instant.now().plusSeconds(300)))
                .signWith(usuarios.getPrivate(), Jwts.SIG.RS256).compact();
        String propositoIncorrecto = Jwts.builder()
                .id("1").issuer("nutrivida").subject("u1")
                .claim("correo", "a@b.cl").claim("rol", "ADMINISTRADOR").claim("prop", "interno")
                .audience().add("nutrivida-usuarios").and()
                .expiration(Date.from(Instant.now().plusSeconds(300)))
                .signWith(usuarios.getPrivate(), Jwts.SIG.RS256).compact();

        assertThat(clinico().validar(audienciaIncorrecta)).isEmpty();
        assertThat(clinico().validar(propositoIncorrecto)).isEmpty();
    }

    @Test
    void rechazaUnTokenDeUsuarioFirmadoConLaClaveCorrectaPeroConRolDeServicioInterno() {
        String token = Jwts.builder()
                .id("1").issuer("nutrivida").subject("u1")
                .claim("correo", "a@b.cl").claim("rol", "SERVICIO_INTERNO").claim("prop", "usuario")
                .audience().add("nutrivida-usuarios").and()
                .expiration(Date.from(Instant.now().plusSeconds(300)))
                .signWith(usuarios.getPrivate(), Jwts.SIG.RS256).compact();

        assertThat(clinico().validar(token)).isEmpty();
    }

    @Test
    void rechazaUnTokenDeUsuarioExpirado() {
        String token = autenticacion().generar("u1", "ana@correo.cl", Rol.PACIENTE, Duration.ofSeconds(-30));

        assertThat(clinico().validar(token)).isEmpty();
    }

    @Test
    void aceptaUnTokenInternoDirigidoAlServicioReceptorConSusPermisos() {
        String token = clinico().generarInterno(PermisosInternos.SERVICIO_AUTENTICACION,
                PermisosInternos.REVOCACIONES_CONSULTAR);

        TokenInterno interno = autenticacion().validarInterno(token).orElseThrow();

        assertThat(interno.emisor()).isEqualTo(PermisosInternos.SERVICIO_CLINICO);
        assertThat(interno.permisos()).containsExactly(PermisosInternos.REVOCACIONES_CONSULTAR);
    }

    @Test
    void unTokenInternoNuncaEsUnTokenDeUsuario() {
        String token = clinico().generarInterno(PermisosInternos.SERVICIO_AUTENTICACION,
                PermisosInternos.REVOCACIONES_CONSULTAR);

        assertThat(autenticacion().validar(token)).isEmpty();
    }

    @Test
    void unTokenDeUsuarioNuncaEsUnTokenInterno() {
        String token = autenticacion().generar("u1", "ana@correo.cl", Rol.ADMINISTRADOR);

        assertThat(clinico().validarInterno(token)).isEmpty();
    }

    @Test
    void rechazaUnTokenInternoDirigidoAOtroServicio() {
        String token = clinico().generarInterno(PermisosInternos.SERVICIO_AGENDA,
                PermisosInternos.AUDITORIAS_CONSULTAR);

        assertThat(autenticacion().validarInterno(token)).isEmpty();
        assertThat(agenda().validarInterno(token)).isNotEmpty();
    }

    @Test
    void ignoraLosPermisosQueElEmisorNoTieneConcedidos() {
        String token = agenda().generarInterno(PermisosInternos.SERVICIO_AUTENTICACION,
                List.of(PermisosInternos.REVOCACIONES_CONSULTAR, PermisosInternos.PACIENTES_CREAR));

        TokenInterno interno = autenticacion().validarInterno(token).orElseThrow();

        assertThat(interno.permisos()).isEqualTo(Set.of(PermisosInternos.REVOCACIONES_CONSULTAR));
    }

    @Test
    void rechazaUnTokenInternoSinNingunPermisoConcedido() {
        String token = agenda().generarInterno(PermisosInternos.SERVICIO_AUTENTICACION,
                PermisosInternos.PACIENTES_CREAR);

        assertThat(autenticacion().validarInterno(token)).isEmpty();
    }

    @Test
    void rechazaUnTokenInternoFirmadoPorUnServicioNoRegistrado() {
        PropiedadesTokens intruso = new PropiedadesTokens("RS256", PermisosInternos.SERVICIO_CLINICO, null,
                null, List.of(pemPublica(usuarios)), pemPrivada(internaIntrusa), publicasInternas(), null, 0);
        String token = new ServicioTokens(
                new PropiedadesSeguridad(null, 15, "nutrivida", List.of(), List.of(), List.of()), intruso)
                .generarInterno(PermisosInternos.SERVICIO_AUTENTICACION, PermisosInternos.REVOCACIONES_CONSULTAR);

        assertThat(autenticacion().validarInterno(token)).isEmpty();
    }

    @Test
    void rechazaUnServicioQueSeHacePasarPorOtro() {
        PropiedadesTokens suplantador = new PropiedadesTokens("RS256", PermisosInternos.SERVICIO_AUTENTICACION, null,
                null, List.of(pemPublica(usuarios)), pemPrivada(internaAgenda), publicasInternas(), null, 0);
        String token = new ServicioTokens(
                new PropiedadesSeguridad(null, 15, "nutrivida", List.of(), List.of(), List.of()), suplantador)
                .generarInterno(PermisosInternos.SERVICIO_CLINICO, PermisosInternos.PACIENTES_CREAR);

        assertThat(clinico().validarInterno(token)).isEmpty();
    }

    @Test
    void rechazaUnTokenInternoConVigenciaExcesiva() {
        String token = Jwts.builder()
                .header().keyId(kidInterno(PermisosInternos.SERVICIO_CLINICO, internaClinico)).and()
                .id("1").issuer(PermisosInternos.SERVICIO_CLINICO).subject(PermisosInternos.SERVICIO_CLINICO)
                .audience().add(PermisosInternos.SERVICIO_AUTENTICACION).and()
                .claim("prop", "interno").claim("permisos", List.of(PermisosInternos.REVOCACIONES_CONSULTAR))
                .issuedAt(new Date()).expiration(Date.from(Instant.now().plus(Duration.ofHours(8))))
                .signWith(internaClinico.getPrivate(), Jwts.SIG.RS256).compact();

        assertThat(autenticacion().validarInterno(token)).isEmpty();
    }

    @Test
    void rechazaUnTokenInternoExpirado() {
        String token = Jwts.builder()
                .header().keyId(kidInterno(PermisosInternos.SERVICIO_CLINICO, internaClinico)).and()
                .id("1").issuer(PermisosInternos.SERVICIO_CLINICO).subject(PermisosInternos.SERVICIO_CLINICO)
                .audience().add(PermisosInternos.SERVICIO_AUTENTICACION).and()
                .claim("prop", "interno").claim("permisos", List.of(PermisosInternos.REVOCACIONES_CONSULTAR))
                .issuedAt(Date.from(Instant.now().minusSeconds(300))).expiration(Date.from(Instant.now().minusSeconds(240)))
                .signWith(internaClinico.getPrivate(), Jwts.SIG.RS256).compact();

        assertThat(autenticacion().validarInterno(token)).isEmpty();
    }

    @Test
    void elModoSimetricoConservaElComportamientoAnterior() {
        ServicioTokens simetrico = new ServicioTokens(
                new PropiedadesSeguridad(SECRETO_SIMETRICO, 15, "nutrivida", List.of(), List.of(), List.of()));
        String token = simetrico.generar("u1", "ana@correo.cl", Rol.SERVICIO_INTERNO, Duration.ofMinutes(1));

        assertThat(simetrico.validar(token)).isNotEmpty();
        assertThat(simetrico.validarInterno(token)).isEmpty();
    }

    @Test
    void rechazaUnModoDeFirmaDesconocido() {
        assertThatThrownBy(() -> new PropiedadesTokens("NONE", null, null, null, null, null, null, null, 0))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void noArrancaEnModoAsimetricoSinClavePublicaDeUsuarios() {
        PropiedadesTokens sinClaves = new PropiedadesTokens("RS256", "servicio-clinico", null, null, null, null,
                Map.of(), null, 0);

        assertThatThrownBy(() -> new ServicioTokens(
                new PropiedadesSeguridad(null, 15, "nutrivida", List.of(), List.of(), List.of()), sinClaves))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void noArrancaConUnaClaveIlegible() {
        PropiedadesTokens ilegible = new PropiedadesTokens("RS256", "servicio-clinico", null, null,
                List.of("-----BEGIN PUBLIC KEY-----\nAAAA\n-----END PUBLIC KEY-----"), null, Map.of(), null, 0);

        assertThatThrownBy(() -> new ServicioTokens(
                new PropiedadesSeguridad(null, 15, "nutrivida", List.of(), List.of(), List.of()), ilegible))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageNotContaining("AAAA");
    }

    private static ServicioTokens clinicoConVigencia(long segundos) {
        PropiedadesTokens propiedades = new PropiedadesTokens("RS256", PermisosInternos.SERVICIO_CLINICO, null, null,
                List.of(pemPublica(usuarios)), pemPrivada(internaClinico), publicasInternas(), null, segundos);
        return new ServicioTokens(
                new PropiedadesSeguridad(null, 15, "nutrivida", List.of(), List.of(), List.of()), propiedades);
    }

    @Test
    void reutilizaElTokenInternoMientrasLeQuedaVigenciaSuficiente() {
        ServicioTokens clinico = clinico();

        String primero = clinico.generarInterno(PermisosInternos.SERVICIO_AUTENTICACION, PermisosInternos.REVOCACIONES_CONSULTAR);
        String segundo = clinico.generarInterno(PermisosInternos.SERVICIO_AUTENTICACION, PermisosInternos.REVOCACIONES_CONSULTAR);
        String otroDestino = clinico.generarInterno(PermisosInternos.SERVICIO_AGENDA, PermisosInternos.AUDITORIAS_CONSULTAR);

        assertThat(segundo).isEqualTo(primero);
        assertThat(otroDestino).isNotEqualTo(primero);
        assertThat(autenticacion().validarInterno(segundo)).isNotEmpty();
    }

    @Test
    void noReutilizaUnTokenInternoQueEstaPorVencer() {
        ServicioTokens clinico = clinicoConVigencia(5);

        String primero = clinico.generarInterno(PermisosInternos.SERVICIO_AUTENTICACION, PermisosInternos.REVOCACIONES_CONSULTAR);
        String segundo = clinico.generarInterno(PermisosInternos.SERVICIO_AUTENTICACION, PermisosInternos.REVOCACIONES_CONSULTAR);

        assertThat(segundo).isNotEqualTo(primero);
    }

    private static String kidInterno(String servicio, KeyPair par) {
        try {
            byte[] resumen = java.security.MessageDigest.getInstance("SHA-256").digest(par.getPublic().getEncoded());
            return servicio + ":" + Base64.getUrlEncoder().withoutPadding().encodeToString(resumen).substring(0, 16);
        } catch (java.security.GeneralSecurityException excepcion) {
            throw new IllegalStateException(excepcion);
        }
    }
}

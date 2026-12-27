package cl.nutrivida.comun.seguridad;

import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ServicioTokensPruebas {

    private static final String SECRETO = "secreto-solo-para-pruebas-automatizadas-0123456789";

    private ServicioTokens crearServicio(String secreto, String emisor) {
        return new ServicioTokens(new PropiedadesSeguridad(secreto, 30, emisor, List.of(), List.of(), List.of()));
    }

    @Test
    void generaYValidaUnTokenConSusDatos() {
        ServicioTokens servicio = crearServicio(SECRETO, "nutrivida");
        String token = servicio.generar("u1", "ana@correo.cl", Rol.NUTRICIONISTA);

        UsuarioAutenticado usuario = servicio.validar(token).orElseThrow();

        assertThat(usuario.usuarioId()).isEqualTo("u1");
        assertThat(usuario.correo()).isEqualTo("ana@correo.cl");
        assertThat(usuario.rol()).isEqualTo(Rol.NUTRICIONISTA);
        assertThat(usuario.identificadorToken()).isNotBlank();
    }

    @Test
    void rechazaUnTokenExpirado() {
        ServicioTokens servicio = crearServicio(SECRETO, "nutrivida");
        String token = servicio.generar("u1", "ana@correo.cl", Rol.PACIENTE, Duration.ofSeconds(-5));

        assertThat(servicio.validar(token)).isEmpty();
    }

    @Test
    void rechazaUnTokenFirmadoConOtroSecreto() {
        String tokenAjeno = crearServicio("otro-secreto-distinto-para-pruebas-9876543210", "nutrivida")
                .generar("u1", "ana@correo.cl", Rol.ADMINISTRADOR);

        assertThat(crearServicio(SECRETO, "nutrivida").validar(tokenAjeno)).isEmpty();
    }

    @Test
    void rechazaUnTokenDeOtroEmisor() {
        String token = crearServicio(SECRETO, "otro-emisor").generar("u1", "ana@correo.cl", Rol.PACIENTE);

        assertThat(crearServicio(SECRETO, "nutrivida").validar(token)).isEmpty();
    }

    @Test
    void rechazaTextoQueNoEsUnToken() {
        assertThat(crearServicio(SECRETO, "nutrivida").validar("no-es-un-token")).isEmpty();
    }

    @Test
    void exigeUnSecretoDeLongitudSuficiente() {
        assertThatThrownBy(() -> crearServicio("corto", "nutrivida")).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void elInstanteDeEmisionConservaLaPrecisionDeMilisegundos() {
        ServicioTokens servicio = crearServicio(SECRETO, "nutrivida");
        Instant antes = Instant.now();
        String token = servicio.generar("u1", "ana@correo.cl", Rol.PACIENTE);
        Instant despues = Instant.now();

        Instant emitido = servicio.validar(token).orElseThrow().emitidoEn();

        assertThat(emitido).isBetween(antes.minusMillis(1), despues.plusMillis(1));
    }

    @Test
    void unTokenSinElReclamoDeMilisegundosUsaLaEmisionEnSegundos() {
        ServicioTokens servicio = crearServicio(SECRETO, "nutrivida");
        Instant ahora = Instant.now();
        String token = Jwts.builder().id("t1").issuer("nutrivida").subject("u1").claim("correo", "ana@correo.cl")
                .claim("rol", "PACIENTE").issuedAt(Date.from(ahora)).expiration(Date.from(ahora.plusSeconds(60)))
                .signWith(Keys.hmacShaKeyFor(SECRETO.getBytes(StandardCharsets.UTF_8))).compact();

        assertThat(servicio.validar(token).orElseThrow().emitidoEn()).isEqualTo(ahora.truncatedTo(java.time.temporal.ChronoUnit.SECONDS));
    }
}

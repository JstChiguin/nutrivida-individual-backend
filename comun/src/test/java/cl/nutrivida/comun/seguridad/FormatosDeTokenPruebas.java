package cl.nutrivida.comun.seguridad;

import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.MalformedJwtException;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.util.Base64;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class FormatosDeTokenPruebas {

    private static final String SECRETO = "secreto-solo-para-pruebas-automatizadas-0123456789";
    private static final String CARGA = "a".repeat(2000);

    private static KeyPair par;

    @BeforeAll
    static void generarClaveDeLaboratorio() throws Exception {
        KeyPairGenerator generador = KeyPairGenerator.getInstance("RSA");
        generador.initialize(2048);
        par = generador.generateKeyPair();
    }

    private static ServicioTokens servicio() {
        return new ServicioTokens(new PropiedadesSeguridad(SECRETO, 15, "nutrivida", List.of(), List.of(), List.of()));
    }

    private static String cifradoConClavePublica() {
        return Jwts.builder().issuer("nutrivida").subject(CARGA).compressWith(Jwts.ZIP.DEF)
                .encryptWith(par.getPublic(), Jwts.KEY.RSA_OAEP_256, Jwts.ENC.A256GCM).compact();
    }

    private static String cifradoDirecto() {
        SecretKey clave = new SecretKeySpec(SECRETO.substring(0, 32).getBytes(StandardCharsets.UTF_8), "AES");
        return Jwts.builder().issuer("nutrivida").subject(CARGA).compressWith(Jwts.ZIP.GZIP)
                .encryptWith(clave, Jwts.ENC.A256GCM).compact();
    }

    private static String codificar(String texto) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(texto.getBytes(StandardCharsets.UTF_8));
    }

    @Test
    void rechazaTokensCifradosYComprimidos() {
        assertThat(cifradoConClavePublica().split("\\.", -1)).hasSize(5);
        assertThat(servicio().validar(cifradoConClavePublica())).isEmpty();
        assertThat(servicio().validar(cifradoDirecto())).isEmpty();
    }

    @Test
    void rechazaTokensSinFirmaYDemasiadoLargos() {
        String sinFirma = codificar("{\"alg\":\"none\"}") + "." + codificar("{\"iss\":\"nutrivida\"}") + ".";
        assertThat(servicio().validar(sinFirma)).isEmpty();
        assertThat(servicio().validar("a." + "b".repeat(FormatoToken.LONGITUD_MAXIMA) + ".c")).isEmpty();
    }

    @Test
    void elControlPrevioDetieneLosFormatosNoAdmitidosAntesDeAnalizarlos() {
        assertThatThrownBy(() -> FormatoToken.exigirFirmado(cifradoConClavePublica())).isInstanceOf(MalformedJwtException.class);
        assertThatThrownBy(() -> FormatoToken.exigirFirmado(null)).isInstanceOf(MalformedJwtException.class);
        assertThat(FormatoToken.exigirFirmado("a.b.c")).isEqualTo("a.b.c");
    }

    @Test
    void laBibliotecaSinClaveDeDescifradoNoAbreUnTokenCifrado() {
        var analizador = Jwts.parser().verifyWith(par.getPublic()).build();

        assertThatThrownBy(() -> analizador.parse(cifradoConClavePublica())).isInstanceOf(JwtException.class);
    }

    @Test
    void sigueAdmitiendoUnTokenFirmadoPropio() {
        ServicioTokens servicio = servicio();

        assertThat(servicio.validar(servicio.generar("u1", "ana@correo.cl", Rol.PACIENTE))).isPresent();
    }
}

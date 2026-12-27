package cl.nutrivida.comun.seguridad;

import cl.nutrivida.comun.demostracion.ContextoInquilino;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jws;
import io.jsonwebtoken.JwsHeader;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.LocatorAdapter;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.security.Key;
import java.security.PrivateKey;
import java.security.PublicKey;
import java.time.Duration;
import java.time.Instant;
import java.util.Collection;
import java.util.Date;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

@Component
public class ServicioTokens {

    private static final int LONGITUD_MINIMA_SECRETO = 32;
    private static final String RECLAMO_CORREO = "correo";
    private static final String RECLAMO_ROL = "rol";
    private static final String RECLAMO_EMITIDO_MS = "emitidoMs";
    private static final String RECLAMO_PROPOSITO = "prop";
    private static final String RECLAMO_INQUILINO = "inq";
    private static final String RECLAMO_ENTORNO = "ent";
    private static final String PROPOSITO_USUARIO = "usuario";
    private static final Duration VIGENCIA_INTERNA_SIMETRICA = Duration.ofMinutes(1);
    private static final String CORREO_INTERNO = "interno@nutrivida.local";

    private final SecretKey clave;
    private final PropiedadesSeguridad propiedades;
    private final PropiedadesTokens propiedadesTokens;
    private final PrivateKey clavePrivadaUsuarios;
    private final String identificadorClaveUsuarios;
    private final Map<String, PublicKey> clavesPublicasUsuarios = new HashMap<>();
    private final TokensInternosAsimetricos tokensInternos;

    public ServicioTokens(PropiedadesSeguridad propiedades) {
        this(propiedades, PropiedadesTokens.simetricas());
    }

    @Autowired
    public ServicioTokens(PropiedadesSeguridad propiedades, PropiedadesTokens propiedadesTokens) {
        this.propiedades = propiedades;
        this.propiedadesTokens = propiedadesTokens;
        if (propiedadesTokens.esAsimetrico()) {
            this.clave = null;
            this.tokensInternos = new TokensInternosAsimetricos(propiedadesTokens);
            if (propiedadesTokens.clavePrivadaUsuarios().isBlank()) {
                this.clavePrivadaUsuarios = null;
                this.identificadorClaveUsuarios = null;
            } else {
                this.clavePrivadaUsuarios = AlmacenClavesPem.leerPrivada(propiedadesTokens.clavePrivadaUsuarios());
                this.identificadorClaveUsuarios = identificadorUsuarios(AlmacenClavesPem.derivarPublica(clavePrivadaUsuarios));
            }
            propiedadesTokens.clavesPublicasUsuarios().forEach(referencia -> {
                PublicKey publica = AlmacenClavesPem.leerPublica(referencia);
                clavesPublicasUsuarios.put(identificadorUsuarios(publica), publica);
            });
            if (clavesPublicasUsuarios.isEmpty() && clavePrivadaUsuarios != null) {
                PublicKey derivada = AlmacenClavesPem.derivarPublica(clavePrivadaUsuarios);
                clavesPublicasUsuarios.put(identificadorUsuarios(derivada), derivada);
            }
            if (clavesPublicasUsuarios.isEmpty()) {
                throw new IllegalStateException("Falta la clave pública para verificar los tokens de usuario");
            }
        } else {
            if (propiedades.secretoJwt() == null || propiedades.secretoJwt().length() < LONGITUD_MINIMA_SECRETO) {
                throw new IllegalStateException(
                        "NUTRIVIDA_JWT_SECRETO debe tener al menos " + LONGITUD_MINIMA_SECRETO + " caracteres");
            }
            this.clave = Keys.hmacShaKeyFor(propiedades.secretoJwt().getBytes(StandardCharsets.UTF_8));
            this.tokensInternos = null;
            this.clavePrivadaUsuarios = null;
            this.identificadorClaveUsuarios = null;
        }
    }

    public boolean esAsimetrico() {
        return propiedadesTokens.esAsimetrico();
    }

    public String generar(String usuarioId, String correo, Rol rol) {
        return generar(usuarioId, correo, rol, Duration.ofMinutes(propiedades.expiracionMinutos()));
    }

    public String generar(String usuarioId, String correo, Rol rol, Duration vigencia) {
        return generar(usuarioId, correo, rol, vigencia, null, null);
    }

    public String generar(String usuarioId, String correo, Rol rol, Duration vigencia, String inquilino, String entorno) {
        Instant ahora = Instant.now();
        return generar(usuarioId, correo, rol, ahora, ahora.plus(vigencia), inquilino, entorno);
    }

    public String generarHasta(String usuarioId, String correo, Rol rol, Instant expiracion, String inquilino, String entorno) {
        return generar(usuarioId, correo, rol, Instant.now(), expiracion, inquilino, entorno);
    }

    private String generar(String usuarioId, String correo, Rol rol, Instant ahora, Instant expiracion, String inquilino,
                           String entorno) {
        if (inquilino != null && (!esAsimetrico() || !ContextoInquilino.esValido(inquilino) || entorno == null)) {
            throw new IllegalArgumentException("Un token de entorno exige RS256, un entorno válido y su identificador");
        }
        var constructor = Jwts.builder()
                .id(UUID.randomUUID().toString())
                .issuer(propiedades.emisor())
                .subject(usuarioId)
                .claim(RECLAMO_CORREO, correo)
                .claim(RECLAMO_ROL, rol.name())
                .claim(RECLAMO_EMITIDO_MS, ahora.toEpochMilli())
                .issuedAt(Date.from(ahora))
                .expiration(Date.from(expiracion));
        if (inquilino != null) {
            constructor.claim(RECLAMO_INQUILINO, inquilino).claim(RECLAMO_ENTORNO, entorno);
        }
        if (!esAsimetrico()) {
            return constructor.signWith(clave).compact();
        }
        if (clavePrivadaUsuarios == null) {
            throw new IllegalStateException("Este servicio no puede emitir tokens de usuario");
        }
        if (rol == Rol.SERVICIO_INTERNO) {
            throw new IllegalArgumentException("Un token de usuario no puede tener el rol de servicio interno");
        }
        return constructor
                .header().keyId(identificadorClaveUsuarios).and()
                .audience().add(propiedadesTokens.audienciaUsuarios()).and()
                .claim(RECLAMO_PROPOSITO, PROPOSITO_USUARIO)
                .signWith(clavePrivadaUsuarios, Jwts.SIG.RS256)
                .compact();
    }

    public String generarInterno(String destino, String permiso) {
        return generarInterno(destino, java.util.List.of(permiso));
    }

    public String generarInterno(String destino, Collection<String> permisos) {
        if (esAsimetrico()) {
            return tokensInternos.generar(destino, permisos);
        }
        return generar(propiedadesTokens.servicio().isBlank() ? "servicio-interno" : propiedadesTokens.servicio(),
                CORREO_INTERNO, Rol.SERVICIO_INTERNO, VIGENCIA_INTERNA_SIMETRICA);
    }

    public Optional<UsuarioAutenticado> validar(String token) {
        try {
            Claims reclamos = analizar(token).getPayload();
            Rol rol = Rol.valueOf(reclamos.get(RECLAMO_ROL, String.class));
            if (esAsimetrico() && rol == Rol.SERVICIO_INTERNO) {
                return Optional.empty();
            }
            String inquilino = reclamos.get(RECLAMO_INQUILINO, String.class);
            String entorno = reclamos.get(RECLAMO_ENTORNO, String.class);
            if (inquilino != null && (!ContextoInquilino.esValido(inquilino) || entorno == null)) {
                return Optional.empty();
            }
            return Optional.of(new UsuarioAutenticado(
                    reclamos.getSubject(), reclamos.get(RECLAMO_CORREO, String.class), rol, reclamos.getId(),
                    instanteDeEmision(reclamos), inquilino, entorno));
        } catch (JwtException | IllegalArgumentException excepcion) {
            return Optional.empty();
        }
    }

    public Optional<TokenInterno> validarInterno(String token) {
        return esAsimetrico() ? tokensInternos.validar(token) : Optional.empty();
    }

    private Jws<Claims> analizar(String token) {
        if (!esAsimetrico()) {
            return Jwts.parser()
                    .verifyWith(clave)
                    .requireIssuer(propiedades.emisor())
                    .build()
                    .parseSignedClaims(FormatoToken.exigirFirmado(token));
        }
        return Jwts.parser()
                .sig().clear().add(Jwts.SIG.RS256).and()
                .keyLocator(new LocatorAdapter<Key>() {
                    @Override
                    protected Key locate(JwsHeader encabezado) {
                        return clavesPublicasUsuarios.get(encabezado.getKeyId());
                    }
                })
                .requireIssuer(propiedades.emisor())
                .requireAudience(propiedadesTokens.audienciaUsuarios())
                .require(RECLAMO_PROPOSITO, PROPOSITO_USUARIO)
                .build()
                .parseSignedClaims(FormatoToken.exigirFirmado(token));
    }

    private static String identificadorUsuarios(PublicKey publica) {
        return "usuarios:" + AlmacenClavesPem.huella(publica);
    }

    private static Instant instanteDeEmision(Claims reclamos) {
        Number milisegundos = reclamos.get(RECLAMO_EMITIDO_MS, Number.class);
        return milisegundos == null ? reclamos.getIssuedAt().toInstant() : Instant.ofEpochMilli(milisegundos.longValue());
    }

    public Instant obtenerExpiracion(String token) {
        return analizar(token).getPayload().getExpiration().toInstant();
    }

    public long getExpiracionSegundos() {
        return Duration.ofMinutes(propiedades.expiracionMinutos()).toSeconds();
    }
}

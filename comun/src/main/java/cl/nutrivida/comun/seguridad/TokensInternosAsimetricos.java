package cl.nutrivida.comun.seguridad;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jws;
import io.jsonwebtoken.JwsHeader;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.LocatorAdapter;

import cl.nutrivida.comun.demostracion.ContextoInquilino;

import java.security.Key;
import java.security.PrivateKey;
import java.security.PublicKey;
import java.time.Duration;
import java.time.Instant;
import java.util.Collection;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

final class TokensInternosAsimetricos {

    private static final String RECLAMO_PROPOSITO = "prop";
    private static final String PROPOSITO_INTERNO = "interno";
    private static final String RECLAMO_PERMISOS = "permisos";
    private static final String RECLAMO_INQUILINO = "inq";
    private static final long VIGENCIA_MAXIMA_SEGUNDOS = 120;
    private static final long DESFASE_RELOJ_SEGUNDOS = 5;
    private static final Duration MARGEN_REUTILIZACION = Duration.ofSeconds(10);

    private final String servicio;
    private final long vigenciaSegundos;
    private final PrivateKey clavePrivada;
    private final String identificadorClave;
    private final Map<String, PublicKey> clavesPublicas = new HashMap<>();
    private final Map<String, Set<String>> permisosPorEmisor = new HashMap<>();
    private final Map<String, TokenEmitido> emitidos = new ConcurrentHashMap<>();

    private record TokenEmitido(String token, Instant vence) {
    }

    TokensInternosAsimetricos(PropiedadesTokens propiedades) {
        this.servicio = propiedades.servicio();
        this.vigenciaSegundos = propiedades.vigenciaInternaSegundos();
        if (propiedades.clavePrivadaInterna().isBlank()) {
            this.clavePrivada = null;
            this.identificadorClave = null;
        } else {
            this.clavePrivada = AlmacenClavesPem.leerPrivada(propiedades.clavePrivadaInterna());
            this.identificadorClave = identificador(servicio, AlmacenClavesPem.derivarPublica(clavePrivada));
        }
        propiedades.clavesPublicasInternas().forEach((emisor, referencia) -> {
            if (referencia != null && !referencia.isBlank()) {
                PublicKey publica = AlmacenClavesPem.leerPublica(referencia);
                clavesPublicas.put(identificador(emisor, publica), publica);
            }
        });
        propiedades.permisosPorEmisor().forEach((emisor, permisos) -> permisosPorEmisor.put(emisor, Set.copyOf(permisos)));
    }

    String generar(String destino, Collection<String> permisos) {
        if (clavePrivada == null || servicio.isBlank()) {
            throw new IllegalStateException("Este servicio no tiene identidad interna configurada");
        }
        String inquilino = ContextoInquilino.actual().orElse(null);
        String clave = destino + "|" + (inquilino == null ? "" : inquilino) + "|"
                + permisos.stream().sorted().collect(Collectors.joining(","));
        Instant ahora = Instant.now();
        TokenEmitido vigente = emitidos.get(clave);
        if (vigente != null && vigente.vence().isAfter(ahora.plus(MARGEN_REUTILIZACION))) {
            return vigente.token();
        }
        String token = firmar(destino, permisos, ahora, inquilino);
        emitidos.put(clave, new TokenEmitido(token, ahora.plusSeconds(vigenciaSegundos)));
        return token;
    }

    private String firmar(String destino, Collection<String> permisos, Instant ahora, String inquilino) {
        var constructor = Jwts.builder()
                .header().keyId(identificadorClave).and()
                .id(UUID.randomUUID().toString())
                .issuer(servicio)
                .subject(servicio)
                .audience().add(destino).and()
                .claim(RECLAMO_PROPOSITO, PROPOSITO_INTERNO)
                .claim(RECLAMO_PERMISOS, List.copyOf(permisos))
                .issuedAt(Date.from(ahora))
                .expiration(Date.from(ahora.plus(Duration.ofSeconds(vigenciaSegundos))));
        if (inquilino != null) {
            constructor.claim(RECLAMO_INQUILINO, inquilino);
        }
        return constructor.signWith(clavePrivada, Jwts.SIG.RS256).compact();
    }

    Optional<TokenInterno> validar(String token) {
        if (clavesPublicas.isEmpty() || servicio.isBlank()) {
            return Optional.empty();
        }
        try {
            Jws<Claims> firmado = Jwts.parser()
                    .sig().clear().add(Jwts.SIG.RS256).and()
                    .keyLocator(new LocatorAdapter<Key>() {
                        @Override
                        protected Key locate(JwsHeader encabezado) {
                            return clavesPublicas.get(encabezado.getKeyId());
                        }
                    })
                    .requireAudience(servicio)
                    .require(RECLAMO_PROPOSITO, PROPOSITO_INTERNO)
                    .clockSkewSeconds(DESFASE_RELOJ_SEGUNDOS)
                    .build()
                    .parseSignedClaims(FormatoToken.exigirFirmado(token));
            return construir(firmado);
        } catch (JwtException | IllegalArgumentException excepcion) {
            return Optional.empty();
        }
    }

    private Optional<TokenInterno> construir(Jws<Claims> firmado) {
        Claims reclamos = firmado.getPayload();
        String emisor = reclamos.getIssuer();
        String identificadorClaveUsada = firmado.getHeader().getKeyId();
        boolean claveDelEmisor = emisor != null && identificadorClaveUsada != null
                && identificadorClaveUsada.startsWith(emisor + ":");
        boolean sinTiempos = reclamos.getIssuedAt() == null || reclamos.getExpiration() == null;
        if (!claveDelEmisor || sinTiempos || reclamos.getId() == null || reclamos.getId().isBlank()) {
            return Optional.empty();
        }
        long vigencia = Duration.between(reclamos.getIssuedAt().toInstant(), reclamos.getExpiration().toInstant()).toSeconds();
        if (vigencia <= 0 || vigencia > VIGENCIA_MAXIMA_SEGUNDOS) {
            return Optional.empty();
        }
        Set<String> permitidos = permisosPorEmisor.getOrDefault(emisor, Set.of());
        Set<String> concedidos = new HashSet<>();
        Object solicitados = reclamos.get(RECLAMO_PERMISOS);
        if (solicitados instanceof Collection<?> coleccion) {
            for (Object permiso : coleccion) {
                if (permiso instanceof String texto && permitidos.contains(texto)) {
                    concedidos.add(texto);
                }
            }
        }
        if (concedidos.isEmpty()) {
            return Optional.empty();
        }
        String inquilino = reclamos.get(RECLAMO_INQUILINO, String.class);
        if (inquilino != null && !ContextoInquilino.esValido(inquilino)) {
            return Optional.empty();
        }
        return Optional.of(new TokenInterno(emisor, Set.copyOf(concedidos), reclamos.getId(), inquilino));
    }

    private static String identificador(String servicio, PublicKey clave) {
        return servicio + ":" + AlmacenClavesPem.huella(clave);
    }
}

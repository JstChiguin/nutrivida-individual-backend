package cl.nutrivida.comun.seguridad;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.List;
import java.util.Map;

@ConfigurationProperties(prefix = "nutrivida.tokens")
public record PropiedadesTokens(
        String modo,
        String servicio,
        String audienciaUsuarios,
        String clavePrivadaUsuarios,
        List<String> clavesPublicasUsuarios,
        String clavePrivadaInterna,
        Map<String, String> clavesPublicasInternas,
        Map<String, List<String>> permisosPorEmisor,
        long vigenciaInternaSegundos) {

    public static final String MODO_SIMETRICO = "HS256";
    public static final String MODO_ASIMETRICO = "RS256";

    public PropiedadesTokens {
        modo = modo == null || modo.isBlank() ? MODO_SIMETRICO : modo.trim().toUpperCase();
        if (!modo.equals(MODO_SIMETRICO) && !modo.equals(MODO_ASIMETRICO)) {
            throw new IllegalStateException("nutrivida.tokens.modo debe ser HS256 o RS256");
        }
        servicio = servicio == null ? "" : servicio.trim();
        audienciaUsuarios = audienciaUsuarios == null || audienciaUsuarios.isBlank() ? "nutrivida-usuarios" : audienciaUsuarios;
        clavePrivadaUsuarios = clavePrivadaUsuarios == null ? "" : clavePrivadaUsuarios.trim();
        clavesPublicasUsuarios = clavesPublicasUsuarios == null ? List.of()
                : clavesPublicasUsuarios.stream().filter(valor -> valor != null && !valor.isBlank()).toList();
        clavePrivadaInterna = clavePrivadaInterna == null ? "" : clavePrivadaInterna.trim();
        clavesPublicasInternas = clavesPublicasInternas == null ? Map.of() : clavesPublicasInternas;
        permisosPorEmisor = permisosPorEmisor == null || permisosPorEmisor.isEmpty()
                ? PermisosInternos.EMISORES_PREDETERMINADOS : permisosPorEmisor;
        vigenciaInternaSegundos = vigenciaInternaSegundos <= 0 ? 60 : Math.min(vigenciaInternaSegundos, 120);
    }

    public static PropiedadesTokens simetricas() {
        return new PropiedadesTokens(null, null, null, null, null, null, null, null, 0);
    }

    public boolean esAsimetrico() {
        return MODO_ASIMETRICO.equals(modo);
    }
}

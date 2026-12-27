package cl.nutrivida.comun.seguridad;

import java.util.List;
import java.util.Map;
import java.util.Set;

public final class PermisosInternos {

    public static final String REVOCACIONES_CONSULTAR = "REVOCACIONES_CONSULTAR";
    public static final String AUDITORIAS_CONSULTAR = "AUDITORIAS_CONSULTAR";
    public static final String PACIENTES_CREAR = "PACIENTES_CREAR";
    public static final String AUTORIZACION_CONSULTAR = "AUTORIZACION_CONSULTAR";
    public static final String DEMOSTRACION_REINICIAR = "DEMOSTRACION_REINICIAR";

    public static final String SERVICIO_AUTENTICACION = "servicio-autenticacion";
    public static final String SERVICIO_CLINICO = "servicio-clinico";
    public static final String SERVICIO_AGENDA = "servicio-agenda";

    public static final String PREFIJO_AUTORIDAD = "PERMISO_";

    public static final Set<String> TODOS = Set.of(
            REVOCACIONES_CONSULTAR, AUDITORIAS_CONSULTAR, PACIENTES_CREAR, AUTORIZACION_CONSULTAR, DEMOSTRACION_REINICIAR);

    public static final Map<String, List<String>> EMISORES_PREDETERMINADOS = Map.of(
            SERVICIO_AUTENTICACION, List.of(PACIENTES_CREAR, DEMOSTRACION_REINICIAR),
            SERVICIO_AGENDA, List.of(REVOCACIONES_CONSULTAR, AUTORIZACION_CONSULTAR),
            SERVICIO_CLINICO, List.of(REVOCACIONES_CONSULTAR, AUDITORIAS_CONSULTAR));

    private PermisosInternos() {
    }
}

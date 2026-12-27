package cl.nutrivida.autenticacion.demostracion;

import cl.nutrivida.comun.seguridad.Rol;
import jakarta.validation.constraints.NotNull;

public record SolicitudSesionDemostracion(@NotNull Rol rol, String tokenVerificacion) {
}

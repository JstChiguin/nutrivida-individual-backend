package cl.nutrivida.autenticacion.demostracion;

import cl.nutrivida.comun.excepciones.ExcepcionNegocio;
import org.springframework.http.HttpStatus;

public class ErrorDemostracion extends ExcepcionNegocio {

    public ErrorDemostracion(HttpStatus estado, String codigo, String mensaje) {
        super(estado, codigo, mensaje);
    }

    public static ErrorDemostracion capacidadAgotada() {
        return new ErrorDemostracion(HttpStatus.SERVICE_UNAVAILABLE, "CAPACIDAD_DEMOSTRACION_AGOTADA",
                "La capacidad de la demostración está temporalmente agotada; intente de nuevo en unos minutos");
    }

    public static ErrorDemostracion verificacionRequerida() {
        return new ErrorDemostracion(HttpStatus.FORBIDDEN, "VERIFICACION_REQUERIDA",
                "Complete la verificación de seguridad para crear un entorno de demostración");
    }

    public static ErrorDemostracion noDisponible() {
        return new ErrorDemostracion(HttpStatus.SERVICE_UNAVAILABLE, "DEMOSTRACION_NO_DISPONIBLE",
                "No fue posible preparar el entorno de demostración; intente de nuevo en unos minutos");
    }
}

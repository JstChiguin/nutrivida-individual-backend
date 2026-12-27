package cl.nutrivida.autenticacion.configuracion;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

@ConfigurationProperties(prefix = "nutrivida.limite-acceso")
public record PropiedadesLimiteAcceso(
        Boolean habilitado,
        Integer intentosPorCuentaYOrigen,
        Integer intentosPorOrigen,
        Integer intentosPorCuenta,
        Integer ventanaMinutos) {

    public PropiedadesLimiteAcceso {
        habilitado = habilitado == null || habilitado;
        intentosPorCuentaYOrigen = positivo(intentosPorCuentaYOrigen, 5);
        intentosPorOrigen = positivo(intentosPorOrigen, 40);
        intentosPorCuenta = positivo(intentosPorCuenta, 40);
        ventanaMinutos = positivo(ventanaMinutos, 15);
    }

    public Duration ventana() {
        return Duration.ofMinutes(ventanaMinutos);
    }

    private static int positivo(Integer valor, int porDefecto) {
        return valor == null || valor <= 0 ? porDefecto : valor;
    }
}

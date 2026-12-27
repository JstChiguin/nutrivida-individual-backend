package cl.nutrivida.autenticacion.servicio;

import cl.nutrivida.autenticacion.repositorio.AlmacenCambiosContrasena;
import cl.nutrivida.autenticacion.repositorio.AlmacenIntentos;
import cl.nutrivida.autenticacion.repositorio.AlmacenRevocaciones;
import cl.nutrivida.autenticacion.repositorio.AlmacenSesiones;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Instant;

@Component
@ConditionalOnProperty(name = "nutrivida.demostracion.habilitada", havingValue = "false", matchIfMissing = true)
public class LimpiezaDatosTemporales {

    private static final Logger registro = LoggerFactory.getLogger(LimpiezaDatosTemporales.class);

    private final AlmacenSesiones almacenSesiones;
    private final AlmacenRevocaciones almacenRevocaciones;
    private final AlmacenCambiosContrasena almacenCambios;
    private final AlmacenIntentos almacenIntentos;
    private final Clock reloj;

    public LimpiezaDatosTemporales(AlmacenSesiones almacenSesiones, AlmacenRevocaciones almacenRevocaciones,
                                   AlmacenCambiosContrasena almacenCambios, AlmacenIntentos almacenIntentos,
                                   Clock reloj) {
        this.almacenSesiones = almacenSesiones;
        this.almacenRevocaciones = almacenRevocaciones;
        this.almacenCambios = almacenCambios;
        this.almacenIntentos = almacenIntentos;
        this.reloj = reloj;
    }

    @Scheduled(fixedDelayString = "${nutrivida.limpieza.intervalo-ms:900000}",
            initialDelayString = "${nutrivida.limpieza.intervalo-ms:900000}")
    public void eliminarExpirados() {
        Instant ahora = reloj.instant();
        int eliminados = almacenSesiones.eliminarExpiradas(ahora)
                + almacenRevocaciones.eliminarExpiradas(ahora)
                + almacenCambios.eliminarExpiradas(ahora)
                + almacenIntentos.eliminarExpiradas(ahora);
        if (eliminados > 0) {
            registro.info("Se eliminaron {} registros temporales vencidos", eliminados);
        }
    }
}

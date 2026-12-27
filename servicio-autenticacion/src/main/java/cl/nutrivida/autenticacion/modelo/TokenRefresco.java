package cl.nutrivida.autenticacion.modelo;

import java.time.Instant;

public record TokenRefresco(
        String huella,
        String usuarioId,
        String familia,
        Instant creadoEn,
        Instant usadoEn,
        boolean revocado,
        Instant sesionExpiraEn,
        String huellaCredencial) {
}

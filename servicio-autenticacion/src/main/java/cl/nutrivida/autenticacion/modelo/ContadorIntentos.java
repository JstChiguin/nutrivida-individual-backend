package cl.nutrivida.autenticacion.modelo;

import java.time.Instant;

public record ContadorIntentos(String id, int intentos, Instant inicio, Instant expiraEn) {
}

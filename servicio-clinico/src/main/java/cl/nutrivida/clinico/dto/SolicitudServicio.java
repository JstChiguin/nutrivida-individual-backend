package cl.nutrivida.clinico.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.util.List;

public record SolicitudServicio(
        @NotBlank @Size(min = 3, max = 100) String nombre,
        @NotBlank @Size(max = 500) String descripcion,
        @NotBlank @Size(max = 60) String categoria,
        @Min(15) @Max(180) int duracionMinutos,
        @Min(0) @Max(1000000) int precioReferencial,
        @Size(max = 600) String dirigidoA,
        @Size(max = 12) List<@NotBlank @Size(max = 160) String> incluye,
        @Size(max = 1000) String desarrollo,
        @Size(max = 600) String preparacion) {
}

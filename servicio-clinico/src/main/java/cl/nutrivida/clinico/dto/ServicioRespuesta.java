package cl.nutrivida.clinico.dto;

import cl.nutrivida.clinico.modelo.ServicioNutricional;

import java.util.List;

public record ServicioRespuesta(
        String id,
        String nombre,
        String descripcion,
        String categoria,
        int duracionMinutos,
        int precioReferencial,
        boolean activo,
        String dirigidoA,
        List<String> incluye,
        String desarrollo,
        String preparacion) {

    public static ServicioRespuesta desde(ServicioNutricional servicio) {
        return new ServicioRespuesta(servicio.id(), servicio.nombre(), servicio.descripcion(), servicio.categoria(),
                servicio.duracionMinutos(), servicio.precioReferencial(), servicio.activo(), servicio.dirigidoA(),
                servicio.incluye(), servicio.desarrollo(), servicio.preparacion());
    }
}

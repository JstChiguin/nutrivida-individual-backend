package cl.nutrivida.autenticacion.demostracion;

public record RespuestaEstadoDemostracion(boolean habilitada, int capacidad, int ocupados, int disponibles,
                                          int vigenciaMinutos) {
}

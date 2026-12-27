package cl.nutrivida.comun.demostracion;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("nutrivida.demostracion")
public record PropiedadesDemostracion(boolean habilitada, int entornos, int vigenciaMinutos,
                                      int solicitudesPorMinutoYEntorno, int creacionesPorOrigenYHora,
                                      int creacionesGlobalesPorHora, int longitudMaximaTexto,
                                      String correoAdministrador, String correoNutricionista, String correoPaciente) {

    public PropiedadesDemostracion {
        entornos = entornos <= 0 ? 8 : Math.min(entornos, ContextoInquilino.ENTORNOS_MAXIMOS);
        vigenciaMinutos = vigenciaMinutos <= 0 ? 30 : Math.min(vigenciaMinutos, 30);
        solicitudesPorMinutoYEntorno = solicitudesPorMinutoYEntorno <= 0 ? 240 : solicitudesPorMinutoYEntorno;
        creacionesPorOrigenYHora = creacionesPorOrigenYHora <= 0 ? 6 : creacionesPorOrigenYHora;
        creacionesGlobalesPorHora = creacionesGlobalesPorHora <= 0 ? 60 : creacionesGlobalesPorHora;
        longitudMaximaTexto = longitudMaximaTexto <= 0 ? 400 : longitudMaximaTexto;
        correoAdministrador = correoAdministrador == null || correoAdministrador.isBlank()
                ? "admin@nutrivida.demo" : correoAdministrador;
        correoNutricionista = correoNutricionista == null || correoNutricionista.isBlank()
                ? "daniela.morales@nutrivida.demo" : correoNutricionista;
        correoPaciente = correoPaciente == null || correoPaciente.isBlank()
                ? "valentina.rojas@nutrivida.demo" : correoPaciente;
    }
}

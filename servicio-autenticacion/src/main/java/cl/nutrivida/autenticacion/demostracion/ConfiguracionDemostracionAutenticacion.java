package cl.nutrivida.autenticacion.demostracion;

import cl.nutrivida.autenticacion.repositorio.RepositorioUsuarios;
import cl.nutrivida.comun.demostracion.AccesoPublico;
import cl.nutrivida.comun.demostracion.PropiedadesDemostracion;
import cl.nutrivida.comun.demostracion.ServicioReinicioEntorno;
import cl.nutrivida.comun.seguridad.ServicioTokens;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

import java.time.Clock;
import java.time.Duration;

@Configuration
@ConditionalOnProperty(name = "nutrivida.demostracion.habilitada", havingValue = "true")
public class ConfiguracionDemostracionAutenticacion {

    @Bean
    public RepositorioEntornosDemostracion repositorioEntornosDemostracion(AccesoPublico acceso) {
        return new RepositorioEntornosDemostracion(acceso.cliente());
    }

    @Bean
    public ClienteReinicioDemostracion clienteReinicioDemostracion(
            @Value("${nutrivida.servicios.clinico-url}") String urlClinico,
            @Value("${nutrivida.servicios.agenda-url}") String urlAgenda, ServicioTokens servicioTokens) {
        return new ClienteReinicioDemostracion(clienteConEspera(urlClinico), clienteConEspera(urlAgenda), servicioTokens);
    }

    @Bean
    public ServicioEntornosDemostracion servicioEntornosDemostracion(PropiedadesDemostracion propiedades,
                                                                     RepositorioEntornosDemostracion entornos,
                                                                     ServicioReinicioEntorno reinicioPropio,
                                                                     ClienteReinicioDemostracion reinicioRemoto,
                                                                     RepositorioUsuarios repositorioUsuarios,
                                                                     ServicioTokens servicioTokens, Clock reloj) {
        return new ServicioEntornosDemostracion(propiedades, entornos, reinicioPropio, reinicioRemoto,
                repositorioUsuarios, servicioTokens, reloj);
    }

    @Bean
    public VerificadorTurnstile verificadorTurnstile(
            @Value("${nutrivida.demostracion.turnstile.clave-secreta:}") String claveSecreta,
            @Value("${nutrivida.demostracion.turnstile.url-verificacion:https://challenges.cloudflare.com/turnstile/v0/siteverify}")
            String urlVerificacion,
            @Value("${nutrivida.seguridad.secreto-pasarela:}") String secretoPasarela) {
        if (!secretoPasarela.isBlank() && claveSecreta.isBlank()) {
            throw new IllegalStateException("Con la pasarela pública activa la modalidad demostrativa exige NUTRIVIDA_TURNSTILE_CLAVE_SECRETA");
        }
        SimpleClientHttpRequestFactory fabrica = new SimpleClientHttpRequestFactory();
        fabrica.setConnectTimeout(Duration.ofSeconds(5));
        fabrica.setReadTimeout(Duration.ofSeconds(8));
        return new VerificadorTurnstile(RestClient.builder().baseUrl(urlVerificacion).requestFactory(fabrica).build(), claveSecreta);
    }

    @Bean
    public ApplicationRunner preparadorEntornosDemostracion(ServicioEntornosDemostracion servicio) {
        return argumentos -> servicio.preparar();
    }

    private static RestClient clienteConEspera(String urlBase) {
        SimpleClientHttpRequestFactory fabrica = new SimpleClientHttpRequestFactory();
        fabrica.setConnectTimeout(Duration.ofSeconds(10));
        fabrica.setReadTimeout(Duration.ofSeconds(60));
        return RestClient.builder().baseUrl(urlBase).requestFactory(fabrica).build();
    }
}

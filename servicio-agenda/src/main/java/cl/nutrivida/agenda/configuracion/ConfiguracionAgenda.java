package cl.nutrivida.agenda.configuracion;

import cl.nutrivida.comun.seguridad.FiltroPasarela;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.client.RestClient;

import java.time.Clock;

@Configuration
@EnableConfigurationProperties(PropiedadesAgenda.class)
public class ConfiguracionAgenda {

    @Bean
    public Clock reloj() {
        return Clock.systemUTC();
    }

    @Bean
    public RestClient clienteRestClinico(PropiedadesAgenda propiedades,
                                         @Value("${nutrivida.seguridad.secreto-pasarela:}") String secretoPasarela) {
        RestClient.Builder constructor = RestClient.builder().baseUrl(propiedades.urlClinico());
        if (!secretoPasarela.isBlank()) {
            constructor.defaultHeader(FiltroPasarela.CABECERA_PASARELA, secretoPasarela.trim());
        }
        return constructor.build();
    }
}

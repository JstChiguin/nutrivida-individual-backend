package cl.nutrivida.comun.json;

import org.springframework.boot.jackson.autoconfigure.JsonMapperBuilderCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import tools.jackson.databind.DeserializationFeature;

@Configuration
public class ConfiguracionJson {

    @Bean
    public JsonMapperBuilderCustomizer valoresAusentesDeTiposPrimitivosComoPredeterminados() {
        return constructor -> constructor.disable(DeserializationFeature.FAIL_ON_NULL_FOR_PRIMITIVES);
    }
}

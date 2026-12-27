package cl.nutrivida.comun.demostracion;

import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.simple.JdbcClient;

import javax.sql.DataSource;

@Configuration
@EnableConfigurationProperties(PropiedadesDemostracion.class)
public class ConfiguracionDemostracion {

    @Bean
    @ConditionalOnProperty(name = "nutrivida.demostracion.habilitada", havingValue = "true")
    static BeanPostProcessor aislamientoPorEntorno(org.springframework.core.env.Environment entorno) {
        return new BeanPostProcessor() {
            @Override
            public Object postProcessAfterInitialization(Object bean, String nombre) {
                if (bean instanceof DataSource origen && !(bean instanceof DataSourceInquilino)) {
                    String modo = entorno.getProperty("nutrivida.tokens.modo", "HS256");
                    if (!"RS256".equalsIgnoreCase(modo)) {
                        throw new IllegalStateException("La modalidad demostrativa exige NUTRIVIDA_TOKENS_MODO=RS256");
                    }
                    validarConexionDirecta(entorno.getProperty("spring.datasource.url", ""));
                    return new DataSourceInquilino(origen);
                }
                return bean;
            }
        };
    }

    static void validarConexionDirecta(String direccionConexion) {
        String normalizada = direccionConexion == null ? "" : direccionConexion.toLowerCase(java.util.Locale.ROOT);
        if (normalizada.contains("-pooler") || normalizada.contains("pgbouncer=true")) {
            throw new IllegalStateException("La modalidad demostrativa exige una conexión directa a PostgreSQL: "
                    + "un agrupador de conexiones en modo de transacción no garantiza el esquema de cada entorno");
        }
    }

    @Bean
    @ConditionalOnProperty(name = "nutrivida.demostracion.habilitada", havingValue = "true")
    public AccesoPublico accesoPublico(DataSource fuente) {
        return new AccesoPublico(JdbcClient.create(((DataSourceInquilino) fuente).sinInquilino()));
    }

    @Bean
    @ConditionalOnProperty(name = "nutrivida.demostracion.habilitada", havingValue = "true")
    public ServicioReinicioEntorno servicioReinicioEntorno(AccesoPublico accesoPublico) {
        return new ServicioReinicioEntorno(accesoPublico.cliente());
    }
}

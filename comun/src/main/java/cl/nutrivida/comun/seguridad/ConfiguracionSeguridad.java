package cl.nutrivida.comun.seguridad;

import cl.nutrivida.comun.demostracion.FiltroModoDemostracion;
import cl.nutrivida.comun.demostracion.PropiedadesDemostracion;
import tools.jackson.databind.ObjectMapper;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.ProviderNotFoundException;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.util.List;

@Configuration
@EnableMethodSecurity
@EnableConfigurationProperties({PropiedadesSeguridad.class, PropiedadesTokens.class, PropiedadesDemostracion.class})
public class ConfiguracionSeguridad {

    private static final String[] RUTAS_DOCUMENTACION = {
            "/swagger-ui.html", "/swagger-ui/**", "/v3/api-docs/**"
    };

    @Bean
    public AuthenticationManager gestorDeAutenticacionSinMecanismosPorUsuarioYContrasena() {
        return autenticacion -> {
            throw new ProviderNotFoundException("La autenticación por usuario y contraseña de Spring Security está deshabilitada; solo se admite el JWT");
        };
    }

    @Bean
    public SecurityFilterChain cadenaDeSeguridad(HttpSecurity http, ServicioTokens servicioTokens,
                                                 ObjectProvider<VerificadorRevocacion> verificadorRevocacion,
                                                 RespuestasSeguridadJson respuestasSeguridad,
                                                 PropiedadesSeguridad propiedades,
                                                 PropiedadesDemostracion demostracion,
                                                 ObjectMapper convertidorJson) throws Exception {
        http
                .csrf(AbstractHttpConfigurer::disable)
                .httpBasic(AbstractHttpConfigurer::disable)
                .formLogin(AbstractHttpConfigurer::disable)
                .logout(AbstractHttpConfigurer::disable)
                .cors(cors -> cors.configurationSource(configuracionCors(propiedades)))
                .sessionManagement(sesion -> sesion.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .exceptionHandling(errores -> errores
                        .authenticationEntryPoint(respuestasSeguridad)
                        .accessDeniedHandler(respuestasSeguridad))
                .authorizeHttpRequests(rutas -> {
                    rutas.requestMatchers(HttpMethod.OPTIONS, "/**").permitAll();
                    rutas.requestMatchers(RUTAS_DOCUMENTACION).permitAll();
                    rutas.requestMatchers(HttpMethod.GET, "/api/v1/estado").permitAll();
                    rutas.requestMatchers(HttpMethod.GET, "/api/v1/nutricionistas/yo").authenticated();
                    if (!propiedades.rutasPublicasGet().isEmpty()) {
                        rutas.requestMatchers(HttpMethod.GET, propiedades.rutasPublicasGet().toArray(String[]::new)).permitAll();
                    }
                    if (!propiedades.rutasPublicasPost().isEmpty()) {
                        rutas.requestMatchers(HttpMethod.POST, propiedades.rutasPublicasPost().toArray(String[]::new)).permitAll();
                    }
                    rutas.anyRequest().authenticated();
                })
                .addFilterBefore(new FiltroAutenticacionJwt(servicioTokens, verificadorRevocacion, respuestasSeguridad,
                        demostracion), UsernamePasswordAuthenticationFilter.class);
        if (demostracion.habilitada()) {
            http.addFilterAfter(new FiltroModoDemostracion(demostracion, convertidorJson), FiltroAutenticacionJwt.class);
        }
        return http.build();
    }

    private CorsConfigurationSource configuracionCors(PropiedadesSeguridad propiedades) {
        CorsConfiguration configuracion = new CorsConfiguration();
        configuracion.setAllowedOrigins(propiedades.origenesPermitidos());
        configuracion.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        configuracion.setAllowedHeaders(List.of("Authorization", "Content-Type", "X-Nutrivida-Csrf"));
        configuracion.setExposedHeaders(List.of("Retry-After"));
        configuracion.setAllowCredentials(true);
        configuracion.setMaxAge(3600L);
        UrlBasedCorsConfigurationSource fuente = new UrlBasedCorsConfigurationSource();
        fuente.registerCorsConfiguration("/**", configuracion);
        return fuente;
    }
}

package cl.nutrivida.autenticacion;

import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.persistence.autoconfigure.EntityScan;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;

@EnableScheduling
@SpringBootApplication(scanBasePackages = {"cl.nutrivida.comun", "cl.nutrivida.autenticacion"})
@EntityScan({"cl.nutrivida.comun", "cl.nutrivida.autenticacion"})
@EnableJpaRepositories({"cl.nutrivida.comun", "cl.nutrivida.autenticacion"})
public class AplicacionAutenticacion {

    public static void main(String[] argumentos) {
        SpringApplication.run(AplicacionAutenticacion.class, argumentos);
    }
}

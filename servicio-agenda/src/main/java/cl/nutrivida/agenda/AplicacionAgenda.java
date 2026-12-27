package cl.nutrivida.agenda;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.persistence.autoconfigure.EntityScan;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;

@SpringBootApplication(scanBasePackages = {"cl.nutrivida.comun", "cl.nutrivida.agenda"})
@EntityScan({"cl.nutrivida.comun", "cl.nutrivida.agenda"})
@EnableJpaRepositories({"cl.nutrivida.comun", "cl.nutrivida.agenda"})
public class AplicacionAgenda {

    public static void main(String[] argumentos) {
        SpringApplication.run(AplicacionAgenda.class, argumentos);
    }
}

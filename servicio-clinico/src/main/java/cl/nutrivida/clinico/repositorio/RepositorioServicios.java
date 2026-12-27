package cl.nutrivida.clinico.repositorio;

import cl.nutrivida.clinico.modelo.ServicioNutricional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface RepositorioServicios extends JpaRepository<ServicioNutricional, String>, JpaSpecificationExecutor<ServicioNutricional> {

    boolean existsByNombreIgnoreCase(String nombre);
}

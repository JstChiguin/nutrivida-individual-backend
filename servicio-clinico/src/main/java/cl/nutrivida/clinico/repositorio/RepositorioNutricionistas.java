package cl.nutrivida.clinico.repositorio;

import cl.nutrivida.clinico.modelo.Nutricionista;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.util.Optional;

public interface RepositorioNutricionistas extends JpaRepository<Nutricionista, String>, JpaSpecificationExecutor<Nutricionista> {

    Optional<Nutricionista> findByUsuarioId(String usuarioId);
}

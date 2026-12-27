package cl.nutrivida.clinico.repositorio;

import cl.nutrivida.clinico.modelo.FichaClinica;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.util.Optional;

public interface RepositorioFichasClinicas extends JpaRepository<FichaClinica, String>, JpaSpecificationExecutor<FichaClinica> {

    Optional<FichaClinica> findByPacienteId(String pacienteId);
}

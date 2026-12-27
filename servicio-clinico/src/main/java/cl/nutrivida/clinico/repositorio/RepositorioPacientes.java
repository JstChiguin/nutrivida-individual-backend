package cl.nutrivida.clinico.repositorio;

import cl.nutrivida.clinico.modelo.Paciente;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.util.Optional;

public interface RepositorioPacientes extends JpaRepository<Paciente, String>, JpaSpecificationExecutor<Paciente> {

    Optional<Paciente> findByUsuarioId(String usuarioId);

    boolean existsByRut(String rut);

    long countByActivoTrue();
}

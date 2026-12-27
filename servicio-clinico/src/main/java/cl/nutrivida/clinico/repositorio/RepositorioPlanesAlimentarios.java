package cl.nutrivida.clinico.repositorio;

import cl.nutrivida.clinico.modelo.PlanAlimentario;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.util.Optional;

public interface RepositorioPlanesAlimentarios extends JpaRepository<PlanAlimentario, String>, JpaSpecificationExecutor<PlanAlimentario> {

    Optional<PlanAlimentario> findByPacienteIdAndEstado(String pacienteId, PlanAlimentario.EstadoPlan estado);

    Optional<PlanAlimentario> findFirstByPacienteIdOrderByNumeroVersionDesc(String pacienteId);
}

package cl.nutrivida.clinico.repositorio;

import cl.nutrivida.clinico.modelo.Medicion;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.util.List;
import java.util.Optional;

public interface RepositorioMediciones extends JpaRepository<Medicion, String>, JpaSpecificationExecutor<Medicion> {

    Optional<Medicion> findFirstByPacienteIdAndEstadoOrderByFechaDesc(String pacienteId, Medicion.EstadoMedicion estado);

    List<Medicion> findByPacienteIdAndEstadoOrderByFechaAsc(String pacienteId, Medicion.EstadoMedicion estado);
}

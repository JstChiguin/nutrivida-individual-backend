package cl.nutrivida.agenda.repositorio;

import cl.nutrivida.agenda.modelo.Cita;
import cl.nutrivida.agenda.modelo.Cita.EstadoCita;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface RepositorioCitas extends JpaRepository<Cita, String>, JpaSpecificationExecutor<Cita> {

    List<Cita> findByPacienteIdAndEstadoInAndInicioLessThanAndFinGreaterThan(String pacienteId,
                                                                             Collection<EstadoCita> estados,
                                                                             Instant fin, Instant inicio);

    List<Cita> findByNutricionistaIdAndEstadoInAndInicioLessThanAndFinGreaterThan(String nutricionistaId,
                                                                                  Collection<EstadoCita> estados,
                                                                                  Instant fin, Instant inicio);

    List<Cita> findByPacienteIdAndEstadoAndInicioGreaterThanAndInicioLessThanEqualOrderByInicio(
            String pacienteId, EstadoCita estado, Instant desde, Instant hasta);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select cita from Cita cita where cita.id = :citaId")
    Optional<Cita> bloquearParaEscritura(@Param("citaId") String citaId);
}

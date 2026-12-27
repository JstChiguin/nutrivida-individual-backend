package cl.nutrivida.agenda.repositorio;

import cl.nutrivida.agenda.modelo.Agenda;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface RepositorioAgendas extends JpaRepository<Agenda, String> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select agenda from Agenda agenda where agenda.id = :nutricionistaId")
    Optional<Agenda> bloquearParaEscritura(@Param("nutricionistaId") String nutricionistaId);
}

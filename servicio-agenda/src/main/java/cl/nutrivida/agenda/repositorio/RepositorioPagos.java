package cl.nutrivida.agenda.repositorio;

import cl.nutrivida.agenda.modelo.Pago;
import cl.nutrivida.agenda.modelo.Pago.EstadoPago;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.util.List;

public interface RepositorioPagos extends JpaRepository<Pago, String>, JpaSpecificationExecutor<Pago> {

    List<Pago> findByCitaIdOrderByCreadoEnDesc(String citaId);

    boolean existsByCitaIdAndEstado(String citaId, EstadoPago estado);
}

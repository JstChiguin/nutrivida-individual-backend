package cl.nutrivida.clinico.repositorio;

import cl.nutrivida.clinico.modelo.SolicitudContacto;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.util.Optional;

public interface RepositorioSolicitudesContacto extends JpaRepository<SolicitudContacto, String>, JpaSpecificationExecutor<SolicitudContacto> {

    Optional<SolicitudContacto> findByClaveDuplicado(String claveDuplicado);
}

package cl.nutrivida.comun.auditoria;

import cl.nutrivida.comun.seguridad.UsuarioAutenticado;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.Map;

@Service
public class ServicioAuditoria {

    private final RepositorioAuditorias repositorioAuditorias;
    private final String nombreServicio;

    public ServicioAuditoria(RepositorioAuditorias repositorioAuditorias,
                             @Value("${spring.application.name}") String nombreServicio) {
        this.repositorioAuditorias = repositorioAuditorias;
        this.nombreServicio = nombreServicio;
    }

    public void registrar(String entidad, String entidadId, String operacion, UsuarioAutenticado responsable,
                          Map<String, Object> detalle) {
        repositorioAuditorias.save(new EntradaAuditoria(
                nombreServicio,
                entidad,
                entidadId,
                operacion,
                responsable == null ? null : responsable.usuarioId(),
                responsable == null ? null : responsable.rol().name(),
                detalle,
                Instant.now()));
    }
}

package cl.nutrivida.comun.auditoria;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface RepositorioAuditorias extends JpaRepository<EntradaAuditoria, String>,
        JpaSpecificationExecutor<EntradaAuditoria> {
}

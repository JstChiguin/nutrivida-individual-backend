package cl.nutrivida.autenticacion.repositorio;

import cl.nutrivida.autenticacion.modelo.Usuario;
import cl.nutrivida.comun.seguridad.Rol;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Optional;

public interface RepositorioUsuarios extends JpaRepository<Usuario, String>, JpaSpecificationExecutor<Usuario> {

    Optional<Usuario> findByCorreo(String correo);

    boolean existsByCorreo(String correo);

    boolean existsByRol(Rol rol);

    @Transactional
    @Modifying(clearAutomatically = true)
    @Query("update Usuario usuario set usuario.ultimoAcceso = :instante where usuario.id = :id")
    int registrarUltimoAcceso(@Param("id") String id, @Param("instante") Instant instante);

    @Transactional
    @Modifying(clearAutomatically = true)
    @Query("update Usuario usuario set usuario.hashContrasena = :nuevo, usuario.actualizadoEn = :instante, "
            + "usuario.version = usuario.version + 1 where usuario.id = :id and usuario.hashContrasena = :anterior")
    int reemplazarHash(@Param("id") String id, @Param("anterior") String anterior, @Param("nuevo") String nuevo,
                       @Param("instante") Instant instante);
}

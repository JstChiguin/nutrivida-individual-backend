package cl.nutrivida.clinico.servicio;

import cl.nutrivida.comun.persistencia.GeneradorIdentificadores;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.transaction.annotation.Transactional;
import cl.nutrivida.clinico.dto.ServicioRespuesta;
import cl.nutrivida.clinico.dto.SolicitudServicio;
import cl.nutrivida.clinico.modelo.ServicioNutricional;
import cl.nutrivida.clinico.repositorio.RepositorioServicios;
import cl.nutrivida.comun.auditoria.ServicioAuditoria;
import cl.nutrivida.comun.excepciones.ConflictoDeNegocio;
import cl.nutrivida.comun.excepciones.RecursoNoEncontrado;
import cl.nutrivida.comun.excepciones.SolicitudInvalida;
import cl.nutrivida.comun.paginacion.ConstructorConsulta;
import cl.nutrivida.comun.paginacion.PaginaRespuesta;
import cl.nutrivida.comun.seguridad.UsuarioAutenticado;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.List;
import java.util.Map;

@Service
public class ServicioCatalogo {

    private static final int BLOQUE_MINUTOS = 15;

    private final RepositorioServicios repositorioServicios;
    private final ServicioAuditoria servicioAuditoria;

    public ServicioCatalogo(RepositorioServicios repositorioServicios,
                            ServicioAuditoria servicioAuditoria) {
        this.repositorioServicios = repositorioServicios;
        this.servicioAuditoria = servicioAuditoria;
    }

    public PaginaRespuesta<ServicioRespuesta> listarServicios(String texto, String categoria, boolean soloActivos,
                                                              Pageable paginacion) {
        ConstructorConsulta consulta = ConstructorConsulta.nuevo()
                .textoEn(texto, "nombre", "descripcion")
                .igual("categoria", categoria)
                .igual("activo", soloActivos ? Boolean.TRUE : null);
        return PaginaRespuesta.de(consulta.paginar(repositorioServicios, paginacion),
                ServicioRespuesta::desde);
    }

    public ServicioRespuesta consultarServicio(String servicioId) {
        return ServicioRespuesta.desde(buscar(servicioId));
    }

    @Transactional
    public ServicioRespuesta crearServicio(SolicitudServicio solicitud, UsuarioAutenticado responsable) {
        validarDuracion(solicitud.duracionMinutos());
        if (repositorioServicios.existsByNombreIgnoreCase(solicitud.nombre().trim())) {
            throw new ConflictoDeNegocio("Ya existe un servicio con ese nombre");
        }
        Instant ahora = Instant.now();
        ServicioNutricional nuevo = new ServicioNutricional(GeneradorIdentificadores.nuevo(), solicitud.nombre().trim(), solicitud.descripcion(),
                solicitud.categoria(), solicitud.duracionMinutos(), solicitud.precioReferencial(), true, ahora, ahora,
                null).conFicha(limpiar(solicitud.dirigidoA()), limpiar(solicitud.incluye()),
                limpiar(solicitud.desarrollo()), limpiar(solicitud.preparacion()));
        ServicioNutricional guardado = guardar(nuevo);
        servicioAuditoria.registrar("servicios", guardado.id(), "CREAR_SERVICIO", responsable, Map.of());
        return ServicioRespuesta.desde(guardado);
    }

    @Transactional
    public ServicioRespuesta actualizarServicio(String servicioId, SolicitudServicio solicitud,
                                                UsuarioAutenticado responsable) {
        validarDuracion(solicitud.duracionMinutos());
        ServicioNutricional actual = buscar(servicioId);
        ServicioNutricional guardado = guardar(actual.conDatos(solicitud.nombre().trim(),
                solicitud.descripcion(), solicitud.categoria(), solicitud.duracionMinutos(),
                solicitud.precioReferencial()).conFicha(
                conservar(solicitud.dirigidoA(), actual.dirigidoA()),
                solicitud.incluye() == null ? actual.incluye() : limpiar(solicitud.incluye()),
                conservar(solicitud.desarrollo(), actual.desarrollo()),
                conservar(solicitud.preparacion(), actual.preparacion())));
        servicioAuditoria.registrar("servicios", servicioId, "ACTUALIZAR_SERVICIO", responsable, Map.of());
        return ServicioRespuesta.desde(guardado);
    }

    @Transactional
    public ServicioRespuesta cambiarEstado(String servicioId, boolean activo, UsuarioAutenticado responsable) {
        ServicioNutricional guardado = guardar(buscar(servicioId).conEstado(activo));
        servicioAuditoria.registrar("servicios", servicioId, activo ? "ACTIVAR_SERVICIO" : "DESACTIVAR_SERVICIO",
                responsable, Map.of());
        return ServicioRespuesta.desde(guardado);
    }

    private static String limpiar(String texto) {
        return texto == null || texto.isBlank() ? null : texto.trim();
    }

    private static List<String> limpiar(List<String> elementos) {
        return elementos == null ? List.of() : elementos.stream().map(String::trim).toList();
    }

    private static String conservar(String solicitado, String actual) {
        return solicitado == null ? actual : limpiar(solicitado);
    }

    private void validarDuracion(int duracionMinutos) {
        if (duracionMinutos % BLOQUE_MINUTOS != 0) {
            throw new SolicitudInvalida("La duración debe ser múltiplo de " + BLOQUE_MINUTOS + " minutos");
        }
    }

    private ServicioNutricional buscar(String servicioId) {
        return repositorioServicios.findById(servicioId)
                .orElseThrow(() -> new RecursoNoEncontrado("No existe el servicio solicitado"));
    }

    private ServicioNutricional guardar(ServicioNutricional servicio) {
        try {
            return repositorioServicios.saveAndFlush(servicio);
        } catch (DataIntegrityViolationException excepcion) {
            throw new ConflictoDeNegocio("Ya existe un servicio con ese nombre");
        }
    }
}

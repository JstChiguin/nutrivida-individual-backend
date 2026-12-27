package cl.nutrivida.autenticacion.servicio;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.transaction.annotation.Transactional;
import cl.nutrivida.autenticacion.dto.SolicitudActualizarUsuario;
import cl.nutrivida.autenticacion.dto.SolicitudCambioContrasena;
import cl.nutrivida.autenticacion.dto.SolicitudCrearUsuario;
import cl.nutrivida.autenticacion.dto.UsuarioRespuesta;
import cl.nutrivida.autenticacion.modelo.Usuario;
import cl.nutrivida.autenticacion.repositorio.RepositorioUsuarios;
import cl.nutrivida.comun.auditoria.ServicioAuditoria;
import cl.nutrivida.comun.excepciones.ConflictoDeNegocio;
import cl.nutrivida.comun.excepciones.CredencialesInvalidas;
import cl.nutrivida.comun.excepciones.RecursoNoEncontrado;
import cl.nutrivida.comun.excepciones.SolicitudInvalida;
import cl.nutrivida.comun.paginacion.ConstructorConsulta;
import cl.nutrivida.comun.paginacion.PaginaRespuesta;
import cl.nutrivida.comun.seguridad.Rol;
import cl.nutrivida.comun.seguridad.UsuarioAutenticado;
import org.springframework.data.domain.Pageable;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.Map;

@Service
public class ServicioUsuarios {

    private final RepositorioUsuarios repositorioUsuarios;
    private final ServicioAutenticacion servicioAutenticacion;
    private final PasswordEncoder codificadorContrasenas;
    private final ServicioAuditoria servicioAuditoria;
    private final ServicioRefresco servicioRefresco;
    private final ServicioLimiteAcceso servicioLimiteAcceso;
    private final ServicioCredenciales servicioCredenciales;

    public ServicioUsuarios(RepositorioUsuarios repositorioUsuarios,
                            ServicioAutenticacion servicioAutenticacion, PasswordEncoder codificadorContrasenas,
                            ServicioAuditoria servicioAuditoria, ServicioRefresco servicioRefresco,
                            ServicioLimiteAcceso servicioLimiteAcceso, ServicioCredenciales servicioCredenciales) {
        this.repositorioUsuarios = repositorioUsuarios;
        this.servicioAutenticacion = servicioAutenticacion;
        this.codificadorContrasenas = codificadorContrasenas;
        this.servicioAuditoria = servicioAuditoria;
        this.servicioRefresco = servicioRefresco;
        this.servicioLimiteAcceso = servicioLimiteAcceso;
        this.servicioCredenciales = servicioCredenciales;
    }

    public PaginaRespuesta<UsuarioRespuesta> listarUsuarios(String texto, Rol rol, Boolean activo, Pageable paginacion) {
        ConstructorConsulta consulta = ConstructorConsulta.nuevo()
                .textoEn(texto, "nombreCompleto", "correo")
                .igual("rol", rol)
                .igual("activo", activo);
        return PaginaRespuesta.de(consulta.paginar(repositorioUsuarios, paginacion), UsuarioRespuesta::desde);
    }

    public UsuarioRespuesta consultarUsuario(String usuarioId) {
        return UsuarioRespuesta.desde(buscarUsuario(usuarioId));
    }

    public UsuarioRespuesta crearUsuario(SolicitudCrearUsuario solicitud, UsuarioAutenticado responsable) {
        if (solicitud.rol() == Rol.SERVICIO_INTERNO) {
            throw new SolicitudInvalida("El rol de servicio interno no puede asignarse a usuarios");
        }
        if (solicitud.traeDatosDePaciente() && solicitud.rol() != Rol.PACIENTE) {
            throw new SolicitudInvalida("Los datos de paciente solo se admiten al crear usuarios con rol PACIENTE");
        }
        if (solicitud.rut() != null && solicitud.rut().isBlank()) {
            throw new SolicitudInvalida("El RUT no puede estar vacío");
        }
        if (solicitud.rol() == Rol.PACIENTE && solicitud.traeDatosDePaciente() && (solicitud.rut() == null)) {
            throw new SolicitudInvalida("El RUT es obligatorio para crear el perfil de un paciente");
        }
        Usuario usuario = servicioAutenticacion.guardarUsuarioNuevo(solicitud.nombreCompleto(),
                ServicioAutenticacion.normalizarCorreo(solicitud.correo()), solicitud.contrasena(), solicitud.rol(),
                solicitud.crearActivo());
        if (solicitud.rol() == Rol.PACIENTE && solicitud.rut() != null) {
            servicioAutenticacion.crearPerfilClinicoOEliminarUsuario(usuario, solicitud.rut(), solicitud.telefono(),
                    solicitud.fechaNacimiento());
        }
        servicioAuditoria.registrar("usuarios", usuario.id(), "CREAR_USUARIO", responsable,
                Map.of("rol", usuario.rol().name(), "activo", usuario.activo(), "conPerfilDePaciente", solicitud.rut() != null));
        return UsuarioRespuesta.desde(usuario);
    }

    @Transactional
    public UsuarioRespuesta actualizarUsuario(String usuarioId, SolicitudActualizarUsuario solicitud,
                                              UsuarioAutenticado responsable) {
        Usuario existente = buscarUsuario(usuarioId);
        String correoNuevo = ServicioAutenticacion.normalizarCorreo(solicitud.correo());
        if (!correoNuevo.equals(existente.correo()) && repositorioUsuarios.existsByCorreo(correoNuevo)) {
            throw new ConflictoDeNegocio("Ya existe un usuario registrado con ese correo");
        }
        Usuario guardado = guardar(existente.conDatosPersonales(solicitud.nombreCompleto().trim(), correoNuevo));
        servicioAuditoria.registrar("usuarios", usuarioId, "ACTUALIZAR_USUARIO", responsable, Map.of());
        return UsuarioRespuesta.desde(guardado);
    }

    @Transactional
    public UsuarioRespuesta cambiarEstado(String usuarioId, boolean activo, UsuarioAutenticado responsable) {
        if (!activo && usuarioId.equals(responsable.usuarioId())) {
            throw new SolicitudInvalida("No puede desactivar su propia cuenta");
        }
        Usuario guardado = guardar(buscarUsuario(usuarioId).conEstado(activo));
        if (!activo) {
            servicioRefresco.revocarSesionesDelUsuario(usuarioId);
        }
        servicioAuditoria.registrar("usuarios", usuarioId, activo ? "ACTIVAR_USUARIO" : "DESACTIVAR_USUARIO",
                responsable, Map.of());
        return UsuarioRespuesta.desde(guardado);
    }

    @Transactional
    public UsuarioRespuesta cambiarRol(String usuarioId, Rol nuevoRol, UsuarioAutenticado responsable) {
        if (nuevoRol == Rol.SERVICIO_INTERNO) {
            throw new SolicitudInvalida("El rol de servicio interno no puede asignarse a usuarios");
        }
        if (usuarioId.equals(responsable.usuarioId())) {
            throw new SolicitudInvalida("No puede modificar su propio rol");
        }
        Usuario existente = buscarUsuario(usuarioId);
        Usuario guardado = guardar(existente.conRol(nuevoRol));
        servicioRefresco.revocarSesionesDelUsuario(usuarioId);
        servicioAuditoria.registrar("usuarios", usuarioId, "CAMBIAR_ROL", responsable,
                Map.of("rolAnterior", existente.rol().name(), "rolNuevo", nuevoRol.name()));
        return UsuarioRespuesta.desde(guardado);
    }

    public void cambiarContrasena(UsuarioAutenticado usuarioAutenticado, SolicitudCambioContrasena solicitud,
                                  String origen) {
        ServicioLimiteAcceso.Reserva reserva = servicioLimiteAcceso
                .reservarCambioDeContrasena(usuarioAutenticado.usuarioId(), origen);
        Usuario usuario = buscarUsuario(usuarioAutenticado.usuarioId());
        if (!codificadorContrasenas.matches(solicitud.contrasenaActual(), usuario.hashContrasena())) {
            throw new CredencialesInvalidas("La contraseña actual es incorrecta");
        }
        servicioLimiteAcceso.registrarExito(reserva);
        servicioCredenciales.iniciarCambio(usuario.id());
        try {
            servicioRefresco.revocarSesionesDelUsuario(usuario.id());
            reemplazarHash(usuario, codificadorContrasenas.encode(solicitud.contrasenaNueva()));
        } catch (RuntimeException excepcion) {
            servicioCredenciales.finalizarCambio(usuario.id());
            throw excepcion;
        }
        servicioCredenciales.finalizarCambio(usuario.id());
        servicioAuditoria.registrar("usuarios", usuario.id(), "CAMBIAR_CONTRASENA", usuarioAutenticado,
                Map.of("sesiones", "revocadas"));
    }

    private void reemplazarHash(Usuario usuario, String nuevoHash) {
        if (repositorioUsuarios.reemplazarHash(usuario.id(), usuario.hashContrasena(), nuevoHash, Instant.now()) != 1) {
            throw new ConflictoDeNegocio("La contraseña cambió de forma simultánea. Inténtelo nuevamente");
        }
    }

    private Usuario buscarUsuario(String usuarioId) {
        return repositorioUsuarios.findById(usuarioId)
                .orElseThrow(() -> new RecursoNoEncontrado("No existe el usuario solicitado"));
    }

    private Usuario guardar(Usuario usuario) {
        try {
            return repositorioUsuarios.saveAndFlush(usuario);
        } catch (DataIntegrityViolationException excepcion) {
            throw new ConflictoDeNegocio("Ya existe un usuario registrado con ese correo");
        }
    }
}

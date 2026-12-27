package cl.nutrivida.autenticacion.servicio;

import cl.nutrivida.comun.persistencia.GeneradorIdentificadores;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import cl.nutrivida.autenticacion.dto.RespuestaSesion;
import cl.nutrivida.autenticacion.dto.SesionEmitida;
import cl.nutrivida.autenticacion.dto.SolicitudInicioSesion;
import cl.nutrivida.autenticacion.dto.SolicitudPerfilPaciente;
import cl.nutrivida.autenticacion.dto.SolicitudRegistroPaciente;
import cl.nutrivida.autenticacion.dto.UsuarioRespuesta;
import cl.nutrivida.autenticacion.modelo.Usuario;
import cl.nutrivida.autenticacion.repositorio.AlmacenRevocaciones;
import cl.nutrivida.autenticacion.repositorio.RepositorioUsuarios;
import cl.nutrivida.comun.auditoria.ServicioAuditoria;
import cl.nutrivida.comun.excepciones.ConflictoDeNegocio;
import cl.nutrivida.comun.excepciones.CredencialesInvalidas;
import cl.nutrivida.comun.excepciones.PermisoDenegado;
import cl.nutrivida.comun.excepciones.RecursoNoEncontrado;
import cl.nutrivida.comun.seguridad.Rol;
import cl.nutrivida.comun.seguridad.ServicioTokens;
import cl.nutrivida.comun.seguridad.UsuarioAutenticado;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Map;
import java.util.UUID;

@Service
public class ServicioAutenticacion {

    private static final Logger REGISTRO = LoggerFactory.getLogger(ServicioAutenticacion.class);

    private final RepositorioUsuarios repositorioUsuarios;
    private final AlmacenRevocaciones almacenRevocaciones;
    private final PasswordEncoder codificadorContrasenas;
    private final ServicioTokens servicioTokens;
    private final ClienteServicioClinico clienteServicioClinico;
    private final ServicioAuditoria servicioAuditoria;
    private final ServicioRefresco servicioRefresco;
    private final ServicioLimiteAcceso servicioLimiteAcceso;
    private final ServicioCredenciales servicioCredenciales;
    private final String hashFicticio;

    public ServicioAutenticacion(RepositorioUsuarios repositorioUsuarios,
                                 AlmacenRevocaciones almacenRevocaciones,
                                 PasswordEncoder codificadorContrasenas,
                                 ServicioTokens servicioTokens,
                                 ClienteServicioClinico clienteServicioClinico,
                                 ServicioAuditoria servicioAuditoria,
                                 ServicioRefresco servicioRefresco,
                                 ServicioLimiteAcceso servicioLimiteAcceso,
                                 ServicioCredenciales servicioCredenciales) {
        this.repositorioUsuarios = repositorioUsuarios;
        this.almacenRevocaciones = almacenRevocaciones;
        this.codificadorContrasenas = codificadorContrasenas;
        this.servicioTokens = servicioTokens;
        this.clienteServicioClinico = clienteServicioClinico;
        this.servicioAuditoria = servicioAuditoria;
        this.servicioRefresco = servicioRefresco;
        this.servicioLimiteAcceso = servicioLimiteAcceso;
        this.servicioCredenciales = servicioCredenciales;
        this.hashFicticio = codificadorContrasenas.encode(UUID.randomUUID().toString());
    }

    public SesionEmitida registrarPaciente(SolicitudRegistroPaciente solicitud) {
        String correo = normalizarCorreo(solicitud.correo());
        Usuario usuario = guardarUsuarioNuevo(solicitud.nombreCompleto(), correo, solicitud.contrasena(), Rol.PACIENTE);
        crearPerfilClinicoOEliminarUsuario(usuario, solicitud.rut(), solicitud.telefono(), solicitud.fechaNacimiento());
        servicioAuditoria.registrar("usuarios", usuario.id(), "REGISTRO_PACIENTE", null, Map.of("correo", correo));
        return crearSesion(usuario, usuario.hashContrasena());
    }

    public void crearPerfilClinicoOEliminarUsuario(Usuario usuario, String rut, String telefono, LocalDate fechaNacimiento) {
        try {
            clienteServicioClinico.crearPerfilPaciente(new SolicitudPerfilPaciente(
                    usuario.id(), usuario.nombreCompleto(), usuario.correo(), rut.trim().toUpperCase(), telefono,
                    fechaNacimiento));
        } catch (RuntimeException excepcion) {
            repositorioUsuarios.deleteById(usuario.id());
            throw excepcion;
        }
    }

    public SesionEmitida iniciarSesion(SolicitudInicioSesion solicitud, String origen) {
        String correo = normalizarCorreo(solicitud.correo());
        ServicioLimiteAcceso.Reserva reserva = servicioLimiteAcceso.reservarInicioDeSesion(correo, origen);
        Usuario usuario = repositorioUsuarios.findByCorreo(correo).orElse(null);
        String hash = usuario == null ? hashFicticio : usuario.hashContrasena();
        boolean coincide = codificadorContrasenas.matches(solicitud.contrasena(), hash);
        if (usuario == null || !coincide) {
            if (usuario != null) {
                auditarSesion(usuario.id(), "INICIO_SESION_RECHAZADO", null, Map.of("motivo", "CREDENCIALES"));
            }
            throw new CredencialesInvalidas("Correo o contraseña incorrectos");
        }
        if (!usuario.activo()) {
            auditarSesion(usuario.id(), "INICIO_SESION_RECHAZADO", null, Map.of("motivo", "CUENTA_INACTIVA"));
            throw new PermisoDenegado("La cuenta se encuentra desactivada");
        }
        if (servicioCredenciales.hayCambioEnCurso(usuario.id())) {
            throw new CredencialesInvalidas("Correo o contraseña incorrectos");
        }
        servicioLimiteAcceso.registrarExito(reserva);
        Instant ahora = Instant.now();
        repositorioUsuarios.registrarUltimoAcceso(usuario.id(), ahora);
        SesionEmitida sesion = crearSesion(usuario.conUltimoAcceso(ahora), usuario.hashContrasena());
        auditarSesion(usuario.id(), "INICIO_SESION", null, Map.of("rol", usuario.rol().name()));
        return sesion;
    }

    public SesionEmitida refrescarSesion(String valorRefresco) {
        ServicioRefresco.Rotacion rotacion = servicioRefresco.rotar(valorRefresco);
        Usuario usuario = repositorioUsuarios.findById(rotacion.usuarioId()).orElse(null);
        if (usuario == null || !usuario.activo()) {
            servicioRefresco.revocarSesionesDelUsuario(rotacion.usuarioId());
            throw new CredencialesInvalidas("La sesión expiró o ya no es válida. Inicie sesión nuevamente");
        }
        SesionEmitida sesion = new SesionEmitida(emitirAcceso(usuario), rotacion.emitido());
        return confirmarCredencial(sesion, usuario.id(), rotacion.huellaCredencial());
    }

    public void cerrarSesion(UsuarioAutenticado usuario, String token, String valorRefresco) {
        servicioRefresco.revocarSesionDe(valorRefresco);
        Instant expiracion = servicioTokens.obtenerExpiracion(token);
        almacenRevocaciones.revocarToken(usuario.identificadorToken(), usuario.usuarioId(), Instant.now(), expiracion);
        auditarSesion(usuario.usuarioId(), "CIERRE_SESION", usuario, Map.of());
    }

    public UsuarioRespuesta obtenerUsuarioActual(UsuarioAutenticado usuarioAutenticado) {
        Usuario usuario = repositorioUsuarios.findById(usuarioAutenticado.usuarioId())
                .orElseThrow(() -> new RecursoNoEncontrado("El usuario de la sesión ya no existe"));
        return UsuarioRespuesta.desde(usuario);
    }

    public Usuario guardarUsuarioNuevo(String nombreCompleto, String correo, String contrasena, Rol rol) {
        return guardarUsuarioNuevo(nombreCompleto, correo, contrasena, rol, true);
    }

    public Usuario guardarUsuarioNuevo(String nombreCompleto, String correo, String contrasena, Rol rol, boolean activo) {
        if (repositorioUsuarios.existsByCorreo(correo)) {
            throw new ConflictoDeNegocio("Ya existe un usuario registrado con ese correo");
        }
        Instant ahora = Instant.now();
        Usuario nuevo = new Usuario(GeneradorIdentificadores.nuevo(), correo, codificadorContrasenas.encode(contrasena), nombreCompleto.trim(), rol,
                activo, ahora, ahora, null, null);
        try {
            return repositorioUsuarios.saveAndFlush(nuevo);
        } catch (DataIntegrityViolationException excepcion) {
            throw new ConflictoDeNegocio("Ya existe un usuario registrado con ese correo");
        }
    }

    public static String normalizarCorreo(String correo) {
        return correo.trim().toLowerCase();
    }

    private void auditarSesion(String usuarioId, String operacion, UsuarioAutenticado responsable,
                               Map<String, Object> detalle) {
        try {
            servicioAuditoria.registrar("sesiones", usuarioId, operacion, responsable, detalle);
        } catch (RuntimeException excepcion) {
            REGISTRO.warn("No se pudo auditar el evento de sesión {}", operacion);
        }
    }

    private SesionEmitida crearSesion(Usuario usuario, String hashUsado) {
        String huella = ServicioCredenciales.huella(hashUsado);
        SesionEmitida sesion = new SesionEmitida(emitirAcceso(usuario), servicioRefresco.emitirNuevaSesion(usuario.id(), huella));
        return confirmarCredencial(sesion, usuario.id(), huella);
    }

    private SesionEmitida confirmarCredencial(SesionEmitida sesion, String usuarioId, String huellaEsperada) {
        Usuario vigente = repositorioUsuarios.findById(usuarioId).orElse(null);
        boolean credencialCambio = vigente == null
                || servicioCredenciales.hayCambioEnCurso(usuarioId)
                || (huellaEsperada != null && !huellaEsperada.equals(ServicioCredenciales.huella(vigente.hashContrasena())));
        if (credencialCambio) {
            invalidarSesionEmitida(sesion, usuarioId);
            throw new CredencialesInvalidas("La sesión expiró o ya no es válida. Inicie sesión nuevamente");
        }
        return sesion;
    }

    private void invalidarSesionEmitida(SesionEmitida sesion, String usuarioId) {
        servicioRefresco.revocarSesionDe(sesion.refresco().valor());
        String token = sesion.cuerpo().token();
        servicioTokens.validar(token).ifPresent(emitido -> almacenRevocaciones.revocarToken(
                emitido.identificadorToken(), usuarioId, Instant.now(), servicioTokens.obtenerExpiracion(token)));
    }

    private RespuestaSesion emitirAcceso(Usuario usuario) {
        String token = servicioTokens.generar(usuario.id(), usuario.correo(), usuario.rol());
        return RespuestaSesion.bearer(token, servicioTokens.getExpiracionSegundos(), UsuarioRespuesta.desde(usuario));
    }
}

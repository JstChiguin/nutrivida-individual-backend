package cl.nutrivida.autenticacion.demostracion;

import cl.nutrivida.autenticacion.dto.RespuestaSesion;
import cl.nutrivida.autenticacion.dto.UsuarioRespuesta;
import cl.nutrivida.autenticacion.modelo.Usuario;
import cl.nutrivida.autenticacion.repositorio.RepositorioUsuarios;
import cl.nutrivida.comun.demostracion.ContextoInquilino;
import cl.nutrivida.comun.demostracion.PropiedadesDemostracion;
import cl.nutrivida.comun.demostracion.ServicioReinicioEntorno;
import cl.nutrivida.comun.excepciones.DemasiadosIntentos;
import cl.nutrivida.comun.excepciones.SolicitudInvalida;
import cl.nutrivida.comun.seguridad.Rol;
import cl.nutrivida.comun.seguridad.ServicioTokens;
import cl.nutrivida.comun.seguridad.UsuarioAutenticado;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

public class ServicioEntornosDemostracion {

    private static final Logger registro = LoggerFactory.getLogger(ServicioEntornosDemostracion.class);
    private static final Duration RECUPERACION_PREPARACION = Duration.ofSeconds(120);

    private final PropiedadesDemostracion propiedades;
    private final RepositorioEntornosDemostracion entornos;
    private final ServicioReinicioEntorno reinicioPropio;
    private final ClienteReinicioDemostracion reinicioRemoto;
    private final RepositorioUsuarios repositorioUsuarios;
    private final ServicioTokens servicioTokens;
    private final Clock reloj;

    public ServicioEntornosDemostracion(PropiedadesDemostracion propiedades, RepositorioEntornosDemostracion entornos,
                                        ServicioReinicioEntorno reinicioPropio,
                                        ClienteReinicioDemostracion reinicioRemoto,
                                        RepositorioUsuarios repositorioUsuarios, ServicioTokens servicioTokens,
                                        Clock reloj) {
        this.propiedades = propiedades;
        this.entornos = entornos;
        this.reinicioPropio = reinicioPropio;
        this.reinicioRemoto = reinicioRemoto;
        this.repositorioUsuarios = repositorioUsuarios;
        this.servicioTokens = servicioTokens;
        this.reloj = reloj;
    }

    public void preparar() {
        entornos.asegurarEntornos(propiedades.entornos(), reloj.instant());
    }

    public RespuestaEstadoDemostracion estado() {
        int ocupados = entornos.contarOcupados(propiedades.entornos(), reloj.instant());
        return new RespuestaEstadoDemostracion(true, propiedades.entornos(), ocupados,
                Math.max(0, propiedades.entornos() - ocupados), propiedades.vigenciaMinutos());
    }

    public RespuestaSesion iniciar(Rol rol, String origen, Optional<UsuarioAutenticado> actual) {
        if (rol == null || rol == Rol.SERVICIO_INTERNO) {
            throw new SolicitudInvalida("Rol de demostración no válido");
        }
        Instant ahora = reloj.instant();
        if (actual.isPresent() && actual.get().inquilino() != null) {
            UsuarioAutenticado sesion = actual.get();
            int numero = ContextoInquilino.numeroDe(sesion.inquilino());
            Instant vence = entornos.vencimientoVigente(numero, sesion.entorno(), ahora)
                    .orElseThrow(ErrorDemostracion::noDisponible);
            return emitir(rol, sesion.inquilino(), sesion.entorno(), vence, ahora);
        }
        controlarLimites(origen, ahora);
        String entornoId = UUID.randomUUID().toString();
        int numero = entornos.reservarDisponible(propiedades.entornos(), entornoId, ahora,
                        ahora.minus(RECUPERACION_PREPARACION))
                .orElseThrow(ErrorDemostracion::capacidadAgotada);
        try {
            entornos.registrarCreacion(origen, ahora);
            reinicioPropio.reiniciar(ContextoInquilino.nombreDe(numero));
            reinicioRemoto.reiniciar(numero);
        } catch (RuntimeException excepcion) {
            registro.warn("No se pudo preparar el entorno de demostración {}: {}", numero, excepcion.getClass().getSimpleName());
            entornos.liberar(numero, entornoId, reloj.instant());
            throw excepcion instanceof ErrorDemostracion ? excepcion : ErrorDemostracion.noDisponible();
        }
        Instant vence = ahora.plus(Duration.ofMinutes(propiedades.vigenciaMinutos()));
        if (!entornos.activar(numero, entornoId, vence, reloj.instant())) {
            throw ErrorDemostracion.noDisponible();
        }
        return emitir(rol, ContextoInquilino.nombreDe(numero), entornoId, vence, ahora);
    }

    public void cerrar(UsuarioAutenticado sesion) {
        if (sesion.inquilino() == null) {
            return;
        }
        int numero = ContextoInquilino.numeroDe(sesion.inquilino());
        entornos.liberar(numero, sesion.entorno(), reloj.instant());
        try {
            reinicioPropio.reiniciar(sesion.inquilino());
            reinicioRemoto.reiniciar(numero);
        } catch (RuntimeException excepcion) {
            registro.warn("La limpieza del entorno {} quedó pendiente hasta su próxima asignación", numero);
        }
    }

    public boolean estaVigente(String inquilino, String entorno) {
        if (inquilino == null || entorno == null || !ContextoInquilino.esValido(inquilino)) {
            return false;
        }
        return entornos.vencimientoVigente(ContextoInquilino.numeroDe(inquilino), entorno, reloj.instant()).isPresent();
    }

    private void controlarLimites(String origen, Instant ahora) {
        Instant desde = ahora.minus(Duration.ofHours(1));
        if (entornos.contarCreacionesDeOrigen(origen, desde) >= propiedades.creacionesPorOrigenYHora()
                || entornos.contarCreaciones(desde) >= propiedades.creacionesGlobalesPorHora()) {
            throw new DemasiadosIntentos("Se alcanzó el límite de entornos de demostración por hora", 600);
        }
    }

    private RespuestaSesion emitir(Rol rol, String inquilino, String entornoId, Instant vence, Instant ahora) {
        String correo = switch (rol) {
            case ADMINISTRADOR -> propiedades.correoAdministrador();
            case NUTRICIONISTA -> propiedades.correoNutricionista();
            case PACIENTE -> propiedades.correoPaciente();
            default -> throw new SolicitudInvalida("Rol de demostración no válido");
        };
        Usuario usuario = ContextoInquilino.ejecutarEn(inquilino, () -> repositorioUsuarios.findByCorreo(correo))
                .filter(candidato -> candidato.rol() == rol)
                .orElseThrow(ErrorDemostracion::noDisponible);
        Duration vigencia = Duration.between(ahora, vence);
        String token = servicioTokens.generarHasta(usuario.id(), usuario.correo(), usuario.rol(), vence, inquilino, entornoId);
        return RespuestaSesion.bearer(token, vigencia.toSeconds(), UsuarioRespuesta.desde(usuario));
    }
}

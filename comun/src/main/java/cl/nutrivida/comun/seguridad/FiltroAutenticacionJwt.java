package cl.nutrivida.comun.seguridad;

import cl.nutrivida.comun.demostracion.ContextoInquilino;
import cl.nutrivida.comun.demostracion.PropiedadesDemostracion;
import cl.nutrivida.comun.excepciones.ServicioNoDisponible;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.HttpHeaders;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

public class FiltroAutenticacionJwt extends OncePerRequestFilter {

    private static final String PREFIJO_BEARER = "Bearer ";

    private final ServicioTokens servicioTokens;
    private final ObjectProvider<VerificadorRevocacion> verificadorRevocacion;

    private final RespuestasSeguridadJson respuestasSeguridad;
    private final boolean modoDemostracion;

    public FiltroAutenticacionJwt(ServicioTokens servicioTokens, ObjectProvider<VerificadorRevocacion> verificadorRevocacion,
                                  RespuestasSeguridadJson respuestasSeguridad) {
        this(servicioTokens, verificadorRevocacion, respuestasSeguridad, null);
    }

    public FiltroAutenticacionJwt(ServicioTokens servicioTokens, ObjectProvider<VerificadorRevocacion> verificadorRevocacion,
                                  RespuestasSeguridadJson respuestasSeguridad, PropiedadesDemostracion demostracion) {
        this.servicioTokens = servicioTokens;
        this.verificadorRevocacion = verificadorRevocacion;
        this.respuestasSeguridad = respuestasSeguridad;
        this.modoDemostracion = demostracion != null && demostracion.habilitada();
    }

    @Override
    protected void doFilterInternal(HttpServletRequest peticion, HttpServletResponse respuesta, FilterChain cadena)
            throws ServletException, IOException {
        ContextoInquilino.limpiar();
        try {
            String cabecera = peticion.getHeader(HttpHeaders.AUTHORIZATION);
            if (cabecera != null && cabecera.startsWith(PREFIJO_BEARER)) {
                String token = cabecera.substring(PREFIJO_BEARER.length());
                try {
                    Optional<UsuarioAutenticado> usuarioDeToken = servicioTokens.validar(token);
                    if (usuarioDeToken.isPresent()) {
                        usuarioDeToken.filter(this::admiteEntorno)
                                .filter(this::noEstaRevocado)
                                .ifPresent(usuario -> establecerAutenticacion(usuario, token));
                    } else {
                        servicioTokens.validarInterno(token)
                                .filter(interno -> !modoDemostracion || interno.inquilino() != null)
                                .ifPresent(interno -> {
                                    fijarInquilino(interno.inquilino());
                                    establecerAutenticacionInterna(interno, token);
                                });
                    }
                } catch (ServicioNoDisponible excepcion) {
                    respuestasSeguridad.servicioNoDisponible(peticion, respuesta, excepcion.getMessage());
                    return;
                }
            }
            cadena.doFilter(peticion, respuesta);
        } finally {
            ContextoInquilino.limpiar();
        }
    }

    private boolean admiteEntorno(UsuarioAutenticado usuario) {
        if (modoDemostracion && (usuario.inquilino() == null || usuario.rol() == Rol.SERVICIO_INTERNO)) {
            return false;
        }
        fijarInquilino(usuario.inquilino());
        return true;
    }

    private void fijarInquilino(String inquilino) {
        if (inquilino != null) {
            ContextoInquilino.fijar(inquilino);
        }
    }

    private boolean noEstaRevocado(UsuarioAutenticado usuario) {
        if (usuario.rol() == Rol.SERVICIO_INTERNO) {
            return true;
        }
        VerificadorRevocacion verificador = verificadorRevocacion.getIfAvailable();
        return verificador != null && !verificador.estaRevocado(usuario);
    }

    private void establecerAutenticacion(UsuarioAutenticado usuario, String token) {
        List<GrantedAuthority> autoridades = new ArrayList<>();
        autoridades.add(new SimpleGrantedAuthority("ROLE_" + usuario.rol().name()));
        if (usuario.rol() == Rol.SERVICIO_INTERNO) {
            PermisosInternos.TODOS.forEach(permiso ->
                    autoridades.add(new SimpleGrantedAuthority(PermisosInternos.PREFIJO_AUTORIDAD + permiso)));
        }
        var autenticacion = new UsernamePasswordAuthenticationToken(usuario, token, autoridades);
        SecurityContextHolder.getContext().setAuthentication(autenticacion);
    }

    private void establecerAutenticacionInterna(TokenInterno interno, String token) {
        List<GrantedAuthority> autoridades = new ArrayList<>();
        autoridades.add(new SimpleGrantedAuthority("ROLE_" + Rol.SERVICIO_INTERNO.name()));
        interno.permisos().forEach(permiso ->
                autoridades.add(new SimpleGrantedAuthority(PermisosInternos.PREFIJO_AUTORIDAD + permiso)));
        var usuario = new UsuarioAutenticado(interno.emisor(), "interno@nutrivida.local", Rol.SERVICIO_INTERNO,
                interno.identificador(), Instant.now());
        var autenticacion = new UsernamePasswordAuthenticationToken(usuario, token, autoridades);
        SecurityContextHolder.getContext().setAuthentication(autenticacion);
    }
}

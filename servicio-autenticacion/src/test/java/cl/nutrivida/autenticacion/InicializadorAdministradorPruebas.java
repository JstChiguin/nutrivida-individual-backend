package cl.nutrivida.autenticacion;

import cl.nutrivida.autenticacion.modelo.Usuario;
import cl.nutrivida.autenticacion.repositorio.RepositorioUsuarios;
import cl.nutrivida.autenticacion.servicio.InicializadorAdministrador;
import cl.nutrivida.autenticacion.servicio.ServicioAutenticacion;
import cl.nutrivida.comun.seguridad.Rol;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.Instant;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class InicializadorAdministradorPruebas {

    private final RepositorioUsuarios repositorio = mock(RepositorioUsuarios.class);
    private final ServicioAutenticacion servicio = mock(ServicioAutenticacion.class);
    private final PasswordEncoder codificador = new BCryptPasswordEncoder(4);

    private InicializadorAdministrador crear(String correo, String contrasena) {
        return new InicializadorAdministrador(repositorio, servicio, codificador, correo, contrasena);
    }

    private Usuario administrador(String hash) {
        return new Usuario("a1", "admin@nutrivida.test", hash, "Administrador", Rol.ADMINISTRADOR, true, Instant.now(),
                Instant.now(), null, 0L);
    }

    @Test
    void sinCredencialesNoHaceNada() {
        crear("", "").run(null);
        crear("admin@nutrivida.test", "").run(null);

        verify(servicio, never()).guardarUsuarioNuevo(any(), any(), any(), any());
        verify(repositorio, never()).save(any());
    }

    @Test
    void creaElAdministradorSoloSiNoExisteNinguno() {
        when(repositorio.existsByRol(Rol.ADMINISTRADOR)).thenReturn(false);

        crear("Admin@Nutrivida.test", "ContrasenaSintetica1").run(null);

        verify(servicio).guardarUsuarioNuevo("Administrador NutriVida", "admin@nutrivida.test", "ContrasenaSintetica1",
                Rol.ADMINISTRADOR);
    }

    @Test
    void noModificaUnAdministradorConContrasenaOperativa() {
        when(repositorio.existsByRol(Rol.ADMINISTRADOR)).thenReturn(true);
        when(repositorio.findByCorreo("admin@nutrivida.test"))
                .thenReturn(Optional.of(administrador(codificador.encode("OtraSintetica2"))));

        crear("admin@nutrivida.test", "ContrasenaSintetica1").run(null);

        verify(repositorio, never()).save(any());
        verify(servicio, never()).guardarUsuarioNuevo(any(), any(), any(), any());
    }

    @Test
    void estableceLaContrasenaDelAdministradorBloqueadoDeUnaSemilla() {
        when(repositorio.existsByRol(Rol.ADMINISTRADOR)).thenReturn(true);
        when(repositorio.findByCorreo("admin@nutrivida.test")).thenReturn(Optional.of(administrador(Usuario.HASH_BLOQUEADO)));

        crear("admin@nutrivida.test", "ContrasenaSintetica1").run(null);

        ArgumentCaptor<Usuario> guardado = ArgumentCaptor.forClass(Usuario.class);
        verify(repositorio).save(guardado.capture());
        assertThat(codificador.matches("ContrasenaSintetica1", guardado.getValue().hashContrasena())).isTrue();
        assertThat(guardado.getValue().hashContrasena()).isNotEqualTo(Usuario.HASH_BLOQUEADO);
    }

    @Test
    void noTocaCuentasBloqueadasQueNoSonElAdministradorConfigurado() {
        Usuario paciente = new Usuario("p1", "admin@nutrivida.test", Usuario.HASH_BLOQUEADO, "Paciente", Rol.PACIENTE, true,
                Instant.now(), Instant.now(), null, 0L);
        when(repositorio.existsByRol(Rol.ADMINISTRADOR)).thenReturn(true);
        when(repositorio.findByCorreo("admin@nutrivida.test")).thenReturn(Optional.of(paciente));

        crear("admin@nutrivida.test", "ContrasenaSintetica1").run(null);
        when(repositorio.findByCorreo("otro@nutrivida.test")).thenReturn(Optional.empty());
        crear("otro@nutrivida.test", "ContrasenaSintetica1").run(null);

        verify(repositorio, never()).save(any());
    }

    @Test
    void unaCuentaBloqueadaNuncaAceptaUnaContrasenaEnElLogin() {
        assertThat(codificador.matches("cualquiera", Usuario.HASH_BLOQUEADO)).isFalse();
        assertThat(codificador.matches(Usuario.HASH_BLOQUEADO, Usuario.HASH_BLOQUEADO)).isFalse();
        assertThat(Usuario.HASH_BLOQUEADO.length()).isGreaterThanOrEqualTo(20);
    }
}

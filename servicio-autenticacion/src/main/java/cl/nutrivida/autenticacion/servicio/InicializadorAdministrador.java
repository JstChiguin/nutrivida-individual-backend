package cl.nutrivida.autenticacion.servicio;

import cl.nutrivida.autenticacion.modelo.Usuario;
import cl.nutrivida.autenticacion.repositorio.RepositorioUsuarios;
import cl.nutrivida.comun.seguridad.Rol;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "nutrivida.demostracion.habilitada", havingValue = "false", matchIfMissing = true)
public class InicializadorAdministrador implements ApplicationRunner {

    private static final Logger registro = LoggerFactory.getLogger(InicializadorAdministrador.class);

    private final RepositorioUsuarios repositorioUsuarios;
    private final ServicioAutenticacion servicioAutenticacion;
    private final PasswordEncoder codificadorContrasenas;
    private final String correoAdministrador;
    private final String contrasenaAdministrador;

    public InicializadorAdministrador(RepositorioUsuarios repositorioUsuarios,
                                      ServicioAutenticacion servicioAutenticacion,
                                      PasswordEncoder codificadorContrasenas,
                                      @Value("${nutrivida.administrador.correo:}") String correoAdministrador,
                                      @Value("${nutrivida.administrador.contrasena:}") String contrasenaAdministrador) {
        this.repositorioUsuarios = repositorioUsuarios;
        this.servicioAutenticacion = servicioAutenticacion;
        this.codificadorContrasenas = codificadorContrasenas;
        this.correoAdministrador = correoAdministrador;
        this.contrasenaAdministrador = contrasenaAdministrador;
    }

    @Override
    public void run(ApplicationArguments argumentos) {
        boolean hayCredenciales = !correoAdministrador.isBlank() && !contrasenaAdministrador.isBlank();
        if (!hayCredenciales) {
            return;
        }
        String correo = ServicioAutenticacion.normalizarCorreo(correoAdministrador);
        if (!repositorioUsuarios.existsByRol(Rol.ADMINISTRADOR)) {
            servicioAutenticacion.guardarUsuarioNuevo("Administrador NutriVida", correo, contrasenaAdministrador,
                    Rol.ADMINISTRADOR);
            registro.info("Se creó la cuenta de administrador inicial");
            return;
        }
        repositorioUsuarios.findByCorreo(correo)
                .filter(usuario -> usuario.rol() == Rol.ADMINISTRADOR && Usuario.HASH_BLOQUEADO.equals(usuario.hashContrasena()))
                .ifPresent(usuario -> {
                    repositorioUsuarios.save(usuario.conHashContrasena(codificadorContrasenas.encode(contrasenaAdministrador)));
                    registro.info("Se estableció la contraseña inicial de la cuenta de administrador bloqueada");
                });
    }
}

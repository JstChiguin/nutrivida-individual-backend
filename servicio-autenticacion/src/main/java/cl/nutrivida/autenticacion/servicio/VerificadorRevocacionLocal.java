package cl.nutrivida.autenticacion.servicio;

import cl.nutrivida.autenticacion.repositorio.AlmacenRevocaciones;
import cl.nutrivida.autenticacion.demostracion.ServicioEntornosDemostracion;
import cl.nutrivida.comun.seguridad.UsuarioAutenticado;
import org.springframework.beans.factory.ObjectProvider;
import cl.nutrivida.comun.seguridad.VerificadorRevocacion;
import org.springframework.stereotype.Component;

@Component
public class VerificadorRevocacionLocal implements VerificadorRevocacion {

    private final AlmacenRevocaciones almacenRevocaciones;

    private final ServicioEntornosDemostracion entornos;

    public VerificadorRevocacionLocal(AlmacenRevocaciones almacenRevocaciones,
                                      ObjectProvider<ServicioEntornosDemostracion> entornos) {
        this.almacenRevocaciones = almacenRevocaciones;
        this.entornos = entornos.getIfAvailable();
    }

    @Override
    public boolean estaRevocado(UsuarioAutenticado usuario) {
        if (entornos != null && !entornos.estaVigente(usuario.inquilino(), usuario.entorno())) {
            return true;
        }
        return almacenRevocaciones.estaRevocado(usuario.identificadorToken(), usuario.usuarioId(), usuario.emitidoEn());
    }
}

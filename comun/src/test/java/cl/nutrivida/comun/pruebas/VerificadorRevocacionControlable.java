package cl.nutrivida.comun.pruebas;

import cl.nutrivida.comun.seguridad.UsuarioAutenticado;
import cl.nutrivida.comun.seguridad.VerificadorRevocacion;

import java.time.Instant;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

public class VerificadorRevocacionControlable implements VerificadorRevocacion {

    private final Set<String> tokensRevocados = ConcurrentHashMap.newKeySet();
    private final Map<String, Instant> usuariosInvalidados = new ConcurrentHashMap<>();

    public void revocarToken(String identificadorToken) {
        tokensRevocados.add(identificadorToken);
    }

    public void invalidarUsuario(String usuarioId) {
        usuariosInvalidados.put(usuarioId, Instant.now());
    }

    public void limpiar() {
        tokensRevocados.clear();
        usuariosInvalidados.clear();
    }

    @Override
    public boolean estaRevocado(UsuarioAutenticado usuario) {
        Instant desde = usuariosInvalidados.get(usuario.usuarioId());
        return tokensRevocados.contains(usuario.identificadorToken())
                || (desde != null && !desde.isBefore(usuario.emitidoEn()));
    }
}

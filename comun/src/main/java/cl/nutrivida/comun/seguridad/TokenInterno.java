package cl.nutrivida.comun.seguridad;

import java.util.Set;

public record TokenInterno(String emisor, Set<String> permisos, String identificador, String inquilino) {

    public TokenInterno(String emisor, Set<String> permisos, String identificador) {
        this(emisor, permisos, identificador, null);
    }
}

package cl.nutrivida.comun.seguridad;

import io.jsonwebtoken.MalformedJwtException;

final class FormatoToken {

    static final int LONGITUD_MAXIMA = 8192;
    private static final int SEPARADORES_DE_UN_TOKEN_FIRMADO = 2;

    private FormatoToken() {
    }

    static String exigirFirmado(String token) {
        if (token == null || token.length() > LONGITUD_MAXIMA
                || token.chars().filter(caracter -> caracter == '.').count() != SEPARADORES_DE_UN_TOKEN_FIRMADO) {
            throw new MalformedJwtException("Formato de token no admitido");
        }
        return token;
    }
}

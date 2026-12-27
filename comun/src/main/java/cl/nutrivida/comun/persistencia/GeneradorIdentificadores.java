package cl.nutrivida.comun.persistencia;

import java.security.SecureRandom;
import java.time.Instant;
import java.util.HexFormat;

public final class GeneradorIdentificadores {

    private static final SecureRandom ALEATORIO = new SecureRandom();

    private GeneradorIdentificadores() {
    }

    public static String nuevo() {
        byte[] bytes = new byte[12];
        ALEATORIO.nextBytes(bytes);
        int segundos = (int) Instant.now().getEpochSecond();
        bytes[0] = (byte) (segundos >>> 24);
        bytes[1] = (byte) (segundos >>> 16);
        bytes[2] = (byte) (segundos >>> 8);
        bytes[3] = (byte) segundos;
        return HexFormat.of().formatHex(bytes);
    }
}

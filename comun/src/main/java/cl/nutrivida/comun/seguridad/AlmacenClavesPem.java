package cl.nutrivida.comun.seguridad;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.MessageDigest;
import java.security.PrivateKey;
import java.security.PublicKey;
import java.security.interfaces.RSAPrivateCrtKey;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.RSAPublicKeySpec;
import java.security.spec.X509EncodedKeySpec;
import java.util.Base64;

final class AlmacenClavesPem {

    private static final String MARCA_PEM = "-----BEGIN";
    private static final int MINIMO_BITS_RSA = 2048;

    private AlmacenClavesPem() {
    }

    static PrivateKey leerPrivada(String referencia) {
        try {
            byte[] contenido = decodificar(texto(referencia));
            PrivateKey clave = KeyFactory.getInstance("RSA").generatePrivate(new PKCS8EncodedKeySpec(contenido));
            if (!(clave instanceof RSAPrivateCrtKey rsa) || rsa.getModulus().bitLength() < MINIMO_BITS_RSA) {
                throw new IllegalStateException("La clave privada debe ser RSA de al menos " + MINIMO_BITS_RSA + " bits");
            }
            return clave;
        } catch (GeneralSecurityException | IllegalArgumentException excepcion) {
            throw new IllegalStateException("No fue posible leer la clave privada indicada");
        }
    }

    static PublicKey leerPublica(String referencia) {
        try {
            byte[] contenido = decodificar(texto(referencia));
            PublicKey clave = KeyFactory.getInstance("RSA").generatePublic(new X509EncodedKeySpec(contenido));
            if (!(clave instanceof java.security.interfaces.RSAPublicKey rsa) || rsa.getModulus().bitLength() < MINIMO_BITS_RSA) {
                throw new IllegalStateException("La clave pública debe ser RSA de al menos " + MINIMO_BITS_RSA + " bits");
            }
            return clave;
        } catch (GeneralSecurityException | IllegalArgumentException excepcion) {
            throw new IllegalStateException("No fue posible leer la clave pública indicada");
        }
    }

    static PublicKey derivarPublica(PrivateKey privada) {
        try {
            RSAPrivateCrtKey rsa = (RSAPrivateCrtKey) privada;
            return KeyFactory.getInstance("RSA").generatePublic(new RSAPublicKeySpec(rsa.getModulus(), rsa.getPublicExponent()));
        } catch (GeneralSecurityException excepcion) {
            throw new IllegalStateException("No fue posible derivar la clave pública");
        }
    }

    static String huella(PublicKey clave) {
        try {
            byte[] resumen = MessageDigest.getInstance("SHA-256").digest(clave.getEncoded());
            return Base64.getUrlEncoder().withoutPadding().encodeToString(resumen).substring(0, 16);
        } catch (GeneralSecurityException excepcion) {
            throw new IllegalStateException("No fue posible calcular la huella de la clave");
        }
    }

    private static String texto(String referencia) {
        if (referencia == null || referencia.isBlank()) {
            throw new IllegalStateException("Falta una clave requerida");
        }
        if (referencia.contains(MARCA_PEM)) {
            return referencia;
        }
        try {
            return Files.readString(Path.of(referencia.trim()), StandardCharsets.UTF_8);
        } catch (IOException excepcion) {
            throw new IllegalStateException("No fue posible leer el archivo de la clave");
        }
    }

    private static byte[] decodificar(String pem) {
        String limpio = pem.replaceAll("-----(BEGIN|END)[A-Z ]+-----", "").replaceAll("\\s", "");
        return Base64.getDecoder().decode(limpio);
    }
}

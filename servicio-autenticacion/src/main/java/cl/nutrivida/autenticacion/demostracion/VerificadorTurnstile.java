package cl.nutrivida.autenticacion.demostracion;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import tools.jackson.databind.JsonNode;

public class VerificadorTurnstile {

    private static final Logger registro = LoggerFactory.getLogger(VerificadorTurnstile.class);
    private static final int LONGITUD_MAXIMA_TOKEN = 2048;

    private final RestClient cliente;
    private final String claveSecreta;

    public VerificadorTurnstile(RestClient cliente, String claveSecreta) {
        this.cliente = cliente;
        this.claveSecreta = claveSecreta == null ? "" : claveSecreta.trim();
    }

    public boolean activo() {
        return !claveSecreta.isEmpty();
    }

    public void exigir(String tokenDesafio, String origen) {
        if (!activo()) {
            return;
        }
        if (tokenDesafio == null || tokenDesafio.isBlank() || tokenDesafio.length() > LONGITUD_MAXIMA_TOKEN) {
            throw ErrorDemostracion.verificacionRequerida();
        }
        MultiValueMap<String, String> formulario = new LinkedMultiValueMap<>();
        formulario.add("secret", claveSecreta);
        formulario.add("response", tokenDesafio);
        if (origen != null && !origen.isBlank()) {
            formulario.add("remoteip", origen);
        }
        JsonNode respuesta;
        try {
            respuesta = cliente.post().contentType(MediaType.APPLICATION_FORM_URLENCODED).body(formulario)
                    .retrieve().body(JsonNode.class);
        } catch (RestClientException excepcion) {
            registro.warn("No fue posible consultar la verificación de Turnstile: {}", excepcion.getClass().getSimpleName());
            throw ErrorDemostracion.noDisponible();
        }
        if (respuesta == null || !respuesta.path("success").asBoolean(false)) {
            registro.info("Verificación de Turnstile rechazada");
            throw ErrorDemostracion.verificacionRequerida();
        }
    }
}

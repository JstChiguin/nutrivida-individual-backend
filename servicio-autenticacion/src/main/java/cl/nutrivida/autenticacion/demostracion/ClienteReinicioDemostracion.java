package cl.nutrivida.autenticacion.demostracion;

import cl.nutrivida.comun.demostracion.ContextoInquilino;
import cl.nutrivida.comun.seguridad.PermisosInternos;
import cl.nutrivida.comun.seguridad.ServicioTokens;
import org.springframework.http.HttpHeaders;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class ClienteReinicioDemostracion {

    private static final Logger registro = LoggerFactory.getLogger(ClienteReinicioDemostracion.class);

    private final RestClient clinico;
    private final RestClient agenda;
    private final ServicioTokens servicioTokens;

    public ClienteReinicioDemostracion(RestClient clinico, RestClient agenda, ServicioTokens servicioTokens) {
        this.clinico = clinico;
        this.agenda = agenda;
        this.servicioTokens = servicioTokens;
    }

    public void reiniciar(int numero) {
        String inquilino = ContextoInquilino.nombreDe(numero);
        ContextoInquilino.ejecutarEn(inquilino, () -> {
            llamar(clinico, PermisosInternos.SERVICIO_CLINICO, numero);
            llamar(agenda, PermisosInternos.SERVICIO_AGENDA, numero);
            return null;
        });
    }

    private void llamar(RestClient cliente, String destino, int numero) {
        String token = servicioTokens.generarInterno(destino, PermisosInternos.DEMOSTRACION_REINICIAR);
        try {
            cliente.post()
                    .uri("/api/v1/internos/demostracion/{numero}/reinicio", numero)
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                    .retrieve()
                    .toBodilessEntity();
        } catch (RestClientResponseException excepcion) {
            registro.warn("El servicio {} respondió {} al reiniciar el entorno {}", destino, excepcion.getStatusCode().value(), numero);
            throw ErrorDemostracion.noDisponible();
        } catch (RestClientException excepcion) {
            registro.warn("El servicio {} no respondió al reiniciar el entorno {}: {}", destino, numero,
                    excepcion.getClass().getSimpleName());
            throw ErrorDemostracion.noDisponible();
        }
    }
}

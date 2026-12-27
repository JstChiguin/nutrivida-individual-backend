package cl.nutrivida.agenda;

import cl.nutrivida.agenda.configuracion.ConfiguracionAgenda;
import cl.nutrivida.agenda.configuracion.PropiedadesAgenda;
import cl.nutrivida.comun.seguridad.FiltroPasarela;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class ClienteClinicoPasarelaPruebas {

    @Test
    void lasConsultasAlServicioClinicoLlevanElSecretoDeLaPasarelaSoloCuandoExiste() throws IOException {
        List<String> recibidas = new ArrayList<>();
        HttpServer servidor = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        servidor.createContext("/", intercambio -> {
            recibidas.add(String.valueOf(intercambio.getRequestHeaders().getFirst(FiltroPasarela.CABECERA_PASARELA)));
            intercambio.sendResponseHeaders(204, -1);
            intercambio.close();
        });
        servidor.start();
        try {
            PropiedadesAgenda propiedades = new PropiedadesAgenda(null, 0, 0,
                    "http://127.0.0.1:" + servidor.getAddress().getPort(), 0);
            ConfiguracionAgenda configuracion = new ConfiguracionAgenda();
            for (String secreto : List.of("secreto-de-pasarela-de-laboratorio-0001", "")) {
                configuracion.clienteRestClinico(propiedades, secreto).get().uri("/api/v1/servicios/1")
                        .retrieve().toBodilessEntity();
            }
        } finally {
            servidor.stop(0);
        }
        assertThat(recibidas).containsExactly("secreto-de-pasarela-de-laboratorio-0001", "null");
    }
}

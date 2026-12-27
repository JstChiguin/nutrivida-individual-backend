package cl.nutrivida.comun.demostracion;

import org.springframework.jdbc.core.simple.JdbcClient;

public class ServicioReinicioEntorno {

    private final JdbcClient clientePublico;

    public ServicioReinicioEntorno(JdbcClient clientePublico) {
        this.clientePublico = clientePublico;
    }

    public void reiniciar(String inquilino) {
        if (!ContextoInquilino.esValido(inquilino)) {
            throw new IllegalArgumentException("Identificador de entorno no válido");
        }
        clientePublico.sql("SELECT public.demostracion_reiniciar(:numero)")
                .param("numero", ContextoInquilino.numeroDe(inquilino))
                .query().singleRow();
    }
}

package cl.nutrivida.comun.excepciones;

import org.springframework.http.HttpStatus;

public class DemasiadosIntentos extends ExcepcionNegocio {

    private final long segundosEspera;

    public DemasiadosIntentos(String mensaje, long segundosEspera) {
        super(HttpStatus.TOO_MANY_REQUESTS, "DEMASIADOS_INTENTOS", mensaje);
        this.segundosEspera = Math.max(1, segundosEspera);
    }

    public long getSegundosEspera() {
        return segundosEspera;
    }
}

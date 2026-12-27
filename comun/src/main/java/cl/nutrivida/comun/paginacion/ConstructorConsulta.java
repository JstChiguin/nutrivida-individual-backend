package cl.nutrivida.comun.paginacion;

import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.Expression;
import jakarta.persistence.criteria.Join;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import jakarta.persistence.criteria.Subquery;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;

public final class ConstructorConsulta {

    private static final char ESCAPE = '!';

    private interface Condicion {
        Predicate aplicar(Root<?> raiz, CriteriaQuery<?> consulta, CriteriaBuilder criterios);
    }

    private final List<Condicion> condiciones = new ArrayList<>();

    private ConstructorConsulta() {
    }

    public static ConstructorConsulta nuevo() {
        return new ConstructorConsulta();
    }

    public ConstructorConsulta textoEn(String texto, String... campos) {
        if (texto != null && !texto.isBlank()) {
            String patron = "%" + escapar(texto.trim().toLowerCase(Locale.ROOT)) + "%";
            condiciones.add((raiz, consulta, criterios) -> criterios.or(java.util.Arrays.stream(campos)
                    .map(campo -> coincide(raiz, consulta, criterios, campo, patron))
                    .toArray(Predicate[]::new)));
        }
        return this;
    }

    public ConstructorConsulta igual(String campo, Object valor) {
        if (valor != null) {
            condiciones.add((raiz, consulta, criterios) -> criterios.equal(raiz.get(campo), valor));
        }
        return this;
    }

    public ConstructorConsulta contiene(String campo, Object valor) {
        if (valor != null) {
            condiciones.add((raiz, consulta, criterios) ->
                    criterios.isMember(valor, raiz.<Collection<Object>>get(campo)));
        }
        return this;
    }

    public ConstructorConsulta entreFechas(String campo, Instant desde, Instant hasta) {
        if (desde != null) {
            condiciones.add((raiz, consulta, criterios) ->
                    criterios.greaterThanOrEqualTo(raiz.<Instant>get(campo), desde));
        }
        if (hasta != null) {
            condiciones.add((raiz, consulta, criterios) -> criterios.lessThan(raiz.<Instant>get(campo), hasta));
        }
        return this;
    }

    public <T> Page<T> paginar(JpaSpecificationExecutor<T> repositorio, Pageable paginacion) {
        return repositorio.findAll(comoEspecificacion(), paginacion);
    }

    private <T> Specification<T> comoEspecificacion() {
        return (raiz, consulta, criterios) -> criterios.and(condiciones.stream()
                .map(condicion -> condicion.aplicar(raiz, consulta, criterios))
                .toArray(Predicate[]::new));
    }

    private static Predicate coincide(Root<?> raiz, CriteriaQuery<?> consulta, CriteriaBuilder criterios, String campo,
                                      String patron) {
        if (!raiz.getModel().getAttribute(campo).isCollection()) {
            return criterios.like(criterios.lower(raiz.get(campo)), patron, ESCAPE);
        }
        Subquery<Integer> existe = consulta.subquery(Integer.class);
        Join<Object, Object> elementos = existe.correlate(raiz).join(campo);
        Expression<String> valor = elementos.as(String.class);
        existe.select(criterios.literal(1)).where(criterios.like(criterios.lower(valor), patron, ESCAPE));
        return criterios.exists(existe);
    }

    private static String escapar(String texto) {
        return texto.replace("!", "!!").replace("%", "!%").replace("_", "!_");
    }
}

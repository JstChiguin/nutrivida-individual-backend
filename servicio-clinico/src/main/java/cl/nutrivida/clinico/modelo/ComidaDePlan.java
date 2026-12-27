package cl.nutrivida.clinico.modelo;

import cl.nutrivida.comun.persistencia.GeneradorIdentificadores;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Embeddable;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OrderColumn;
import jakarta.persistence.Table;
import org.hibernate.annotations.Fetch;
import org.hibernate.annotations.FetchMode;

import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "plan_comidas")
public class ComidaDePlan {

    @Id
    private String id;
    private String nombre;
    private String horario;
    private String recomendaciones;
    @ElementCollection(fetch = FetchType.EAGER)
    @Fetch(FetchMode.SUBSELECT)
    @CollectionTable(name = "comida_alimentos", joinColumns = @JoinColumn(name = "comida_id"))
    @OrderColumn(name = "posicion")
    private List<Porcion> alimentos;

    protected ComidaDePlan() {
    }

    ComidaDePlan(PlanAlimentario.Comida comida) {
        this.id = GeneradorIdentificadores.nuevo();
        this.nombre = comida.nombre();
        this.horario = comida.horario();
        this.recomendaciones = comida.recomendaciones();
        this.alimentos = new ArrayList<>();
        if (comida.alimentos() != null) {
            comida.alimentos().forEach(porcion ->
                    alimentos.add(new Porcion(porcion.alimento(), porcion.cantidad(), porcion.unidad())));
        }
    }

    @Embeddable
    public record Porcion(String alimento, double cantidad, String unidad) {
    }

    PlanAlimentario.Comida comoComida() {
        return new PlanAlimentario.Comida(nombre, horario, alimentos.stream()
                .map(porcion -> new PlanAlimentario.AlimentoPorcion(porcion.alimento(), porcion.cantidad(),
                        porcion.unidad()))
                .toList(), recomendaciones);
    }
}

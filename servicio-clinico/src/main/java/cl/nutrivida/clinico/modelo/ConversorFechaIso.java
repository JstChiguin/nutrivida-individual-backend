package cl.nutrivida.clinico.modelo;

import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;

import java.time.LocalDate;

@Converter
public class ConversorFechaIso implements AttributeConverter<String, LocalDate> {

    @Override
    public LocalDate convertToDatabaseColumn(String fecha) {
        return fecha == null ? null : LocalDate.parse(fecha);
    }

    @Override
    public String convertToEntityAttribute(LocalDate fecha) {
        return fecha == null ? null : fecha.toString();
    }
}

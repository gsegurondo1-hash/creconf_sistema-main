package com.creconf.backend.entity.converter;

import com.creconf.backend.entity.EstadoDiseno;
import jakarta.persistence.Converter;

@Converter(autoApply = false)
public class EstadoDisenoConverter extends EnumBdConverter<EstadoDiseno> {
    public EstadoDisenoConverter() {
        super(EstadoDiseno.class);
    }
}

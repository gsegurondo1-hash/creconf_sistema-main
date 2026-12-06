package com.creconf.backend.entity.converter;

import com.creconf.backend.entity.EstadoDespacho;
import jakarta.persistence.Converter;

@Converter(autoApply = false)
public class EstadoDespachoConverter extends EnumBdConverter<EstadoDespacho> {
    public EstadoDespachoConverter() {
        super(EstadoDespacho.class);
    }
}

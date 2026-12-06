package com.creconf.backend.entity.converter;

import com.creconf.backend.entity.EstadoFactura;
import jakarta.persistence.Converter;

@Converter(autoApply = false)
public class EstadoFacturaConverter extends EnumBdConverter<EstadoFactura> {
    public EstadoFacturaConverter() {
        super(EstadoFactura.class);
    }
}

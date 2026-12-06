package com.creconf.backend.entity.converter;

import com.creconf.backend.entity.EstadoPago;
import jakarta.persistence.Converter;

@Converter(autoApply = false)
public class EstadoPagoConverter extends EnumBdConverter<EstadoPago> {
    public EstadoPagoConverter() {
        super(EstadoPago.class);
    }
}

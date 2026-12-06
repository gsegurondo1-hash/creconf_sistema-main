package com.creconf.backend.entity.converter;

import com.creconf.backend.entity.TipoPago;
import jakarta.persistence.Converter;

@Converter(autoApply = false)
public class TipoPagoConverter extends EnumBdConverter<TipoPago> {
    public TipoPagoConverter() {
        super(TipoPago.class);
    }
}

package com.creconf.backend.entity.converter;

import com.creconf.backend.entity.EstadoConfirmacionPago;
import jakarta.persistence.Converter;

@Converter(autoApply = false)
public class EstadoConfirmacionPagoConverter extends EnumBdConverter<EstadoConfirmacionPago> {
    public EstadoConfirmacionPagoConverter() {
        super(EstadoConfirmacionPago.class);
    }
}

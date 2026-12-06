package com.creconf.backend.entity.converter;

import com.creconf.backend.entity.TipoMovimiento;
import jakarta.persistence.Converter;

@Converter(autoApply = false)
public class TipoMovimientoConverter extends EnumBdConverter<TipoMovimiento> {
    public TipoMovimientoConverter() {
        super(TipoMovimiento.class);
    }
}

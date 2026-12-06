package com.creconf.backend.entity.converter;

import com.creconf.backend.entity.TipoEntrega;
import jakarta.persistence.Converter;

@Converter(autoApply = false)
public class TipoEntregaConverter extends EnumBdConverter<TipoEntrega> {
    public TipoEntregaConverter() {
        super(TipoEntrega.class);
    }
}

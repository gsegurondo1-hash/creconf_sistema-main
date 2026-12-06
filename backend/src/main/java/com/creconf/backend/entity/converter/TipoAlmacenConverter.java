package com.creconf.backend.entity.converter;

import com.creconf.backend.entity.TipoAlmacen;
import jakarta.persistence.Converter;

@Converter(autoApply = false)
public class TipoAlmacenConverter extends EnumBdConverter<TipoAlmacen> {
    public TipoAlmacenConverter() {
        super(TipoAlmacen.class);
    }
}

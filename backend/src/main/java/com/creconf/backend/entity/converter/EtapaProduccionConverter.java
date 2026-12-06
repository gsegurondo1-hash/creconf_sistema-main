package com.creconf.backend.entity.converter;

import com.creconf.backend.entity.EtapaProduccion;
import jakarta.persistence.Converter;

@Converter(autoApply = false)
public class EtapaProduccionConverter extends EnumBdConverter<EtapaProduccion> {
    public EtapaProduccionConverter() {
        super(EtapaProduccion.class);
    }
}

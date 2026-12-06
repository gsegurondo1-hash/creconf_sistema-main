package com.creconf.backend.entity.converter;

import com.creconf.backend.entity.EstadoEtapa;
import jakarta.persistence.Converter;

@Converter(autoApply = false)
public class EstadoEtapaConverter extends EnumBdConverter<EstadoEtapa> {
    public EstadoEtapaConverter() {
        super(EstadoEtapa.class);
    }
}

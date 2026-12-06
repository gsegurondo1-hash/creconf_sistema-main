package com.creconf.backend.entity.converter;

import com.creconf.backend.entity.EstadoReposicion;
import jakarta.persistence.Converter;

@Converter(autoApply = false)
public class EstadoReposicionConverter extends EnumBdConverter<EstadoReposicion> {
    public EstadoReposicionConverter() {
        super(EstadoReposicion.class);
    }
}

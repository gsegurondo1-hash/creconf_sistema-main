package com.creconf.backend.entity.converter;

import com.creconf.backend.entity.TemaVisual;
import jakarta.persistence.Converter;

/** usuario.tema_preferido es VARCHAR con CHECK ('claro' | 'oscuro'), no un ENUM de Postgres. */
@Converter(autoApply = false)
public class TemaVisualConverter extends EnumBdConverter<TemaVisual> {
    public TemaVisualConverter() {
        super(TemaVisual.class);
    }
}

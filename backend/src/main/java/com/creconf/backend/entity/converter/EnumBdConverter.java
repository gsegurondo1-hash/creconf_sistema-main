package com.creconf.backend.entity.converter;

import com.creconf.backend.entity.EnumBd;
import jakarta.persistence.AttributeConverter;

/**
 * Conversor generico EnumBd <-> texto del ENUM nativo de Postgres. Se usa
 * en vez de @JdbcTypeCode(NAMED_ENUM) porque ese modo compara por
 * Enum.name(), y los nombres Java no pueden llevar tildes ni espacios.
 * Cada enum solo necesita una subclase de una linea.
 */
public abstract class EnumBdConverter<E extends Enum<E> & EnumBd> implements AttributeConverter<E, String> {

    private final Class<E> tipo;

    protected EnumBdConverter(Class<E> tipo) {
        this.tipo = tipo;
    }

    @Override
    public String convertToDatabaseColumn(E attribute) {
        return attribute == null ? null : attribute.getValorBd();
    }

    @Override
    public E convertToEntityAttribute(String dbData) {
        return dbData == null ? null : EnumBd.desde(tipo, dbData);
    }
}

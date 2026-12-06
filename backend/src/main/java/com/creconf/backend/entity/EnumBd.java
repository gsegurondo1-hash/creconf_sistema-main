package com.creconf.backend.entity;

/**
 * Enum de Java que corresponde a un ENUM nativo de Postgres cuyos valores
 * tienen tildes, espacios o simbolos ("En Producción", "Anticipo 50%").
 * Cada constante guarda su texto exacto de BD en {@link #getValorBd()}.
 */
public interface EnumBd {

    String getValorBd();

    static <E extends Enum<E> & EnumBd> E desde(Class<E> tipo, String valorBd) {
        for (E e : tipo.getEnumConstants()) {
            if (e.getValorBd().equals(valorBd)) {
                return e;
            }
        }
        throw new IllegalArgumentException("Valor desconocido '" + valorBd + "' para " + tipo.getSimpleName());
    }
}

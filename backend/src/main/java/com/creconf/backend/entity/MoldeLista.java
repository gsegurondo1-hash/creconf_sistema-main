package com.creconf.backend.entity;

import java.util.Arrays;
import java.util.Optional;

/**
 * Moldes de la lista confirmada (V22). En la BD se guarda el texto ("Hombre", "Mujer", "Niño").
 * Las tallas de cada molde estan en la tabla talla_lista (V23) y se pueden editar.
 */
public enum MoldeLista {
    HOMBRE("Hombre"),
    MUJER("Mujer"),
    NINO("Niño");

    private final String valorBd;

    MoldeLista(String valorBd) {
        this.valorBd = valorBd;
    }

    public String getValorBd() {
        return valorBd;
    }

    public static Optional<MoldeLista> desdeBd(String valor) {
        return Arrays.stream(values()).filter(m -> m.valorBd.equals(valor)).findFirst();
    }
}

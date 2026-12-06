package com.creconf.backend.entity;

/**
 * ENUM nativo "etapa_produccion_enum". El orden de declaracion ES el orden
 * de la linea de produccion: cada etapa solo empieza cuando la anterior
 * esta completa.
 */
public enum EtapaProduccion implements EnumBd {
    CORTE("Corte"),
    IMPRESION("Impresión"),
    CONFECCION("Confección"),
    PLANCHA("Plancha"),
    TERMINADO("Terminado");

    private final String valorBd;

    EtapaProduccion(String valorBd) {
        this.valorBd = valorBd;
    }

    @Override
    public String getValorBd() {
        return valorBd;
    }

    /** Etapa que debe estar completa antes de esta; null para CORTE. */
    public EtapaProduccion anterior() {
        return ordinal() == 0 ? null : values()[ordinal() - 1];
    }

    public boolean esPrimera() {
        return this == CORTE;
    }

    public static int total() {
        return values().length;
    }
}

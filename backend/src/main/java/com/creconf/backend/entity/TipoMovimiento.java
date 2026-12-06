package com.creconf.backend.entity;

/** ENUM nativo "tipo_movimiento_enum". */
public enum TipoMovimiento implements EnumBd {
    ENTRADA("Entrada"),
    SALIDA("Salida");

    private final String valorBd;

    TipoMovimiento(String valorBd) {
        this.valorBd = valorBd;
    }

    @Override
    public String getValorBd() {
        return valorBd;
    }
}

package com.creconf.backend.entity;

/** ENUM nativo "estado_factura_enum". */
public enum EstadoFactura implements EnumBd {
    EMITIDA("Emitida"),
    ANULADA("Anulada");

    private final String valorBd;

    EstadoFactura(String valorBd) {
        this.valorBd = valorBd;
    }

    @Override
    public String getValorBd() {
        return valorBd;
    }
}

package com.creconf.backend.entity;

/**
 * Corresponde al ENUM nativo de Postgres "estado_pago_enum". Se
 * recalcula automaticamente por el trigger trg_aplicar_pago cada vez
 * que se inserta un pago; el Service nunca lo escribe directamente.
 */
public enum EstadoPago implements EnumBd {
    PENDIENTE("Pendiente"),
    ANTICIPO_50("Anticipo 50%"),
    PAGADO_TOTAL("Pagado Total");

    private final String valorBd;

    EstadoPago(String valorBd) {
        this.valorBd = valorBd;
    }

    @Override
    public String getValorBd() {
        return valorBd;
    }

    public static EstadoPago desde(String valorBd) {
        return EnumBd.desde(EstadoPago.class, valorBd);
    }
}

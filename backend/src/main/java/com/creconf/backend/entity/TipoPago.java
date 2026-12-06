package com.creconf.backend.entity;

/** ENUM nativo "tipo_pago_enum" (V18): los 6 tipos de pago que usa la empresa. */
public enum TipoPago implements EnumBd {
    /** Pago para iniciar el diseño (primer pago, menos del 50%). */
    ANTICIPO_DISENO("Anticipo de diseño"),
    /** Deja pagado exactamente el 50%: habilita la produccion. */
    ANTICIPO_50("Anticipo del 50%"),
    /** Abono adicional que no termina de pagar. */
    AMORTIZACION("Amortización del saldo"),
    /** Termina de pagar lo pendiente. */
    CANCELACION_SALDO("Cancelación del saldo restante"),
    /** El 100% en una sola vez. */
    PAGO_TOTAL("Pago total"),
    /** Primer pago (o hasta llegar) por encima del 50%, sin completar el total. */
    ANTICIPO_SUPERIOR_50("Anticipo superior al 50%");

    private final String valorBd;

    TipoPago(String valorBd) {
        this.valorBd = valorBd;
    }

    @Override
    public String getValorBd() {
        return valorBd;
    }
}

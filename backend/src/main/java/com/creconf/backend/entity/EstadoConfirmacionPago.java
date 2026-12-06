package com.creconf.backend.entity;

/** Corresponde al ENUM nativo de Postgres "estado_confirmacion_pago". */
public enum EstadoConfirmacionPago implements EnumBd {
    PENDIENTE("Pendiente"),
    VERIFICADO("Verificado"),
    RECHAZADO("Rechazado");

    private final String valorBd;

    EstadoConfirmacionPago(String valorBd) {
        this.valorBd = valorBd;
    }

    @Override
    public String getValorBd() {
        return valorBd;
    }

    public static EstadoConfirmacionPago desde(String valorBd) {
        return EnumBd.desde(EstadoConfirmacionPago.class, valorBd);
    }
}

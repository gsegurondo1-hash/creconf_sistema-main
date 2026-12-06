package com.creconf.backend.entity;

/** ENUM nativo "tipo_entrega_enum". */
public enum TipoEntrega implements EnumBd {
    RETIRO_ALMACEN("Retiro en Almacén"),
    DELIVERY_LOCAL("Delivery Local"),
    ENVIO_NACIONAL("Envío Nacional");

    private final String valorBd;

    TipoEntrega(String valorBd) {
        this.valorBd = valorBd;
    }

    @Override
    public String getValorBd() {
        return valorBd;
    }
}

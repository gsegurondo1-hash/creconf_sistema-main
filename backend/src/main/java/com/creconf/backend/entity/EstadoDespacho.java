package com.creconf.backend.entity;

/**
 * ENUM nativo "estado_despacho_enum".
 *   PROGRAMADO  -> EN_TRANSITO | ENTREGADO (retiro en almacen) | OBSERVADO
 *   EN_TRANSITO -> ENTREGADO | OBSERVADO
 *   OBSERVADO   -> PROGRAMADO (se reprograma: cliente ausente, direccion mal...)
 *   ENTREGADO   : final
 */
public enum EstadoDespacho implements EnumBd {
    PROGRAMADO("Programado"),
    EN_TRANSITO("En Tránsito"),
    ENTREGADO("Entregado"),
    OBSERVADO("Observado");

    private final String valorBd;

    EstadoDespacho(String valorBd) {
        this.valorBd = valorBd;
    }

    @Override
    public String getValorBd() {
        return valorBd;
    }

    public boolean puedePasarA(EstadoDespacho destino) {
        return switch (this) {
            case PROGRAMADO -> destino == EN_TRANSITO || destino == ENTREGADO || destino == OBSERVADO;
            case EN_TRANSITO -> destino == ENTREGADO || destino == OBSERVADO;
            case OBSERVADO -> destino == PROGRAMADO;
            case ENTREGADO -> false;
        };
    }
}

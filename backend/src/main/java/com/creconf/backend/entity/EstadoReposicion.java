package com.creconf.backend.entity;

/**
 * ENUM nativo "estado_reposicion_enum": prendas con falla que hay que rehacer.
 *   PENDIENTE  -> EN_PROCESO (se empieza a rehacer) | RECHAZADO (no procede)
 *   EN_PROCESO -> REHECHO
 *   REHECHO    -> APROBADO (paso control de calidad) | EN_PROCESO (sigue mal)
 *   APROBADO, RECHAZADO: cerrados
 */
public enum EstadoReposicion implements EnumBd {
    PENDIENTE("Pendiente"),
    EN_PROCESO("En Proceso"),
    REHECHO("Rehecho"),
    APROBADO("Aprobado"),
    RECHAZADO("Rechazado");

    private final String valorBd;

    EstadoReposicion(String valorBd) {
        this.valorBd = valorBd;
    }

    @Override
    public String getValorBd() {
        return valorBd;
    }

    public boolean puedePasarA(EstadoReposicion destino) {
        return switch (this) {
            case PENDIENTE -> destino == EN_PROCESO || destino == RECHAZADO;
            case EN_PROCESO -> destino == REHECHO;
            case REHECHO -> destino == APROBADO || destino == EN_PROCESO;
            case APROBADO, RECHAZADO -> false;
        };
    }

    public boolean estaAbierta() {
        return this != APROBADO && this != RECHAZADO;
    }
}

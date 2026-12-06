package com.creconf.backend.entity;

/**
 * ENUM nativo "estado_diseno_enum".
 * Flujo: PENDIENTE -> EN_PROCESO -> APROBADO (final)
 *                        ^   |
 *                        |   v
 *                      RECHAZADO (el cliente pide cambios; suma una revision)
 */
public enum EstadoDiseno implements EnumBd {
    PENDIENTE("Pendiente"),
    EN_PROCESO("En Proceso"),
    APROBADO("Aprobado"),
    RECHAZADO("Rechazado");

    private final String valorBd;

    EstadoDiseno(String valorBd) {
        this.valorBd = valorBd;
    }

    @Override
    public String getValorBd() {
        return valorBd;
    }
}

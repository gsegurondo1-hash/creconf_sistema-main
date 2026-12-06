package com.creconf.backend.entity;

/** ENUM nativo "estado_etapa_enum". */
public enum EstadoEtapa implements EnumBd {
    EN_PROCESO("En Proceso"),
    COMPLETADO("Completado");

    private final String valorBd;

    EstadoEtapa(String valorBd) {
        this.valorBd = valorBd;
    }

    @Override
    public String getValorBd() {
        return valorBd;
    }
}

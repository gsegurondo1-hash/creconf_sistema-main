package com.creconf.backend.entity;

/** Tema de la interfaz que eligio el usuario (columna usuario.tema_preferido, V16). */
public enum TemaVisual implements EnumBd {
    CLARO("claro"),
    OSCURO("oscuro");

    private final String valorBd;

    TemaVisual(String valorBd) {
        this.valorBd = valorBd;
    }

    @Override
    public String getValorBd() {
        return valorBd;
    }

    public TemaVisual opuesto() {
        return this == CLARO ? OSCURO : CLARO;
    }
}

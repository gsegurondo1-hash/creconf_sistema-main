package com.creconf.backend.entity;

/** ENUM nativo "tipo_almacen_enum": que clase de prenda terminada hay en stock. */
public enum TipoAlmacen implements EnumBd {
    SOBRANTE_PRODUCCION("Sobrante de Producción"),
    MUESTRA_EXHIBICION("Muestra de Exhibición"),
    REMATE("Remate");

    private final String valorBd;

    TipoAlmacen(String valorBd) {
        this.valorBd = valorBd;
    }

    @Override
    public String getValorBd() {
        return valorBd;
    }
}

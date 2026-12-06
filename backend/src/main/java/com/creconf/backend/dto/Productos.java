package com.creconf.backend.dto;

import java.math.BigDecimal;

/** Datos del catalogo que no son el producto en si. */
public final class Productos {

    private Productos() {
    }

    /**
     * Precio de una talla del producto (V19). ajuste = precio - precio base (puede ser negativo:
     * tallas de niño). colores = cuantas variantes (colores) de esa talla tiene. distintos = true
     * si los colores de esa talla no tienen todos el mismo precio.
     */
    public record PrecioTalla(String talla, BigDecimal precio, BigDecimal ajuste, int colores, boolean distintos) {
    }
}

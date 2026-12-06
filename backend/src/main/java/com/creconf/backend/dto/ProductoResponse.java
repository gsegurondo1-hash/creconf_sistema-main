package com.creconf.backend.dto;

import java.math.BigDecimal;

/** Producto del catalogo. V19: marca, codigo, venta y coleccion. */
public record ProductoResponse(
        Integer idProducto,
        Integer idTipoProducto,
        String nombreTipoProducto,
        String nombre,
        String linea,
        String descripcion,
        BigDecimal precioBase,
        String moneda,
        boolean habilitado,
        String marca,
        String codigo,
        String venta,
        String coleccion
) {
    /** "COM-002 · Combo STRIVO…" o solo el nombre si no tiene codigo. */
    public String nombreConCodigo() {
        return codigo == null ? nombre : codigo + " · " + nombre;
    }
}

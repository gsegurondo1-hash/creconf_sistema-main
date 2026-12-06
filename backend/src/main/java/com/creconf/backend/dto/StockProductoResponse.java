package com.creconf.backend.dto;

import com.creconf.backend.entity.TipoAlmacen;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

public record StockProductoResponse(
        Integer idStockProducto,
        Integer idProducto,
        String nombreProducto,
        Integer idPedidoOrigen,
        String nroHojaPedidoOrigen,
        TipoAlmacen tipoAlmacen,
        Integer cantidad,
        boolean estaPersonalizado,
        BigDecimal precioRemate,
        String moneda,
        String ubicacionAlmacen,
        String motivoIngreso,
        OffsetDateTime fechaIngreso
) {
}

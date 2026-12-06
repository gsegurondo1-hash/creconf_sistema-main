package com.creconf.backend.dto;

import java.math.BigDecimal;
import java.util.List;

public record DetallePedidoResponse(
        Integer idDetallePedido,
        Integer idVariante,
        Integer idProducto,
        String nombreProducto,
        String talla,
        String colorBase,
        Integer cantidad,
        BigDecimal precioUnitario,
        BigDecimal subtotal,
        List<DetallePedidoItemResponse> items
) {
}

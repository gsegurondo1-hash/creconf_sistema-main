package com.creconf.backend.dto;

import java.math.BigDecimal;

public record DetalleCompraResponse(
        Integer idDetalleCompra,
        Integer idInsumo,
        String codigoSku,
        String nombreInsumo,
        String unidadMedida,
        BigDecimal cantidad,
        BigDecimal costoUnitario,
        BigDecimal subtotal
) {
}

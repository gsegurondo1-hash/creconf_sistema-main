package com.creconf.backend.dto;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;

public record CompraResponse(
        Integer idCompra,
        Integer idProveedor,
        String nombreProveedor,
        Integer idUsuarioRegistra,
        String nombreUsuarioRegistra,
        OffsetDateTime fechaCompra,
        BigDecimal totalCompra,
        String moneda,
        BigDecimal tipoCambio,
        BigDecimal totalEnBolivianos,
        String referenciaFactura,
        List<DetalleCompraResponse> detalles
) {
}
